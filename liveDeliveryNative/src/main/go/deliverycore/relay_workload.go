package deliverycore

import (
	"context"
	"errors"
	"io"
	"net"
	"sync"
	"time"
)

// File-v1 prefix4 + nonce24 + authentication tag16. Pinned SendFile uses
// (1<<14)-16 plaintext bytes per ordinary record; the final record may be short.
const privateRelayRecordOverhead int64 = 44
const privateRelayStandardPlaintext int64 = (1 << 14) - 16
const privateRelayHandshakeBytes int64 = 1024

// A sender receives only handshake plus one bounded ACK; a receiver writes it.
const privateRelayControlBytes int64 = 65536 + privateRelayHandshakeBytes + privateRelayRecordOverhead

// Each authenticated record requires at least one original collect Read. That
// Read debits the SAME cumulative working owner first. Other actual protocol
// debits only reduce this upper envelope; tiny-record acceptance is not promised.
const privateRelayReceiveRecords int64 = (privateWorkingLimit - privateRecordBytes - privateJavaMetadataBytes - privateFixedTransportBytes - int64(sourceChunkLimit)) / privateReceiveReadDebit
const privateRelayReceivePayloadBytes int64 = maxPayload + privateRelayReceiveRecords*privateRelayRecordOverhead + privateRelayHandshakeBytes

func privateRelaySenderBytes(length int64) (int64, error) {
	if length < 0 || length > maxPayload {
		return 0, errors.New("relay_payload_bounds")
	}
	records := (length + privateRelayStandardPlaintext - 1) / privateRelayStandardPlaintext
	return length + records*privateRelayRecordOverhead + privateRelayHandshakeBytes, nil
}

type privateRelayWire struct {
	net.Conn
	ctx                     context.Context
	current                 func() bool
	end                     time.Time
	readMu, writeMu         sync.Mutex
	readBytes, writeBytes   int64
	readLimit, writeLimit   int64
	readFailed, writeFailed bool
}

func newPrivateRelayWire(raw net.Conn, ctx context.Context, current func() bool, owner *privateWorking, generation int64) (net.Conn, error) {
	if raw == nil || ctx == nil || current == nil || ctx.Err() != nil {
		return nil, errors.New("relay_owner_required")
	}
	readLimit, writeLimit, err := owner.relayWireBudget(generation)
	if err != nil {
		return nil, err
	}
	if !current() {
		return nil, errors.New("relay_owner_required")
	}
	end := time.Now().Add(privateSocketLife)
	if d, ok := ctx.Deadline(); ok && d.Before(end) {
		end = d
	}
	if raw.SetDeadline(end) != nil {
		return nil, errors.New("relay_deadline")
	}
	return &privateRelayWire{Conn: raw, ctx: ctx, current: current, end: end, readLimit: readLimit, writeLimit: writeLimit}, nil
}
func (c *privateRelayWire) live() bool {
	return c.ctx.Err() == nil && time.Now().Before(c.end) && c.current()
}
func (c *privateRelayWire) Read(p []byte) (int, error) {
	c.readMu.Lock()
	defer c.readMu.Unlock()
	if len(p) == 0 {
		return 0, nil
	}
	if c.readFailed || !c.live() || c.readBytes >= c.readLimit {
		c.readFailed = true
		return 0, errors.New("relay_read_budget")
	}
	if int64(len(p)) > c.readLimit-c.readBytes {
		p = p[:int(c.readLimit-c.readBytes)]
	}
	n, e := c.Conn.Read(p)
	if n < 0 || n > len(p) || n == 0 && e == nil {
		c.readFailed = true
		return 0, io.ErrNoProgress
	}
	c.readBytes += int64(n)
	if e != nil || !c.live() {
		c.readFailed = true
		if e == nil {
			e = errors.New("relay_read_refused")
		}
	}
	return n, e
}
func (c *privateRelayWire) Write(p []byte) (int, error) {
	c.writeMu.Lock()
	defer c.writeMu.Unlock()
	if len(p) == 0 {
		return 0, nil
	}
	if c.writeFailed || !c.live() || int64(len(p)) > c.writeLimit-c.writeBytes {
		c.writeFailed = true
		return 0, errors.New("relay_write_budget")
	}
	c.writeBytes += int64(len(p))
	n, e := c.Conn.Write(p)
	if n < 0 || n > len(p) {
		c.writeFailed = true
		return 0, io.ErrShortWrite
	}
	if n != len(p) || e != nil || !c.live() {
		c.writeFailed = true
		if e == nil {
			e = io.ErrShortWrite
		}
	}
	return n, e
}
func (c *privateRelayWire) clamp(t time.Time) time.Time {
	if t.IsZero() || t.After(c.end) {
		return c.end
	}
	return t
}
func (c *privateRelayWire) SetDeadline(t time.Time) error { return c.Conn.SetDeadline(c.clamp(t)) }
func (c *privateRelayWire) SetReadDeadline(t time.Time) error {
	return c.Conn.SetReadDeadline(c.clamp(t))
}
func (c *privateRelayWire) SetWriteDeadline(t time.Time) error {
	return c.Conn.SetWriteDeadline(c.clamp(t))
}
