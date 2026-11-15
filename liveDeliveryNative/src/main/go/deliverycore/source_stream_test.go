package deliverycore

import (
	"bytes"
	"context"
	"crypto/sha256"
	"errors"
	"io"
	"net"
	"runtime"
	"testing"
	"time"
)

type streamSource struct {
	length, offset                                        int64
	closeCalled, failRead, failClose, surplus, failVerify bool
	verifyCalls                                           int
	verifiedOffset                                        int64
	maxRead                                               int
}

func (s *streamSource) Verify(_, _, offset int64) (int32, error) {
	s.verifyCalls++
	if s.failVerify || offset != s.verifiedOffset {
		return 0, errors.New("source preflight refused")
	}
	s.verifiedOffset += min(sourceVerifyStep, s.length-offset)
	return 1, nil
}
func (s *streamSource) Read(int64, int64, int64, int32) ([]byte, error) {
	return nil, errors.New("region path required")
}
func (s *streamSource) PurlReadInto(_, _, offset int64, dst []byte) (int, error) {
	if s.failRead {
		return 0, errors.New("held source failed")
	}
	if offset != s.offset {
		return 0, errors.New("wrong original offset")
	}
	if len(dst) > s.maxRead {
		s.maxRead = len(dst)
	}
	n := int64(len(dst))
	if n > s.length-offset {
		n = s.length - offset
	}
	for i := int64(0); i < n; i++ {
		dst[i] = byte((offset+i)*31 + 7)
	}
	s.offset += n
	if n == 0 && s.surplus {
		dst[0] = 7
		return 1, nil
	}
	return int(n), nil
}
func (s *streamSource) CloseVerified(_, _, length int64, digest []byte) (int32, error) {
	s.closeCalled = true
	if s.failClose || s.offset != s.length || length != s.length || !bytes.Equal(digest, patternDigest(length)) {
		return 0, errors.New("physical close refused")
	}
	return 1, nil
}
func (*streamSource) Cancel(int64, int64) (int32, error)  { return 1, nil }
func (*streamSource) Retired(int64, int64) (int32, error) { return 1, nil }
func patternDigest(length int64) []byte {
	h := sha256.New()
	var chunk [32768]byte
	for offset := int64(0); offset < length; {
		n := int64(len(chunk))
		if n > length-offset {
			n = length - offset
		}
		for i := int64(0); i < n; i++ {
			chunk[i] = byte((offset+i)*31 + 7)
		}
		h.Write(chunk[:n])
		offset += n
	}
	return h.Sum(nil)
}
func readerOperation(source *streamSource) *SendOperation {
	c := &Client{}
	ctx, cancel := context.WithCancel(context.Background())
	o := &SendOperation{owner: c, id: 1, sourceGeneration: 2, length: source.length, source: source, ctx: ctx, cancel: cancel, started: true, sourceVerified: true, now: time.Now, wake: make(chan struct{}, 1)}
	c.activeSend = o
	return o
}
func TestOwnedSourceStreamExactBytesAndCloseAtBoundaries(t *testing.T) {
	for _, n := range []int64{0, 1, 32767, 32768, 32769, 16 << 20, (16 << 20) + 1, 128 << 20} {
		s := &streamSource{length: n}
		o := readerOperation(s)
		r := o.sourceReader()
		h := sha256.New()
		var chunk [16368]byte
		written, err := io.CopyBuffer(h, r, chunk[:])
		if err != nil || written != n || !bytes.Equal(h.Sum(nil), patternDigest(n)) {
			t.Fatalf("length %d: %d %v", n, written, err)
		}
		if !s.closeCalled || !o.verifiedClose || s.maxRead > 32768 {
			t.Fatalf("unverified or unbounded source %d", n)
		}
	}
}
func TestOwnedSourceStreamRejectsReadCloseSurplusAndCancellation(t *testing.T) {
	for _, s := range []*streamSource{{length: 32769, failRead: true}, {length: 32769, failClose: true}, {length: 32769, surplus: true}} {
		o := readerOperation(s)
		_, err := io.Copy(io.Discard, o.sourceReader())
		if err == nil || o.verifiedClose {
			t.Fatal("failed source became verified")
		}
	}
	s := &streamSource{length: 32769}
	o := readerOperation(s)
	r := o.sourceReader()
	var chunk [16368]byte
	if _, err := r.Read(chunk[:]); err != nil {
		t.Fatal(err)
	}
	o.cancelled = true
	if _, err := r.Read(chunk[:]); err == nil || o.verifiedClose {
		t.Fatal("cancelled source continued")
	}
}
func TestMaximumSourceStreamDoesNotAllocateAFileSizedBuffer(t *testing.T) {
	s := &streamSource{length: 128 << 20}
	o := readerOperation(s)
	// Portable Go producer allocation measurement, not Android whole-process RSS.
	var before, after runtime.MemStats
	runtime.ReadMemStats(&before)
	if _, err := io.Copy(io.Discard, o.sourceReader()); err != nil {
		t.Fatal(err)
	}
	runtime.ReadMemStats(&after)
	if after.TotalAlloc-before.TotalAlloc > 1024*1024 {
		t.Fatalf("stream allocated %d bytes", after.TotalAlloc-before.TotalAlloc)
	}
}

func TestStreamBufferRequiresOriginalWorkingAdmission(t *testing.T) {
	s := &streamSource{length: 0}
	o := readerOperation(s)
	o.owner.platform = true
	o.owner.working = &privateWorking{used: privateWorkingLimit}
	if o.sourceReader() != nil || o.owner.working.used != privateWorkingLimit {
		t.Fatal("unreserved stream buffer admitted")
	}
}

func TestStreamPreservesStandardRecordCountAcrossSourceChunks(t *testing.T) {
	for _, length := range []int64{32769, 128 << 20} {
		o := readerOperation(&streamSource{length: length})
		r := o.sourceReader()
		var record [16368]byte
		records := int64(0)
		for {
			n, err := r.Read(record[:])
			if n > 0 {
				records++
			}
			if err == io.EOF {
				break
			}
			if err != nil {
				t.Fatal(err)
			}
		}
		expected := (length + int64(len(record)) - 1) / int64(len(record))
		if records != expected {
			t.Fatalf("length %d emitted %d records, original wire budget admits %d", length, records, expected)
		}
	}
}

type silentStreamEvents struct{}

func (silentStreamEvents) Code(int64, string, int32) (int32, error)    { return 1, nil }
func (silentStreamEvents) Progress(int64, int64, int64) (int32, error) { return 1, nil }
func (silentStreamEvents) Outcome(int64, int32) (int32, error)         { return 1, nil }
func TestHardCeilingMetadataIsRepresentableWithoutProducingBytes(t *testing.T) {
	source := &streamSource{length: maxPayload}
	client := &Client{initialized: true}
	operation, err := client.NewSend(1, maxPayload, "file", source, silentStreamEvents{})
	if err != nil || operation == nil || int64(int32(maxPayload)) != maxPayload || source.offset != 0 {
		t.Fatal("signed 32-bit metadata boundary refused or produced bytes", err)
	}
	operation.Cancel()
	if _, err := client.NewSend(1, maxPayload+1, "file", source, silentStreamEvents{}); err == nil {
		t.Fatal("unrepresentable legacy offer admitted")
	}
}

// The captured large-file deadline must reach the actual socket wrapper; the
// old six-minute clamp used to override a valid two-hour operation.
func TestLargeSessionSocketKeepsCapturedDeadline(t *testing.T) {
	for _, duration := range []time.Duration{time.Minute, 2 * time.Hour} {
		left, right := net.Pipe()
		ctx, cancel := context.WithDeadline(context.Background(), time.Now().Add(duration))
		raw, err := newPrivateTLSWire(left, ctx, func() bool { return true })
		if err != nil {
			t.Fatal(err)
		}
		cutoff, _ := ctx.Deadline()
		if got := raw.(*privateTLSWire).end; !got.Equal(cutoff) {
			t.Errorf("captured deadline shortened by %s", cutoff.Sub(got))
		}
		cancel()
		left.Close()
		right.Close()
	}
}

func TestUnverifiedSourceCannotProducePayloadReader(t *testing.T) {
	s := &streamSource{length: 2 * 16368, failVerify: true}
	o := readerOperation(s)
	o.sourceVerified = false
	if o.verifySource() || o.sourceReader() != nil || s.verifyCalls != 1 || s.offset != 0 || s.closeCalled {
		t.Fatal("failed source verification authorized payload")
	}
}
func TestSourceVerificationIsBoundedAndCompleteBeforeReaderAdmission(t *testing.T) {
	for _, length := range []int64{0, 1, sourceVerifyStep, sourceVerifyStep + 1, 128 << 20} {
		s := &streamSource{length: length}
		o := readerOperation(s)
		o.sourceVerified = false
		if o.sourceReader() != nil || !o.verifySource() || !o.sourceVerified || s.offset != 0 {
			t.Fatal("source verification did not precede payload")
		}
		expected := max(int64(1), (length+sourceVerifyStep-1)/sourceVerifyStep)
		if int64(s.verifyCalls) != expected || o.sourceReader() == nil {
			t.Fatal("unbounded or incomplete source verification")
		}
	}
}
func TestUnsafeUnicodeLineSeparatorsCannotBecomeOfferNames(t *testing.T) {
	for _, name := range []string{"first\u2028second.txt", "first\u2029second.txt", "first\nsecond.txt"} {
		if inertName(name) {
			t.Fatal("multiline offer admitted")
		}
	}
}
