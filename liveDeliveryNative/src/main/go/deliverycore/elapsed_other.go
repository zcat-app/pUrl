//go:build !linux && !android

package deliverycore

import "errors"

func elapsedMilliseconds() (int64, error) {
	return 0, errors.New("elapsed_clock_unavailable")
}
