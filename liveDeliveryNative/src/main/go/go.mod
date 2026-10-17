module purl.local/live-delivery

go 1.26.0

require (
	github.com/klauspost/compress v1.17.11
	github.com/psanford/wormhole-william v0.0.0
	golang.org/x/crypto v0.57.0
	golang.org/x/mobile v0.0.0-20260908204917-8b95e45f8d3e
	golang.org/x/mod v0.41.0
	golang.org/x/sync v0.23.0
	golang.org/x/sys v0.48.0
	golang.org/x/tools v0.50.0
	nhooyr.io/websocket v1.8.17
	salsa.debian.org/vasudev/gospake2 v0.0.0-20210510093858-d91629950ad1
)

replace github.com/psanford/wormhole-william => ./core
