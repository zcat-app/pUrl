package main

import (
	"testing"
	"time"
)

func TestPeerWindow(t *testing.T) {
	const mib = 1024 * 1024
	for _, tc := range []struct {
		mode string
		size int
		want time.Duration
	}{
		{"receive", 16 * mib, 350 * time.Second},
		{"receive", 16*mib + 1, 40 * time.Minute},
		{"receive", 128 * mib, 40 * time.Minute},
		{"send", 128 * mib, 40 * time.Minute},
		{"send-beyond-short", 16 * mib, 12 * time.Minute},
		{"send", 0, 350 * time.Second},
	} {
		kind := "opaque"
		if tc.mode == "send-beyond-short" {
			kind = "mht"
		}
		got, err := peerWindow(request{Mode: tc.mode, Kind: kind, Size: tc.size}, true)
		if err != nil || got != tc.want {
			t.Errorf("%s size %d: got %v, %v; want %v", tc.mode, tc.size, got, err, tc.want)
		}
	}
}

func TestS5ReceiveRequiresSize(t *testing.T) {
	r := request{Mode: "receive", Kind: "opaque"}
	if _, err := peerWindow(r, true); err == nil {
		t.Fatal("missing S5 resend size accepted")
	}
	if got, err := peerWindow(r, false); err != nil || got != 350*time.Second {
		t.Fatalf("ordinary receiver: %v, %v", got, err)
	}
}
