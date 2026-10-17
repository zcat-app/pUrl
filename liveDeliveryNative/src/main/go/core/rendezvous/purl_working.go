package rendezvous

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"unicode/utf8"

	"github.com/psanford/wormhole-william/rendezvous/internal/msgs"
	"nhooyr.io/websocket"
	"nhooyr.io/websocket/wsjson"
)

// Original native owner; returned bytes never refund a cumulative debit.
type PURLWorkingAllowance interface{ DebitPURL(bytes int64) error }
type purlWorkingOption struct{ owner PURLWorkingAllowance }

func (o purlWorkingOption) setValue(c *Client) { c.working = o.owner }
func WithPURLWorkingAllowance(owner PURLWorkingAllowance) ClientOption {
	return purlWorkingOption{owner}
}
func (c *Client) HasPURLWorkingOwner() bool { return c.working != nil }
func (c *Client) DebitPURL(n int64) error {
	if c.working == nil {
		return nil
	}
	return c.working.DebitPURL(n)
}
func (c *Client) readPURLFrame(ctx context.Context) ([]byte, error) {
	if c.working == nil {
		_, b, e := c.wsClient.Read(ctx)
		return b, e
	}
	if err := c.claimPURLMessage(false); err != nil {
		return nil, err
	}
	if len(c.readArena) != purlMessageLimit+1 {
		return nil, errors.New("original read arena required")
	}
	kind, r, err := c.wsClient.Reader(ctx)
	if err != nil {
		return nil, err
	}
	if kind != websocket.MessageText {
		return nil, errors.New("mailbox message type refused")
	}
	n := 0
	for {
		k, e := r.Read(c.readArena[n:])
		n += k
		if n > purlMessageLimit {
			return nil, errors.New("mailbox frame bounds")
		}
		if e == io.EOF {
			break
		}
		if e != nil {
			return nil, e
		}
		if k == 0 {
			return nil, io.ErrNoProgress
		}
	}
	// Queues/consumers may retain a frame beyond the next Reader: copy explicitly,
	// after debit, instead of borrowing a mutable arena under an unrelated mutex.
	if err = c.DebitPURL(int64(n)); err != nil {
		return nil, err
	}
	out := make([]byte, n)
	copy(out, c.readArena[:n])
	return out, nil
}
func (c *Client) unmarshalPURL(data []byte, v any) error {
	if len(data) > purlMessageLimit || !utf8.Valid(data) {
		return errors.New("mailbox JSON bound")
	}
	// Fixed schema contains strings, not arbitrary JSON object retention. Debit
	// escaped-string decoding and complete string backing before decoder entry.
	if err := c.DebitPURL(6*int64(len(data)) + 128); err != nil {
		return err
	}
	return json.Unmarshal(data, v)
}
func workingJSONBound(v any) (int64, error) {
	var fields []string
	switch m := v.(type) {
	case *msgs.Bind:
		if len(m.ClientVersion) > 2 {
			return 0, errors.New("client version bounds")
		}
		fields = append([]string{m.Type, m.ID, m.Side, m.AppID}, m.ClientVersion...)
	case *msgs.Allocate:
		fields = []string{m.Type, m.ID}
	case *msgs.Claim:
		fields = []string{m.Type, m.ID, m.Nameplate}
	case *msgs.Open:
		fields = []string{m.Type, m.ID, m.Mailbox}
	case *msgs.Add:
		fields = []string{m.Type, m.ID, m.Phase, m.Body}
	case *msgs.List:
		fields = []string{m.Type, m.ID}
	case *msgs.Release:
		fields = []string{m.Type, m.ID, m.Nameplate}
	case *msgs.Close:
		fields = []string{m.Type, m.ID, m.Mailbox, m.Mood}
	default:
		return 0, errors.New("private outbound schema refused")
	}
	n := int64(512) // finite known JSON keys, punctuation and scalar overhead
	for _, field := range fields {
		if len(field) > purlMessageLimit {
			return 0, errors.New("mailbox field bounds")
		}
		n += 6 * int64(len(field))
	}
	if n > purlMessageLimit {
		return 0, errors.New("mailbox JSON bounds")
	}
	return n, nil
}
func (c *Client) writePURLJSON(ctx context.Context, v any) error {
	if c.working == nil {
		return wsjson.Write(ctx, c.wsClient, v)
	}
	if err := c.claimPURLMessage(true); err != nil {
		return err
	}
	n, err := workingJSONBound(v)
	if err != nil {
		return err
	}
	// Growing encoder backing plus the returned copy are charged before Marshal.
	// This is an explicit attributable producer, not a whole Go-heap claim.
	if err = c.DebitPURL(5 * n); err != nil {
		return err
	}
	data, err := json.Marshal(v)
	if err != nil {
		return err
	}
	if int64(len(data)) > n {
		return errors.New("outbound JSON producer exceeded bound")
	}
	return c.wsClient.Write(ctx, websocket.MessageText, data)
}

// Closed one-file graph (including ACKs, responses and own/peer events) fits 64.
// Counts are cumulative, including malformed/failed messages; no retry refunds.
func (c *Client) claimPURLMessage(write bool) error {
	c.workingMessages.Lock()
	defer c.workingMessages.Unlock()
	count := &c.workingReads
	if write {
		count = &c.workingWrites
	}
	if *count >= purlQueueEntries {
		return errors.New("private mailbox message count")
	}
	*count++
	return nil
}
