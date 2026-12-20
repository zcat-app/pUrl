// Explicit synthetic counterpart for LiveDeliveryDeviceTest. Never linked into an APK.
package main

import (
	"bytes"
	"compress/zlib"
	"context"
	"crypto/sha256"
	"crypto/tls"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"errors"
	"github.com/psanford/wormhole-william/wormhole"
	"hash/crc32"
	"io"
	"net"
	"os"
	"strconv"
	"sync"
	"sync/atomic"
	"time"
)

type request struct {
	Mode string
	Kind string
	Size int
	Code string
}
type tracked struct {
	net.Conn
	once          sync.Once
	closed        *atomic.Int32
	ctx           context.Context
	delay          time.Duration
	delayWindow    time.Duration
	firstWriteOnce sync.Once
	firstWriteAt   time.Time
	payloadWrites  *atomic.Int32
	observeClose  bool
	observeOnce   sync.Once
	onPeerClose   func(int, error)
	observers     *sync.WaitGroup
}

// Delay actual transit payload writes only; handshake/control records remain normal.
func (c *tracked) Write(b []byte) (int, error) {
	if c.delay > 0 && len(b) >= 1024 {
		// This synthetic partial slow transfer cannot finish before its350s cap.
		// After the transit handshake no ACK/data can precede its complete16MiB.
		// Observe actual EOF independently while the original writer is held.
		if c.observeClose {
			c.observeOnce.Do(func() {
				c.observers.Add(1)
				go func() { defer c.observers.Done(); var b [1]byte; n, e := c.Conn.Read(b[:]); c.onPeerClose(n, e) }()
			})
		}
		applyDelay := true
		if c.delayWindow > 0 {
			c.firstWriteOnce.Do(func() { c.firstWriteAt = time.Now() })
			if time.Since(c.firstWriteAt) >= c.delayWindow {
				applyDelay = false
			}
		}
		if applyDelay {
			timer := time.NewTimer(c.delay)
			defer timer.Stop()
			select {
			case <-timer.C:
			case <-c.ctx.Done():
				return 0, c.ctx.Err()
			}
		}
		c.payloadWrites.Add(1)
	}
	return c.Conn.Write(b)
}
func (c *tracked) Close() error {
	e := c.Conn.Close()
	if e == nil {
		c.once.Do(func() { c.closed.Add(1) })
	}
	return e
}
func payload(r request) ([]byte, error) {
	switch r.Kind {
	case "postmax":
		var png bytes.Buffer
		png.Write([]byte{137, 80, 78, 71, 13, 10, 26, 10})
		chunk := func(name string, data []byte) {
			binary.Write(&png, binary.BigEndian, uint32(len(data)))
			png.WriteString(name)
			png.Write(data)
			crc := crc32.NewIEEE()
			crc.Write([]byte(name))
			crc.Write(data)
			binary.Write(&png, binary.BigEndian, crc.Sum32())
		}
		var ihdr bytes.Buffer
		binary.Write(&ihdr, binary.BigEndian, uint32(1024))
		binary.Write(&ihdr, binary.BigEndian, uint32(1020))
		ihdr.Write([]byte{8, 6, 0, 0, 0})
		chunk("IHDR", ihdr.Bytes())
		var compressed bytes.Buffer
		z, e := zlib.NewWriterLevel(&compressed, zlib.NoCompression)
		if e != nil {
			return nil, e
		}
		row := make([]byte, 4097)
		for at := 1; at < len(row); at += 4 {
			row[at] = 12
			row[at+1] = 34
			row[at+2] = 56
			row[at+3] = 255
		}
		for y := 0; y < 1020; y++ {
			z.Write(row)
		}
		if z.Close() != nil {
			return nil, errors.New("fixture PNG")
		}
		chunk("IDAT", compressed.Bytes())
		chunk("IEND", nil)
		if png.Len() > 4*1024*1024 {
			return nil, errors.New("fixture PNG bound")
		}
		var b bytes.Buffer
		b.WriteString("PURLPOST")
		for _, n := range []uint16{1, 0, 6, 0} {
			binary.Write(&b, binary.BigEndian, n)
		}
		for i := 0; i < 3; i++ {
			binary.Write(&b, binary.BigEndian, uint32(0))
		}
		for i := 0; i < 4; i++ {
			b.Write([]byte{2, 0, 0, 0})
			binary.Write(&b, binary.BigEndian, uint32(8+png.Len()))
			binary.Write(&b, binary.BigEndian, uint32(1024))
			binary.Write(&b, binary.BigEndian, uint32(1020))
			b.Write(png.Bytes())
		}
		textBytes := 16*1024*1024 - b.Len() - 16
		for i := 0; i < 2; i++ {
			n := textBytes / 2
			if i == 1 {
				n = textBytes - n
			}
			if n < 1 || n > 32768 {
				return nil, errors.New("fixture text bound")
			}
			b.Write([]byte{1, 0, 0, 0})
			binary.Write(&b, binary.BigEndian, uint32(n))
			b.Write(bytes.Repeat([]byte{'t'}, n))
		}
		if b.Len() != 16*1024*1024 {
			return nil, errors.New("fixture package bound")
		}
		return b.Bytes(), nil
	case "raw":
		return []byte("<!doctype html><html><body>received saved text</body></html>"), nil
	case "post":
		var b bytes.Buffer
		b.WriteString("PURLPOST")
		for _, n := range []uint16{1, 0, 1, 0} {
			binary.Write(&b, binary.BigEndian, n)
		}
		for i := 0; i < 3; i++ {
			binary.Write(&b, binary.BigEndian, uint32(0))
		}
		b.Write([]byte{1, 0, 0, 0})
		text := []byte("complete received text")
		binary.Write(&b, binary.BigEndian, uint32(len(text)))
		b.Write(text)
		return b.Bytes(), nil
	case "malformed":
		return []byte("PURLPOSTmalformed"), nil
	case "mht":
		return mhtPayload(r.Size, false)
	case "mht-malformed":
		return mhtPayload(r.Size, true)
	case "opaque":
		if r.Size < 0 || r.Size > 256*1024*1024 {
			return nil, errors.New("size")
		}
		b := make([]byte, r.Size)
		for i := range b {
			b[i] = byte(i*31 + 7)
		}
		return b, nil
	default:
		return nil, errors.New("kind")
	}
}

// Deterministic valid or malformed MHT of exact byte length, paired with S5MhtFixture.java.
func mhtPayload(size int, malformed bool) ([]byte, error) {
	if size < 0 || size > 256*1024*1024 {
		return nil, errors.New("size")
	}
	sizeText := strconv.Itoa(size)
	version := "1.0"
	if malformed {
		version = "2.0"
	}
	prefix := "MIME-Version: " + version + "\r\n" +
		"Content-Type: multipart/related; boundary=PURLS5MHT\r\n\r\n" +
		"--PURLS5MHT\r\n" +
		"Content-Type: text/html; charset=UTF-8\r\n" +
		"Content-Transfer-Encoding: 7bit\r\n" +
		"Content-Location: https://example.invalid/s5-mht\r\n\r\n" +
		"<!doctype html><html><head><title>S5-MHT-" + sizeText + "</title><meta name=\"viewport\" content=\"width=device-width\"></head>" +
		"<body style=\"margin:0\"><img width=\"64\" height=\"64\" src=\"badge.svg\"><p>S5 MHT " + sizeText + "</p>" +
		"<script>document.title='bad'</script></body></html>\r\n" +
		"--PURLS5MHT\r\n" +
		"Content-Type: image/svg+xml\r\n" +
		"Content-Transfer-Encoding: 7bit\r\n" +
		"Content-ID: <badge>\r\n" +
		"Content-Location: badge.svg\r\n\r\n" +
		"<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"64\" height=\"64\" viewBox=\"0 0 1 1\"><rect width=\"1\" height=\"1\" fill=\"#ff00ff\"/></svg>\r\n" +
		"--PURLS5MHT\r\n" +
		"Content-Type: font/woff\r\n" +
		"Content-Transfer-Encoding: binary\r\n" +
		"Content-ID: <pad>\r\n" +
		"Content-Location: https://example.invalid/s5-pad.woff\r\n\r\n"
	tail := "\r\n--PURLS5MHT--\r\n"
	padLen := size - len(prefix) - len(tail)
	if padLen < 1 {
		return nil, errors.New("mht size")
	}
	out := make([]byte, size)
	off := copy(out, prefix)
	for i := 0; i < padLen; i++ {
		if (i & 63) == 63 {
			out[off+i] = '\n'
		} else {
			out[off+i] = byte('a' + (((i&63)*31 + ((i>>10)&255)*17 + 7) & 15))
		}
	}
	copy(out[off+padLen:], tail)
	return out, nil
}

// Fixed, nonsecret diagnostics only: never retain peer codes, raw errors or URLs.
func setupFailureKind(err error) string {
	if err == nil {
		return "none"
	}
	if errors.Is(err, context.DeadlineExceeded) {
		return "deadline"
	}
	if errors.Is(err, context.Canceled) {
		return "cancelled"
	}
	var networkError net.Error
	if errors.As(err, &networkError) && networkError.Timeout() {
		return "network_timeout"
	}
	var certificateError *tls.CertificateVerificationError
	if errors.As(err, &certificateError) {
		return "tls_certificate"
	}
	return "send_setup_failed"
}

func peerWindow(r request, requireSize bool) (time.Duration, error) {
	if requireSize && r.Mode == "receive" && r.Size <= 0 {
		return 0, errors.New("S5 resend requires the reviewed size")
	}
	if r.Mode == "send-slow" && (r.Kind != "opaque" || r.Size != 16*1024*1024) {
		return 0, errors.New("partial slow fixture only")
	}
	if r.Mode == "send-beyond-short" && (r.Kind != "mht" || r.Size < 256*1024 || r.Size > 16*1024*1024) {
		return 0, errors.New("beyond-short fixture only")
	}
	duration := 350 * time.Second
	if r.Mode == "send-beyond-short" {
		duration = 12 * time.Minute
	}
	if r.Size > 16*1024*1024 {
		duration = 40 * time.Minute
	} // Large counterparts cover the bounded slow-Tor test window.
	return duration, nil
}

func run() error {
	var r request
	if json.NewDecoder(io.LimitReader(os.Stdin, 4096)).Decode(&r) != nil {
		return errors.New("request")
	}
	// Only the offline harness requests this mode. Older peers cannot start
	// a transfer for it, and this peer returns before creating a client.
	preflight := r.Mode == "receive-window"
	if preflight {
		r.Mode = "receive"
	}
	duration, err := peerWindow(r, os.Getenv("PURL_S5_REQUIRE_SIZE") == "1")
	if err != nil {
		return err
	}
	if preflight {
		return json.NewEncoder(os.Stdout).Encode(map[string]int{"size": r.Size, "seconds": int(duration / time.Second)})
	}
	ctx, cancel := context.WithTimeout(context.Background(), duration)
	defer cancel()
	var admitted, closed, payloadWrites atomic.Int32
	var codeMu sync.Mutex
	var codeAt time.Time
	var peerCloseAfterCode atomic.Int64
	var observers sync.WaitGroup
	var unexpectedPeerBytes atomic.Bool
	var cancelledAfterPeerClose atomic.Bool
	var mu sync.Mutex
	seen := map[string]bool{}
	dial := func(ctx context.Context, network, address string) (net.Conn, error) {
		if network != "tcp" || (address != "relay.magic-wormhole.io:443" && address != "transit.magic-wormhole.io:4001") {
			return nil, errors.New("destination")
		}
		mu.Lock()
		duplicate := seen[address]
		seen[address] = true
		mu.Unlock()
		if duplicate {
			return nil, errors.New("second attempt")
		}
		c, e := (&net.Dialer{Timeout: 15 * time.Second}).DialContext(ctx, network, address)
		if e != nil {
			return nil, errors.New("dial")
		}
		admitted.Add(1)
		delay := time.Duration(0)
		delayWindow := time.Duration(0)
		if address == "transit.magic-wormhole.io:4001" {
			if r.Mode == "send-slow" {
				delay = 20 * time.Second
			}
			if r.Mode == "send-beyond-short" {
				delay = 20 * time.Second
				delayWindow = 315 * time.Second
			}
			if r.Mode == "send-stall" {
				delay = 90 * time.Second
			}
		}
		return &tracked{Conn: c, closed: &closed, ctx: ctx, delay: delay, delayWindow: delayWindow, payloadWrites: &payloadWrites, observeClose: r.Mode == "send-slow" || r.Mode == "send-stall", observers: &observers, onPeerClose: func(n int, e error) {
			if n != 0 || e == nil {
				unexpectedPeerBytes.Store(true)
				return
			}
			if errors.Is(e, net.ErrClosed) {
				return
			} // Our own cleanup is not peer closure.
			codeMu.Lock()
			elapsed := time.Since(codeAt).Milliseconds()
			codeMu.Unlock()
			peerCloseAfterCode.Store(elapsed)
			cancelledAfterPeerClose.Store(true)
			cancel()
		}}, nil
	}
	client, e := wormhole.NewPURLRelayOnlyClient("wss://relay.magic-wormhole.io/v1", "transit.magic-wormhole.io:4001", dial, &tls.Config{MinVersion: tls.VersionTLS12})
	if e != nil {
		return errors.New("client")
	}
	client.PassPhraseComponentLength = 6
	enc := json.NewEncoder(os.Stdout)
	var length int64
	var digest string
	var offeredName string
	ack := false
	var locallyCancelled, codeAllocated atomic.Bool
	setupFailure := "none"
	if r.Mode == "send" || r.Mode == "send-cancel" || r.Mode == "send-expire" || r.Mode == "send-stall" || r.Mode == "send-slow" || r.Mode == "send-beyond-short" {
		data, e := payload(r)
		if e != nil {
			return e
		}
		length = int64(len(data))
		d := sha256.Sum256(data)
		digest = hex.EncodeToString(d[:])
		_, status, e := client.SendFile(ctx, "unverified-file.bin", bytes.NewReader(data), wormhole.WithPURLCodeAllocated(func(code string) error {
			codeAllocated.Store(true)
			if r.Mode == "send-cancel" {
				// Leave enough headroom for process startup and public relay offer arrival in case=1.
				time.AfterFunc(30*time.Second, func() { locallyCancelled.Store(true); cancel() })
			}
			// Expiry belongs to the app's original offer/operation, not a competing
			// 90-second peer timer. The finite350-second context still bounds this fixture.
			codeMu.Lock()
			codeAt = time.Now()
			codeMu.Unlock()
			return enc.Encode(map[string]any{"code": code})
		}))
		if !codeAllocated.Load() {
			setupFailure = setupFailureKind(e)
		}
		if e == nil && status != nil {
			select {
			case result, ok := <-status:
				ack = ok && result.OK && result.Error == nil
			case <-ctx.Done():
			}
		}
	} else if r.Mode == "receive" || r.Mode == "decline" {
		incoming, e := client.PURLReceiveFile(ctx, r.Code)
		if e != nil || incoming == nil {
			return errors.New("receive")
		}
		if incoming.Type != wormhole.TransferFile || incoming.TransferBytes64 < 0 || incoming.TransferBytes64 > (1<<31)-1 {
			_ = incoming.Reject()
			return errors.New("offer")
		}
		offeredName = incoming.Name
		if r.Mode == "decline" {
			_ = incoming.Reject()
		} else {
			h := sha256.New()
			length, e = io.Copy(h, io.LimitReader(incoming, incoming.TransferBytes64+1))
			digest = hex.EncodeToString(h.Sum(nil))
			closeErr := incoming.Close()
			ack = e == nil && closeErr == nil && length == incoming.TransferBytes64
		}
	} else {
		return errors.New("mode")
	}
	cancel()
	retired := false
	end := time.Now().Add(10 * time.Second)
	for time.Now().Before(end) {
		active, e := client.PURLSessionActive()
		if e == nil && !active && admitted.Load() == closed.Load() {
			retired = true
			break
		}
		time.Sleep(10 * time.Millisecond)
	}
	if !retired {
		return errors.New("retirement")
	}
	observersDone := make(chan struct{})
	go func() { observers.Wait(); close(observersDone) }()
	select {
	case <-observersDone:
	case <-time.After(time.Second):
		return errors.New("peer observer retained")
	}
	return enc.Encode(map[string]any{"done": true, "code_allocated": codeAllocated.Load(), "setup_failure_kind": setupFailure, "ack": ack, "locally_cancelled": locallyCancelled.Load(), "length": length, "sha256": digest, "filename": offeredName, "sockets": admitted.Load(), "closed": closed.Load(), "payload_writes": payloadWrites.Load(), "peer_close_after_code_ms": peerCloseAfterCode.Load(), "unexpected_peer_bytes": unexpectedPeerBytes.Load(), "cancelled_after_observed_peer_close": cancelledAfterPeerClose.Load()})
}
func main() {
	if run() != nil {
		json.NewEncoder(os.Stdout).Encode(map[string]any{"done": true, "error": "synthetic peer failed"})
		os.Exit(1)
	}
}
