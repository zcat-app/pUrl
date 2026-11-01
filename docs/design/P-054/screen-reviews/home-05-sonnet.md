# Home (MainActivity): screen handoff 05 (Sonnet 5.5, medium), cycle 5 of 5 (extra approved cycle)

Scope: `MainActivity` and all connected UI in Clear (B) and Zorro (E). Host only, offline, one worker, 2 GiB, shared lock. No device, emulator, ADB, install, native probe, agent or reviewer, self-score, promotion, Git mutation or SPEC edit. Evidence: `.scratch/P-054-home/cycle5/`. No verdict here; `home-04-opus.md` and `home-04-sonnet.md` are untouched.

## 1. Finding dispositions

| Finding | Disposition |
| --- | --- |
| **B-1** (a tapped destination stays checked; the phone bar shows two primary labels, the rail loses Clean's check; restored state can disagree) | **Reproduced on the exact cycle-4 source with real `performClick`, then fixed.** See section 2. The recreate/restore half was not isolated before the fix (2.4). |
| **N-a'** stale Javadoc ("every destination is an icon where not even that fits one row") | Fixed. The `adaptDestinations` Javadoc now describes selected-label fallback, then the side-padding drop and Flow wrap. |
| N-b', N-c' | Not changed (non-blocking, no new evidence). Every render, dialog, nav strip and landscape image is byte-identical to cycle 4 (552, 66, 44 and 100 compared, 0 differing), so the tight fits and the 130% interpretation are exactly as reviewed. |
| Cycle-4 mandatory fixes (cs/ru selected label including 320@200%; landscape destinations reachable without rotation) | Preserved. The ladder, `scrollShortRails` and their f3 methods are unchanged and pass. |
| N-j (IME/Binder) | Still NOT ESTABLISHED (host only). |

## 2. B-1: cause, falsification and fix

### 2.1 Cause
Clear's destinations are `RadioButton`s. A real tap runs `CompoundButton.toggle()` before the click owner, so the tapped item becomes checked and then the Activity starts another screen. Home stays alive (`REORDER_TO_FRONT`). The phone bar is a ConstraintLayout, not a RadioGroup, so Clean stays checked as well. The rail's RadioGroup moves the check off the screen's own destination. The pill is baked into the screen's own icon, so label colour (state_checked) and pill can disagree.

One shared binder serves Clean, Saved, Library and Settings. Saved's editor re-marks its own destination after binding (`AddressBookDetailActivity.markSavedDestination`, `setSelected(true)`), so a value captured at bind time would be wrong. The fix follows the view's SELECTED state, which the Activity owns.

### 2.2 Fix (`AppearanceActivity`; one shared binder, no layout or resource change)
- `holdNavigationSelection(root)`: for a RadioGroup holding destinations it calls `check(selectedId)`, or `clearCheck()` when none is selected. For a standalone button it calls `setChecked(isSelected())`. It runs from every destination and Settings tap before the owner starts, and from `onResume`.
- `setSaveEnabled(false)` on the nav items, so a restored button state cannot override the binding.
- `nav_settings` takes `selected = layout checked` at bind, so the Settings screen's own state comes from its layout and a tapped Settings on another screen is reasserted off. No visual effect: no drawable or colour keys on state_selected.
- A screen with no selected destination keeps none; nothing is forced to Clean.
- Unchanged: ids, routes, `REORDER_TO_FRONT`, the `!selected` gate, names, tooltips, stateDescription, 48dp targets, `adaptDestinations`, `scrollShortRails`.
- Not taken: re-asserting only `nav_clean` (wrong on Saved, Library and Settings screens), a non-toggling override of the radio (loses framework radio semantics), resource edits.

### 2.3 Before-fail / after-pass (new `ActualNavigationSelectionHostTest`, 6 methods)
For every destination copy (shown and hidden) it asserts checked, selected, stateDescription, label colour (`b_primary` vs `b_on_surface_variant`) and icon instance. It also asserts the rail group's own record and that exactly one shown destination is checked. Real taps hit the shown item of each destination (bar 4, rail 5 including Settings). Intents are checked: component, flags (`REORDER_TO_FRONT`; Settings 0) and no self-launch. After the taps it runs pause/resume, stop/start, recreate after one tap, and recreate after every tap then resume.

Cases: en bar 411 light and rail 900x700 light; cs bar 411@200% dark and rail 900x700@200% dark; es compact bar 320x480@200% dark and landscape-phone rail 891x411 light; ru bar 320@200% light and landscape-phone rail 891x411@200% dark. Callers: Saved rail and bar, Library rail and bar, Settings rail, Saved rail in ru at 200%. One more method checks that a screen with no selected destination stays without one after every tap and a resume.

| Run | Source | Result |
| --- | --- | --- |
| run1 (kept, superseded) | cycle-4 | Test compile error (wrong `VisitActivity` package). No behaviour result. |
| run2 (kept) | cycle-4 | 6/6 fail on checked state, e.g. `en bar p0 after tap nav_saved: nav_saved (shown) checked expected:<false> but was:<true>` and `Saved rail after tap nav_clean: nav_clean (shown) checked expected:<false> but was:<true>`. The harness still leaked started-activity intents between Activities. |
| run3 (kept, superseded) | fixed | 5 fail on my own harness: Robolectric's started-activity queue is shared, so leftover intents read as a "self-launch". The bar cases had already passed their state assertions. |
| run4 | fixed | **6/6 pass** after draining the queue before each tap. |
| **run5** | cycle-4 `AppearanceActivity` temporarily restored, corrected test | **6/6 fail** with the same checked-state counterexamples. The fix was restored in the same command; its hash was verified identical to the saved copy. |
| final f15 | fixed, frozen | 6/6 pass. |

### 2.4 Limits of the proof
- The phone-bar counterexample is reproduced directly. The rail counterexample is reproduced on the Saved rail (a Clean tap moves the check off Saved). Home's rail unchecking of Clean is asserted, but each Home method stopped at its first failure (the bar), so it was not separately observed before the fix.
- The restore-after-recreate half of the finding was **not isolated**. With the fix, recreate passes, but `onResume` also reasserts, so disabling saved state is belt and braces and was not falsified on its own.
- Real process death, TalkBack and hardware focus are not exercised.

## 3. Whole-Activity preservation map
Unchanged and passing (f1 to f4): exact `URL_TYPED_ENTRY` with manual provenance through button, Go and Enter; the 65,536 UTF-16 whole-edit refusal and exact-bound admission; explicit-Paste-only clipboard with truthful empty and over-long toasts; draft, tips fold and locale recreation; no preference writes; Archive entry with no URL; Library-owned `RECEIVE_LIVE` consumed once at the first non-busy state and never replayed; no Home Send dialog; overflow About, Exit (`finish()`) and Cancel through `ScreenCapturePolicy.showDialog`, dismissed on stop and never replayed; Czech Exit stays "Ukončit"; English 411@200% keeps four labels; cs/ru selected-label fallback with stateDescription; whole wide labels; 48dp targets; pinned Settings on the normal-size rail; landscape rail scrolling; Zorro tile stacking; no icons-only waiver. No route, consent, native or storage authority changed. Zorro has no nav ids and is untouched.

## 4. Source-matched evidence (frozen: hashes identical before and after, one worker, shared lock)
f1 to f15, plus f12 `assembleDebug`, f13 `lintDebug` and f14 `compileDebugAndroidTestJavaWithJavac`, all exit 0 (`final/summary.txt`). Unique methods per batch from the XML: f1 2, f2 2, f3 35, f4 3, f5 1, f6 2, f7 1, f8 10, f9 17, f10 7, f11 1, f15 6 = **87 unique methods, 0 failures, 0 errors, 0 skips** (81 from cycle 4 plus 6 new). Lint: 998 issues in `final/lint-results-debug.xml`, 0 errors, the same count as cycle 4's file. The shared affected-caller batches (f4 Library entry, f5 Core, f6 Settings, f7 Chrome, f8 Saved, f9 Editor, f10 Secondary/DisabledAction/Entry/RouteSheet, f11 Library states) ran again on the changed binder as caller evidence, not as another Activity review.

## 5. Whole-unit manifest (against my own `home-baseline-manifest.json`)
`home-cycle5-diff-from-baseline.json`: baseline 2163, current 2176, **12 changed, 13 new, 0 deleted**. Against cycle 4 only `AppearanceActivity`, `ARCHITECTURE.md` and the new test class differ. This report and the evidence folder were written after the manifest and are not counted.

Under `app/src`:
- changed: `PrivateLibraryDeviceTest`, `AppearanceActivity`, `MainActivity`, `PrivateLibraryActivity`, `main_activity`, `e_main_activity`, the four `b_home_strings`, `values-cs/strings.xml`;
- new: `ActualHomeHostTest`, `ActualNavigationSelectionHostTest`, `ActualHomeLibraryEntryHostTest`, both w600dp layouts;
- deleted: none.

Outside `app/src`: `docs/ARCHITECTURE.md` changed; 8 review documents new. SPEC and the rail, bar and dialog layouts are unchanged.

Patch against the cycle-4 files: `cycle5.patch` (sha256 `6008e1f47d9896361202794346024fc01fb47cfbf15a2decf12cb72c6e0ea915`). Predecessors: `cycle5/before/files/`. Cycle 5 changes `AppearanceActivity` (hold, saved-state, Javadoc), `docs/ARCHITECTURE.md` (one sentence) and adds the test class.

Complete frozen hashes (`final/hashes-listing.txt`, identical before and after the checks):

| File | sha256 |
| --- | --- |
| `app/src/main/java/crypto/crab/app/purl/ui/MainActivity.java` | `be350b102ac6c38c716f54ed84b7bf650184e61eeb1332593af06e6586368314` |
| `app/src/main/java/crypto/crab/app/purl/ui/AppearanceActivity.java` | `d687d3e106e01dde8606f529946a3bbd82a6a6bef2d83d37a9a615a1b8ead776` |
| `app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibraryActivity.java` | `150d2a4212713ebb2d9118d1932f7dd644386bc75db86c4e35628c2ff18befb8` |
| `app/src/main/res/layout/e_main_activity.xml` | `031902af5d4b26094f7dc4f872a654b9f95b68e4fa89da218a7e18c80546b882` |
| `app/src/main/res/layout-w600dp/e_main_activity.xml` | `3cd0fa86621d84b86e77c0bfc1b8ebd9aaf17bca043cbd3b8d166b00b2cbe96a` |
| `app/src/main/res/layout/main_activity.xml` | `18019fe9619a42cf65018bf10bc1b4636fde9441a19bce4ff17929401d5fb294` |
| `app/src/main/res/layout-w600dp/main_activity.xml` | `b305d742c2231e8e3505cee22ae8c61926fea8fa2c99365857863930814d908f` |
| `app/src/main/res/values/b_home_strings.xml` | `024e174adc70e5e46f734096488d465a5fdacce1aa73d168805d54eac2529c08` |
| `app/src/main/res/values-cs/b_home_strings.xml` | `48aa5b12c438725b83615c55870dfcb56e5eb917ec3c33f9a2ad32536d185c20` |
| `app/src/main/res/values-es/b_home_strings.xml` | `cf4f3c97c95192d97198f953ee320676ed7e420e51f539c1be3f7e423227bf12` |
| `app/src/main/res/values-ru/b_home_strings.xml` | `6c60e08d2fd48fe836c414a9a1e273f22008f5cbf2a12ea89f0b41bfe7a3697c` |
| `app/src/main/res/values-cs/strings.xml` | `8089be747666ed6611621dd8e4b7da7c5666d638d602f63ae608cd242394ef17` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualHomeHostTest.java` | `7051266a7c85608451d21a67bd5fa1c15bfac945a20c714dcad4ce8ac26f8c6a` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/web/ActualHomeLibraryEntryHostTest.java` | `5556a486d3b8ae65eb7cd6067372df48efc77a7b7f224e0f0e471f6c868d4883` |
| `app/src/androidTest/java/crypto/crab/app/purl/ui/web/PrivateLibraryDeviceTest.java` | `d08d94ebf686221e086ee835b7672797065fb01b1663883591659f3c1995b7a5` |
| `docs/ARCHITECTURE.md` | `42c64f4551cc033faf7d0a8c581ca7301e3c4da4580c28fe04a7bf3aa5f41e29` |
| `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualNavigationSelectionHostTest.java` | `172fb06d345fa4300238064af5b258bf61fc4ad0daa2f9b0884810d17548b25e` |

## 6. Images actually opened and comparisons
- B original `round-6/home__phone-font200-light`: four labels, Clean selected with its pill. Current `renders/clear-light-en-5-s0` matches that bar geometry and selection.
- Current `renders/clear-dark-cs-7-s2` (wide, 200%): the rail shows only Clean selected, with whole labels and Settings pinned at the bottom.
- Current `nav/bar-light-ru-p1` (320@200%): each of the four selections shows exactly one pill and one primary-colour label, and the selected label is whole.
- Byte comparison with cycle 4: all 762 render, dialog, nav and landscape PNGs are identical, so resting presentation is unchanged. The fix changes state after taps and lifecycle, which the tests check and pixels cannot.
- Not opened: the other renders; they are covered by assertions only.

## 7. Coverage and limits
- Coverage: B and E, light and dark, en/cs/es/ru; the Home matrix profiles from cycle 4 (411, 411@200%, 130%, 320@200%, compact, wide, wide 200%, tall, landscape 891x411 at 1x and 200%); the new selection tests across ordinary, large, compact and landscape bar/rail in both modes and four locales, without a full cross product.
- Host and Robolectric only. No device, IME, TalkBack speech, real insets or fonts, real task stack or process death. Accessibility and key activation reach the same `performClick` path, but only the touch-equivalent path was driven.

## 8. Implementer correction check (brief)
I re-read the patch against B-1. Both nav tap paths (destination and Settings) and `onResume` call the single hold. A screen that re-marks its destination after binding (the Saved editor) is honoured because the hold reads SELECTED, and the Saved editor's own listener removal is safe since its item is already checked. No path forces Clean. The harness bugs (compile error, intent-queue leak) were mine and are kept as superseded runs. Scores stay fixed from the first review: B all 5 except state 4 and content 4; E all 5 except state 4 (content 5). No self-score, no independent review. Ready for the one fresh Opus 5 whole-Activity verification.
