package wormhole

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
)

// purlOwnedSnapshot borrows an already-private exact-capacity allocation. This
// helper creates only a reader, never another payload allocation or byte copy.
func purlOwnedSnapshot(payload []byte) (*bytes.Reader, error) {
	if payload == nil || int64(len(payload)) > purlMaxPayload || cap(payload) != len(payload) {
		return nil, errors.New("invalid owned snapshot")
	}
	return bytes.NewReader(payload), nil
}

// PURLSendOwnedSnapshot is an internal Go bridge for the reviewed private
// deliverycore collector ONLY. The trusted owner must have verified exact source
// bytes/EOF/close, must never mutate or expose this backing array, and must retain
// its reservation until genuine core/owner retirement. Arbitrary caller-owned
// arrays do not acquire an immutability guarantee by invoking this bridge.
//
// Exported Go visibility crosses packages; this is not a bound Java API. Public
// SendFile keeps its original untrusted-reader admission and private-copy rules.
func (c *Client) PURLSendOwnedSnapshot(ctx context.Context, fileName string, payload []byte, opts ...SendOption) (string, chan SendResult, error) {
	if c == nil || c.relayOnly == nil || ctx == nil || len(fileName) > 255 {
		return "", nil, errors.New("owned snapshot requires bounded relay-only owner")
	}
	if err := ctx.Err(); err != nil {
		return "", nil, err
	}
	reader, err := purlOwnedSnapshot(payload)
	if err != nil {
		return "", nil, err
	}
	return c.PURLSendOwnedReader(ctx, fileName, int64(len(payload)), reader, opts...)
}

// PURLSendOwnedReader is the private cross-package bridge for an original sealed
// storage source. The owner retains its claim/read/retirement authority; the reader
// must verify exact EOF/digest/physical close before returning EOF. No Java API or
// arbitrary provider is admitted by this internal bridge.
func (c *Client) PURLSendOwnedReader(ctx context.Context, fileName string, length int64, reader io.Reader, opts ...SendOption) (string, chan SendResult, error) {
	if c == nil || c.relayOnly == nil || ctx == nil || reader == nil || length < 0 || length > purlMaxPayload || len(fileName) > 255 {
		return "", nil, errors.New("invalid owned source")
	}
	snapshot, admissionErr := c.enterPURL(ctx)
	if admissionErr != nil {
		return "", nil, admissionErr
	}
	c = snapshot
	operationEnd, operationErr := c.beginSessionWork()
	if operationErr != nil {
		if c.session != nil {
			c.session.stop()
			c.session.await()
		}
		return "", nil, operationErr
	}
	if c.session != nil {
		ctx = c.session.ctx
	}
	async := false
	defer func() {
		if !async && c.session != nil {
			c.session.stop()
		}
		operationEnd()
		if !async && c.session != nil {
			c.session.await()
		}
	}()
	if err := c.validateRelayAddr(); err != nil {
		return "", nil, fmt.Errorf("invalid TransitRelayAddress: %s", err)
	}
	if err := ctx.Err(); err != nil {
		return "", nil, err
	}
	offer := &offerMsg{File: &offerFile{FileName: fileName, FileSize: length}}
	code, ch, err := c.sendFileDirectory(ctx, offer, reader, opts...)
	if err == nil {
		async = true
	}
	return code, ch, err
}
