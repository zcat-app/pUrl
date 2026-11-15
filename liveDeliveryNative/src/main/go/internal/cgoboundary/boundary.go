// Package cgoboundary is a test-only C boundary for the source buffer regression.
// Production deliverycore does not import it.
package cgoboundary

/*
static void accept_pointer(const void *p) {
    volatile const unsigned char *b = (const unsigned char *)p;
    (void)*b;
}
*/
import "C"
import "unsafe"

// Borrow checks the same opaque pointer shape passed to the JNI Source bridge.
// C reads one byte synchronously and retains no pointer.
func Borrow(pointer unsafe.Pointer) { C.accept_pointer(pointer) }
