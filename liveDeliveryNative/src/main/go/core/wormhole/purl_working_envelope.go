package wormhole

import "errors"

// Closed private generic-message schema. Counts actual strings BEFORE encoding;
// no arbitrary object traversal or merely checking the finished Marshal result.
func envelopeBound(v *genericMessage) (int64, error) {
	if v == nil {
		return 0, errors.New("private envelope required")
	}
	n := int64(512)
	add := func(s string) bool {
		if len(s) > 255 {
			return false
		}
		n += 6 * int64(len(s))
		return true
	}
	if v.Offer != nil {
		f := v.Offer.File
		if v.Offer.Message != nil || v.Offer.Directory != nil || f == nil || f.FileSize < 0 || f.FileSize > purlMaxPayload || !add(f.FileName) {
			return 0, errors.New("private file envelope bounds")
		}
	}
	if v.Answer != nil && (!add(v.Answer.MessageAck) || !add(v.Answer.FileAck)) {
		return 0, errors.New("answer envelope bounds")
	}
	if v.Error != nil && !add(*v.Error) {
		return 0, errors.New("error envelope bounds")
	}
	if v.Transit != nil {
		t := v.Transit
		if len(t.AbilitiesV1) > 2 || len(t.HintsV1) > 1 {
			return 0, errors.New("relay envelope bounds")
		}
		for _, a := range t.AbilitiesV1 {
			if !add(a.Type) {
				return 0, errors.New("relay envelope bounds")
			}
		}
		for _, h := range t.HintsV1 {
			if !add(h.Type) || !add(h.Hostname) || len(h.Hints) > 1 {
				return 0, errors.New("relay envelope bounds")
			}
			for _, s := range h.Hints {
				if !add(s.Type) || !add(s.Hostname) {
					return 0, errors.New("relay envelope bounds")
				}
			}
		}
	}
	return n, nil
}
func (cc *clientProtocol) debitEnvelope(v *genericMessage) error {
	if !cc.rc.HasPURLWorkingOwner() {
		return nil
	}
	n, err := envelopeBound(v)
	if err != nil {
		return err
	}
	return cc.rc.DebitPURL(5 * n)
}
