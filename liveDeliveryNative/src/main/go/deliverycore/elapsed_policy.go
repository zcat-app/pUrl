package deliverycore

import "time"

// Install before the original slot is published. Every subsequent clock read
// occurs under its existing owner lock, including the fail-closed error latch.
func (o *SendOperation) useElapsedClock(read func() (int64, error)) {
	o.suspendClock = true
	o.now = func() time.Time {
		millis, err := read()
		if err != nil || millis < 0 {
			o.clockFailed = true
			return time.Time{}
		}
		return time.UnixMilli(millis)
	}
}
