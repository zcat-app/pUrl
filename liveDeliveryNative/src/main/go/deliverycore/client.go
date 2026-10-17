// Package deliverycore captures relay/TLS policy and dormant Source/Send ownership.
// No exported Start, scanner admission, listener or product activation exists.
package deliverycore

import (
	"context"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/hex"
	"errors"
	"net"
	"reflect"
	"sync"

	"github.com/psanford/wormhole-william/wormhole"
)

const RouteDirect int32 = 0
const RouteTor int32 = 1

// Both interfaces are worker callbacks outside owner locks. Return exactly 1,nil
// only for the captured operation/route generation. Exceptions/errors refuse.
type Gate interface {
	Current(generation int64) (int32, error)
}

// Exact admitted diagnostic method shape. The future Java adapter MUST bind this
// reference to the same system-root snapshot/generation and support captured host.
// Native root bytes alone are not Android system-only or scanner admission.
type Trust interface {
	Verify(generation int64, peerDER []byte, host, authType string) (int32, error)
}

func absent(v any) bool {
	if v == nil {
		return true
	}
	r := reflect.ValueOf(v)
	switch r.Kind() {
	case reflect.Pointer, reflect.Interface, reflect.Map, reflect.Func, reflect.Slice, reflect.Chan:
		return r.IsNil()
	}
	return false
}

type Client struct {
	sendMu         sync.Mutex
	activeSend     *SendOperation
	sendSequence   int64
	initialized    bool
	platform       bool
	working        *privateWorking
	mailboxURL     string
	mailbox, relay endpoint
	mode           int32
	proxy          string
	generation     int64
	roots          []byte
	pool           *x509.CertPool
	rootsHash      string
	gate           Gate
	trust          Trust
	// Private controlled-fixture injection, absent from generated API.
	testDial func(context.Context, string, string) (net.Conn, error)
}

// NewClient only validates/captures policy. No callback, DNS, socket, goroutine,
// code allocation, protocol session or deadline is started by this constructor.
func NewClient(mailboxURL, relayHost string, relayPort, routeMode int32, proxyIP string, proxyPort int32, routeGeneration int64, systemRoots []byte, gate Gate, trust Trust) (*Client, error) {
	canonical, mail, err := mailboxEndpoint(mailboxURL)
	if err != nil {
		return nil, err
	}
	onion, err := hostOK(relayHost)
	if err != nil {
		return nil, err
	}
	if relayPort < 1 || relayPort > 65535 || routeGeneration <= 0 || absent(gate) || absent(trust) {
		return nil, errors.New("policy_required")
	}
	if routeMode != RouteDirect && routeMode != RouteTor {
		return nil, errors.New("route_refused")
	}
	proxy := ""
	if routeMode == RouteDirect {
		if proxyIP != "" || proxyPort != 0 || mail.onion || onion {
			return nil, errors.New("direct_policy_refused")
		}
	} else {
		ip := net.ParseIP(proxyIP)
		if ip == nil || !ip.IsLoopback() || proxyPort < 1 || proxyPort > 65535 {
			return nil, errors.New("numeric_route_required")
		}
		proxy = net.JoinHostPort(ip.String(), itoa(proxyPort))
	}
	if len(systemRoots) > maxRootBytes {
		return nil, errors.New("certificate_bounds")
	}
	roots := append([]byte(nil), systemRoots...)
	pool, err := rootPool(roots)
	if err != nil {
		return nil, err
	}
	sum := sha256.Sum256(roots)
	return &Client{initialized: true, mailboxURL: canonical, mailbox: mail, relay: endpoint{relayHost, relayPort, onion}, mode: routeMode, proxy: proxy, generation: routeGeneration, roots: roots, pool: pool, rootsHash: hex.EncodeToString(sum[:]), gate: gate, trust: trust}, nil
}
func (c *Client) MailboxURL() string {
	if c == nil || !c.initialized {
		return ""
	}
	return c.mailboxURL
}
func (c *Client) RelayAddress() string {
	if c == nil || !c.initialized {
		return ""
	}
	return c.relay.address()
}
func (c *Client) RouteMode() int32 {
	if c == nil || !c.initialized {
		return -1
	}
	return c.mode
}
func (c *Client) RouteGeneration() int64 {
	if c == nil || !c.initialized {
		return 0
	}
	return c.generation
}
func (c *Client) RootsSHA256() string {
	if c == nil || !c.initialized {
		return ""
	}
	return c.rootsHash
}
func (c *Client) current(ctx context.Context) bool {
	if c == nil || !c.initialized || ctx == nil || ctx.Err() != nil {
		return false
	}
	return c.currentWith(ctx, c.gate)
}
func (c *Client) currentWith(ctx context.Context, gate Gate) bool {
	if c == nil || !c.initialized || ctx == nil || ctx.Err() != nil {
		return false
	}
	value, err := gate.Current(c.generation)
	return value == 1 && err == nil && ctx.Err() == nil
}

// Private future operation-context composition, never a public Start/Send grant.
// Context belongs to the actual operation, not constructor lifetime or UI display.
func (c *Client) protocol(ctx context.Context) (*wormhole.Client, error) {
	if c == nil || !c.initialized || ctx == nil || ctx.Err() != nil {
		return nil, errors.New("operation_required")
	}
	return c.protocolWith(ctx, c.gate, c.trust, c.dial)
}
func (c *Client) protocolWith(ctx context.Context, gate Gate, trust Trust, dial func(context.Context, string, string) (net.Conn, error)) (*wormhole.Client, error) {
	if c == nil || !c.initialized || ctx == nil || ctx.Err() != nil {
		return nil, errors.New("operation_required")
	}
	core, err := wormhole.NewPURLRelayOnlyClient(c.mailboxURL, c.relay.address(), dial, c.tlsConfigWith(ctx, gate, trust))
	if err == nil && c.platform {
		err = core.AttachPURLWorkingOwner(c.working)
	}
	if err != nil {
		return nil, errors.New("protocol_refused")
	}
	core.PassPhraseComponentLength = 6
	return core, nil
}
func (c *Client) tlsConfig(ctx context.Context) *tls.Config {
	return c.tlsConfigWith(ctx, c.gate, c.trust)
}
func (c *Client) tlsConfigWith(ctx context.Context, gate Gate, trust Trust) *tls.Config {
	if c.platform {
		return c.platformTLS(ctx, gate, trust)
	}
	cfg := &tls.Config{RootCAs: c.pool, ServerName: c.mailbox.host, MinVersion: tls.VersionTLS12, InsecureSkipVerify: false}
	cfg.VerifyConnection = func(cs tls.ConnectionState) error { return c.verifyWith(ctx, cs, gate, trust) }
	return cfg
}
func (c *Client) verify(ctx context.Context, cs tls.ConnectionState) error {
	return c.verifyWith(ctx, cs, c.gate, c.trust)
}
func (c *Client) verifyWith(ctx context.Context, cs tls.ConnectionState, gate Gate, trust Trust) error {
	// Go deliberately omits SNI for IP literals, while Config.ServerName still
	// verifies their IP SAN. DNS names must retain the exact captured SNI.
	sni := c.mailbox.host
	if net.ParseIP(sni) != nil {
		sni = ""
	}
	if cs.ServerName != sni || len(cs.VerifiedChains) == 0 || len(cs.PeerCertificates) == 0 || cs.PeerCertificates[0] == nil || cs.PeerCertificates[0].VerifyHostname(c.mailbox.host) != nil || !c.currentWith(ctx, gate) {
		return errors.New("normal_verification_required")
	}
	framed, err := peerFrame(cs.PeerCertificates)
	if err != nil {
		return err
	}
	auth, err := authType(cs.Version, cs.CipherSuite)
	if err != nil {
		return err
	}
	value, callbackErr := trust.Verify(c.generation, framed, c.mailbox.host, auth)
	if callbackErr != nil || value != 1 || !c.currentWith(ctx, gate) {
		return errors.New("platform_refused")
	}
	return nil
}
