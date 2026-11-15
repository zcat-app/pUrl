package deliverycore

import (
	"crypto/sha256"
	"errors"
	"hash"
	"io"
	"strings"
	"unicode"
	"unicode/utf8"
)

const sourceChunkLimit int32 = 32 << 10
const sourceVerifyStep int64 = 1 << 20

// Native operation ID is NOT a Service source allocation/operation/generation or
// private read-action identity. A future Java wrapper authenticates ALL captured
// Service receipt fields; these scalar callback tags grant no Android authority.
type Source interface {
	// One bounded original-storage verification step, before code or payload.
	Verify(operation, sourceGeneration, offset int64) (int32, error)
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
		if unicode.IsControl(r) || unicode.In(r, unicode.Cf, unicode.Zl, unicode.Zp) {
			return false
		}
	}
	return true
}

// ownedSourceReader streams the original sealed Android snapshot. Its fixed buffer
// coalesces native record reads into the existing 32 KiB Source protocol. Close/EOF
// is verified before the core can consume an ACK or report sender success.
type ownedSourceReader struct {
	operation  *SendOperation
	buffer     []byte
	offset     int64
	start, end int
	digest     hash.Hash
	finished   bool
}

func (r *ownedSourceReader) Read(destination []byte) (int, error) {
	o := r.operation
	if !o.live() {
		return 0, errors.New("source_cancelled")
	}
	copied := 0
	for copied < len(destination) {
		if r.start == r.end {
			if r.offset == o.length {
				if !r.finished {
					var tail [1]byte
					count, err := o.readSourceInto(r.offset, tail[:])
					if err != nil {
						return 0, err
					}
					if count != 0 {
						return 0, errors.New("source_surplus")
					}
					if !o.enter() {
						return 0, errors.New("source_cancelled")
					}
					value, err := o.source.CloseVerified(o.id, o.sourceGeneration, o.length, r.digest.Sum(nil))
					o.leave()
					if err != nil || value != 1 || !o.live() {
						return 0, errors.New("source_verified_close_refused")
					}
					o.owner.sendMu.Lock()
					o.verifiedClose = true
					o.owner.sendMu.Unlock()
					r.finished = true
				}
				return copied, io.EOF
			}
			maximum := int64(len(r.buffer))
			if maximum > o.length-r.offset {
				maximum = o.length - r.offset
			}
			count, err := o.readSourceInto(r.offset, r.buffer[:maximum:maximum])
			if err != nil {
				return 0, err
			}
			if count <= 0 || int64(count) > maximum {
				return 0, errors.New("source_count_refused")
			}
			r.digest.Write(r.buffer[:count])
			r.offset += int64(count)
			r.start = 0
			r.end = count
			if !o.ioProgress(int64(count)) {
				return 0, errors.New("source_cancelled")
			}
		}
		count := copy(destination[copied:], r.buffer[r.start:r.end])
		clear(r.buffer[r.start : r.start+count])
		r.start += count
		copied += count
	}
	return copied, nil
}
func (o *SendOperation) sourceReader() *ownedSourceReader {
	if !o.sourceVerified {
		return nil
	}
	if o.owner.platform && (o.owner.working == nil || o.owner.working.DebitPURL(int64(sourceChunkLimit)) != nil) {
		return nil
	}
	// Separate pointer-free allocation: JNI borrows this backing array. Embedding
	// it in the reader would expose the reader's Go pointers to cgo's checker.
	return &ownedSourceReader{operation: o, buffer: make([]byte, sourceChunkLimit), digest: sha256.New()}
}

func (o *SendOperation) verifySource() bool {
	for offset := int64(0); ; {
		if !o.live() || !o.enter() {
			return false
		}
		value, err := o.source.Verify(o.id, o.sourceGeneration, offset)
		o.leave()
		if err != nil || value != 1 || !o.live() {
			return false
		}
		step := sourceVerifyStep
		if step > o.length-offset {
			step = o.length - offset
		}
		offset += step
		if step > 0 && !o.ioProgress(step) {
			return false
		}
		if offset == o.length {
			o.owner.sendMu.Lock()
			o.sourceVerified = true
			o.owner.sendMu.Unlock()
			return true
		}
	}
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
