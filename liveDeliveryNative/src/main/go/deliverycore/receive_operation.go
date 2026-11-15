package deliverycore

import (
	"context"
	"crypto/sha256"
	"errors"
	"io"
	"strconv"
	"strings"
	"time"

	"github.com/psanford/wormhole-william/wordlist"
	"github.com/psanford/wormhole-william/wormhole"
)

const ReceiveStored int32 = 1 // local verified staging, never scan/Keep/peer ACK confirmation
const ReceiveFailed int32 = 2

const privateReceiveReadDebit int64 = 256 // cumulative per actual collect Read; shared relay framing envelope
const ReceiveDeclined int32 = 3

type ReceiveOffer struct {
	operation, generation, length int64
	name                          string
}

func (f *ReceiveOffer) OperationID() int64 {
	if f == nil {
		return 0
	}
	return f.operation
}
func (f *ReceiveOffer) Generation() int64 {
	if f == nil {
		return 0
	}
	return f.generation
}
func (f *ReceiveOffer) DeclaredBytes() int64 {
	if f == nil {
		return 0
	}
	return f.length
}
func (f *ReceiveOffer) SuggestedName() string {
	if f == nil {
		return ""
	}
	return f.name
}

type ReceiveEvents interface {
	Offer(operationID int64, offer *ReceiveOffer, decisionMilliseconds int32) (int32, error)
	Progress(operationID, receivedBytes, totalBytes int64) (int32, error)
	Outcome(operationID int64, status int32) (int32, error)
}

// The private sentinel occupies the existing Client slot but is never returned
// as a SendOperation or passed to sender start/cancel/run/retire/workerDone. Only
// common route/callback/socket guards are reused. No Source authority exists.
type ReceiveOperation struct {
	lease                            *SendOperation
	generation                       int64
	code                             string
	sink                             *OwnedReceiveSink
	events                           ReceiveEvents
	working                          *privateWorking
	incoming                         *wormhole.IncomingMessage
	offer                            *ReceiveOffer
	decision                         chan bool
	decisionDeadline                 time.Time
	decided, sinkRetired, coreClosed bool
	completed, abortRequested        bool
	stopCalls                        int // Accepted stop/fence handoffs retain this original owner.
	elapsedDeadline                  int64
	elapsedNow                       func() (int64, error)
	arena                            []byte
}

// NewReceive reserves one dormant slot only. originConfirmed records explicit
// private-origin consent, never storage/scanner authority. Connect separately
// requires the sealed original-producer/control reservation inlet.
func (c *Client) NewReceive(generation int64, code string, originConfirmed bool, sink *OwnedReceiveSink, events ReceiveEvents) (*ReceiveOperation, error) {
	if c == nil || !c.initialized || generation <= 0 || !originConfirmed || !receiveCode(code) || sink == nil || absent(events) {
		return nil, errors.New("receive_metadata_refused")
	}
	c.sendMu.Lock()
	defer c.sendMu.Unlock()
	if c.activeSend != nil {
		return nil, errors.New("operation_busy")
	}
	if c.sendSequence == int64(^uint64(0)>>1) {
		return nil, errors.New("operation_identity_exhausted")
	}
	if c.platform {
		if err := c.working.claimReceive(generation); err != nil {
			return nil, err
		}
	}
	c.sendSequence++
	ctx, cancel := context.WithCancel(context.Background())
	l := &SendOperation{owner: c, id: c.sendSequence, ctx: ctx, cancel: cancel, done: make(chan struct{}), wake: make(chan struct{}, 1), now: time.Now}
	configureOperationClock(l)
	w := c.working
	if w == nil {
		w = newPrivateWorking()
	}
	o := &ReceiveOperation{lease: l, generation: generation, code: code, sink: sink, events: events, working: w, decision: make(chan bool, 1), elapsedNow: elapsedMilliseconds}
	c.activeSend = l
	return o, nil
}
func receiveCode(code string) bool {
	if len(code) > 255 {
		return false
	}
	parts := strings.Split(code, "-")
	if len(parts) != 7 {
		return false
	}
	n, e := strconv.ParseUint(parts[0], 10, 32)
	if e != nil || n == 0 || strconv.FormatUint(n, 10) != parts[0] {
		return false
	}
	for i := 0; i < 6; i++ {
		found := false
		for _, p := range wordlist.RawWords {
			word := p.Odd
			if i%2 != 0 {
				word = p.Even
			}
			if parts[i+1] == word {
				found = true
				break
			}
		}
		if !found {
			return false
		}
	}
	return true
}
func (o *ReceiveOperation) ID() int64 {
	if o == nil || o.lease == nil {
		return 0
	}
	return o.lease.id
}
func (o *ReceiveOperation) SinkGeneration() int64 {
	if o == nil {
		return 0
	}
	return o.generation
}
func (o *ReceiveOperation) Retired() bool {
	if o == nil || o.lease == nil {
		return false
	}
	return o.lease.Retired()
}
func (o *ReceiveOperation) AwaitRetired(ms int32) (bool, error) {
	if o == nil || o.lease == nil {
		return false, errors.New("observation_bounds")
	}
	return o.lease.AwaitRetired(ms)
}

// A one-use explicit action tied to the original published offer. Neither the
// Offer callback return nor expiry ever chooses Receive automatically.
func (o *ReceiveOperation) Receive(offerID int64) error { return o.choose(offerID, true) }
func (o *ReceiveOperation) Decline(offerID int64) error { return o.choose(offerID, false) }
func (o *ReceiveOperation) choose(id int64, accept bool) error {
	if o == nil || o.lease == nil {
		return errors.New("receive_decision_refused")
	}
	l := o.lease
	l.owner.sendMu.Lock()
	defer l.owner.sendMu.Unlock()
	if !l.liveLocked() || !o.elapsedCurrentLocked() || o.offer == nil || id != o.offer.operation || o.decided || !l.now().Before(o.decisionDeadline) {
		return errors.New("receive_decision_refused")
	}
	o.decided = true
	o.decision <- accept
	return nil
}
func (o *ReceiveOperation) Connect() error { return o.connect(0) }

// ConnectBefore binds this original operation to Android elapsedRealtime's
// suspend-inclusive absolute cutoff. It cannot reset or extend a started session.
func (o *ReceiveOperation) ConnectBefore(elapsedDeadlineMilliseconds int64) error {
	if elapsedDeadlineMilliseconds <= 0 {
		return errors.New("connect_deadline_refused")
	}
	return o.connect(elapsedDeadlineMilliseconds)
}
func (o *ReceiveOperation) connect(elapsedDeadline int64) error {
	if o == nil || o.lease == nil {
		return errors.New("connect_refused")
	}
	l := o.lease
	l.owner.sendMu.Lock()
	remaining := 5 * time.Minute
	if elapsedDeadline != 0 {
		now, err := o.elapsedNow()
		if err != nil || now < 0 || elapsedDeadline <= now || elapsedDeadline-now > 7200000 {
			l.owner.sendMu.Unlock()
			return errors.New("connect_deadline_refused")
		}
		remaining = time.Duration(elapsedDeadline-now) * time.Millisecond
	}
	if l.started || !l.liveLocked() {
		l.owner.sendMu.Unlock()
		return errors.New("connect_refused")
	}
	o.elapsedDeadline = elapsedDeadline
	l.started = true
	l.absolute = l.now().Add(remaining)
	l.idle = l.now().Add(60 * time.Second)
	l.workers += 2
	l.owner.sendMu.Unlock()
	go o.watch()
	go o.run()
	return nil
}

// Called with the original owner locked. This is a local clock read, never a
// foreign Gate/Binder call that could strand the independent expiry watch.
func (o *ReceiveOperation) elapsedCurrentLocked() bool {
	if o.elapsedDeadline == 0 {
		return true
	}
	now, err := o.elapsedNow()
	return err == nil && now >= 0 && now < o.elapsedDeadline
}
func (o *ReceiveOperation) Cancel() { o.stop(true) }

// Normal transport shutdown uses the private committed receipt; only public
// Cancel/deadline/failure requests invalidate that pending local decision.
func (o *ReceiveOperation) stop(explicitAbort bool) {
	handoff := o.beginStop(explicitAbort)
	o.completeStop(&handoff)
}

// A stack-owned reference for this one accepted stop call. Its original owner
// remains live from abort publication through the actual cross-runtime fence.
// These phases are private production ownership transitions, not test hooks.
type receiveStopHandoff struct {
	original               *ReceiveOperation
	abort, launch, pending bool
}

func (o *ReceiveOperation) beginStop(explicitAbort bool) receiveStopHandoff {
	if o == nil || o.lease == nil {
		return receiveStopHandoff{}
	}
	l := o.lease
	l.owner.sendMu.Lock()
	defer l.owner.sendMu.Unlock()
	if l.retired || l.owner.activeSend != l {
		return receiveStopHandoff{}
	}
	o.stopCalls++ // BEFORE publishing abort and unlocking; never an unowned fence gap.
	abort := explicitAbort || !o.completed || o.abortRequested
	if abort {
		o.abortRequested = true
		o.sinkRetired = false
	}
	l.cancelled = true
	if !l.started {
		l.settled = true
	}
	launch := !l.retiring
	if launch {
		l.retiring = true
		l.workers++
	}
	return receiveStopHandoff{original: o, abort: abort, launch: launch, pending: true}
}
func (o *ReceiveOperation) completeStop(handoff *receiveStopHandoff) {
	if o == nil || handoff == nil || handoff.original != o || !handoff.pending {
		return
	}
	l := o.lease
	// The Android fence is deliberately outside the Client lock and never waits
	// on storage's writer/monitor. stopCalls retains its pending handoff meanwhile.
	if handoff.abort {
		o.sink.fence()
	}
	l.cancel()
	l.owner.sendMu.Lock()
	if handoff.abort {
		o.sinkRetired = false
	} // A pre-fence observation cannot survive fence return.
	o.stopCalls--
	handoff.pending = false
	launch := handoff.launch
	l.owner.sendMu.Unlock()
	l.signal()
	if launch {
		go o.retire()
	}
}
func (o *ReceiveOperation) workerDone() {
	l := o.lease
	l.owner.sendMu.Lock()
	l.workers-- // Only this run/watch reference; the retirement worker owns final commit.
	l.owner.sendMu.Unlock()
	l.signal()
}

// One original terminal action and its observation share a captured mode and
// entered callback reference. A pending fence or changed mode invalidates it.
func (o *ReceiveOperation) terminalStep() {
	l := o.lease
	l.owner.sendMu.Lock()
	if l.retired || l.owner.activeSend != l || o.stopCalls != 0 || o.sinkRetired {
		l.owner.sendMu.Unlock()
		return
	}
	aborting := o.abortRequested
	l.callbacks++
	l.owner.sendMu.Unlock()
	err := o.sink.terminal()
	retired := false
	if err == nil {
		retired, err = o.sink.retired()
	}
	l.owner.sendMu.Lock()
	l.callbacks--
	if err == nil && retired && !l.retired && l.owner.activeSend == l && o.stopCalls == 0 && o.abortRequested == aborting {
		o.sinkRetired = true
	}
	l.owner.sendMu.Unlock()
}
func (o *ReceiveOperation) retirementReadyLocked() bool {
	l := o.lease
	return !l.retired && l.owner.activeSend == l && l.retiring && l.settled && o.sinkRetired && l.coreRetired &&
		l.workers == 1 && l.callbacks == 0 && l.sockets == 0 && o.stopCalls == 0
}

// Revalidate an advisory ready decision and consume the final original worker
// under the SAME lock that publishes retirement. Accepted Cancel either wins
// before this commit (the worker stays alive), or observes already retired work.
func (o *ReceiveOperation) finishRetirement() bool {
	l := o.lease
	l.owner.sendMu.Lock()
	if !o.retirementReadyLocked() {
		l.owner.sendMu.Unlock()
		return false
	}
	l.workers--
	o.arena = nil
	o.code = ""
	l.retired = true
	l.owner.activeSend = nil
	close(l.done)
	l.owner.sendMu.Unlock()
	o.sink.release() // Foreign pin only; no Android/process/descriptor/quota release.
	return true
}
func (o *ReceiveOperation) watch() {
	defer o.workerDone()
	l := o.lease
	// One reusable timer: elapsed cutoff rechecks do not allocate per tick.
	timer := time.NewTimer(0)
	defer timer.Stop()
	for {
		l.owner.sendMu.Lock()
		deadline := l.idle
		if l.absolute.Before(deadline) {
			deadline = l.absolute
		}
		if !o.decisionDeadline.IsZero() && o.decisionDeadline.Before(deadline) {
			deadline = o.decisionDeadline
		}
		wait := deadline.Sub(l.now())
		if l.clockFailed {
			wait = 0
		}
		if l.suspendClock {
			wait = min(wait, 50*time.Millisecond)
		}
		if o.elapsedDeadline != 0 {
			now, err := o.elapsedNow()
			if err != nil || now < 0 || now >= o.elapsedDeadline {
				wait = 0
			} else {
				wait = min(wait, time.Duration(o.elapsedDeadline-now)*time.Millisecond, 50*time.Millisecond)
			}
		}
		l.owner.sendMu.Unlock()
		if wait <= 0 {
			o.Cancel()
			return
		}
		timer.Reset(wait)
		select {
		case <-l.ctx.Done():
			return
		case <-l.wake:
		case <-timer.C:
		}
	}
}
func (o *ReceiveOperation) liveRoute() bool {
	l := o.lease
	l.owner.sendMu.Lock()
	current := o.elapsedCurrentLocked()
	l.owner.sendMu.Unlock()
	return current && l.live() && l.owner.currentWith(l.ctx, operationGate{l})
}
func (o *ReceiveOperation) run() {
	l := o.lease
	status := ReceiveFailed
	defer func() {
		if l.live() && l.enter() {
			o.events.Outcome(l.id, status)
			l.leave()
		}
		l.owner.sendMu.Lock()
		l.settled = true
		l.owner.sendMu.Unlock()
		o.stop(false)
		o.workerDone()
	}()
	// Original producer/control ownership precedes all working allocation, Gate,
	// TLS, mailbox/relay, parser or plaintext producers. Default sink refuses here.
	if !l.enter() {
		return
	}
	err := o.sink.prepare(l.id, o.generation)
	l.leave()
	if err != nil || !o.liveRoute() {
		return
	}
	if err = o.working.DebitPURL(int64(sourceChunkLimit)); err != nil {
		return
	}
	o.arena = make([]byte, sourceChunkLimit)
	core, err := l.owner.protocolWith(l.ctx, operationGate{l}, operationTrust{l}, l.dial)
	if err != nil {
		return
	}
	if !l.owner.platform {
		if err = core.AttachPURLWorkingOwner(o.working); err != nil {
			return
		}
	}
	l.owner.sendMu.Lock()
	l.core = core
	code := o.code
	l.owner.sendMu.Unlock()
	incoming, err := core.PURLReceiveFile(l.ctx, code)
	if err != nil {
		return
	}
	l.owner.sendMu.Lock()
	o.incoming = incoming
	l.owner.sendMu.Unlock()
	n := incoming.TransferBytes64
	if incoming.Type != wormhole.TransferFile || incoming.FileCount != 1 || n < 0 || n > maxPayload || incoming.UncompressedBytes64 != n || !o.liveRoute() {
		return
	}
	offer := &ReceiveOffer{operation: l.id, generation: o.generation, length: n, name: incoming.Name}
	l.owner.sendMu.Lock()
	o.offer = offer
	o.decisionDeadline = l.now().Add(60 * time.Second)
	if l.absolute.Before(o.decisionDeadline) {
		o.decisionDeadline = l.absolute
	}
	remaining := int32(o.decisionDeadline.Sub(l.now()) / time.Millisecond)
	l.owner.sendMu.Unlock()
	l.signal()
	if !l.enter() {
		return
	}
	v, err := o.events.Offer(l.id, offer, remaining)
	l.leave()
	if v != 1 || err != nil || !o.liveRoute() {
		return
	}
	select {
	case accept := <-o.decision:
		if !accept {
			if l.live() {
				_ = incoming.Reject()
				status = ReceiveDeclined
			}
			return
		}
	case <-l.ctx.Done():
		return
	}
	l.owner.sendMu.Lock()
	decisionLive := l.now().Before(o.decisionDeadline)
	if decisionLive {
		o.decisionDeadline = time.Time{}
	}
	l.owner.sendMu.Unlock()
	l.signal()
	if !decisionLive || !o.liveRoute() || !l.enter() {
		return
	}
	err = o.sink.reserve(n)
	l.leave()
	if err != nil || !o.liveRoute() {
		return
	}
	if err = o.collect(incoming, n); err != nil || !o.liveRoute() {
		return
	}
	l.owner.sendMu.Lock()
	if l.liveLocked() && !o.abortRequested {
		o.completed = true
		status = ReceiveStored
	}
	l.owner.sendMu.Unlock()
}

// One original fixed arena. Coalesce small authenticated records before the
// borrowed storage callback; no per-record JNI producers or copied full plane.
// Per-read metadata debit is cumulative and may refuse adversarial tiny records.
func (o *ReceiveOperation) collect(r io.Reader, n int64) error {
	l := o.lease
	h := sha256.New()
	off := int64(0)
	filled := 0
	eof := false
	emptyInitialRead := false
	for !eof {
		if !o.liveRoute() {
			return errors.New("receive_route_refused")
		}
		if err := o.working.DebitPURL(privateReceiveReadDebit); err != nil {
			return err
		}
		amount, err := r.Read(o.arena[filled:])
		if amount < 0 || amount > len(o.arena)-filled || int64(amount) > n-off-int64(filled) {
			return errors.New("receive_length_mismatch")
		}
		filled += amount
		if err != nil && err != io.EOF {
			return err
		}
		eof = err == io.EOF
		if amount == 0 && !eof {
			// Unchanged file-v1 empty Read accepts and writes ACK, then returns
			// (0,nil) once. A second actual Read MUST return EOF; never invent it.
			if n == 0 && off == 0 && filled == 0 && !emptyInitialRead {
				emptyInitialRead = true
				continue
			}
			return io.ErrNoProgress
		}
		if filled == len(o.arena) || eof {
			if filled > 0 {
				p := o.arena[:filled]
				h.Write(p)
				if !l.enter() {
					return errors.New("receive_cancelled")
				}
				writeErr := o.sink.write(off, p)
				l.leave()
				if writeErr != nil || !o.liveRoute() {
					return errors.New("receive_write_failed")
				}
				off += int64(filled)
				filled = 0
				if !l.enter() {
					return errors.New("receive_cancelled")
				}
				v, e := o.events.Progress(l.id, off, n)
				l.leave()
				if v != 1 || e != nil || !o.liveRoute() {
					return errors.New("receive_progress_refused")
				}
			}
		}
	}
	if off != n {
		return io.ErrUnexpectedEOF
	}
	var digest [sha256.Size]byte
	h.Sum(digest[:0])
	if !o.liveRoute() || !l.enter() {
		return errors.New("receive_cancelled")
	}
	err := o.sink.closeVerified(n, digest)
	l.leave()
	if err != nil || !o.liveRoute() {
		return errors.New("receive_commit_failed")
	}
	return nil
}
func (o *ReceiveOperation) retire() {
	l := o.lease
	ticker := time.NewTicker(20 * time.Millisecond)
	defer ticker.Stop()
	for {
		o.terminalStep()
		l.owner.sendMu.Lock()
		incoming := o.incoming
		settled := l.settled
		core := l.core
		closed := o.coreClosed
		l.owner.sendMu.Unlock()
		if incoming != nil && !closed {
			_ = incoming.Close()
			l.owner.sendMu.Lock()
			o.coreClosed = true
			l.owner.sendMu.Unlock()
		}
		inactive := core == nil
		if core != nil {
			active, e := core.PURLSessionActive()
			inactive = e == nil && !active
		}
		l.owner.sendMu.Lock()
		if settled && inactive {
			l.coreRetired = true
		}
		ready := o.retirementReadyLocked()
		l.owner.sendMu.Unlock()
		if ready && o.finishRetirement() {
			return
		}
		<-ticker.C
	}
}
