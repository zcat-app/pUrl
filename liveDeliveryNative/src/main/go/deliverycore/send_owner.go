package deliverycore

// Private immutable metadata, read by JNI from the original concrete Java owner.
// These fields alone are insufficient: Android must also compare actual Source
// and Events object identity through Seq before invoking the private start.
type originalSendFacts struct {
	job                                                                     string
	workspace, worker, action, generation, source, length, sourceGeneration int64
}

func (o *SendOperation) originalPlatformOwner(c *Client, f originalSendFacts) bool {
	if o == nil || c == nil || o.owner != c || !c.initialized || !c.platform || c.working == nil {
		return false
	}
	c.sendMu.Lock()
	defer c.sendMu.Unlock()
	c.working.mu.Lock()
	defer c.working.mu.Unlock()
	claim := c.working.claim
	return claim != nil && !claim.receiving && claim.sendClaimed && !claim.receiveClaimed &&
		claim.id == f.workspace && claim.worker == f.worker && claim.operation == f.action &&
		claim.generation == f.generation && claim.generation == c.generation && claim.job == f.job &&
		claim.source == f.source && claim.length == f.length && o.length == f.length &&
		o.sourceGeneration == f.sourceGeneration && c.activeSend == o && !o.started && o.liveLocked()
}
