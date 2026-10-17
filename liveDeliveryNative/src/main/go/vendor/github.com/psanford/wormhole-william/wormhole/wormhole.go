// Package wormhole provides a magic wormhole client implementation.
package wormhole

import (
	"context"
	"crypto/sha256"
	"crypto/tls"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"reflect"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"github.com/psanford/wormhole-william/internal/crypto"
	"github.com/psanford/wormhole-william/rendezvous"
	"golang.org/x/crypto/hkdf"
	"golang.org/x/crypto/nacl/secretbox"
	"salsa.debian.org/vasudev/gospake2"
)

// A Client is wormhole client. Its zero value is a usable client.
type Client struct {
	// relayOnly is copied at entry to each bounded diagnostic session.
	relayOnly         *relayOnlyPolicy
	sessionRelease    func()
	sessionHTTPClient *http.Client
	session           *purlSessionOwner
	// AppID is the identity string of the client sent to the rendezvous
	// server. Two clients can only communicate if they have the same
	// AppID. The AppID should be a domain name + path to make it
	// globally unique. If empty, WormholeCLIAppID will be used.
	AppID string
	// RendezvousURL is the url of the Rendezvous server. If empty,
	// DefaultRendezvousURL will be used.
	RendezvousURL string

	// TransitRelayAddress is the host:port address to offer
	// to use for file transfers where direct connections are unavailable.
	// If empty, DefaultTransitRelayAddress will be used.
	TransitRelayAddress string

	// PassPhraseComponentLength is the number of words to use
	// when generating a passprase. Any value less than 2 will
	// default to 2.
	PassPhraseComponentLength int

	// VerifierOk specifies an optional hook to be called before
	// transmitting/receiving the encrypted payload.
	//
	// If VerifierOk is non-nil it will be called after the PAKE
	// hand-shake has succeeded passing in the verifier code. Callers
	// can then prompt the user to confirm the code matches via an out
	// of band mechanism before proceeding with the file transmission.
	// If VerifierOk returns false the transmission will be aborted.
	VerifierOk func(verifier string) bool
}

// NewPURLRelayOnlyClient creates the diagnostic single-file client. No default
// endpoints, environment proxies, redirects or peer-selected dial targets apply.
// The dialer owns route admission and must obey ctx cancellation.
func NewPURLRelayOnlyClient(mailboxURL, relayAddress string, dial func(context.Context, string, string) (net.Conn, error), tlsConfig *tls.Config) (*Client, error) {
	u, err := url.Parse(mailboxURL)
	if err != nil || u == nil || (u.Scheme != "ws" && u.Scheme != "wss") || u.Hostname() == "" || u.User != nil || u.Fragment != "" || dial == nil {
		return nil, errors.New("invalid explicit mailbox route")
	}
	host, port, err := net.SplitHostPort(relayAddress)
	if err != nil || host == "" {
		return nil, errors.New("invalid explicit relay route")
	}
	n, err := strconv.Atoi(port)
	if err != nil || n < 1 || n > 65535 {
		return nil, errors.New("invalid relay port")
	}
	mailboxPort := u.Port()
	if mailboxPort == "" {
		if u.Scheme == "wss" {
			mailboxPort = "443"
		} else {
			mailboxPort = "80"
		}
	}
	mailboxAddress := net.JoinHostPort(u.Hostname(), mailboxPort)
	policy := &relayOnlyPolicy{mailboxURL: mailboxURL, relayAddress: relayAddress, dial: dial}
	var config *tls.Config
	if tlsConfig != nil {
		config = tlsConfig.Clone()
	}
	policy.mailboxAddress = mailboxAddress
	policy.httpTransport = &http.Transport{Proxy: nil, TLSClientConfig: config, DisableKeepAlives: true, ForceAttemptHTTP2: false}

	return &Client{relayOnly: policy}, nil
}

// AttachPURLWorkingOwner binds one original cumulative byte owner BEFORE a session.
// It does not start transport or grant product/workspace admission.
func (c *Client) AttachPURLWorkingOwner(owner rendezvous.PURLWorkingAllowance) error {
	if c == nil || c.relayOnly == nil || owner == nil || c.relayOnly.active.Load() || c.relayOnly.working != nil {
		return errors.New("working owner refused")
	}
	c.relayOnly.httpTransport.MaxResponseHeaderBytes = 4096
	c.relayOnly.httpTransport.ReadBufferSize = 4096
	c.relayOnly.httpTransport.WriteBufferSize = 4096
	c.relayOnly.httpTransport.TLSHandshakeTimeout = 60 * time.Second
	c.relayOnly.httpTransport.ResponseHeaderTimeout = 60 * time.Second
	c.relayOnly.httpTransport.DisableCompression = true
	c.relayOnly.working = owner
	return nil
}

type relayOnlyPolicy struct {
	active         atomic.Bool
	mailboxURL     string
	relayAddress   string
	dial           func(context.Context, string, string) (net.Conn, error)
	mailboxAddress string
	httpTransport  *http.Transport
	working        rendezvous.PURLWorkingAllowance
}

// One private lifetime covers both transports and existing protocol actors.
// Registration and sealing share the mutex; retirement is not a caller result.
type purlSessionOwner struct {
	ctx        context.Context
	cancel     context.CancelFunc
	policy     *relayOnlyPolicy
	mu         sync.Mutex
	workers    int
	sealed     bool
	retired    chan struct{}
	parentStop func() bool
	parentEnd  func()
	recordBuf  *purlRecordWorkspace
}

func (o *purlSessionOwner) retireLocked() {
	if o.sealed && o.workers == 0 {
		select {
		case <-o.retired:
		default:
			o.policy.active.Store(false)
			close(o.retired)
		}
	}
}
func (o *purlSessionOwner) endLease() func() {
	var once sync.Once
	return func() { once.Do(func() { o.mu.Lock(); o.workers--; o.retireLocked(); o.mu.Unlock() }) }
}

// BeginPURL also implements the typed optional rendezvous lifecycle seam.
func (o *purlSessionOwner) BeginPURL() (func(), error) {
	o.mu.Lock()
	defer o.mu.Unlock()
	if o.sealed || o.ctx.Err() != nil {
		return nil, errors.New("diagnostic session retired")
	}
	o.workers++
	return o.endLease(), nil
}
func (o *purlSessionOwner) stop() {
	o.mu.Lock()
	o.sealed = true
	stopParent := o.parentStop
	endParent := o.parentEnd
	o.mu.Unlock()
	o.cancel()
	if stopParent != nil && stopParent() {
		endParent()
	}
	o.mu.Lock()
	o.retireLocked()
	o.mu.Unlock()
}
func (o *purlSessionOwner) await() error {
	timer := time.NewTimer(2 * time.Second)
	defer timer.Stop()
	select {
	case <-o.retired:
		return nil
	case <-timer.C:
		return errors.New("diagnostic session retirement timed out; admission retained")
	}
}
func (o *purlSessionOwner) ownConn(conn net.Conn) (net.Conn, error) {
	o.mu.Lock()
	if o.sealed || o.ctx.Err() != nil {
		o.mu.Unlock()
		conn.Close()
		return nil, errors.New("late connection refused")
	}
	// Count the admitted connection and its cancellation callback independently.
	o.workers += 2
	connectionEnd, callbackEnd := o.endLease(), o.endLease()
	owned := &purlSessionConn{Conn: conn, end: connectionEnd, callbackEnd: callbackEnd}
	owned.stop = context.AfterFunc(o.ctx, func() { defer callbackEnd(); owned.closeRaw() })
	o.mu.Unlock()
	return owned, nil
}
func (o *purlSessionOwner) dialAddress(network, address string) (net.Conn, error) {
	end, err := o.BeginPURL()
	if err != nil {
		return nil, err
	}
	defer end()
	conn, err := o.policy.dial(o.ctx, network, address)
	if cancelErr := o.ctx.Err(); cancelErr != nil {
		if conn != nil {
			conn.Close()
		}
		return nil, cancelErr
	}
	if err != nil {
		if conn != nil {
			conn.Close()
		}
		return nil, err
	}
	if conn == nil {
		return nil, errors.New("dial returned no connection")
	}
	return o.ownConn(conn)
}
func (o *purlSessionOwner) dialMailbox(_ context.Context, network, address string) (net.Conn, error) {
	if network != "tcp" || address != o.policy.mailboxAddress {
		return nil, errors.New("unapproved mailbox destination")
	}
	return o.dialAddress(network, address)
}
func (c *Client) beginSessionWork() (func(), error) {
	if c.session == nil {
		return func() {}, nil
	}
	return c.session.BeginPURL()
}
func (c *Client) enterPURL(ctx context.Context) (*Client, error) {
	if c.relayOnly == nil {
		return c, nil
	}
	if err := ctx.Err(); err != nil {
		return nil, err
	}
	if !c.relayOnly.active.CompareAndSwap(false, true) {
		return nil, errors.New("diagnostic transfer already owned")
	}
	snapshot := *c
	sessionCtx, cancel := context.WithCancel(ctx)
	owner := &purlSessionOwner{ctx: sessionCtx, cancel: cancel, policy: c.relayOnly, retired: make(chan struct{})}
	// Parent cancellation is itself a registered callback. Setup is protected so
	// an already-racing cancellation cannot observe an uninitialized stop handle.
	owner.mu.Lock()
	owner.workers++
	owner.parentEnd = owner.endLease()
	owner.parentStop = context.AfterFunc(ctx, func() { defer owner.parentEnd(); owner.stop() })
	owner.mu.Unlock()
	snapshot.session = owner
	transport := c.relayOnly.httpTransport.Clone()
	transport.DialContext = owner.dialMailbox
	var httpWire http.RoundTripper = transport
	if c.relayOnly.working != nil {
		httpWire = &purlUpgradeTransport{transport: transport}
	}
	snapshot.sessionHTTPClient = &http.Client{Transport: httpWire, CheckRedirect: func(*http.Request, []*http.Request) error { return errors.New("mailbox redirect refused") }}
	snapshot.sessionRelease = func() { owner.stop(); transport.CloseIdleConnections(); owner.await() }
	return &snapshot, nil
}

func (c *Client) rendezvousClient(side, appID string) *rendezvous.Client {
	if c.relayOnly != nil {
		return rendezvous.NewClient(c.url(), side, appID, rendezvous.WithPURLHTTPClient(c.sessionHTTPClient), rendezvous.WithPURLLifecycle(c.session), rendezvous.WithPURLWorkingAllowance(c.relayOnly.working))
	}
	return rendezvous.NewClient(c.url(), side, appID)
}

var (
	// WormholeCLIAppID is the AppID used by the python magic wormhole
	// client. In order to interoperate with that client you must use
	// the same AppID.
	WormholeCLIAppID = "lothar.com/wormhole/text-or-file-xfer"

	// DefaultRendezvousURL is the default Rendezvous server to use.
	DefaultRendezvousURL = "ws://relay.magic-wormhole.io:4000/v1"

	// DefaultTransitRelayAddress is the default transit server to ues.
	DefaultTransitRelayAddress = "transit.magic-wormhole.io:4001"
)

func (c *Client) url() string {
	if c.relayOnly != nil {
		return c.relayOnly.mailboxURL
	}
	if c.RendezvousURL != "" {
		return c.RendezvousURL
	}
	return DefaultRendezvousURL
}

func (c *Client) appID() string {
	if c.AppID != "" {
		return c.AppID
	}
	return WormholeCLIAppID
}

func (c *Client) wordCount() int {
	if c.PassPhraseComponentLength > 1 {
		return c.PassPhraseComponentLength
	} else {
		return 2
	}
}

func (c *Client) relayAddr() string {
	if c.relayOnly != nil {
		return c.relayOnly.relayAddress
	}
	if c.TransitRelayAddress != "" {
		return c.TransitRelayAddress
	}
	return DefaultTransitRelayAddress
}

func (c *Client) validateRelayAddr() error {
	if c.relayAddr() == "" {
		return nil
	}
	_, _, err := net.SplitHostPort(c.relayAddr())
	return err
}

// SendResult has information about whether or not a Send command was successful.
type SendResult struct {
	OK    bool
	Error error
}

var errDecryptFailed = errors.New("decrypt message failed")

func openAndUnmarshal(v interface{}, mb rendezvous.MailboxEvent, sharedKey []byte, budgets ...rendezvous.PURLWorkingAllowance) error {
	if len(budgets) > 0 && budgets[0] != nil {
		if err := budgets[0].DebitPURL(8*int64(len(mb.Body)) + 1024 + 8*int64(len(sharedKey)+len(mb.Side)+len(mb.Phase))); err != nil {
			return err
		}
	}
	if len(mb.Body) < 2*(crypto.NonceSize+secretbox.Overhead) || len(mb.Body) > 64<<10 {
		return errors.New("mailbox ciphertext length outside diagnostic bounds")
	}
	keySlice := derivePhaseKey(string(sharedKey), mb.Side, mb.Phase)
	nonceAndSealedMsg, err := hex.DecodeString(mb.Body)
	if err != nil {
		return err
	}

	nonce, sealedMsg := splitNonce(nonceAndSealedMsg)

	var openKey [32]byte
	copy(openKey[:], keySlice)

	out, ok := secretbox.Open(nil, sealedMsg, &nonce, &openKey)
	if !ok {
		return errDecryptFailed
	}

	if strict, ok := v.(purlStrictOfferTarget); ok {
		if err := purlValidateReceiveOffer(out); err != nil {
			return err
		}
		v = strict.target
	}
	return json.Unmarshal(out, v)
}

func sendEncryptedMessage(ctx context.Context, rc *rendezvous.Client, msg, sharedKey []byte, sideID, phase string) error {
	if err := rc.DebitPURL(8*int64(len(msg)) + 1024 + 8*int64(len(sharedKey)+len(sideID)+len(phase))); err != nil {
		return err
	}
	var sealKey [32]byte
	nonce := crypto.RandNonce()

	msgKey := derivePhaseKey(string(sharedKey), sideID, phase)
	copy(sealKey[:], msgKey)

	sealedMsg := secretbox.Seal(nil, msg, &nonce, &sealKey)
	nonceAndSealedMsg := append(nonce[:], sealedMsg...)
	hexNonceAndSealedMsg := hex.EncodeToString(nonceAndSealedMsg)

	return rc.AddMessage(ctx, phase, hexNonceAndSealedMsg)
}

func jsonHexMarshal(msg interface{}) string {
	jsonMsg, err := json.Marshal(msg)
	if err != nil {
		panic(err)
	}

	return hex.EncodeToString(jsonMsg)
}

func jsonHexUnmarshal(hexStr string, msg interface{}) error {
	b, err := hex.DecodeString(hexStr)
	if err != nil {
		return err
	}

	return json.Unmarshal(b, msg)
}

const secreboxKeySize = 32

func derivePhaseKey(key, side, phase string) []byte {
	sideSha := sha256.Sum256([]byte(side))
	phaseSha := sha256.Sum256([]byte(phase))
	purpose := "wormhole:phase:" + string(sideSha[:]) + string(phaseSha[:])

	r := hkdf.New(sha256.New, []byte(key), nil, []byte(purpose))
	out := make([]byte, secreboxKeySize)

	_, err := io.ReadFull(r, out)
	if err != nil {
		panic(err)
	}
	return out
}

func deriveTransitKey(key []byte, appID string) []byte {
	purpose := appID + "/transit-key"

	r := hkdf.New(sha256.New, key, nil, []byte(purpose))
	out := make([]byte, secreboxKeySize)

	_, err := io.ReadFull(r, out)
	if err != nil {
		panic(err)
	}
	return out
}

func deriveVerifier(key []byte) []byte {
	purpose := "wormhole:verifier"

	r := hkdf.New(sha256.New, key, nil, []byte(purpose))
	out := make([]byte, secreboxKeySize)

	_, err := io.ReadFull(r, out)
	if err != nil {
		panic(err)
	}
	return out
}

type pakeMsg struct {
	Body string `json:"pake_v1"`
}

type offerMsg struct {
	Message   *string         `json:"message,omitempty"`
	Directory *offerDirectory `json:"directory,omitempty"`
	File      *offerFile      `json:"file,omitempty"`
}

func (m *offerMsg) Type() collectType {
	return collectOffer
}

type offerDirectory struct {
	Dirname  string `json:"dirname"`
	Mode     string `json:"mode"`
	NumBytes int64  `json:"numbytes"`
	NumFiles int64  `json:"numfiles"`
	ZipSize  int64  `json:"zipsize"`
}

type offerFile struct {
	FileName string `json:"filename"`
	FileSize int64  `json:"filesize"`
}

type genericMessage struct {
	Offer       *offerMsg       `json:"offer,omitempty"`
	Answer      *answerMsg      `json:"answer,omitempty"`
	Transit     *transitMsg     `json:"transit,omitempty"`
	AppVersions *appVersionsMsg `json:"app_versions,omitempty"`
	Error       *string         `json:"error,omitempty"`
}

type appVersionsMsg struct {
}

type answerMsg struct {
	MessageAck string `json:"message_ack,omitempty"`
	FileAck    string `json:"file_ack,omitempty"`
}

func (m *answerMsg) Type() collectType {
	return collectAnswer
}

type collectable interface {
	Type() collectType
}

func splitNonce(sealedMsg []byte) (nonce [24]byte, msg []byte) {
	if len(sealedMsg) < 24 {
		return nonce, nil
	}
	copy(nonce[:], sealedMsg[:24])
	return nonce, sealedMsg[24:]
}

type transitAbility struct {
	Type string `json:"type"`
}

type transitHintsV1 struct {
	Hostname string               `json:"hostname"`
	Port     int                  `json:"port"`
	Priority float64              `json:"priority"`
	Type     string               `json:"type"`
	Hints    []transitHintsV1Hint `json:"hints"`
}

type transitHintsV1Hint struct {
	Hostname string  `json:"hostname"`
	Port     int     `json:"port"`
	Priority float64 `json:"priority"`
	Type     string  `json:"type"`
}

type transitMsg struct {
	AbilitiesV1 []transitAbility `json:"abilities-v1"`
	HintsV1     []transitHintsV1 `json:"hints-v1"`
}

func (m *transitMsg) Type() collectType {
	return collectTransit
}

type msgCollector struct {
	strictReceiveOffer bool
	working            rendezvous.PURLWorkingAllowance
	sharedKey          []byte
	collectOffer       bool
	collectTransit     bool
	collectAnswer      bool

	subscribe chan *collectSubscription

	closeMu sync.Mutex
	closed  bool
	done    chan error
}

func newMsgCollector(sharedKey []byte, budgets ...rendezvous.PURLWorkingAllowance) *msgCollector {
	var owner rendezvous.PURLWorkingAllowance
	if len(budgets) > 0 {
		owner = budgets[0]
	}
	return &msgCollector{working: owner,
		sharedKey: sharedKey,
		subscribe: make(chan *collectSubscription),
		done:      make(chan error, 1),
	}
}

func (c *msgCollector) close() {
	c.closeMu.Lock()
	defer c.closeMu.Unlock()
	if !c.closed {
		c.closed = true
		close(c.done)
	}
}

func (c *msgCollector) closeWithErr(err error) {
	c.closeMu.Lock()
	defer c.closeMu.Unlock()
	if !c.closed {
		c.closed = true
		c.done <- err
		close(c.done)
	}
}

func (c *msgCollector) waitFor(msg collectable) error {
	msgValue := reflect.ValueOf(msg)
	if msgValue.Kind() != reflect.Ptr {
		return errors.New("you must pass waitFor a pointer to a struct")
	}

	sub := collectSubscription{
		collectMsg: msg,
		result:     make(chan collectResult, 1),
	}

	select {
	case err := <-c.done:
		if err != nil {
			return err
		}
		return errors.New("msgCollector closed")
	case c.subscribe <- &sub:
	}

	var result collectResult
	select {
	case result = <-sub.result:
	case err := <-c.done:
		if err != nil {
			return err
		}
		return errors.New("msgCollector closed")
	}
	if result.err != nil {
		return result.err
	}

	dst := msgValue.Elem()
	src := reflect.ValueOf(result.result).Elem()

	dst.Set(src)

	return nil
}

type collectResult struct {
	err    error
	result collectable
}

type collectSubscription struct {
	collectMsg collectable
	result     chan collectResult
}

func (c *msgCollector) collect(ch <-chan rendezvous.MailboxEvent) {
	pendingMsgs := make(map[collectType]collectable)
	seen := make(map[collectType]bool)
	nextPhase := 0
	waiters := make(map[collectType]*collectSubscription)

	errorResult := func(e error) {
		c.closeWithErr(e)

		for t, waiter := range waiters {
			waiter.result <- collectResult{
				err: e,
			}

			delete(waiters, t)
		}
	}

	for {
		select {
		case <-c.done:
			return
		case sub := <-c.subscribe:
			collectType := sub.collectMsg.Type()

			if m := pendingMsgs[collectType]; m != nil {
				sub.result <- collectResult{
					result: m,
				}
				delete(pendingMsgs, collectType)
			} else {
				if waiters[collectType] != nil {
					sub.result <- collectResult{
						err: errors.New("there is already a pending collect request for this type"),
					}
				} else {
					waiters[collectType] = sub
				}
			}
		case gotMsg, ok := <-ch:
			if !ok {
				c.close()
				return
			}
			if gotMsg.Error != nil {
				errorResult(gotMsg.Error)
				return
			}

			phase, err := strconv.Atoi(gotMsg.Phase)
			if err != nil || phase != nextPhase {
				errorResult(fmt.Errorf("got unexpected phase: %s", gotMsg.Phase))
				return
			}

			nextPhase++
			var msg genericMessage
			var target interface{} = &msg
			if c.strictReceiveOffer {
				target = purlStrictOfferTarget{&msg}
			}
			err = openAndUnmarshal(target, gotMsg, c.sharedKey, c.working)
			if err != nil {
				errorResult(err)
				return
			}

			count := 0
			if msg.Offer != nil {
				count++
			}
			if msg.Transit != nil {
				count++
			}
			if msg.Answer != nil {
				count++
			}
			if msg.Error != nil {
				count++
			}
			if msg.AppVersions != nil {
				count++
			}
			if count != 1 {
				errorResult(errors.New("ambiguous application message"))
				return
			}
			var resultMsg collectable
			var t collectType
			if msg.Offer != nil {
				t = collectOffer
				resultMsg = msg.Offer
			} else if msg.Transit != nil {
				t = collectTransit
				resultMsg = msg.Transit
			} else if msg.Answer != nil {
				t = collectAnswer
				resultMsg = msg.Answer
			} else if msg.Error != nil {
				errorResult(fmt.Errorf("TransferError: %s", *msg.Error))
				return
			} else {
				continue
			}

			if seen[t] {
				errorResult(errors.New("duplicate application message"))
				return
			}
			seen[t] = true
			if sub := waiters[t]; sub != nil {
				sub.result <- collectResult{
					result: resultMsg,
				}
				delete(waiters, t)
			} else {
				if pendingMsgs[t] != nil {
					errorResult(fmt.Errorf("got multiple messages of type %s", t))
					return
				}
				pendingMsgs[t] = resultMsg
			}
		}
	}
}

type clientProtocol struct {
	strictReceiveOffer bool
	sharedKey          []byte
	phaseCounter       int
	ch                 <-chan rendezvous.MailboxEvent
	rc                 *rendezvous.Client
	spake              *gospake2.SPAKE2
	sideID             string
	appID              string
	session            *purlSessionOwner
}

func newClientProtocol(ctx context.Context, rc *rendezvous.Client, sideID, appID string, owners ...*purlSessionOwner) *clientProtocol {
	recvChan := rc.MsgChan(ctx)
	var owner *purlSessionOwner
	if len(owners) > 0 {
		owner = owners[0]
	}
	return &clientProtocol{
		strictReceiveOffer: ctx.Value(purlReceiveOfferKey{}) == true,
		session:            owner,
		ch:                 recvChan,
		rc:                 rc,
		sideID:             sideID,
		appID:              appID,
	}
}

func (cc *clientProtocol) WritePake(ctx context.Context, code string) error {
	if err := cc.rc.DebitPURL(4096 + 8*int64(len(code)+len(cc.appID))); err != nil {
		return err
	}
	pw := gospake2.NewPassword(code)
	spake := gospake2.SPAKE2Symmetric(pw, gospake2.NewIdentityS(cc.appID))
	cc.spake = &spake
	pakeMsgBody := cc.spake.Start()

	pm := pakeMsg{
		Body: hex.EncodeToString(pakeMsgBody),
	}

	return cc.rc.AddMessage(ctx, "pake", jsonHexMarshal(pm))
}

func (cc *clientProtocol) ReadPake(ctx context.Context) error {
	var pake pakeMsg
	err := cc.readPlaintext(ctx, "pake", &pake)
	if err != nil {
		return err
	}

	if err := cc.rc.DebitPURL(2048 + int64(len(pake.Body))); err != nil {
		return err
	}
	otherSidesMsg, err := hex.DecodeString(pake.Body)
	if err != nil {
		return err
	}

	sharedKey, err := cc.spake.Finish(otherSidesMsg)
	if err != nil {
		return err
	}

	cc.sharedKey = sharedKey

	return nil
}

func (cc *clientProtocol) Verifier() ([]byte, error) {
	if cc.sharedKey == nil {
		return nil, errors.New("shared key not established yet")
	}

	return deriveVerifier(cc.sharedKey), nil
}

func (cc *clientProtocol) WriteVersion(ctx context.Context) error {
	phase := "version"
	verInfo := genericMessage{
		AppVersions: &appVersionsMsg{},
	}

	if err := cc.debitEnvelope(&verInfo); err != nil {
		return err
	}
	jsonOut, err := json.Marshal(verInfo)
	if err != nil {
		return err
	}

	err = sendEncryptedMessage(ctx, cc.rc, jsonOut, cc.sharedKey, cc.sideID, phase)
	return err
}

func (cc *clientProtocol) ReadVersion() (*appVersionsMsg, error) {
	var v appVersionsMsg
	err := cc.openAndUnmarshal("version", &v)
	if err != nil {
		return nil, err
	}
	return &v, nil
}

func (cc *clientProtocol) WriteAppData(ctx context.Context, v *genericMessage) error {
	nextPhase := cc.phaseCounter
	cc.phaseCounter++

	if err := cc.debitEnvelope(v); err != nil {
		return err
	}
	jsonOut, err := json.Marshal(v)
	if err != nil {
		return err
	}

	phase := strconv.Itoa(nextPhase)

	return sendEncryptedMessage(ctx, cc.rc, jsonOut, cc.sharedKey, cc.sideID, phase)
}

func (cc *clientProtocol) openAndUnmarshal(phase string, v interface{}) error {
	gotMsg := <-cc.ch
	if gotMsg.Error != nil {
		return gotMsg.Error
	}

	if gotMsg.Phase != phase {
		return fmt.Errorf("got unexpected phase while waiting for %s: %s", phase, gotMsg.Phase)
	}

	return openAndUnmarshal(v, gotMsg, cc.sharedKey, cc.rc)
}

func (cc *clientProtocol) readPlaintext(ctx context.Context, phase string, v interface{}) error {
	var gotMsg rendezvous.MailboxEvent
	select {
	case gotMsg = <-cc.ch:
	case <-ctx.Done():
		return ctx.Err()
	}
	if gotMsg.Error != nil {
		return gotMsg.Error
	}

	if gotMsg.Phase != phase {
		return fmt.Errorf("got unexpected phase while waiting for %s: %s", phase, gotMsg.Phase)
	}

	if err := cc.rc.DebitPURL(8*int64(len(gotMsg.Body)) + 128); err != nil {
		return err
	}
	err := jsonHexUnmarshal(gotMsg.Body, &v)
	if err != nil {
		return err
	}

	return nil
}

type collectType int

const (
	collectOffer collectType = iota + 1
	collectTransit
	collectAnswer
)

func (ct collectType) String() string {
	switch ct {
	case collectOffer:
		return "Offer"
	case collectTransit:
		return "Transit"
	case collectAnswer:
		return "Answer"
	default:
		return fmt.Sprintf("collectTypeUnkown<%d>", ct)
	}
}

func (cc *clientProtocol) Collect(msgTypes ...collectType) (*msgCollector, error) {
	collector := newMsgCollector(cc.sharedKey, cc.rc)
	collector.strictReceiveOffer = cc.strictReceiveOffer

	for _, mt := range msgTypes {
		switch mt {
		case collectOffer:
			collector.collectOffer = true
		case collectTransit:
			collector.collectTransit = true
		case collectAnswer:
			collector.collectAnswer = true
		default:
			return nil, fmt.Errorf("unknown collect msg type %d", msgTypes)
		}
	}

	actorEnd := func() {}
	if cc.session != nil {
		var err error
		actorEnd, err = cc.session.BeginPURL()
		if err != nil {
			return nil, err
		}
	}
	go func() { defer actorEnd(); collector.collect(cc.ch) }()
	return collector, nil
}

func nameplateFromCode(code string) (string, error) {
	nameplate := strings.SplitN(code, "-", 2)[0]

	_, err := strconv.Atoi(nameplate)
	if err != nil {
		return "", errors.New("non-numeric nameplate")
	}

	return nameplate, nil
}
