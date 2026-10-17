package wormhole

import (
	"encoding/binary"
	"errors"
	"io"
	"math"
	"math/big"
	"net"

	"github.com/psanford/wormhole-william/internal/crypto"
	"golang.org/x/crypto/nacl/secretbox"
)

// One original pURL owner retains these fixed arrays, including after cancellation
// or a result. Only its winning cryptor claims them; Close never clears them.
// This is bounded scratch, not physical heap retirement or common-quota release.
type purlRecordWorkspace struct {
	frame  [4 + purlMaxRecord]byte
	cipher [purlMaxPlaintext + secretbox.Overhead]byte
	plain  [purlMaxPlaintext]byte
}

func newPURLTransportCryptor(conn net.Conn, transitKey []byte, readPurpose, writePurpose string, owner *purlSessionOwner) (*transportCryptor, error) {
	if conn == nil || owner == nil {
		return nil, errors.New("private record owner required")
	}
	owner.mu.Lock()
	defer owner.mu.Unlock()
	if owner.policy == nil || owner.ctx == nil || owner.sealed || owner.ctx.Err() != nil || owner.recordBuf != nil {
		return nil, errors.New("private record owner unavailable")
	}
	cryptor := newTransportCryptor(conn, transitKey, readPurpose, writePurpose)
	owner.recordBuf = &purlRecordWorkspace{}
	cryptor.recordBuf = owner.recordBuf
	return cryptor, nil
}

// Returned plaintext is borrowed ONLY by the two closed private callsites:
// IncomingMessage keeps it until buf drains under its original consumer lease;
// the sender parses its sole ACK synchronously. A mutex around this call alone
// could not protect that borrow. Neither Close nor concurrent callbacks reuse it.
func (d *transportCryptor) readPURLRecord() ([]byte, error) {
	if d.err != nil {
		return nil, d.err
	}
	_, err := io.ReadFull(d.conn, d.prefixBuf[:4])
	if err != nil {
		d.err = err
		return nil, d.err
	}
	l := binary.BigEndian.Uint32(d.prefixBuf[:4])
	if l < crypto.NonceSize+secretbox.Overhead || l > purlMaxRecord {
		d.err = errors.New("record length outside diagnostic bounds")
		return nil, d.err
	}
	_, err = io.ReadFull(d.conn, d.prefixBuf[4:])
	if err != nil {
		d.err = err
		return nil, err
	}
	var nonce [24]byte
	copy(nonce[:], d.prefixBuf[4:])
	var bigNonce big.Int
	bigNonce.SetBytes(nonce[:])
	if bigNonce.Cmp(d.nextReadNonce) != 0 {
		d.err = errors.New("received out-of-order record")
		return nil, d.err
	}
	d.nextReadNonce.Add(d.nextReadNonce, big.NewInt(1))
	sealedMsg := d.recordBuf.cipher[: l-crypto.NonceSize : l-crypto.NonceSize]
	_, err = io.ReadFull(d.conn, sealedMsg)
	if err != nil {
		d.err = err
		return nil, d.err
	}
	// Pinned secretbox rejects ANY overlap, even exact in-place output.
	out, ok := secretbox.Open(d.recordBuf.plain[:0], sealedMsg, &nonce, &d.readKey)
	if !ok {
		d.err = errDecryptFailed
		return nil, d.err
	}
	return out[:len(out):len(out)], nil
}

// The sole admitted writer retains frame through the actual raw Write return.
// Input and frame are disjoint; a receiver ACK cannot overwrite read plaintext.
func (d *transportCryptor) writePURLRecord(msg []byte) error {
	if len(msg) > purlMaxPlaintext {
		return errors.New("plaintext exceeds diagnostic record bound")
	}
	var nonce [crypto.NonceSize]byte
	if d.nextWriteNonce == math.MaxUint64 {
		return errors.New("nonce exhaustion")
	}
	binary.BigEndian.PutUint64(nonce[crypto.NonceSize-8:], d.nextWriteNonce)
	d.nextWriteNonce++
	frame := d.recordBuf.frame[:4+crypto.NonceSize]
	copy(frame[4:], nonce[:])
	frame = secretbox.Seal(frame, msg, &nonce, &d.writeKey)
	binary.BigEndian.PutUint32(frame[:4], uint32(len(frame)-4))
	n, err := d.conn.Write(frame[:len(frame):len(frame)])
	if err == nil && n != len(frame) {
		err = io.ErrShortWrite
	}
	return err
}
