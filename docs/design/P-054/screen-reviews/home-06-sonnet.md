# Home (MainActivity): screen handoff 06 (Sonnet 5.5, medium), cycle 6 of 6 (resumed after pause; no verdict, no self-score)

Scope: whole `MainActivity` and all connected UI (Clear B, Zorro E). Host only (Robolectric/JVM, Gradle assemble/lint/Android-test compile). No device, emulator, ADB, install, agent, reviewer, promotion, Git mutation or SPEC edit. Evidence: `.scratch/P-054-home/cycle6/`. `home-05-opus.md` and `home-05-sonnet.md` are untouched.

## 1. Finding dispositions

| Finding | Disposition |
| --- | --- |
| **T-1** (Clear Home breaks words at 640x360 landscape 200%: es "co/mpartirlos", "Compa/rtir", ru "Подели…") | **Falsified against source, then fixed.** Cause confirmed: `layout-w600dp/main_activity.xml` kept two panes beside the widened rail (about 100dp of tip-title text at 200%). Fix: judged on the real laid-out text, the ways pane moves under the clean pane (one scroller, same views and ids). Section 2. |
| Extra finding from the new tests (not in the report) | **Zorro (E) at 640x360 200% es**: the "Revisar portapapeles" button word was wider than its box (339 > 320px). E was never rendered at that cell in cycle 5. Same fallback on Zorro's row (it becomes a column). |
| MISSING COVERAGE (whole content, E at 640x360@200 and 891x363, real viewport and scrolled positions, ordinary-label break/glyph assertions, dialogs at short landscape) | New `ActualHomeResponsiveHostTest` (section 3). |
| B-1 and all earlier mandatory fixes | Preserved: `ActualNavigationSelectionHostTest` 6/6 and the 35-method Home behaviour batch pass on the final source. |
| N-1 stale bar comments | Fixed in the four `b_part_bar_{clean,library,browse,saved}.xml` comments (comment-only). The `AppearanceActivity` Javadoc comes from the immutable adopted source and is already accurate. |
| N-2 | Accepted as logic coverage; no production UI invented. |
| N-3 transient TalkBack toggle speech | Runtime-unverified and unchanged; no framework semantics touched. |

## 2. Shared dependency and T-1 design

**Shared helper.** `AppearanceActivity.java` is now the immutable About4 candidate (sha256 `97812a64a9d4d0ee8b653eb18a92ef8e75cf431178c1e21768b902184a706020`, hashed and compared before copying). It differs from d687 only in `railColumn()`: the nearest vertical fixed-positive-width LinearLayout above the group, skipping ScrollView wrappers, widen-only. No conflict with Home: no Home symbol changed. Nav owner state, click/resume/recreation hold, English 4-label 411@200, cs/ru selected-label fallback and short-height rail scroll are unchanged and re-run (g4, g6; callers g7 to g13). Home's own rail is not pre-wrapped, so the centring defect the helper fixes is not reproducible on Home; the new rail test guards Home's centring and no-narrowing and did not fail before. About's PASS does not prove other callers; g7 to g13 are caller regressions, not a design review of them.

**T-1.** `MainActivity.stackPanesWhenTheirWordsDoNotFit`: on each layout of the pane row, `everyWordFits` walks the shown texts (the real `Layout` width against `measureText` of each word). Once any word is wider than its own text box, the second pane moves under the first. Clear: the ways column is re-parented into the clean column inside the one scroller (focus restored; the clean column drops its bottom padding). Zorro: the two-pane row becomes a vertical column. Windows where every word fits keep the original pair. Zorro's tool tiles keep their existing fallback: their rows are excluded from the pane judgement, and the tile fallback defers only when the panes are about to stack for another reason. Layout edits are ids only (`home_pane_*` in both w600dp layouts). The decision is sticky per Activity and re-judged on every layout until it happens, so tips shown later are judged too (not tested: a fixture where only a later-shown tips row fails).

Result across the grid (`final/responsive/notes-*.txt`): Clear stacks at 640x360 @200% in all four locales and stays side by side at 640x360 @100%, 891x363 and 891x411 (both scales). Zorro stacks only es at 640x360 @200% (4 runs); all other Zorro cells stay as before. No copy was changed.

## 3. Before-fail / after-pass

| Run | Source | Result |
| --- | --- | --- |
| run1 | fixed (first cut) | es, ru content tests pass (before the word-wider-than-box rule). |
| **run2-before-cycle5-mainactivity** | cycle-5 `MainActivity` + new layout ids | **3/3 fail**: buttons' glyphs clipped vertically (es "Pegar del portapapeles" 286 > 223px, ru "Вставить из буфера", "Проверить параметры"), a ru paragraph's glyphs leaving its box, and the stacked-order test. |
| run3 | fixed + rule "word wider than its text box" | es fails on Zorro "portapapeles" (339 > 320): the E defect. |
| run4/5/6 | fixed | pass. |
| superseded final (`superseded-final-g1-g5-killed-before-tile-fix-final/`) | before the tile-row classification fix | g4 failed (`wideLargeTextStacksZorroToolTiles…`: panes stacked because of tile words, changing a reviewed Zorro composition). Killed at g5; **not counted**. |
| **final (current)** | frozen | g1 to g16 exit 0 (section 4). g10 was interrupted by the pause (`final/g10-INTERRUPTED-by-pause.log` kept) and rerun on identical source. |

The before-run's actual `Compa / rtir` split was not itself flagged by the first rule (that word does not fit any line there); the "word wider than its text box" rule added in run3 is what names it, but I did not re-run the cycle-5 source with that rule. The clipping failures above are the before-fail evidence.

New tests (`ActualHomeResponsiveHostTest`, 11 methods): four per-locale content matrices (2 skins x 640x360, 891x363, 891x411 x 100%/200% x light/dark, plus the long wrapped link at 200%; 36 runs per locale); four per-locale overflow-dialog matrices (3 sizes x 2 scales x 2 modes); fitting 891x411 keeps two panes in all locales; stacked order/ids/tips fold/Receive route; wide-rail centring and no narrowing (en, cs, ru; 900x700, 891x411, 891x363, 640x360; 100/200%). Assertions are behavioural: no line ends inside a word that would have fitted a line (hyphen/punctuation boundaries allowed); no ordinary word wider than its whole text box; no ellipsis; glyph lines inside their text box and every ancestor; no vertical clip; every command shown; pinned header controls inside the window; 48dp named targets; each content pane scrolled to its true end by overlapping steps; dialog title/rows/Cancel scrolled fully into the single sheet scroller.

## 4. Final source-matched evidence
Frozen hashes identical before and after (`final/frozen-hashes-{before,after}-checks.txt`, diff empty). Exit 0: g1 responsive (11 methods), g2 en/cs matrix (2), g3 es/ru matrix (2), g4 behaviour/nav/dialogs/landscape (35), g5 Library entry (3), g6 navigation selection (6), g7 core screens (1), g8 settings (2), g9 chrome (1), g10 saved populated (10), g11 editors/transfer (17), g12 secondary/disabled/entry/route sheet (7), g13 library states (1), g14 `assembleDebug`, g15 `lintDebug`, g16 `compileDebugAndroidTestJavaWithJavac`. **98 unique JUnit methods, 0 failures, 0 errors** (`final/xml-g*`). Lint: 1003 warnings, 0 errors (`final/lint-results-debug.xml`); +6 `InconsistentLayout` against cycle 5's 998 (the new ids exist only in the w600dp variants). Assembly and lint are not runtime proof; diagnostic-overlay exclusion was not re-verified (no source-set change).

## 5. Whole-unit manifest
Against my OWN initial `home-baseline-manifest.json` (`home-cycle6-diff.json`): **15 changed, 6 new, 0 deleted** under `app/src`.
- changed: `PrivateLibraryDeviceTest`, `AppearanceActivity`, `MainActivity`, `PrivateLibraryActivity`, `b_part_bar_{browse,clean,library,saved}`, `main_activity`, `e_main_activity`, `values{,-cs,-es,-ru}/b_home_strings`, `values-cs/strings.xml`;
- new: `ActualHomeHostTest`, `ActualHomeResponsiveHostTest`, `ActualNavigationSelectionHostTest`, `ActualHomeLibraryEntryHostTest`, both w600dp layouts.

Cycle 5 to 6 delta against root `home-06-before-app-src-manifest.json`: **9 changed** (`ActualHomeHostTest` pane-count expectation, `AppearanceActivity`, `MainActivity`, both w600dp layouts, four bar comments), **1 new** (`ActualHomeResponsiveHostTest`), 0 deleted. `docs/ARCHITECTURE.md` gained one paragraph (outside `app/src`). Predecessors: `cycle6/before/`.

Guarded hashes (identical before and after the final checks):

| File | sha256 |
| --- | --- |
| `app/src/main/java/crypto/crab/app/purl/ui/MainActivity.java` | `1da04801f1d2253c7551d7a82fe10b15300e40458fe3bb3374c42c9377598445` |
| `app/src/main/java/crypto/crab/app/purl/ui/AppearanceActivity.java` | `97812a64a9d4d0ee8b653eb18a92ef8e75cf431178c1e21768b902184a706020` |
| `app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibraryActivity.java` | `150d2a4212713ebb2d9118d1932f7dd644386bc75db86c4e35628c2ff18befb8` |
| `app/src/main/res/layout/e_main_activity.xml` | `031902af5d4b26094f7dc4f872a654b9f95b68e4fa89da218a7e18c80546b882` |
| `app/src/main/res/layout-w600dp/e_main_activity.xml` | `955aa4acf541f4e64284c01a8ffa2a346a1dd4ff5519229f6b07d0c59c7bc74d` |
| `app/src/main/res/layout/main_activity.xml` | `18019fe9619a42cf65018bf10bc1b4636fde9441a19bce4ff17929401d5fb294` |
| `app/src/main/res/layout-w600dp/main_activity.xml` | `39657a29503d7b8fbab6317acac42c41b4488734320528ef082d6b3e4de79f30` |
| `app/src/main/res/values/b_home_strings.xml` | `024e174adc70e5e46f734096488d465a5fdacce1aa73d168805d54eac2529c08` |
| `app/src/main/res/values-cs/b_home_strings.xml` | `48aa5b12c438725b83615c55870dfcb56e5eb917ec3c33f9a2ad32536d185c20` |
| `app/src/main/res/values-es/b_home_strings.xml` | `cf4f3c97c95192d97198f953ee320676ed7e420e51f539c1be3f7e423227bf12` |
| `app/src/main/res/values-ru/b_home_strings.xml` | `6c60e08d2fd48fe836c414a9a1e273f22008f5cbf2a12ea89f0b41bfe7a3697c` |
| `app/src/main/res/values-cs/strings.xml` | `8089be747666ed6611621dd8e4b7da7c5666d638d602f63ae608cd242394ef17` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualHomeHostTest.java` | `648d8b43c7e99efa9b5c4514c82d3c583aaddd5b99914978783e0543868820eb` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/web/ActualHomeLibraryEntryHostTest.java` | `5556a486d3b8ae65eb7cd6067372df48efc77a7b7f224e0f0e471f6c868d4883` |
| `app/src/androidTest/java/crypto/crab/app/purl/ui/web/PrivateLibraryDeviceTest.java` | `d08d94ebf686221e086ee835b7672797065fb01b1663883591659f3c1995b7a5` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualNavigationSelectionHostTest.java` | `172fb06d345fa4300238064af5b258bf61fc4ad0daa2f9b0884810d17548b25e` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualHomeResponsiveHostTest.java` | `321ee704dd6ca3e9848fd97a1fbfb7b052d8ef95e1a4e5f234b6cedb91604b4b` |
| `app/src/main/res/layout/b_part_bar_clean.xml` | `e5806ef23f8a75ab668cb5ea8d2aebe9b80a94f5785bbb3032288ab702baa317` |
| `app/src/main/res/layout/b_part_bar_library.xml` | `84dce893e89e7c635458c6678c339ac5e43677ab112b18184d5182714489792a` |
| `app/src/main/res/layout/b_part_bar_browse.xml` | `cb267484d15b12772e57f05cd3e94708191edacb29f36ba43b068966ca4d72ae` |
| `app/src/main/res/layout/b_part_bar_saved.xml` | `4dfa6e30f228d42638c7062b4919d2e17d0255580b72a77afa7934942131f301` |
| `docs/ARCHITECTURE.md` (mutable doc, listed for identity only) | `c4b159014dfaad8947fcd3248cb35349fdfb4265bcb849843fe32830a8ca4a12` |
| `docs/SPEC.md` | `7ec1abf4ad60297887e4acff966777b939418828002b44f8e6d34875addac964` |
| `gradle/libs.versions.toml` | `d51038996de759118d193445ad2ba2a57b64e568f046bfa4524695312df3864b` |
| `app/build.gradle` | `f4474ec4f7bab774fc0942d82cf4a691b38d0e2dd0e5a094ace459faec01f02a` |
| `build.gradle` | `3e7d95403be47306b28f084f9b70a7b1e6aaf2abb015ae674831030b2a64d748` |
| `settings.gradle` | `0f1ee6de6df15571935dcb79317f71bdb9fa9a19ec45c4c5cac2dadf26cc0e0f` |
| `gradle.properties` | `ef035b19d8237ea1e4734ffc9a57fe5f923a8448f4f2a002529bedd03fe7109b` |

## 6. Images actually opened
Originals: B and E Home phone-200 and tablet designs were opened in earlier cycles; no original exists for 640x360, 891x363 or these dialogs, so only the DESIGN rules apply. Current frames from `final/responsive/` (final source), which I opened this session: Clear light es 640x360@200 y0 and y1 (heading "Limpia los enlaces antes de compartirlos" whole, field card, "Pegar del portapapeles" whole, rail logo and selected label, pinned header); Clear dark ru 640x360@200 y0 (heading whole); Clear light ru 891x363@200 y1 (side by side kept, tips text whole); Zorro dark es 640x360@200 y0 (masthead, panel title, field, filled button); Zorro light es 640x360@200 y3 (tool tiles "Enlaces guardados", "Abrir archivo" whole, pairs kept); dialog dark ru and light es at 640x360@200 (title, About, Exit, Cancel whole). Frames from before the tile fix were opened too and are superseded.

## 7. Coverage and honest gaps
By assertion: four locales, both skins, light and dark, 640x360, 891x363, 891x411, 100% and 200%, the long-link state at 200%, real window viewport plus overlapping scroll steps (445 files in `final/responsive`, a handful opened). Existing 10-profile matrices and the dialog matrix still pass. Gaps: no device fonts, insets, IME, TalkBack, D-pad or process death; no new focus/error/empty renders at the new sizes beyond the existing behaviour tests; heights below 360dp not covered; stacking is sticky and may flash one frame (same as the existing tile fallback); the measured rule decides composition, so a designer's unmeasured intent for other cells is not asserted.

## 8. Implementer correction check (brief)
Re-read the diff against T-1: judgement uses laid-out text; nothing hidden, truncated, shrunk or re-worded; ids and click owners untouched; the moved views keep their listeners and state. Receive, Archive, Paste, Go/Enter, overflow, bounds and draft paths were not edited and their tests pass. My own mistake (pane stacking changed the reviewed Zorro tile composition) is kept as a superseded run and corrected. Scores stay fixed from cycle 1: B all 5 except state 4 and content 4; E all 5 except state 4 (content 5). No self-score, no review.
