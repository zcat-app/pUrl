package wormhole

import "errors"

// PURLSessionActive observes the existing relay-only retirement authority. False
// says nothing about caller-owned work or callbacks. Ordinary clients have no
// such authority and are refused; this does not initiate or retire any work.
func (c *Client) PURLSessionActive() (bool, error) {
	if c == nil || c.relayOnly == nil {
		return false, errors.New("relay-only diagnostic client required")
	}
	return c.relayOnly.active.Load(), nil
}
