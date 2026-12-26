# Strict owned JPEG validation

Pinned upstream stable-maintenance libjpeg-turbo 3.2.2 source, verified against the
GitHub release asset SHA-256 in source.json. The source archive is unmodified.
The ordinary offline Gradle task verifies/unpacks it into app/build; ndk-build
compiles only the scalar decompression closure. No upstream tools, SIMD, encoder,
TurboJPEG API/JNI, network fetch or extra process is installed.

The existing isolated raster worker treats every codec warning as refusal, reads
all scanlines and requires successful finish. Explicit destruction precedes platform
pixel conversion; it grants no scanner result or separate publication receipt.
The no-backing-store manager fails rather than creating a temporary file. The
32 MiB codec limit remains inside the original precharged raster workspace.

Keep LICENSE.md and README.ijg with redistributions. The companion licence archive includes
these notices in licenses/libjpeg-turbo.txt. This dependency does not select
a license for pURL itself. See P-048 and its workflow verification record.
