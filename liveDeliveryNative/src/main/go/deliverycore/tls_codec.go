// Root/peer framing and auth mapping derived unchanged from reviewed tlsprobe/codec.go.
package deliverycore

import (
	"crypto/tls"
	"crypto/x509"
	"encoding/binary"
	"errors"
)

const maxDER = 32768
const maxRoots = 512
const maxRootBytes = 16777216
const maxPeers = 16
const maxPeerBytes = 262144

// Internal JNI representation, never a network protocol: big-endian count,
// then count repetitions of big-endian length and one complete DER certificate.
func parseFrame(data []byte, countLimit, byteLimit int) ([]*x509.Certificate, error) {
	if len(data) < 4 || len(data) > byteLimit {
		return nil, errors.New("certificate_bounds")
	}
	count := uint64(binary.BigEndian.Uint32(data[:4]))
	if count == 0 || count > uint64(countLimit) {
		return nil, errors.New("certificate_count")
	}
	certs := make([]*x509.Certificate, 0, int(count))
	offset := 4
	for i := uint64(0); i < count; i++ {
		if len(data)-offset < 4 {
			return nil, errors.New("certificate_frame")
		}
		n := uint64(binary.BigEndian.Uint32(data[offset : offset+4]))
		offset += 4
		if n == 0 || n > maxDER || n > uint64(len(data)-offset) {
			return nil, errors.New("certificate_frame")
		}
		cert, err := x509.ParseCertificate(data[offset : offset+int(n)])
		if err != nil {
			return nil, errors.New("certificate_der")
		}
		certs = append(certs, cert)
		offset += int(n)
	}
	if offset != len(data) {
		return nil, errors.New("certificate_surplus")
	}
	return certs, nil
}

func rootPool(data []byte) (*x509.CertPool, error) {
	certs, err := parseFrame(data, maxRoots, maxRootBytes)
	if err != nil {
		return nil, err
	}
	pool := x509.NewCertPool()
	for _, cert := range certs {
		if !cert.IsCA {
			return nil, errors.New("root_not_ca")
		}
		pool.AddCert(cert)
	}
	return pool, nil
}

func peerFrame(certs []*x509.Certificate) ([]byte, error) {
	if len(certs) == 0 || len(certs) > maxPeers || certs[0] == nil || certs[0].IsCA {
		return nil, errors.New("peer_leaf")
	}
	size := 4
	for i, cert := range certs {
		if cert == nil || len(cert.Raw) == 0 || len(cert.Raw) > maxDER {
			return nil, errors.New("peer_bounds")
		}
		size += 4 + len(cert.Raw)
		if size > maxPeerBytes {
			return nil, errors.New("peer_bounds")
		}
		if i > 0 {
			if !cert.IsCA || certs[i-1].CheckSignatureFrom(cert) != nil {
				return nil, errors.New("peer_order")
			}
		}
	}
	out := make([]byte, size)
	binary.BigEndian.PutUint32(out[:4], uint32(len(certs)))
	offset := 4
	for _, cert := range certs {
		binary.BigEndian.PutUint32(out[offset:offset+4], uint32(len(cert.Raw)))
		offset += 4
		copy(out[offset:], cert.Raw)
		offset += len(cert.Raw)
	}
	return out, nil
}

func authType(version, cipher uint16) (string, error) {
	if version == tls.VersionTLS13 {
		switch cipher {
		case tls.TLS_AES_128_GCM_SHA256, tls.TLS_AES_256_GCM_SHA384, tls.TLS_CHACHA20_POLY1305_SHA256:
			return "GENERIC", nil
		}
	} else if version == tls.VersionTLS12 {
		switch cipher {
		case tls.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256, tls.TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384, tls.TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256, tls.TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA, tls.TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA, tls.TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA256:
			return "ECDHE_RSA", nil
		case tls.TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256, tls.TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384, tls.TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256, tls.TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA, tls.TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA, tls.TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA256:
			return "ECDHE_ECDSA", nil
		case tls.TLS_RSA_WITH_AES_128_GCM_SHA256, tls.TLS_RSA_WITH_AES_256_GCM_SHA384, tls.TLS_RSA_WITH_AES_128_CBC_SHA, tls.TLS_RSA_WITH_AES_256_CBC_SHA, tls.TLS_RSA_WITH_AES_128_CBC_SHA256:
			return "RSA", nil
		}
	}
	return "", errors.New("tls_mapping_refused")
}
