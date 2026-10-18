//go:build linux || android

package deliverycore

import (
	"errors"
	"syscall"
	"unsafe"
)

// Android elapsedRealtime uses CLOCK_BOOTTIME (7), including device suspend.
// Read it directly with the target ABI's Timespec/syscall definitions; no wall
// clock or suspend-excluding fallback is allowed for an original cutoff.
func elapsedMilliseconds() (int64, error) {
	var stamp syscall.Timespec
	_, _, errno := syscall.Syscall(syscall.SYS_CLOCK_GETTIME, 7, uintptr(unsafe.Pointer(&stamp)), 0)
	if errno != 0 {
		return 0, errno
	}
	if stamp.Sec < 0 || stamp.Nsec < 0 || stamp.Nsec >= 1000000000 || int64(stamp.Sec) > (1<<63-1-999)/1000 {
		return 0, errors.New("elapsed_clock_refused")
	}
	return int64(stamp.Sec)*1000 + int64(stamp.Nsec)/1000000, nil
}
