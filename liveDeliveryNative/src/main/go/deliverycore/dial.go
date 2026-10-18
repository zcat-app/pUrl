package deliverycore

import (
	"context"
	"encoding/binary"
	"errors"
	"io"
	"net"
	"strconv"
	"time"
)

func itoa(port int32) string { return strconv.Itoa(int(port)) }
func fullWrite(w io.Writer, b []byte) error {
	n, e := w.Write(b)
	if e == nil && n != len(b) {
		return io.ErrShortWrite
	}
	return e
}

// Same reviewed reply bounds; the opaque bound address never grants destination authority.
func readReply(r io.Reader) error {
	header := make([]byte, 4)
	if _, e := io.ReadFull(r, header); e != nil {
		return errors.New("socks_reply")
	}
	if header[0] != 5 || header[1] != 0 || header[2] != 0 {
		return errors.New("socks_refused")
	}
	n := 0
	switch header[3] {
	case 1:
		n = 4
	case 4:
		n = 16
	case 3:
		length := []byte{0}
		if _, e := io.ReadFull(r, length); e != nil || length[0] == 0 {
			return errors.New("socks_reply")
		}
		n = int(length[0])
	default:
		return errors.New("socks_reply")
	}
	if _, e := io.ReadFull(r, make([]byte, n+2)); e != nil {
		return errors.New("socks_reply")
	}
	return nil
}
func connectFrame(ep endpoint) []byte {
	request := []byte{5, 1, 0}
	ip := net.ParseIP(ep.host)
	if v4 := ip.To4(); v4 != nil {
		request = append(request, 1)
		request = append(request, v4...)
	} else if ip != nil {
		request = append(request, 4)
		request = append(request, ip.To16()...)
	} else {
		request = append(request, 3, byte(len(ep.host)))
		request = append(request, []byte(ep.host)...)
	}
	return binary.BigEndian.AppendUint16(request, uint16(ep.port))
}
func (c *Client) dial(ctx context.Context, network, address string) (out net.Conn, returnErr error) {
	if c == nil {
		return nil, errors.New("endpoint_refused")
	}
	return c.dialWith(ctx, network, address, c.gate, c.testDial)
}
func (c *Client) dialWith(ctx context.Context, network, address string, gate Gate, provided func(context.Context, string, string) (net.Conn, error)) (out net.Conn, returnErr error) {
	if c == nil || !c.initialized || network != "tcp" || (address != c.mailbox.address() && address != c.relay.address()) {
		return nil, errors.New("endpoint_refused")
	}
	if !c.currentWith(ctx, gate) {
		return nil, errors.New("route_refused")
	}
	if c.platform {
		var err error
		if address == c.mailbox.address() {
			err = c.working.beginMailbox()
		} else {
			err = c.working.beginRelay()
			if err == nil {
				_, _, err = c.working.relayWireBudget(c.generation)
			}
		}
		if err != nil {
			return nil, err
		}
	}
	dial := provided
	if dial == nil {
		dial = func(ctx context.Context, n, a string) (net.Conn, error) {
			var d net.Dialer
			return d.DialContext(ctx, n, a)
		}
	}
	target := address
	if c.mode == RouteTor {
		target = c.proxy
	}
	raw, err := dial(ctx, "tcp", target)
	if err != nil {
		return raw, errors.New("dial_refused")
	}
	if raw == nil {
		return nil, errors.New("dial_refused")
	}
	// Setup cancellation is owned until this function actually returns. The existing
	// protocol owns admitted raw sockets afterward; this is not a retirement receipt.
	done := make(chan struct{})
	stop := context.AfterFunc(ctx, func() { defer close(done); raw.Close() })
	defer func() {
		if !stop() {
			<-done
		}
		if ctx.Err() != nil && returnErr == nil {
			returnErr = errors.New("route_refused")
			out = nil
		}
		if returnErr != nil {
			raw.Close()
		}
	}()
	if !c.currentWith(ctx, gate) {
		return nil, errors.New("route_refused")
	}
	finish := func() (net.Conn, error) {
		if c.platform && address == c.mailbox.address() {
			return newPrivateTLSWire(raw, ctx, func() bool { return c.currentWith(ctx, gate) })
		}
		if c.platform {
			return newPrivateRelayWire(raw, ctx, func() bool { return c.currentWith(ctx, gate) }, c.working, c.generation)
		}
		return raw, nil
	}
	if c.mode == RouteDirect {
		return finish()
	}
	deadline := time.Now().Add(60 * time.Second)
	if end, ok := ctx.Deadline(); ok && end.Before(deadline) {
		deadline = end
	}
	if raw.SetDeadline(deadline) != nil {
		return nil, errors.New("socks_deadline")
	}
	if fullWrite(raw, []byte{5, 1, 0}) != nil {
		return nil, errors.New("socks_write")
	}
	greeting := make([]byte, 2)
	if _, err = io.ReadFull(raw, greeting); err != nil || greeting[0] != 5 || greeting[1] != 0 {
		return nil, errors.New("socks_greeting")
	}
	if !c.currentWith(ctx, gate) {
		return nil, errors.New("route_refused")
	}
	ep := c.mailbox
	if address == c.relay.address() {
		ep = c.relay
	}
	if fullWrite(raw, connectFrame(ep)) != nil {
		return nil, errors.New("socks_write")
	}
	if err = readReply(raw); err != nil {
		return nil, err
	}
	if !c.currentWith(ctx, gate) {
		return nil, errors.New("route_refused")
	}
	if raw.SetDeadline(time.Time{}) != nil {
		return nil, errors.New("socks_deadline")
	}
	return finish()
}
