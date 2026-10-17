package wormhole

import (
	"errors"
	"net/http"
	"net/http/httptrace"
	"net/textproto"
	"sync/atomic"
)

// Private one-upgrade graph; default public legacy HTTP transport is unchanged.
// MaxResponseHeaderBytes=4096 and <=3 parsed informational/final responses fit
// the precharged 16KiB header window. The third informational response fails
// AFTER parsing but BEFORE another header producer. No arbitrary repeat reset.
type purlUpgradeTransport struct {
	transport *http.Transport
	claimed   atomic.Bool
}

func (t *purlUpgradeTransport) RoundTrip(r *http.Request) (*http.Response, error) {
	if r == nil || !t.claimed.CompareAndSwap(false, true) {
		return nil, errors.New("private upgrade retry")
	}
	informational := 0
	trace := &httptrace.ClientTrace{Got1xxResponse: func(_ int, _ textproto.MIMEHeader) error {
		informational++
		if informational >= 3 {
			return errors.New("private upgrade informational count")
		}
		return nil
	}}
	return t.transport.RoundTrip(r.WithContext(httptrace.WithClientTrace(r.Context(), trace)))
}
