package deliverycore

import (
	"crypto/sha256"
	"errors"
	"sync"
)

// These private records are issued by the serialized storage owner, after its
// original incoming producer registration and common-quota checkpoint. No JNI
// callback, caller boolean or transport ACK is a constructor for these records.
type receiveControl struct {
	operation, generation, epoch int64
	worker, identity             string
	charged                      int64
}
type receiveAllocation struct {
	control         *receiveControl
	identity        string
	length, charged int64
}
type receiveReceipt struct {
	allocation        *receiveAllocation
	length            int64
	digest            [sha256.Size]byte
	storageAllocation int64 // Exact original Android closed receipt, not a caller token.
}
type receiveOwner interface {
	prepare(operation, generation, controlBytes int64) (*receiveControl, error)
	reserve(*receiveControl, int64, int64) (*receiveAllocation, error)
	write(*receiveAllocation, int64, []byte) error // borrowed only until this call returns
	commit(*receiveAllocation, int64, [sha256.Size]byte) (*receiveReceipt, error)
	drain(operation, generation int64, control *receiveControl) error
	cancel(operation, generation int64, control *receiveControl) error
	retired(operation, generation int64, control *receiveControl) (bool, error)
}

// OwnedReceiveSink has no public positive factory. Its zero value refuses work.
// The Android-only concrete bridge binds its original registered owner; a
// foreign caller cannot substitute its own storage callbacks.
// No local path, FD, peer filename or receipt is accepted from a caller.
type OwnedReceiveSink struct {
	mu                    sync.Mutex
	owner                 receiveOwner
	control               *receiveControl
	allocation            *receiveAllocation
	receipt               *receiveReceipt
	offset                int64
	attempted, cancelling bool
	operation, generation int64
}

func receivePayloadCharge(n int64) (int64, error) {
	if n < 0 || n > maxPayload {
		return 0, errors.New("receive_length_refused")
	}
	// Exact private fixed-frame inlet profile, admitted atomically by its original
	// Android owner: output L plus two cumulative Parcel payload representations
	// W and finite 1024-byte per-write metadata. Fixed arrays/control precede this.
	chunkBytes := int64(sourceChunkLimit)
	nchunks := (n + chunkBytes - 1) / chunkBytes
	return n + 2*chunkBytes*nchunks + 1024*nchunks, nil
}
func (s *OwnedReceiveSink) prepare(op, gen int64) error {
	if s == nil {
		return errors.New("receive_owner_required")
	}
	s.mu.Lock()
	if s.owner == nil || s.attempted || s.cancelling || op <= 0 || gen <= 0 || (s.operation != 0 && (s.operation != op || s.generation != gen)) {
		s.mu.Unlock()
		return errors.New("receive_owner_required")
	}
	s.attempted = true
	s.operation, s.generation = op, gen
	owner := s.owner
	s.mu.Unlock()
	c, err := owner.prepare(op, gen, privateWorkingLimit)
	s.mu.Lock()
	defer s.mu.Unlock()
	// Retain even malformed/failed partial admissions for original owner cleanup.
	s.control = c
	if err != nil || c == nil || c.operation != op || c.generation != gen || c.epoch <= 0 || c.worker == "" || c.identity == "" || c.charged != privateWorkingLimit {
		return errors.New("receive_control_refused")
	}
	return nil
}
func (s *OwnedReceiveSink) reserve(n int64) error {
	charge, err := receivePayloadCharge(n)
	if err != nil {
		return err
	}
	s.mu.Lock()
	c := s.control
	owner := s.owner
	if c == nil || s.cancelling || s.allocation != nil {
		s.mu.Unlock()
		return errors.New("receive_reservation_refused")
	}
	s.mu.Unlock()
	a, err := owner.reserve(c, n, charge)
	s.mu.Lock()
	defer s.mu.Unlock()
	s.allocation = a
	if err != nil || a == nil || a.control != c || a.identity == "" || a.identity == c.identity || a.length != n || a.charged != charge || s.cancelling {
		return errors.New("receive_reservation_refused")
	}
	return nil
}
func (s *OwnedReceiveSink) write(off int64, p []byte) error {
	s.mu.Lock()
	a := s.allocation
	owner := s.owner
	if a == nil || s.cancelling || s.receipt != nil || off != s.offset || len(p) == 0 || len(p) > int(sourceChunkLimit) || off < 0 || int64(len(p)) > a.length-off {
		s.mu.Unlock()
		return errors.New("receive_write_refused")
	}
	s.mu.Unlock()
	if err := owner.write(a, off, p); err != nil {
		return err
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.cancelling {
		return errors.New("receive_cancelled")
	}
	s.offset += int64(len(p))
	return nil
}
func (s *OwnedReceiveSink) closeVerified(n int64, digest [sha256.Size]byte) error {
	s.mu.Lock()
	a := s.allocation
	owner := s.owner
	if a == nil || s.cancelling || s.receipt != nil || n != a.length || s.offset != n {
		s.mu.Unlock()
		return errors.New("receive_commit_refused")
	}
	s.mu.Unlock()
	r, err := owner.commit(a, n, digest)
	s.mu.Lock()
	defer s.mu.Unlock()
	if err != nil || r == nil || r.allocation != a || r.length != n || r.digest != digest || s.cancelling {
		return errors.New("receive_commit_refused")
	}
	s.receipt = r
	return nil
}

// fence is publication invalidation, not handle retirement. The Android owner's
// fence only changes a volatile admission flag; it never waits for storage I/O.
func (s *OwnedReceiveSink) fence() {
	if s == nil {
		return
	}
	s.mu.Lock()
	s.cancelling = true
	owner := s.owner
	s.mu.Unlock()
	if f, ok := owner.(interface{ fence() }); ok {
		f.fence()
	}
}
func (s *OwnedReceiveSink) terminal() error {
	if s == nil {
		return nil
	}
	s.mu.Lock()
	owner, c, op, gen, attempted := s.owner, s.control, s.operation, s.generation, s.attempted
	drain := s.receipt != nil && !s.cancelling
	s.mu.Unlock()
	if owner == nil || (!attempted && op == 0) {
		return nil
	}
	if drain {
		return owner.drain(op, gen, c)
	}
	return owner.cancel(op, gen, c)
}

// Release only foreign-object pinning after native callbacks, workers, sockets
// and this inlet have actually drained; it never releases journal quota.
func (s *OwnedReceiveSink) release() {
	if s == nil {
		return
	}
	s.mu.Lock()
	owner := s.owner
	s.mu.Unlock()
	if r, ok := owner.(interface{ release() }); ok {
		r.release()
	}
}
func (s *OwnedReceiveSink) retired() (bool, error) {
	if s == nil {
		return true, nil
	}
	s.mu.Lock()
	owner, c, attempted, op, gen := s.owner, s.control, s.attempted, s.operation, s.generation
	s.mu.Unlock()
	if owner == nil || (!attempted && op == 0) {
		return true, nil
	}
	// nil after a failed prepare does not establish no entered producer. The
	// original owner must affirm retirement even for a partial/no-record entry.
	return owner.retired(op, gen, c)
}
