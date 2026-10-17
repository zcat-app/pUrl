package deliverycore

import (
	"context"
	"crypto/tls"
	"crypto/x509"
	"errors"
	"net"
)

func (c *Client) platformTLS(ctx context.Context, gate Gate, trust Trust) *tls.Config {
	// Only this constructor-admitted path delegates chain verification to Android.
	// The callback is mandatory and performs captured hostname/SNI + complete
	// platform validation. Public NewClient's default Go verification is unchanged.
	cfg := &tls.Config{ServerName: c.mailbox.host, MinVersion: tls.VersionTLS12, InsecureSkipVerify: true, Renegotiation: tls.RenegotiateNever}
	cfg.VerifyConnection = func(cs tls.ConnectionState) error { return c.verifyPlatform(ctx, cs, gate, trust) }
	return cfg
}
func peerFrameLength(certs []*x509.Certificate) (int64, error) {
	if len(certs) == 0 || len(certs) > maxPeers || certs[0] == nil || certs[0].IsCA {
		return 0, errors.New("peer_leaf")
	}
	n := int64(4)
	for i, cert := range certs {
		if cert == nil || len(cert.Raw) == 0 || len(cert.Raw) > maxDER {
			return 0, errors.New("peer_bounds")
		}
		n += 4 + int64(len(cert.Raw))
		if n > maxPeerBytes {
			return 0, errors.New("peer_bounds")
		}
		if i > 0 && (!cert.IsCA || certs[i-1].CheckSignatureFrom(cert) != nil) {
			return 0, errors.New("peer_order")
		}
	}
	return n, nil
}
func (c *Client) verifyPlatform(ctx context.Context, cs tls.ConnectionState, gate Gate, trust Trust) error {
	if c == nil || !c.platform || c.working == nil || absent(gate) || absent(trust) || cs.DidResume || cs.Version < tls.VersionTLS12 {
		return errors.New("platform_policy_required")
	}
	sni := c.mailbox.host
	if net.ParseIP(sni) != nil {
		sni = ""
	}
	if cs.ServerName != sni || len(cs.PeerCertificates) == 0 || cs.PeerCertificates[0] == nil || cs.PeerCertificates[0].VerifyHostname(c.mailbox.host) != nil || !c.currentWith(ctx, gate) {
		return errors.New("platform_host_required")
	}
	n, err := peerFrameLength(cs.PeerCertificates)
	if err != nil {
		return err
	}
	auth, err := authType(cs.Version, cs.CipherSuite)
	if err != nil {
		return err
	}
	if err = c.working.enterPeer(n); err != nil {
		return err
	}
	defer c.working.leavePeer()
	framed, err := peerFrame(cs.PeerCertificates)
	if err != nil {
		return err
	}
	value, err := trust.Verify(c.generation, framed, c.mailbox.host, auth)
	if err != nil || value != 1 || !c.currentWith(ctx, gate) {
		return errors.New("platform_refused")
	}
	return nil
}
