package deliverycore

import (
	"errors"
	"sync/atomic"
)

var platformWorkspaceSequence atomic.Int64

// One claim belongs to the original privateWorking, never to a reported ceiling.
// The fields stay retained after refusal, Cancel and operation retirement.
type platformWorkspaceClaim struct {
	id, worker, operation, generation, source, length int64
	job                                               string
	sendClaimed, receiveClaimed, receiving            bool
}

// ClaimPlatformWorkspace materializes the reserved native constituent before
// Android grants Source_OPEN. It starts no transport or callback and is not an
// Android source/scan/descriptor/helper/quota retirement receipt.
func (c *Client) ClaimPlatformWorkspace(job string, worker, operation, generation, source, length, maximum int64) (int64, error) {
	return c.claimPlatformWorkspace(job, worker, operation, generation, source, length, maximum, false)
}

// ClaimPlatformReceiveWorkspace captures the original receive control owner before
// any mailbox, offer parser, plaintext, sink callback or JNI producer. No payload
// size/source exists yet; this fixed claim grants no Android sink or quota authority.
func (c *Client) ClaimPlatformReceiveWorkspace(job string, worker, operation, generation, maximum int64) (int64, error) {
	return c.claimPlatformWorkspace(job, worker, operation, generation, 0, 0, maximum, true)
}

func (c *Client) claimPlatformWorkspace(job string, worker, operation, generation, source, length, maximum int64, receiving bool) (int64, error) {
	if c == nil || !c.initialized || !c.platform || c.working == nil || !workspaceJob(job) ||
		worker <= 0 || operation <= 0 || generation <= 0 || generation != c.generation ||
		(!receiving && source <= 0) || (receiving && (source != 0 || length != 0)) ||
		length < 0 || length > maxPayload || maximum != privateWorkingLimit {
		return 0, errors.New("working_claim_refused")
	}
	c.sendMu.Lock()
	defer c.sendMu.Unlock()
	w := c.working
	w.mu.Lock()
	defer w.mu.Unlock()
	if c.activeSend != nil || c.sendSequence != 0 || w.claim != nil || w.peerClaimed || w.peerActive ||
		w.mailboxClaimed || w.relayClaimed || w.used != privateRecordBytes+privateJavaMetadataBytes+privateFixedTransportBytes {
		return 0, errors.New("working_claim_refused")
	}
	var id int64
	for {
		previous := platformWorkspaceSequence.Load()
		if previous == int64(^uint64(0)>>1) {
			return 0, errors.New("working_identity_exhausted")
		}
		if platformWorkspaceSequence.CompareAndSwap(previous, previous+1) {
			id = previous + 1
			break
		}
	}
	w.claim = &platformWorkspaceClaim{id: id, worker: worker, operation: operation, generation: generation, source: source, length: length, job: job, receiving: receiving}
	return id, nil
}

func workspaceJob(job string) bool {
	if len(job) != 36 || job[14] != '4' || !(job[19] == '8' || job[19] == '9' || job[19] == 'a' || job[19] == 'b') {
		return false
	}
	for i, c := range job {
		if i == 8 || i == 13 || i == 18 || i == 23 {
			if c != '-' {
				return false
			}
			continue
		}
		if !(c >= '0' && c <= '9' || c >= 'a' && c <= 'f') {
			return false
		}
	}
	return true
}

// Caller holds sendMu. This is consumed BEFORE a new dormant operation can be
// allocated. The original claim cannot authorize a replacement after retirement.
func (w *privateWorking) claimSend(length int64) error {
	if w == nil {
		return errors.New("working_owner_required")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.claim == nil || w.claim.receiving || w.claim.sendClaimed || w.claim.length != length {
		return errors.New("working_claim_refused")
	}
	w.claim.sendClaimed = true
	return nil
}

// Caller holds sendMu. Only the original receive control claim can reserve the
// dormant receive operation. Cancellation/retirement never reset this claim.
func (w *privateWorking) claimReceive(generation int64) error {
	if w == nil {
		return errors.New("working_owner_required")
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.claim == nil || !w.claim.receiving || w.claim.receiveClaimed || w.claim.generation != generation {
		return errors.New("working_claim_refused")
	}
	w.claim.receiveClaimed = true
	return nil
}
