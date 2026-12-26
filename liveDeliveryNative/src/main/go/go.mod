module purl.local/live-delivery

go 1.26.0

require (
	github.com/klauspost/compress v1.21.0
	github.com/psanford/wormhole-william v0.0.0
	golang.org/x/crypto v0.62.0
	golang.org/x/mobile v0.0.0-20261210021432-8278c22f72ca
	golang.org/x/mod v0.44.0
	golang.org/x/sync v0.25.0
	golang.org/x/sys v0.51.0
	golang.org/x/tools v0.54.0
	nhooyr.io/websocket v1.8.17
	salsa.debian.org/vasudev/gospake2 v0.0.0-20210510093858-d91629950ad1
)

replace github.com/psanford/wormhole-william => ./core
