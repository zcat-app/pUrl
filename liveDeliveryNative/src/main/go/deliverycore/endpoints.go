package deliverycore

import (
	"bytes"
	"crypto/sha3"
	"encoding/base32"
	"errors"
	"net"
	"net/url"
	"strconv"
	"strings"
	"unicode"
	"unicode/utf8"
)

type endpoint struct {
	host  string
	port  int32
	onion bool
}

func (e endpoint) address() string { return net.JoinHostPort(e.host, strconv.Itoa(int(e.port))) }
func textOK(s string, limit int) bool {
	if s == "" || len(s) > limit || !utf8.ValidString(s) {
		return false
	}
	for _, r := range s {
		if unicode.IsSpace(r) || unicode.IsControl(r) || unicode.In(r, unicode.Cf) || r == '\\' {
			return false
		}
	}
	return true
}

// Inputs are the captured SharingServerConfig's canonical ASCII socket hosts.
// No IDNA remapping, URL hints or resolution can change that captured identity.
func hostOK(host string) (bool, error) {
	if !textOK(host, 255) || strings.ContainsAny(host, "[]%") || strings.ToLower(host) != host {
		return false, errors.New("host_refused")
	}
	if strings.Contains(host, ":") {
		if net.ParseIP(host) == nil {
			return false, errors.New("host_refused")
		}
		return false, nil
	}
	if len(host) > 253 || strings.HasSuffix(host, ".") {
		return false, errors.New("host_refused")
	}
	labels := strings.Split(host, ".")
	for _, label := range labels {
		if len(label) == 0 || len(label) > 63 || label[0] == '-' || label[len(label)-1] == '-' {
			return false, errors.New("host_refused")
		}
		for _, c := range label {
			if !(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-') {
				return false, errors.New("host_refused")
			}
		}
	}
	suffix := labels[len(labels)-1]
	if suffix == "i2p" {
		return false, errors.New("i2p_unavailable")
	}
	if suffix == "onion" {
		if len(labels) < 2 {
			return false, errors.New("onion_refused")
		}
		identity := labels[len(labels)-2]
		if len(identity) != 56 {
			return false, errors.New("onion_refused")
		}
		decoded, err := base32.StdEncoding.WithPadding(base32.NoPadding).DecodeString(strings.ToUpper(identity))
		if err != nil || len(decoded) != 35 || decoded[34] != 3 {
			return false, errors.New("onion_refused")
		}
		input := append([]byte(".onion checksum"), decoded[:32]...)
		input = append(input, decoded[34])
		sum := sha3.Sum256(input)
		if !bytes.Equal(decoded[32:34], sum[:2]) {
			return false, errors.New("onion_refused")
		}
		return true, nil
	}
	numeric := true
	for _, r := range suffix {
		if r < '0' || r > '9' {
			numeric = false
		}
	}
	hex := strings.HasPrefix(suffix, "0x")
	if hex {
		for _, r := range suffix[2:] {
			if !(r >= '0' && r <= '9' || r >= 'a' && r <= 'f') {
				hex = false
			}
		}
	}
	if numeric || hex {
		ip := net.ParseIP(host)
		if ip == nil || ip.To4() == nil || ip.String() != host {
			return false, errors.New("host_refused")
		}
	}
	return false, nil
}
func mailboxEndpoint(entered string) (string, endpoint, error) {
	if !textOK(entered, 2048) {
		return "", endpoint{}, errors.New("mailbox_refused")
	}
	u, err := url.Parse(entered)
	if err != nil || u.Scheme != "wss" || u.Opaque != "" || u.Host == "" || u.User != nil || u.RawQuery != "" || u.ForceQuery || u.Fragment != "" || strings.ContainsAny(entered, "?#") {
		return "", endpoint{}, errors.New("mailbox_refused")
	}
	host := u.Hostname()
	onion, err := hostOK(host)
	if err != nil {
		return "", endpoint{}, err
	}
	portText := u.Port()
	if portText == "" {
		portText = "443"
	}
	port64, err := strconv.ParseInt(portText, 10, 32)
	if err != nil || port64 < 1 || port64 > 65535 || strconv.FormatInt(port64, 10) != portText {
		return "", endpoint{}, errors.New("mailbox_port_refused")
	}
	ep := endpoint{host: host, port: int32(port64), onion: onion}
	// Detect ambiguous authority, empty port, escaped host and unbracketed IPv6.
	expectedHost := ep.address()
	if u.Port() == "" {
		expectedHost = host
		if strings.Contains(host, ":") {
			expectedHost = "[" + host + "]"
		}
	}
	if u.Host != expectedHost {
		return "", endpoint{}, errors.New("mailbox_authority_refused")
	}
	path := u.EscapedPath()
	if path == "" {
		path = "/v1"
	}
	if !strings.HasPrefix(path, "/") || !textOK(u.Path, 2048) && u.Path != "" {
		return "", endpoint{}, errors.New("mailbox_path_refused")
	}
	// URI decoding must not make percent-escaped controls/spaces admissible.
	for i := 0; i < len(path); i++ {
		if path[i] == '%' {
			if i+2 >= len(path) {
				return "", endpoint{}, errors.New("mailbox_path_refused")
			}
			n, e := strconv.ParseUint(path[i+1:i+3], 16, 8)
			if e != nil || n <= 32 || n == 127 {
				return "", endpoint{}, errors.New("mailbox_path_refused")
			}
			i += 2
		}
	}
	canonical := "wss://" + ep.address() + path
	if len(canonical) > 2048 {
		return "", endpoint{}, errors.New("mailbox_refused")
	}
	return canonical, ep, nil
}
