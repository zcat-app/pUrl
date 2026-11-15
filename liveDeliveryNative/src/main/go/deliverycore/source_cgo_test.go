//go:build cgo

package deliverycore

import (
	"purl.local/live-delivery/internal/cgoboundary"
	"testing"
	"unsafe"
)

func TestOwnedSourceBufferCanBeBorrowedByC(t *testing.T) {
	operation := readerOperation(&streamSource{length: 1})
	reader := operation.sourceReader()
	// An embedded byte array in an owner containing Go pointers fails this
	// boundary even though ordinary Go-only stream tests preserve its bytes.
	cgoboundary.Borrow(unsafe.Pointer(&reader.buffer[0]))
}
