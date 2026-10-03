# pURL Viewer Lab

An opt-in, separate test application for [P-018](../docs/plan/tickets/P-018-viewer-lab.md).
It compares three inspection mechanisms; it does not replace the production viewer.
Read the [measurements and limitations](../docs/verification/P-018-viewer-lab.md).

Using JDK 25, build `./gradlew -PpurlViewerLab=true :viewerLab:assembleDebug`.
The APK is `viewerLab/build/outputs/apk/debug/viewerLab-debug.apk`. Install it on an
existing test device with `adb install -r <apk-path>` and open **pURL Viewer Lab**.
This command does not start an emulator. For this workstation's automated device
checks, use `scripts/test-local.sh --check`, then `--viewer-lab`, with the documented
GPU setup in [local testing](../docs/process/local-testing.md). The runner owns and
stops its emulator. Never distribute these experimental APKs.

1. Choose page JavaScript and synthetic SOCKS, then an engine.
2. The built-in page offers an actual form POST, GET, redirect, and parallel fetches.
3. Enable Pause, perform a page action, select a pending row, then STEP or DROP.
   Responses have their own checkpoint. Dropping a response cannot undo its request.
4. RUN releases outstanding holds and disables future pauses. Home, Back and Reload
   use the selected backend. Android Back exits to the engine chooser.
5. Disconnect deliberately removes inspection so its actual consequences can be
   observed. Exit and reopen the Activity to restore the controller.

The proxy maps only `lab.invalid` at the fixture's assigned port to the local server;
no real site is forwarded. Direct mode uses `127.0.0.1`. The separate localhost
bypass probe is automated. No arbitrary URL field, real accounts, Tor service,
production cookie restrictions or archive support are included. Page script settings
are local to each prototype. The release lab is intentionally non-debuggable but
locally debug-key signed for testing; CDP explicitly enables WebView debugging.

All UI/receipt data is synthetic. English diagnostic strings, bounded adapter body
buffering and per-request cancellation on adapter disconnect are intentional lab
simplifications. A passing comparison suite can include **negative findings**
asserted as reproducible observations; it does not mean every engine preserves all
features or satisfies the product privacy contract.
