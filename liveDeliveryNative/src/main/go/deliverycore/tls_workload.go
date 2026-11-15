package deliverycore

import (
	"context"
	"encoding/binary"
	"errors"
	"io"
	"net"
	"sync"
	"time"
)

const privateTLSRecordLimit = 18432 // pinned TLS1.2 ciphertext ceiling; TLS1.3 is smaller
const privateTLSRecords = 2048

// Certificate message ceiling + one upgrade header window + 64 maximum mailbox
// messages + finite per-record framing/auth overhead. This operational ceiling
// admits the ordinary one-file graph and refuses fragmentation/control floods.
const privateTLSWireBytes int64 = 262144 + 16384 + 64*65536 + privateTLSRecords*(5+256)
const privateSocketLife = 121 * time.Minute // initial60s + maximum configured large-file session<=2h

// One original connection, no reset/refund/reconnect. The five-byte header is
// held before delivering ANY record bytes to TLS; a refused length/count/total
// cannot cause TLS to consume that header/body. TLS engine memory is operational.
type privateTLSWire struct {
	net.Conn
	ctx                       context.Context
	current                   func() bool
	end                       time.Time
	readMu, writeMu           sync.Mutex
	header                    [5]byte
	headerAt, remaining       int
	readRecords, writeRecords int
	readBytes, writeBytes     int64
	readFailed, writeFailed   bool
}

func newPrivateTLSWire(raw net.Conn, ctx context.Context, current func() bool) (net.Conn, error) {
	if raw == nil || ctx == nil || current == nil || ctx.Err() != nil || !current() {
		return nil, errors.New("wire_owner_required")
	}
	end := time.Now().Add(privateSocketLife)
	if deadline, ok := ctx.Deadline(); ok && deadline.Before(end) {
		end = deadline
	}
	if err := raw.SetDeadline(end); err != nil {
		return nil, errors.New("wire_deadline")
	}
	return &privateTLSWire{Conn: raw, ctx: ctx, current: current, end: end, headerAt: 5}, nil
}
func validPrivateTLSHeader(h []byte) (int, error) {
	if len(h) != 5 || h[0] < 20 || h[0] > 23 || h[1] != 3 || h[2] > 3 {
		return 0, errors.New("wire_record_header")
	}
	n := int(binary.BigEndian.Uint16(h[3:]))
	if n < 1 || n > privateTLSRecordLimit {
		return 0, errors.New("wire_record_length")
	}
	return n, nil
}
func (c *privateTLSWire) live() bool {
	return c.ctx.Err() == nil && time.Now().Before(c.end) && c.current()
}
func (c *privateTLSWire) Read(p []byte) (int, error) {
	c.readMu.Lock()
	defer c.readMu.Unlock()
	if len(p) == 0 {
		return 0, nil
	}
	if c.readFailed || !c.live() {
		c.readFailed = true
		return 0, errors.New("wire_read_refused")
	}
	if c.headerAt == 5 && c.remaining == 0 {
		if c.readRecords >= privateTLSRecords || c.readBytes >= privateTLSWireBytes {
			c.readFailed = true
			return 0, errors.New("wire_read_budget")
		}
		if _, err := io.ReadFull(c.Conn, c.header[:]); err != nil {
			c.readFailed = true
			return 0, err
		}
		n, err := validPrivateTLSHeader(c.header[:])
		if err != nil || int64(5+n) > privateTLSWireBytes-c.readBytes || !c.live() {
			c.readFailed = true
			return 0, errors.New("wire_read_budget")
		}
		c.readRecords++
		c.readBytes += int64(5 + n)
		c.remaining = n
		c.headerAt = 0
	}
	if c.headerAt < 5 {
		n := copy(p, c.header[c.headerAt:])
		c.headerAt += n
		return n, nil
	}
	if len(p) > c.remaining {
		p = p[:c.remaining]
	}
	n, err := c.Conn.Read(p)
	if n < 0 || n > len(p) || n == 0 && err == nil {
		c.readFailed = true
		return 0, io.ErrNoProgress
	}
	c.remaining -= n
	if err != nil || !c.live() {
		c.readFailed = true
		if err == nil {
			err = errors.New("wire_read_refused")
		}
	}
	return n, err
}
func (c *privateTLSWire) Write(p []byte) (int, error) {
	c.writeMu.Lock()
	defer c.writeMu.Unlock()
	if len(p) == 0 {
		return 0, nil
	}
	if c.writeFailed || !c.live() {
		c.writeFailed = true
		return 0, errors.New("wire_write_refused")
	}
	// Pinned Go writeRecordLocked sends complete records (possibly coalesced).
	// Admission validates the ENTIRE call before any underlying write. Arbitrary
	// partial-header/body callers refuse; incoming fragmentation remains supported.
	count := 0
	for at := 0; at < len(p); {
		if len(p)-at < 5 {
			c.writeFailed = true
			return 0, errors.New("wire_write_frame")
		}
		n, err := validPrivateTLSHeader(p[at : at+5])
		if err != nil || n > len(p)-at-5 {
			c.writeFailed = true
			return 0, errors.New("wire_write_frame")
		}
		count++
		at += 5 + n
	}
	if count > privateTLSRecords-c.writeRecords || int64(len(p)) > privateTLSWireBytes-c.writeBytes {
		c.writeFailed = true
		return 0, errors.New("wire_write_budget")
	}
	c.writeRecords += count
	c.writeBytes += int64(len(p)) // BEFORE write; short/error never refunds
	n, err := c.Conn.Write(p)
	if n < 0 || n > len(p) {
		c.writeFailed = true
		return 0, io.ErrShortWrite
	}
	if n != len(p) || err != nil || !c.live() {
		c.writeFailed = true
		if err == nil {
			err = io.ErrShortWrite
		}
	}
	return n, err
}
func (c *privateTLSWire) clamp(t time.Time) time.Time {
	if t.IsZero() || t.After(c.end) {
		return c.end
	}
	return t
}
func (c *privateTLSWire) SetDeadline(t time.Time) error { return c.Conn.SetDeadline(c.clamp(t)) }
func (c *privateTLSWire) SetReadDeadline(t time.Time) error {
	return c.Conn.SetReadDeadline(c.clamp(t))
}
func (c *privateTLSWire) SetWriteDeadline(t time.Time) error {
	return c.Conn.SetWriteDeadline(c.clamp(t))
}
