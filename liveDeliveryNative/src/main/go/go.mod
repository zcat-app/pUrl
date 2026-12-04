module purl.local/live-delivery

go 1.26.0

require (
	github.com/klauspost/compress v1.20.5
	github.com/psanford/wormhole-william v0.0.0
	golang.org/x/crypto v0.59.0
	golang.org/x/mobile v0.0.0-20261117202452-47699113848a
	golang.org/x/mod v0.43.0
	golang.org/x/sync v0.25.0
	golang.org/x/sys v0.50.0
	golang.org/x/tools v0.53.0
	nhooyr.io/websocket v1.8.17
	salsa.debian.org/vasudev/gospake2 v0.0.0-20210510093858-d91629950ad1
)

replace github.com/psanford/wormhole-william => ./core
