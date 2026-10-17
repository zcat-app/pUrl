//go:build android && cgo

package deliverycore

/*
#include <stdint.h>
int64_t purl_receive_call(int32_t refnum, int32_t command, int64_t operation, int64_t generation, int64_t first, int64_t second, void *bytes, int32_t count);
int32_t purl_receive_event(int32_t refnum, int32_t command, int64_t operation, int64_t first, int64_t second, int32_t offer);
*/
import "C"

import (
	"crypto/sha256"
	"errors"
	"runtime"
	"sync"
	"unsafe"

	"golang.org/x/mobile/bind/seq"
)

// Only the concrete final Android adapter can issue these private calls. These
// lowercase cgo exports are not a generic gobind callback/factory API. The C
// implementation is appended to the existing pinned deliverycore region TU.
const (
	androidReceiveBind = iota
	androidReceivePrepare
	androidReceiveReserve
	androidReceiveWrite
	androidReceiveCommit
	androidReceiveDrain
	androidReceiveAbort
	androidReceiveRetired
	androidReceiveFence
)

var errAndroidReceiveRefused = errors.New("receive_original_owner_refused")

type androidReceiveOwner struct {
	mu     sync.Mutex
	ref    *seq.Ref
	client *Client
	// UUID owner/job/boot/incarnation (two halves each), worker/store action/
	// generation/workspace, storage PID/start/UID, transfer PID/start/UID, INBOUND.
	facts                                                        [19]int64
	operation, generation                                        int64
	control                                                      *receiveControl
	allocation                                                   *receiveAllocation
	receipt                                                      *receiveReceipt
	aborted, drained, actorsDrained, released                    bool
	fenced, drainAttempted, abortAttempted, observationAttempted bool
}

func androidUUID(high, low int64) string {
	const digits = "0123456789abcdef"
	var out [36]byte
	position := 0
	for index := 0; index < 16; index++ {
		if index == 4 || index == 6 || index == 8 || index == 10 {
			out[position] = '-'
			position++
		}
		value, byteIndex := uint64(high), index
		if index >= 8 {
			value, byteIndex = uint64(low), index-8
		}
		shift := uint(56 - 8*byteIndex)
		b := byte(value >> shift)
		out[position], out[position+1] = digits[b>>4], digits[b&15]
		position += 2
	}
	return string(out[:])
}

//export purl_receive_capture
func purl_receive_capture(clientRef C.int32_t, adapterRef C.int32_t, facts *C.int64_t, code *C.uint8_t, codeLength C.int32_t, confirmed C.int32_t) (C.int32_t, C.int32_t) {
	fail := func() (C.int32_t, C.int32_t) {
		return C.int32_t(seq.NullRefNum), C.int32_t(seq.ToRefNum(errAndroidReceiveRefused))
	}
	if clientRef >= 0 || adapterRef <= 0 || adapterRef == seq.NullRefNum || facts == nil || code == nil || codeLength < 1 || codeLength > 255 || confirmed != 1 {
		return fail()
	}
	client, ok := seq.FromRefNum(int32(clientRef)).Get().(*Client)
	if !ok || client == nil || !client.initialized || !client.platform || client.working == nil {
		return fail()
	}
	owner := &androidReceiveOwner{ref: seq.FromRefNum(int32(adapterRef)), client: client}
	for index, value := range unsafe.Slice(facts, 19) {
		owner.facts[index] = int64(value)
	}
	f := owner.facts
	if f[8] <= 0 || f[9] <= 0 || f[10] <= 0 || f[11] <= 0 || f[12] <= 0 || f[13] <= 0 || f[14] < 0 || f[15] <= 0 || f[16] <= 0 || f[17] != f[14] || f[18] != 1 || f[12] == f[15] {
		return fail()
	}
	client.sendMu.Lock()
	client.working.mu.Lock()
	claim := client.working.claim
	valid := claim != nil && claim.receiving && !claim.receiveClaimed && !claim.sendClaimed && claim.id == f[11] && claim.worker == f[8] && claim.operation == f[9] && claim.generation == f[10] && claim.job == androidUUID(f[2], f[3])
	client.working.mu.Unlock()
	client.sendMu.Unlock()
	if !valid {
		return fail()
	}
	// Code is bounded ASCII copied once from the JNI stack, never a retained C pointer.
	enteredCode := string(unsafe.Slice((*byte)(unsafe.Pointer(code)), int(codeLength)))
	sink := &OwnedReceiveSink{owner: owner}
	op, err := client.NewReceive(f[10], enteredCode, true, sink, owner)
	if err != nil {
		return C.int32_t(seq.NullRefNum), C.int32_t(seq.ToRefNum(err))
	}
	owner.operation, owner.generation = op.ID(), op.SinkGeneration()
	sink.operation, sink.generation = owner.operation, owner.generation
	// Bind only the actual returned factory result. A failed bind still returns
	// that original operation for Java retention/cancellation; it never reclaims.
	if owner.call(androidReceiveBind, 0, 0, nil) != 1 {
		op.Cancel()
	}
	return C.int32_t(seq.ToRefNum(op)), C.int32_t(seq.NullRefNum)
}

func (a *androidReceiveOwner) call(command int32, first, second int64, bytes []byte) int64 {
	a.mu.Lock()
	ref := a.ref
	if a.released || ref == nil {
		a.mu.Unlock()
		return -1
	}
	// Existing Seq transit increment is consumed by go_seq_from_refnum in C.
	refnum := ref.Bind_IncNum()
	a.mu.Unlock()
	var pointer unsafe.Pointer
	if len(bytes) > 0 {
		pointer = unsafe.Pointer(&bytes[0])
	}
	result := C.purl_receive_call(C.int32_t(refnum), C.int32_t(command), C.int64_t(a.operation), C.int64_t(a.generation), C.int64_t(first), C.int64_t(second), pointer, C.int32_t(len(bytes)))
	// Equivalent to the existing fromSlice(false) region path: pointer-free Go
	// memory is borrowed only until synchronous C/Java/Binder returns.
	runtime.KeepAlive(bytes)
	runtime.KeepAlive(ref)
	return int64(result)
}
func (a *androidReceiveOwner) prepare(op, gen, controlBytes int64) (*receiveControl, error) {
	if op != a.operation || gen != a.generation || controlBytes != privateWorkingLimit || a.call(androidReceivePrepare, 0, 0, nil) != 1 {
		return nil, errAndroidReceiveRefused
	}
	control := &receiveControl{operation: op, generation: gen, epoch: a.facts[11], worker: androidUUID(a.facts[6], a.facts[7]), identity: androidUUID(a.facts[2], a.facts[3]), charged: privateWorkingLimit}
	a.mu.Lock()
	a.control = control
	a.mu.Unlock()
	return control, nil
}
func (a *androidReceiveOwner) reserve(control *receiveControl, length, charged int64) (*receiveAllocation, error) {
	expected, err := receivePayloadCharge(length)
	a.mu.Lock()
	original := a.control
	a.mu.Unlock()
	if err != nil || control != original || charged != expected || a.call(androidReceiveReserve, length, charged, nil) != 1 {
		return nil, errAndroidReceiveRefused
	}
	allocation := &receiveAllocation{control: control, identity: "original-inbound-payload", length: length, charged: charged}
	a.mu.Lock()
	a.allocation = allocation
	a.mu.Unlock()
	return allocation, nil
}
func (a *androidReceiveOwner) write(allocation *receiveAllocation, offset int64, bytes []byte) error {
	a.mu.Lock()
	original := a.allocation
	a.mu.Unlock()
	if allocation != original || a.call(androidReceiveWrite, offset, 0, bytes) != 1 {
		return errAndroidReceiveRefused
	}
	return nil
}
func (a *androidReceiveOwner) commit(allocation *receiveAllocation, length int64, hash [sha256.Size]byte) (*receiveReceipt, error) {
	a.mu.Lock()
	original := a.allocation
	a.mu.Unlock()
	if allocation == nil || allocation != original || length != allocation.length {
		return nil, errAndroidReceiveRefused
	}
	storageAllocation := a.call(androidReceiveCommit, length, 0, hash[:])
	if storageAllocation <= 0 {
		return nil, errAndroidReceiveRefused
	}
	receipt := &receiveReceipt{allocation: allocation, length: length, digest: hash, storageAllocation: storageAllocation}
	a.mu.Lock()
	a.receipt = receipt
	a.mu.Unlock()
	return receipt, nil
}
func (a *androidReceiveOwner) drain(op, gen int64, control *receiveControl) error {
	a.mu.Lock()
	if op != a.operation || gen != a.generation || control != a.control {
		a.mu.Unlock()
		return errAndroidReceiveRefused
	}
	if a.drained && !a.fenced {
		a.mu.Unlock()
		return nil
	}
	if a.fenced || a.drainAttempted || a.receipt == nil || op != a.operation || gen != a.generation || control != a.control {
		a.mu.Unlock()
		return errAndroidReceiveRefused
	}
	a.drainAttempted = true // No replay after uncertain storage dispatch.
	a.mu.Unlock()
	if a.call(androidReceiveDrain, 0, 0, nil) != 1 {
		return errAndroidReceiveRefused
	}
	a.mu.Lock()
	a.drained = true
	a.mu.Unlock()
	return nil
}
func (a *androidReceiveOwner) fence() {
	a.mu.Lock()
	if a.fenced {
		a.mu.Unlock()
		return
	}
	a.fenced = true
	a.mu.Unlock()
	_ = a.call(androidReceiveFence, 0, 0, nil)
}
func (a *androidReceiveOwner) cancel(op, gen int64, control *receiveControl) error {
	// Fence is monitor-free and always precedes the potentially blocking abort.
	a.fence()
	a.mu.Lock()
	if op != a.operation || gen != a.generation || (control != nil && control != a.control) {
		a.mu.Unlock()
		return errAndroidReceiveRefused
	}
	if a.aborted {
		a.mu.Unlock()
		return nil
	}
	if a.abortAttempted || op != a.operation || gen != a.generation || (control != nil && control != a.control) {
		a.mu.Unlock()
		return errAndroidReceiveRefused
	}
	a.abortAttempted = true
	a.observationAttempted = false
	a.actorsDrained = false
	a.mu.Unlock()
	if a.call(androidReceiveAbort, 0, 0, nil) != 1 {
		return errAndroidReceiveRefused
	}
	a.mu.Lock()
	a.aborted = true
	a.mu.Unlock()
	return nil
}
func (a *androidReceiveOwner) retired(op, gen int64, control *receiveControl) (bool, error) {
	a.mu.Lock()
	if op != a.operation || gen != a.generation || (control != nil && control != a.control) {
		a.mu.Unlock()
		return false, errAndroidReceiveRefused
	}
	if a.actorsDrained {
		a.mu.Unlock()
		return true, nil
	}
	if (!a.aborted && !a.drained) || a.observationAttempted {
		a.mu.Unlock()
		return false, nil
	}
	a.observationAttempted = true // One finite attempt per terminal mode; false/unknown remains blocked.
	aborting := a.aborted
	a.mu.Unlock()
	result := a.call(androidReceiveRetired, 0, 0, nil)
	if result < 0 {
		return false, errAndroidReceiveRefused
	}
	a.mu.Lock()
	if a.aborted != aborting || (a.fenced && !a.aborted) {
		a.mu.Unlock()
		return false, nil
	}
	if result == 1 {
		a.actorsDrained = true
	}
	a.mu.Unlock()
	return result == 1, nil
}
func (a *androidReceiveOwner) release() {
	a.mu.Lock()
	if !a.actorsDrained || a.released {
		a.mu.Unlock()
		return
	}
	a.released = true
	ref := a.ref
	a.ref = nil
	a.mu.Unlock()
	// Only the existing foreign-object pin is released, after native callers have
	// drained. The Android owner/arrays/process and all quota remain separately owned.
	runtime.SetFinalizer(ref, nil)
	seq.FinalizeRef(ref)
}
func (a *androidReceiveOwner) event(command int32, operation, first, second int64, offer *ReceiveOffer) (int32, error) {
	a.mu.Lock()
	ref := a.ref
	if a.released || ref == nil {
		a.mu.Unlock()
		return 0, errAndroidReceiveRefused
	}
	number := ref.Bind_IncNum()
	a.mu.Unlock()
	offerRef := int32(seq.NullRefNum)
	if offer != nil {
		offerRef = seq.ToRefNum(offer)
	}
	result := C.purl_receive_event(C.int32_t(number), C.int32_t(command), C.int64_t(operation), C.int64_t(first), C.int64_t(second), C.int32_t(offerRef))
	runtime.KeepAlive(ref)
	if result < 0 {
		return 0, errAndroidReceiveRefused
	}
	return int32(result), nil
}
func (a *androidReceiveOwner) Offer(operation int64, offer *ReceiveOffer, milliseconds int32) (int32, error) {
	return a.event(0, operation, int64(milliseconds), 0, offer)
}
func (a *androidReceiveOwner) Progress(operation, received, total int64) (int32, error) {
	return a.event(1, operation, received, total, nil)
}
func (a *androidReceiveOwner) Outcome(operation int64, status int32) (int32, error) {
	return a.event(2, operation, int64(status), 0, nil)
}
