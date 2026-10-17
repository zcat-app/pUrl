package deliverycore

import (
	"crypto/sha256"
	"errors"
	"strings"
	"unicode"
	"unicode/utf8"
)

const sourceChunkLimit int32 = 32 << 10

// Native operation ID is NOT a Service source allocation/operation/generation or
// private read-action identity. A future Java wrapper authenticates ALL captured
// Service receipt fields; these scalar callback tags grant no Android authority.
type Source interface {
	Read(operation, sourceGeneration, offset int64, maximum int32) ([]byte, error)
	CloseVerified(operation, sourceGeneration, declaredBytes int64, digest []byte) (int32, error)
	Cancel(operation, sourceGeneration int64) (int32, error)
	Retired(operation, sourceGeneration int64) (int32, error)
}

// Private collector seam for the Android foreign proxy. The interface is not
// exported/bound; its method is exported solely to cross the generated main
// package boundary. The destination is borrowed only until this call returns.
type sourceRegionReader interface {
	PurlReadInto(operation, sourceGeneration, offset int64, destination []byte) (int, error)
}

// Worker callbacks only; no UI reference/activation, raw exception text or scan/Keep outcome.
type Events interface {
	Code(operation int64, code string, remainingMillis int32) (int32, error)
	Progress(operation, sentBytes, totalBytes int64) (int32, error)
	Outcome(operation int64, status int32) (int32, error)
}

func inertName(s string) bool {
	if s == "" || s == "." || s == ".." || strings.ContainsAny(s, "/\\") || strings.TrimSpace(s) != s || len(s) > 255 || !utf8.ValidString(s) {
		return false
	}
	for _, r := range s {
		if unicode.IsControl(r) || unicode.In(r, unicode.Cf) {
			return false
		}
	}
	return true
}
func (o *SendOperation) collect() error {
	if !o.live() {
		return errors.New("cancelled")
	}
	o.owner.sendMu.Lock()
	o.payload = make([]byte, int(o.length))
	o.payloadCapacity = int64(cap(o.payload))
	o.owner.sendMu.Unlock()
	digest := sha256.New()
	offset := int64(0)
	for offset < o.length {
		maximum := int32(o.length - offset)
		if maximum > sourceChunkLimit {
			maximum = sourceChunkLimit
		}
		end := offset + int64(maximum)
		destination := o.payload[offset:end:end]
		count, err := o.readSourceInto(offset, destination)
		if err != nil {
			return err
		}
		if count <= 0 || count > len(destination) {
			return errors.New("source_count_refused")
		}
		digest.Write(destination[:count])
		offset += int64(count)
		if !o.ioProgress(int64(count)) {
			return errors.New("cancelled")
		}
	}
	var tail [1]byte
	count, err := o.readSourceInto(offset, tail[:])
	if err != nil {
		return err
	}
	if count != 0 {
		return errors.New("source_surplus")
	}
	expected := digest.Sum(nil)
	if !o.enter() {
		return errors.New("cancelled")
	}
	value, callbackErr := o.source.CloseVerified(o.id, o.sourceGeneration, o.length, expected)
	o.leave()
	if callbackErr != nil || value != 1 || !o.live() {
		return errors.New("source_verified_close_refused")
	}
	o.owner.sendMu.Lock()
	o.verifiedClose = true
	o.owner.sendMu.Unlock()
	return nil
}

// Keep the entered callback through the copy, including a synchronous JNI
// region-copy tail. Cancellation fences acceptance; it cannot release a worker's
// destination while that callback is still using it.
func (o *SendOperation) readSourceInto(offset int64, destination []byte) (int, error) {
	if len(destination) == 0 || len(destination) > int(sourceChunkLimit) {
		return 0, errors.New("source_count_refused")
	}
	if !o.live() || !o.enter() {
		return 0, errors.New("cancelled")
	}
	var count int
	var err error
	if source, ok := o.source.(sourceRegionReader); ok {
		count, err = source.PurlReadInto(o.id, o.sourceGeneration, offset, destination)
	} else {
		var bytes []byte
		bytes, err = o.source.Read(o.id, o.sourceGeneration, offset, int32(len(destination)))
		count = len(bytes)
		if err == nil && count <= len(destination) {
			copy(destination, bytes)
		}
	}
	o.leave()
	if err != nil || !o.live() {
		return 0, errors.New("source_read_refused")
	}
	return count, nil
}
