# Opt-in I2P functional fixtures

`cpp/guard_probe.c` is a host-built debug attach agent, outside all Android build
source sets. It is never a pURL library or APK input. It checks the original
running debuggable pURL process through Android's supported attach-agent command.
It does not start another application, alter settings, or touch router/naming data.

Compile it with the selected device ABI's NDK r29 clang, `-shared -fPIC -O2
-Wall -Wextra -Werror -Wno-deprecated-declarations
-Wl,-z,max-page-size=16384`. Then use:

```sh
python3 scripts/i2p-functional-guard.py --adb /absolute/path/to/adb \
  --serial ACTUAL_SERIAL --process main --agent /absolute/path/to/probe.so \
  --output /absolute/path/to/owned-main-evidence
# A separate invocation observes an already-running original I2P worker:
python3 scripts/i2p-functional-guard.py --adb /absolute/path/to/adb \
  --serial ACTUAL_SERIAL --process worker --agent /absolute/path/to/probe.so \
  --output /absolute/path/to/owned-worker-evidence
```

Require the main control first. Its process clone and native-thread clone must
both actually create and reap immediate-exit children; absent-path exec must
return ENOENT. The worker must retain its exact incarnation, allow an ordinary
native thread, and return EPERM for process clone and exec in both relevant
threads. Architecture-specific fork/vfork attempts are recorded where available.
`clone3` and `execveat` baseline attempts run in disposable native children:
Android can kill unknown syscalls with SIGSYS. They are not directly attempted
in the worker and are not claimed as unique evidence of pURL's filter.

The script pins the observed package/process/PID/start ticks/UID/nonce, writes
only a fixed temporary agent and finite receipt in pURL's code cache, and removes
those exact files afterward. A failed or missing receipt is a failed check.
Native children execute no Java/ART or application writer code. No timing or
throughput result is produced. Do not use this fixture to infer release-device
support or other ABI/page-size results.

The separate host `I2pOwnedTlsFixture` main in `src/test` uses synthetic I2P
destinations and ephemeral certificates under ignored owned scratch storage.
Its generated debug-only TLS profile is selected explicitly by
`PURL_I2P_TLS_PROFILE=/absolute/path/to/profile.init.gradle
scripts/test-local.sh --i2p-owned-tls`. This retains normal hostname/chain
verification with one explicitly trusted fixture CA; it is not public-CA proof.
The profile refuses release tasks. Restore a clean ordinary build and inspect
actual packaging for test CA/profile exclusion before ordinary/release use.
