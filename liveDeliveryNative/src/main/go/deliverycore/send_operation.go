package deliverycore

import (
	"context"
	"errors"
	"net"
	"sync"
	"time"

	"github.com/psanford/wormhole-william/wormhole"
)

const SendAcknowledged int32 = 1
const SendFailed int32 = 2
const maxPayload int64 = 16 << 20

// SendOperation reserves this Client only. It neither grants Android storage or
// scanner admission nor releases any quota. Metadata and callback references are
// fixed before first entry. Its only execution entry is package-private.
type SendOperation struct {
	owner                                          *Client
	id, sourceGeneration, length                   int64
	name                                           string
	source                                         Source
	events                                         Events
	ctx                                            context.Context
	cancel                                         context.CancelFunc
	done, wake                                     chan struct{}
	now                                            func() time.Time // Android boot clock; private logical-clock tests
	suspendClock, clockFailed                      bool
	started, cancelled, settled, retired, retiring bool
	verifiedClose, sourceRetired, coreRetired      bool
	workers, callbacks, sockets                    int
	core                                           *wormhole.Client
	payload                                        []byte
	payloadCapacity                                int64
	idle, absolute                                 time.Time
	outcome                                        int32
}

// NewSend captures metadata and reserves one dormant operation; it starts no
// callback, goroutine, source read, socket, code allocation or clock.
func (c *Client) NewSend(sourceGeneration, declaredBytes int64, suggestedName string, source Source, events Events) (*SendOperation, error) {
	if c == nil || !c.initialized || sourceGeneration <= 0 || declaredBytes < 0 || declaredBytes > maxPayload || !inertName(suggestedName) || absent(source) || absent(events) {
		return nil, errors.New("source_metadata_refused")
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
		if err := c.working.claimSend(declaredBytes); err != nil {
			return nil, err
		}
	}
	c.sendSequence++
	ctx, cancel := context.WithCancel(context.Background())
	o := &SendOperation{owner: c, id: c.sendSequence, sourceGeneration: sourceGeneration, length: declaredBytes, name: suggestedName, source: source, events: events, ctx: ctx, cancel: cancel, done: make(chan struct{}), wake: make(chan struct{}, 1), now: time.Now}
	configureOperationClock(o)
	c.activeSend = o
	return o, nil
}
func (o *SendOperation) ID() int64 {
	if o == nil {
		return 0
	}
	return o.id
}
func (o *SendOperation) SourceGeneration() int64 {
	if o == nil {
		return 0
	}
	return o.sourceGeneration
}
func (o *SendOperation) DeclaredBytes() int64 {
	if o == nil {
		return 0
	}
	return o.length
}

// Retired observes these entered Go callbacks/workers, known raw sockets and
// core plus Source-reported retirement only. Direct resolver/helper and actual
// Android/JNI/Service receipt retirement are separate unmeasured activation gates.
func (o *SendOperation) Retired() bool {
	if o == nil || o.owner == nil {
		return false
	}
	o.owner.sendMu.Lock()
	defer o.owner.sendMu.Unlock()
	return o.retired
}

// Timeout is an observation, never retirement/release or a new worker.
func (o *SendOperation) AwaitRetired(milliseconds int32) (bool, error) {
	if o == nil || o.owner == nil || milliseconds < 0 || milliseconds > 10000 {
		return false, errors.New("observation_bounds")
	}
	if o.Retired() {
		return true, nil
	}
	if milliseconds == 0 {
		return false, nil
	}
	timer := time.NewTimer(time.Duration(milliseconds) * time.Millisecond)
	defer timer.Stop()
	select {
	case <-o.done:
		return true, nil
	case <-timer.C:
		return o.Retired(), nil
	}
}
func (o *SendOperation) liveLocked() bool {
	if o.retired || o.cancelled || o.owner.activeSend != o || o.ctx.Err() != nil {
		return false
	}
	now := o.now()
	return !o.clockFailed && (o.idle.IsZero() || now.Before(o.idle)) && (o.absolute.IsZero() || now.Before(o.absolute))
}
func (o *SendOperation) live() bool {
	o.owner.sendMu.Lock()
	defer o.owner.sendMu.Unlock()
	return o.liveLocked()
}
func (o *SendOperation) enter() bool {
	o.owner.sendMu.Lock()
	defer o.owner.sendMu.Unlock()
	if !o.liveLocked() {
		return false
	}
	o.callbacks++
	return true
}
func (o *SendOperation) terminalEnter() bool {
	o.owner.sendMu.Lock()
	defer o.owner.sendMu.Unlock()
	if o.retired || o.owner.activeSend != o {
		return false
	}
	o.callbacks++
	return true
}
func (o *SendOperation) leave() { o.owner.sendMu.Lock(); o.callbacks--; o.owner.sendMu.Unlock() }
func (o *SendOperation) signal() {
	select {
	case o.wake <- struct{}{}:
	default:
	}
}
func (o *SendOperation) ioProgress(n int64) bool {
	o.owner.sendMu.Lock()
	live := o.liveLocked()
	if live && n > 0 {
		o.idle = o.now().Add(60 * time.Second)
	}
	o.owner.sendMu.Unlock()
	if n > 0 {
		o.signal()
	}
	return live
}

// Fences immediately. Cancellation callbacks are worker calls with their own
// ownership; even a failed/held Cancel cannot release the operation by time.
func (o *SendOperation) Cancel() {
	if o == nil || o.owner == nil {
		return
	}
	o.owner.sendMu.Lock()
	if o.retired {
		o.owner.sendMu.Unlock()
		return
	}
	o.cancelled = true
	if !o.started {
		o.settled = true
	}
	launch := !o.retiring
	if launch {
		o.retiring = true
		o.workers++
	}
	o.owner.sendMu.Unlock()
	o.cancel()
	o.signal()
	if launch {
		go o.retire()
	}
}
func (o *SendOperation) start() error {
	o.owner.sendMu.Lock()
	if o.started || !o.liveLocked() {
		o.owner.sendMu.Unlock()
		return errors.New("start_refused")
	}
	o.started = true
	o.idle = o.now().Add(60 * time.Second)
	o.workers += 2
	o.owner.sendMu.Unlock()
	go o.watch()
	go o.run()
	return nil
}
func (o *SendOperation) workerDone() {
	o.owner.sendMu.Lock()
	defer o.owner.sendMu.Unlock()
	o.workers--
	if o.settled && o.sourceRetired && o.coreRetired && o.workers == 0 && o.callbacks == 0 && o.sockets == 0 && !o.retired {
		// Only positively retired actors permit dropping the owned payload reference.
		// This is NOT an Android quota/charged-copy release receipt.
		o.payload = nil
		o.retired = true
		o.owner.activeSend = nil
		close(o.done)
	}
}
func (o *SendOperation) watch() {
	defer o.workerDone()
	timer := time.NewTimer(0)
	defer timer.Stop()
	for {
		o.owner.sendMu.Lock()
		deadline := o.idle
		if !o.absolute.IsZero() && o.absolute.Before(deadline) {
			deadline = o.absolute
		}
		wait := deadline.Sub(o.now())
		if o.clockFailed {
			wait = 0
		}
		if o.suspendClock {
			wait = min(wait, 50*time.Millisecond)
		}
		o.owner.sendMu.Unlock()
		if wait <= 0 {
			o.Cancel()
			return
		}
		timer.Reset(wait)
		select {
		case <-o.ctx.Done():
			return
		case <-o.wake:
		case <-timer.C:
		}
	}
}
func (o *SendOperation) allocated(code string) error {
	// Before the foreign Events proxy creates UTF16/String backing. A mailbox
	// nameplate is peer supplied; the private Java owner has a fixed code budget.
	if len(code) > 255 {
		return errors.New("code_bounds_refused")
	}
	o.owner.sendMu.Lock()
	if !o.liveLocked() || !o.absolute.IsZero() {
		o.owner.sendMu.Unlock()
		return errors.New("code_refused")
	}
	o.absolute = o.now().Add(5 * time.Minute)
	o.owner.sendMu.Unlock()
	o.signal()
	if !o.owner.currentWith(o.ctx, operationGate{o}) {
		return errors.New("code_route_refused")
	}
	if !o.enter() {
		return errors.New("code_refused")
	}
	o.owner.sendMu.Lock()
	remaining := int32(o.absolute.Sub(o.now()) / time.Millisecond)
	o.owner.sendMu.Unlock()
	value, err := o.events.Code(o.id, code, remaining)
	o.leave()
	if value != 1 || err != nil || !o.live() || !o.owner.currentWith(o.ctx, operationGate{o}) {
		return errors.New("code_refused")
	}
	return nil
}
func (o *SendOperation) progress(sent, total int64) {
	if !o.owner.currentWith(o.ctx, operationGate{o}) {
		o.Cancel()
		return
	}
	if !o.enter() {
		return
	}
	value, err := o.events.Progress(o.id, sent, total)
	o.leave()
	if value != 1 || err != nil || !o.live() {
		o.Cancel()
	}
}
func (o *SendOperation) run() {
	status := SendFailed
	defer func() {
		// Outcome is distinct from real actor retirement and is never sent after a
		// prior cancellation/deadline fence. It runs on this same owned worker.
		if o.live() && o.enter() {
			o.owner.sendMu.Lock()
			o.outcome = status
			o.owner.sendMu.Unlock()
			o.events.Outcome(o.id, status)
			o.leave()
		}
		o.owner.sendMu.Lock()
		o.settled = true
		o.owner.sendMu.Unlock()
		o.Cancel()
		o.workerDone()
	}()
	if o.collect() != nil || !o.live() {
		return
	}
	payload, err := o.ownedPayload()
	if err != nil {
		return
	}
	core, err := o.owner.protocolWith(o.ctx, operationGate{o}, operationTrust{o}, o.dial)
	if err != nil {
		return
	}
	o.owner.sendMu.Lock()
	o.core = core
	o.owner.sendMu.Unlock()
	_, results, err := core.PURLSendOwnedSnapshot(o.ctx, o.name, payload, wormhole.WithPURLCodeAllocated(o.allocated), wormhole.WithProgress(o.progress))
	if err != nil {
		return
	}
	success := false
	for result := range results {
		success = result.OK && result.Error == nil
	}
	if success && o.live() && o.owner.currentWith(o.ctx, operationGate{o}) {
		status = SendAcknowledged
	}
}

// ownedPayload lends only the same verified private collector allocation to the
// internal core bridge. The original worker/core/callback/socket ownership still
// retains it; this is not a quota/GC/Android retirement receipt.
func (o *SendOperation) ownedPayload() ([]byte, error) {
	o.owner.sendMu.Lock()
	defer o.owner.sendMu.Unlock()
	if !o.liveLocked() || !o.started || o.workers < 1 || !o.verifiedClose || o.payload == nil || o.length < 0 || o.length > maxPayload || int64(len(o.payload)) != o.length || int64(cap(o.payload)) != o.length || o.payloadCapacity != o.length {
		return nil, errors.New("owned_snapshot_refused")
	}
	return o.payload, nil
}

// One retirement actor per original operation; it remains owned if any callback
// or raw Close remains held. Source.Retired must mean actual physical retirement.
// CloseVerified's boolean alone cannot release the source or Android ownership.
func (o *SendOperation) retire() {
	defer o.workerDone()
	o.owner.sendMu.Lock()
	closed := o.verifiedClose
	o.owner.sendMu.Unlock()
	if !closed && o.terminalEnter() {
		o.source.Cancel(o.id, o.sourceGeneration)
		o.leave()
	}
	ticker := time.NewTicker(20 * time.Millisecond)
	defer ticker.Stop()
	for {
		o.owner.sendMu.Lock()
		known := o.sourceRetired
		core := o.core
		o.owner.sendMu.Unlock()
		if !known && o.terminalEnter() {
			value, err := o.source.Retired(o.id, o.sourceGeneration)
			o.leave()
			if value == 1 && err == nil {
				o.owner.sendMu.Lock()
				o.sourceRetired = true
				o.owner.sendMu.Unlock()
			}
		}
		inactive := core == nil
		if core != nil {
			active, err := core.PURLSessionActive()
			inactive = err == nil && !active
		}
		o.owner.sendMu.Lock()
		// No restart: a run worker can still be preparing/entering the captured core.
		if o.settled && inactive {
			o.coreRetired = true
		}
		ready := o.settled && o.sourceRetired && o.coreRetired && o.workers == 1 && o.callbacks == 0 && o.sockets == 0
		o.owner.sendMu.Unlock()
		if ready {
			return
		}
		<-ticker.C
	}
}

type operationGate struct{ o *SendOperation }

func (g operationGate) Current(generation int64) (int32, error) {
	o := g.o
	if generation != o.owner.generation || !o.enter() {
		return 0, errors.New("route_refused")
	}
	value, err := o.owner.gate.Current(generation)
	o.leave()
	if value != 1 || err != nil || !o.live() {
		return 0, errors.New("route_refused")
	}
	return 1, nil
}

type operationTrust struct{ o *SendOperation }

func (t operationTrust) Verify(generation int64, der []byte, host, auth string) (int32, error) {
	o := t.o
	if generation != o.owner.generation || !o.enter() {
		return 0, errors.New("trust_refused")
	}
	value, err := o.owner.trust.Verify(generation, der, host, auth)
	o.leave()
	if value != 1 || err != nil || !o.live() {
		return 0, errors.New("trust_refused")
	}
	return 1, nil
}
func (o *SendOperation) dial(ctx context.Context, n, a string) (net.Conn, error) {
	return o.owner.dialWith(ctx, n, a, operationGate{o}, func(ctx context.Context, n, a string) (net.Conn, error) {
		provided := o.owner.testDial
		if provided == nil {
			provided = func(ctx context.Context, n, a string) (net.Conn, error) {
				var d net.Dialer
				return d.DialContext(ctx, n, a)
			}
		}
		raw, err := provided(ctx, n, a)
		if raw == nil {
			return nil, err
		}
		o.owner.sendMu.Lock()
		o.sockets++
		o.owner.sendMu.Unlock()
		held := &sendConn{Conn: raw, o: o}
		if err != nil {
			held.Close()
			return nil, err
		}
		return held, nil
	})
}

// Core/setup Close ownership is preserved through the actual raw Close return.
// A failed Close remains uncertain and counted even after core reports inactive.
type sendConn struct {
	net.Conn
	o        *SendOperation
	once     sync.Once
	closeErr error
}

func (c *sendConn) Read(p []byte) (int, error) {
	n, e := c.Conn.Read(p)
	if n > 0 {
		c.o.ioProgress(int64(n))
	}
	return n, e
}
func (c *sendConn) Write(p []byte) (int, error) {
	n, e := c.Conn.Write(p)
	if n > 0 {
		c.o.ioProgress(int64(n))
	}
	return n, e
}
func (c *sendConn) Close() error {
	c.once.Do(func() {
		c.closeErr = c.Conn.Close()
		if c.closeErr == nil {
			c.o.owner.sendMu.Lock()
			c.o.sockets--
			c.o.owner.sendMu.Unlock()
		}
	})
	return c.closeErr
}
