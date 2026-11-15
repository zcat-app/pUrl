package deliverycore

import (
	"errors"
	"sync"
)

const privateWorkingLimit int64 = 128 << 20
const privateRecordBytes int64 = 196668

// Retained Java metadata producer slice, separate from cumulative <=L chunks.
const privateJavaMetadataBytes int64 = 64 << 20

// One mailbox: fixed HTTP/WebSocket buffers and finite endpoint/SOCKS/factory
// backing. Engine/provider objects are operational, not an all-heap assertion.
const privateFixedTransportBytes int64 = 131072

// Two bounded current-store alias results: prefix7 + NAME_MAX255 UTF16 chars.
const privateAliasBytes int64 = 2 * 262 * 2

// One original Client owns cumulative debits for its entire incarnation. There
// is intentionally no refund/reset method, including after callbacks or Cancel.
type privateWorking struct {
	mu             sync.Mutex
	used           int64
	peerClaimed    bool
	peerActive     bool
	mailboxClaimed bool
	relayClaimed   bool
	claim          *platformWorkspaceClaim
}

func newPrivateWorking() *privateWorking {
	return &privateWorking{used: privateRecordBytes + privateJavaMetadataBytes + privateFixedTransportBytes}
}
func (w *privateWorking) DebitPURL(n int64) error {
	if w == nil || n < 0 {
		return errors.New("working_size_refused")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if n > privateWorkingLimit-w.used {
		return errors.New("working_exhausted")
	}
	w.used += n
	return nil
}
func (w *privateWorking) enterPeer(n int64) error {
	if w == nil || n < 4 || n > maxPeerBytes {
		return errors.New("working_peer_refused")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.peerClaimed || 2*n+privateAliasBytes > privateWorkingLimit-w.used {
		return errors.New("working_peer_refused")
	}
	w.used += 2*n + privateAliasBytes // native frame + generated JNI NewByteArray, BEFORE either allocation
	w.peerClaimed = true
	w.peerActive = true
	return nil
}
func (w *privateWorking) leavePeer() { w.mu.Lock(); w.peerActive = false; w.mu.Unlock() }
func (w *privateWorking) beginMailbox() error {
	if w == nil {
		return errors.New("working_owner_required")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.mailboxClaimed {
		return errors.New("working_mailbox_already_entered")
	}
	w.mailboxClaimed = true
	return nil
}
func (w *privateWorking) beginRelay() error {
	if w == nil {
		return errors.New("working_owner_required")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.relayClaimed {
		return errors.New("working_relay_already_entered")
	}
	w.relayClaimed = true
	return nil
}

// Captured original direction only. beginRelay is a one-attempt producer latch;
// an invalid claim is refused BEFORE any raw dial and cannot reset that latch.
func (w *privateWorking) relayWireBudget(generation int64) (int64, int64, error) {
	if w == nil {
		return 0, 0, errors.New("relay_owner_required")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	claim := w.claim
	if !w.relayClaimed || claim == nil || claim.id <= 0 || claim.worker <= 0 || claim.operation <= 0 || !workspaceJob(claim.job) || generation <= 0 || claim.generation != generation {
		return 0, 0, errors.New("relay_original_claim_required")
	}
	if claim.receiving {
		if !claim.receiveClaimed || claim.sendClaimed || claim.source != 0 || claim.length != 0 {
			return 0, 0, errors.New("relay_receive_claim_required")
		}
		return privateRelayReceivePayloadBytes, privateRelayControlBytes, nil
	}
	if !claim.sendClaimed || claim.receiveClaimed || claim.source <= 0 {
		return 0, 0, errors.New("relay_send_claim_required")
	}
	bytes, err := privateRelaySenderBytes(claim.length)
	if err != nil {
		return 0, 0, err
	}
	return privateRelayControlBytes, bytes, nil
}
