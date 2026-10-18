//go:build android && cgo

package deliverycore

/*
#include <stdint.h>
int32_t purl_send_matches(int32_t adapter, int32_t source, int32_t events);
*/
import "C"

import (
	"errors"
	"runtime"
	"unsafe"

	"golang.org/x/mobile/bind/seq"
)

var errOriginalSendOwner = errors.New("send_original_owner_refused")

//export purl_send_start
func purl_send_start(clientRef C.int32_t, operationRef C.int32_t, adapterRef C.int32_t, original *C.int64_t, jobBytes *C.uint8_t) C.int32_t {
	// Every received negative Go transit ref is consumed even when its type is
	// wrong. The positive adapter transit ref is always consumed by matches.
	var c *Client
	var o *SendOperation
	if clientRef < 0 {
		c, _ = seq.FromRefNum(int32(clientRef)).Get().(*Client)
	}
	if operationRef < 0 {
		o, _ = seq.FromRefNum(int32(operationRef)).Get().(*SendOperation)
	}
	sourceRef, eventsRef := int32(seq.NullRefNum), int32(seq.NullRefNum)
	var f originalSendFacts
	// Debit fixed scalar/job bridge backing from the original native allowance
	// before the bounded job copy; refusal never refunds or creates a new owner.
	valid := c != nil && c.initialized && c.platform && c.working != nil && o != nil && o.owner == c &&
		original != nil && jobBytes != nil && adapterRef > 0 && adapterRef != seq.NullRefNum
	if valid {
		valid = c.working.DebitPURL(128) == nil
	}
	if valid {
		values := unsafe.Slice(original, 7)
		// Only synchronous bounded pointer-free C stack inputs; retain neither pointer.
		f = originalSendFacts{job: string(unsafe.Slice((*byte)(unsafe.Pointer(jobBytes)), 36)),
			workspace: int64(values[0]), worker: int64(values[1]), action: int64(values[2]),
			generation: int64(values[3]), source: int64(values[4]), length: int64(values[5]), sourceGeneration: int64(values[6])}
		valid = workspaceJob(f.job) && o.originalPlatformOwner(c, f)
	}
	if valid {
		// A normal generated Java proxy has this exact Seq transit method. Reject a
		// native Source/Events implementation instead of treating matching IDs as identity.
		_, sourceForeign := o.source.(interface{ Bind_proxy_refnum__() int32 })
		_, eventsForeign := o.events.(interface{ Bind_proxy_refnum__() int32 })
		valid = sourceForeign && eventsForeign
		if valid {
			sourceRef, eventsRef = seq.ToRefNum(o.source), seq.ToRefNum(o.events)
		}
	}
	if adapterRef <= 0 {
		adapterRef = C.int32_t(seq.NullRefNum)
	}
	matched := C.purl_send_matches(adapterRef, C.int32_t(sourceRef), C.int32_t(eventsRef))
	runtime.KeepAlive(o)
	if !valid || matched != 1 || !o.originalPlatformOwner(c, f) || !c.currentWith(o.ctx, operationGate{o}) {
		return C.int32_t(seq.ToRefNum(errOriginalSendOwner))
	}
	// Cancel/duplicate entry can race the synchronous identity check. Original
	// start's same-lock live/started check owns the final transition and workers.
	if err := o.start(); err != nil {
		return C.int32_t(seq.ToRefNum(errOriginalSendOwner))
	}
	return C.int32_t(seq.NullRefNum)
}
