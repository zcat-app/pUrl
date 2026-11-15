package wormhole

import (
	"encoding/json"
	"testing"
)

func TestReceiveOfferRejectsMultilineFilenameBeforeExposure(t *testing.T) {
	for _, name := range []string{"first\u2028second.txt", "first\u2029second.txt", "first\nsecond.txt"} {
		encoded, err := json.Marshal(map[string]any{"offer": map[string]any{"file": map[string]any{"filename": name, "filesize": 1}}})
		if err != nil {
			t.Fatal(err)
		}
		if err := purlValidateReceiveOffer(encoded); err == nil || err.Error() != "receive_offer_name" {
			t.Fatalf("unsafe filename %q reached ordinary offer decoding: %v", name, err)
		}
	}
	encoded, err := json.Marshal(map[string]any{"offer": map[string]any{"file": map[string]any{"filename": "東京 résumé.txt", "filesize": 1}}})
	if err != nil {
		t.Fatal(err)
	}
	if err := purlValidateReceiveOffer(encoded); err != nil {
		t.Fatalf("inert Unicode filename refused: %v", err)
	}
}
