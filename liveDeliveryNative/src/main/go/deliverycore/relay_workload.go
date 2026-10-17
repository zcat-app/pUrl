package deliverycore

import (
	"context"
	"errors"
	"io"
	"net"
	"sync"
	"time"
)

// One FILE16MiB sends <=257 encrypted records, each prefix4+nonce24+tag16,
// plus <=1KiB finite relay/peer handshake. Incoming handshake plus one bounded
// final acknowledgment record fits64KiB+1KiB+44. No Receive API is introduced.
const privateRelaySendBytes int64 = 16*1024*1024 + 257*44 + 1024
const privateRelayReceiveBytes int64 = 65536 + 1024 + 44

type privateRelayWire struct {
	net.Conn
	ctx                     context.Context
	current                 func() bool
	end                     time.Time
	readMu, writeMu         sync.Mutex
	readBytes, writeBytes   int64
	readFailed, writeFailed bool
}

func newPrivateRelayWire(raw net.Conn, ctx context.Context, current func() bool) (net.Conn, error) {
	if raw == nil || ctx == nil || current == nil || ctx.Err() != nil || !current() {
		return nil, errors.New("relay_owner_required")
	}
	end := time.Now().Add(privateSocketLife)
	if d, ok := ctx.Deadline(); ok && d.Before(end) {
		end = d
	}
	if raw.SetDeadline(end) != nil {
		return nil, errors.New("relay_deadline")
	}
	return &privateRelayWire{Conn: raw, ctx: ctx, current: current, end: end}, nil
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
	if c.readFailed || !c.live() || c.readBytes >= privateRelayReceiveBytes {
		c.readFailed = true
		return 0, errors.New("relay_read_budget")
	}
	if int64(len(p)) > privateRelayReceiveBytes-c.readBytes {
		p = p[:int(privateRelayReceiveBytes-c.readBytes)]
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
	if c.writeFailed || !c.live() || int64(len(p)) > privateRelaySendBytes-c.writeBytes {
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
