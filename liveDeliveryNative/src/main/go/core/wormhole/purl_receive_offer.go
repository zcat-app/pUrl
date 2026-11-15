package wormhole

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"io"
	"strconv"
	"strings"
	"unicode"
	"unicode/utf8"
)

type purlReceiveOfferKey struct{}
type purlStrictOfferTarget struct{ target interface{} }

// PURLReceiveFile is the private deliverycore bridge: existing Receive/Send wire
// and cryptography remain unchanged. Only this opt-in relay-only entry validates
// the authenticated offer shape before ordinary decoding loses duplicate keys.
func (c *Client) PURLReceiveFile(ctx context.Context, code string) (*IncomingMessage, error) {
	if c == nil || c.relayOnly == nil || ctx == nil {
		return nil, errors.New("receive_relay_owner_required")
	}
	return c.Receive(context.WithValue(ctx, purlReceiveOfferKey{}, true), code)
}

// Fixed three-level file-offer schema, not a general JSON validation framework.
// Non-offer application frames keep the existing bounded protocol parser.
func purlValidateReceiveOffer(b []byte) error {
	if len(b) == 0 || len(b) > 64<<10 || !utf8.Valid(b) {
		return errors.New("receive_offer_shape")
	}
	d := json.NewDecoder(bytes.NewReader(b))
	d.UseNumber()
	t, err := d.Token()
	if err != nil || t != json.Delim('{') {
		return errors.New("receive_offer_shape")
	}
	seen := map[string]bool{}
	offer := false
	for d.More() {
		k, e := d.Token()
		key, ok := k.(string)
		if e != nil || !ok || seen[key] {
			return errors.New("receive_offer_duplicate")
		}
		// The following ordinary JSON struct decode also matches folded field
		// names. Reject aliases here before their unvalidated value can populate
		// Offer; preserve canonical schema and other protocol frames unchanged.
		if key != "offer" && strings.EqualFold(key, "offer") {
			return errors.New("receive_offer_noncanonical")
		}
		seen[key] = true
		if key == "offer" {
			offer = true
			if e = purlReadSoleFileOffer(d); e != nil {
				return e
			}
		} else {
			// A bounded raw field is necessary to reach an offer independent of key
			// order. Its existing cumulative mailbox allowance already precedes decode.
			var value json.RawMessage
			if e = d.Decode(&value); e != nil {
				return e
			}
		}
	}
	t, err = d.Token()
	if err != nil || t != json.Delim('}') {
		return errors.New("receive_offer_shape")
	}
	if _, err = d.Token(); err != io.EOF {
		return errors.New("receive_offer_tail")
	}
	if offer && len(seen) != 1 {
		return errors.New("receive_offer_ambiguous")
	}
	return nil
}
func purlReadSoleFileOffer(d *json.Decoder) error {
	t, e := d.Token()
	if e != nil || t != json.Delim('{') || !d.More() {
		return errors.New("receive_offer_shape")
	}
	k, e := d.Token()
	if e != nil || k != "file" {
		return errors.New("receive_offer_file_required")
	}
	t, e = d.Token()
	if e != nil || t != json.Delim('{') {
		return errors.New("receive_offer_shape")
	}
	nameSeen, sizeSeen := false, false
	for d.More() {
		k, e = d.Token()
		if e != nil {
			return e
		}
		switch k {
		case "filename":
			if nameSeen {
				return errors.New("receive_offer_duplicate")
			}
			nameSeen = true
			var name string
			if e = d.Decode(&name); e != nil || !purlReceiveInertName(name) {
				return errors.New("receive_offer_name")
			}
		case "filesize":
			if sizeSeen {
				return errors.New("receive_offer_duplicate")
			}
			sizeSeen = true
			v, e := d.Token()
			n, ok := v.(json.Number)
			if e != nil || !ok {
				return errors.New("receive_offer_size")
			}
			value, e := strconv.ParseInt(string(n), 10, 64)
			if e != nil || value < 0 || value > purlMaxPayload {
				return errors.New("receive_offer_size")
			}
		default:
			return errors.New("receive_offer_field")
		}
	}
	t, e = d.Token()
	if e != nil || t != json.Delim('}') || !nameSeen || !sizeSeen || d.More() {
		return errors.New("receive_offer_shape")
	}
	t, e = d.Token()
	if e != nil || t != json.Delim('}') {
		return errors.New("receive_offer_shape")
	}
	return nil
}
func purlReceiveInertName(s string) bool {
	if s == "" || len(s) > 255 || !utf8.ValidString(s) {
		return false
	}
	for _, r := range s {
		if unicode.IsControl(r) || unicode.Is(unicode.Cf, r) || unicode.Is(unicode.Zl, r) || unicode.Is(unicode.Zp, r) {
			return false
		}
	}
	return true // display metadata, never a path or classification authority
}
