# P-057 validation and independent review

Date: 2026-11-02. Base: `afbb874f742e058b4c4f9a711ffc47bfd407cac3`.
The copy pass is integrated locally. See the [integration record](../P-057-local-integration.md). It is not released.
C01 remains deferred. No device or network tests were run for this change.

## Scope and result

All 1,347 original resource keys were checked across English, Czech, Spanish and
Russian. The source inventory has 5,301 leaf values, including plurals and
non-translatable identifiers. The pass revises 188 keys. Already clear labels,
protocol/data values, attribution lists and legal licence bodies remain.
Both Clear and Zorro use the same accepted copy meanings. No SPEC, routing,
persistence, selection, manifest, font size or responsive geometry changed.

The final executable/resource/host-test diff SHA-256 is
`8590a55a2c44c5c6b466b666c6f1309a5208e90dcc279d5ca80854de57cb43fb`.
It is computed with:

```bash
git diff afbb874f742e058b4c4f9a711ffc47bfd407cac3 -- \
  app/src/main/res app/src/main/java app/src/appearanceHostTest | sha256sum
```

This identifies the uncommitted candidate; it is not a commit or merge claim.
The [coverage ledger](coverage.json) lists each retained or revised key.
The [findings record](findings.md) explains verified corrections and test changes.

## Validation

Runs used the wrapper offline, JDK 25, one Gradle worker, no parallel tasks,
locally configured SDK/NDK/Go and cached Robolectric SDK 36/native graphics.
Host workers were isolated per class. Heavy groups used the shared local lock.
The machine-specific init scripts, commands, XML, logs, source fingerprints and
review reports remain in ignored `.scratch/p057-mobile-copy-20261102/`.

| Check | Recorded result |
| --- | --- |
| XML, original keys, format inputs, embedded URLs, plurals | Pass: all 1,347 keys reviewed; 188 revised keys; no integrity errors |
| Final ordinary debug APK and Android-test APK | Pass; includes Android-test source compilation |
| Final unit-test source compilation | Pass |
| Final lintDebug | Pass: no errors, 1,166 warnings retained |
| About / Cleaning / Open section | 13 / 14 / 4 focused methods pass |
| Settings / Guide / Sharing servers | 13 / 1 / 6 focused methods pass |
| Home / Core / Visit / route sheet | 4 / 1 / 17 / 1 focused methods pass |
| Viewer dialogs / consent dialogs / secondary screens | 5 / 4 / 1 focused methods pass |
| Saved / editor / bookmark transfer | 4 / 5 / 4 focused methods pass |
| Library | All six selected methods pass, including four-language light matrices, difficult dark cells and compact dialogs |
| Trusted names copy/review coverage | Four focused methods pass; replacement matrix completes all 64 cells' copy, identities, geometry, accessibility and state checks before the separately retained gate failure |
| Final actual APK resources | Final Names notice/stale, receipt and reset text found in all four locales; baseline overlay absent from ordinary resource-merge inputs |
| Final diff check | Pass |

There are **107 distinct passing focused methods**, counted once. The count uses
only methods selected by each recorded command and the latest observation for
each method. It excludes stale XML copied from earlier runs and baseline controls.
It is not a full application regression-suite result.

The selected Gradle commands use these ordinary tasks:

```bash
./gradlew --offline --no-daemon --max-workers=1 --no-parallel \
  -PpurlAppearanceHost=true :app:assembleDebug :app:assembleDebugAndroidTest \
  :app:lintDebug :app:compileDebugUnitTestJavaWithJavac
```

Focused host runs add `:app:testDebugUnitTest --tests <class-or-method>`.
The named classes are `ActualAboutHostTest`, `ActualCleaningHostTest`,
`ActualCleaningOpenSectionHostTest`, `ActualSettingsHostTest`, `ActualUserGuideHostTest`,
`ActualSharingServersHostTest`, `ActualHomeHostTest`, `ActualCoreScreensHostTest`,
`ActualVisitHostTest`, `ActualRouteSheetHostTest`, `ActualViewerDialogsHostTest`,
`ActualConsentDialogsHostTest`, `ActualSecondaryScreensHostTest`,
`ActualSavedPopulatedHostTest`, `ActualEditorHostTest`,
`ActualBookmarkTransferHostTest`, `ActualLibraryStatesHostTest` and
`ActualI2pNamesHostTest`. The recorded command files specify the selected methods;
this list does not claim that every method in each class ran.

## Checks deliberately left red

- **Names:** the replacement method retains 16 gate-expectation failures after
  measuring all 64 cells. The identical method with all four original Names
  resource files produces the same 16 messages in the same order. The temporary
  debug-only resource overlay was removed, then ordinary artifacts were rebuilt.
  This isolates the observed outcomes from the rewrite. It does not prove
  production gate correctness or explain every preceding layout/scroll event.
- **I2P:** its scene method retains 20 first-frame position findings after all
  768 cells completed structural checks. They concern Connecting/Limit; the
  revised stop note is GONE in those states. The affected presenter, layout and
  visible text are unchanged. This is a source comparison, not a separately
  executed base runtime. The full I2P scene method is not described as passing.

[Named baseline checks](baseline-checks.json) preserve those outcomes.
Neither test was weakened or marked successful. These are separate follow-up
investigations; this copy approval does not accept a design exception or claim
that their underlying behavior is correct. Earlier host memory failures and stale
fixture failures remain in raw evidence and are not counted as passing attempts.

## Independent reviews

All three reviewers used `gpt-6-astra`, high effort, fresh context and read-only
source inspection. There was no separate pre-review agent. Findings were checked
against owners and counterexamples before correction.

| Reviewer task | Scope | Actual verdict |
| --- | --- | --- |
| `/root/p057_resumed_review_clean` | Home, Cleaning, Saved/editor, bookmark transfer; addendum covers Visit/ExplicitVisit and incoming-link routers | APPROVE for bounded copy scope |
| `/root/p057_resumed_review_help` | Settings/Appearance, About/licences, Guide, Trusted names and Sharing servers | APPROVE for bounded copy scope |
| `/root/p057_resumed_review_viewer` | Viewer and connected dialogs, I2P Visit, Library and live transfer | APPROVE for bounded copy scope |

The reports retain the baseline discrepancies and host-only limits. Their source
reviews and final evidence support the bounded copy pass. They do not approve
integration, release, C01, full P-050 capture acceptance, runtime routing/storage,
installed TalkBack, universal accessibility or every device/provider.

No executable change followed the final reviews. P-057 is done after local
integration and source-matched offline verification. Unrelated unfinished work
is preserved. The open investigations are [P-058](../../plan/tickets/P-058-trusted-names-reading-gate.md)
and [P-059](../../plan/tickets/P-059-i2p-initial-viewport.md).
