package deliverycore

import (
	"errors"
	"net"
)

// NewPlatformClient captures the private Android-system verifier and original
// workspace. It grants no Start, storage, scan or retirement authority. The public
// NewClient path continues to clone and verify its explicit roots unchanged.
func NewPlatformClient(mailboxURL, relayHost string, relayPort, routeMode int32, proxyIP string, proxyPort int32, routeGeneration int64, gate Gate, trust Trust) (*Client, error) {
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
	return &Client{initialized: true, mailboxURL: canonical, mailbox: mail, relay: endpoint{relayHost, relayPort, onion}, mode: routeMode, proxy: proxy, generation: routeGeneration, gate: gate, trust: trust, platform: true, working: newPrivateWorking()}, nil
}
