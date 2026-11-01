# B/E feature compatibility and unresolved decisions

## Corrected implementation requirement — 2026-10-22

The user clarified: preserve every existing app feature **and** the selected B/E
design features. B/E are presentation templates selected by the user, not palettes
to put over the legacy view hierarchy. The existing implementation is a behavior/
resource-ownership source, not a constraint on composition, hierarchy or navigation.
A real incompatibility must be reported with options and resolved with the user;
no feature or design affordance may silently disappear.

The previous screen attempt is rejected as a presentation implementation. Its
host tests cover only their recorded code/resource scope and do not establish
visual acceptance. A recovery snapshot exists under ignored
`.scratch/P-054-rejected-layout-attempt/`. No runtime phase has been authorized.

## Resolution recorded after user approval

The user explicitly approved the concrete B-1/B-4 amendments after this map was
presented. Route decisions1 and4 below are resolved in favor of the designed
per-visit and archive-child choices, with the exact mandatory-route, consent and
retirement boundaries in the adopted SPEC. The proposed-amendment file now records
that approval. Do not treat those historical alternatives as still awaiting a user
choice. Editor capabilities and Exit/other-app placement are compatible integration
work under the clarified preserve-both requirement. Report genuinely new conflicts
before choosing a resolution; none is inferred merely from extra implementation work.

## Both sides of the mapping

| Feature group | B design features to retain | E design features to retain | Current app functionality to retain / integration work |
| --- | --- | --- | --- |
| Structure | Clean landing, four icon+label destinations, selected pill, compact viewer, wide rail/two panes | Task home, black/crimson/gold masthead, serif headings, task tiles, Midnight/Parchment, decorative character grammar | Existing launcher/deep links/Share/selection cut/edit, Back and live drafts; build new layouts and bind commands rather than retaining old screen structure |
| Manual entry | Empty entry card, typed/pasted URL, cleaning affordance | Home URL field and Clean link, explicit clipboard check | Preserve current manual/external provenance, source and output edits, clipboard security; editor-mode decision below |
| Result | Tonal result card, counts, prominent Share, Copy, Save, Open, original-source disclosure | Result panel and dock, Share/Copy/Save/Open, Original, route sheet | Bind existing share, clipboard write, bookmark-add and viewer paths; new entries must not save/open/read clipboard implicitly |
| Parameter editing | Kept/Dropped pills, switches, occurrence metadata, explanation entry, Undo/Restore, wrapping controls | State stamp, independent Keep/Drop action, explanation, Undo/Reset, character/type treatment | Preserve exact occurrences, query/fragment location, rule/manual explanation, duplicates, full direct-edit warning, bounded full-state Undo. Show original states without mock text; fix ambiguous action/state icons |
| Route entry | Route menu and route-labelled Open | Open-route sheet, route-labelled dock | Existing global Direct/Tor policy, onion requirement, host-selected I2P, fixed viewer routes, exact readiness/consents. Per-visit route decision below |
| Viewing | Compact host/full URL disclosure, route+page status, Reload/Save/Inspect/Details, sticky route tasks | Compact task chrome, status line, DNS limit, labelled dock, route/task panels | Existing request/page/capture labels, readiness/refusals, scripts/forms, DNS/VPN limits, Load/Retry/Cancel/Close, no replay; template components must bind actual states |
| Inspector | Queue, STEP/DROP/RUN, neutral wait, request information | Request/Response cards, I2P timing, queue and consent grammar | Response inspector missing from B mock must be designed in B's component system. All actual header/body/console/redirect feedback retained; no missing real feature justified by template omissions |
| Consent/dialogs | Rounded sheets/dialogs, object/limits/action hierarchy, scrollable bodies, pinned warnings | Your choice/scope, destination well, full consent and pinned actions | Every existing JS/form/onion/archive/I2P/name/live/delete confirmation; translated full warnings and target/route identity, existing authority checks unchanged |
| Saved links | Search, topics/chips, grouped list, more actions, add/edit, transfer states | Search/topics, grouped links, conflict/error cards | Existing original-key editing, collision/missing refusal, all metadata, Visit/Copy/Delete, import/export preview/counts/selection/atomicity. Search/topic affordances use real local data, never designer samples |
| Library | Pending decision card/pinned Keep/Delete, selection controls, final image modes, quota/cleanup | Task/decision panel, post/image/Raw presentation, pinned actions | Full original library selection/range editing/order, native final pixels, Raw bytes, limits/no-backup disclosures, readers/quota/retirement; fill mock gaps using each template's own components |
| Live transfer | Send/offer/end-state composition | Send/Receive setup, code/offer/confirmation/end states | B lacks complete Receive setup and live confirmation: add code entry/private-code consent, server+route+byte/kind/Not scanned confirmation, Tor Start/Retry and real cancellation/progress without losing design identity |
| Archive | Offline reader, native Links, explicit online launch/recovery, save/capture states | Offline/online-child consent and recovery, snapshot task chrome | Preserve exact source/capture/route labels, original parent/reader retirement, sealed export, local recovery. Route chooser conflict below |
| I2P | Start/ready/load/expiry/stop/retirement cards, trusted-name list and review | Identity consent, task states, pinned exact name reviews | Existing embedded router/generation/resource/name authority, explicit Start/Load/Stop, full disclosures and no replay; first-use setup remains local |
| Settings | Grouped privacy/network/appearance/help, icon rows, language choices | Grouped task panels and full limits, appearance controls | All current settings plus approved per-skin modes. Theme UI comes from each template; language and protection remain fully described |
| Guide/About | B typography/cards/step composition | E severity poses, editorial headings, guide task composition | Preserve help, website/contact/other-app entry capabilities; links retain original explicit route/external-opening behavior |
| Accessibility/adaptation | Real tab state, wrapping actions, icon targets, focus, wide rail/two panes | Distinct state/action glyphs, focus, full warnings, wide layouts | 200% text, 320dp/wide, en/cs/es/ru, actual accessibility semantics. Fix clipping with faithful adaptive composition rather than deleting controls |

## Decisions that cannot be silently inferred

### 1. Route controls: global setting versus one visit

Observed current contract: SPEC B-1 uses the global Direct/Tor preference for
ordinary links, actual-host-selected I2P and mandatory onion routing. Every opened
viewer has a fixed route. B describes its editor route menu as global; E describes
a one-off route choice for that visit. E explicitly labels that as a product proposal.

Recommendation: preserve both designs' route controls. Make the scope visible:
B can edit the global preference; E's sheet could either edit that same preference
with an honest label or become a true one-visit override. A true override requires
an explicit B-1 amendment and corresponding original-owner route admission/tests.
Do not render a one-visit control that silently changes the global setting.

### 2. Editor entry and editable fields

Observed current behavior: manual entry allows source editing and disables output
editing; external entry locks source and allows output editing. B/E show an editable
cleaned result plus an Original control; E's home also has a URL draft.

Recommendation: preserve both original-source and cleaned-result editing capabilities,
using explicit edit modes and the existing CleaningSession provenance/Undo model.
Both edit capabilities can use explicit affordances in every entry mode; this is
compatible with C-4 rather than grounds to retain the old layout or drop editing. The home
field must enter the correct draft/provenance mode rather than accidentally being
classified as an external share because it contains a URL extra.

### 3. Existing Exit and other-app actions

Observed: the app has explicit Exit on Home and external other-app links on About.
The designs remove or demote some of them; their docs explicitly call this a product
decision. The user's clarification now requires keeping the capabilities.

Recommendation: keep them reachable in an appropriate overflow/About location
within both designs, without restoring the old button stack. This is a presentation placement within the authorized scope, not another approval
gate. B's new Clean landing needs the overflow entry as well.

### 4. Archive online route chooser

Observed: some B online-confirmation mock states offer a Direct/Tor chooser.
SPEC B-4 freezes the ordinary archive route preference for that viewer/session.
An in-dialog chooser cannot silently override that route/ownership contract.

Recommendation: retain a route-labelled confirmation with its fixed admitted route,
or explicitly approve a separate fresh-visit route choice and the required B-4
amendment/ownership checks. Do not fake a selectable route that has no effect.

## Compatible additions that should not be dropped

Copy/Save beside Share, explicit paste/check-clipboard, actual local search/topic
chips, full-address/original disclosures, native bottom navigation, wide panes,
mascot severity, focus/state semantics and designed progress/decision presentation
are implementation work, not reasons to revert to old layouts. They must be wired
to real local commands/state. Any newly discovered mismatch joins this map before
a choice is made. Static mock sample data and designer annotations never become
product content.

## Validation correction

The initial resource harness inflated layouts without the app's AppCompat/Material
factory, so those screenshots are also an inaccurate component rendering. Correcting
that harness alone cannot fix the rejected composition. First rebuild faithful
production layouts; then compare their actual host renders with the selected final
references, with synthetic data clearly distinguished from product state. Complete
all host checks after the rebuild. API30/current real-device lifecycle, routing,
archive/transfer and accessibility acceptance remains pending runtime approval.

## Round 7 requirement record: DNS warning density (human decision pending only if the 200% budget is judged insufficient)

SPEC B-3 requires a visible, accurate limitation notice with an adjacent Enable JavaScript option; amended item 7 requires "complete localized warnings"; P-053 requires the existing
notice to be explicit about DNS hints outside the route, scripts-off exposure and the unverified external-VPN protection. The selected designs (B `DESIGN.md` phone short form + chevron; E one-row
Limit) show progressive disclosure, which is not a recorded human acceptance. Round 7 therefore keeps the complete existing localized string permanently drawn, as a compact band. At fontScale >= 1.3
(longest in es/cs) that paragraph plus stacked pills can fill the notices window, so the forms notice is reached by scrolling. A collapsed first-sentence form with an in-place expander would
shorten this but moves the VPN and Safe Browsing sentences behind a tap: it is NOT implemented and needs the human's decision. No SPEC text was edited.

## Round 8 requirement record: DNS warning presentation — human decision PENDING (2026-10-23)

Opus7 §3D confirmed the ambiguity (SPEC B-2/B-3 "visible accurate limitation notice", U-3.7 "complete localized warnings", P-053 "visible warnings explain the measured system-resolver hint path and unverified session/VPN protection"; B/E templates show a short lead with a chevron).
Root asked the human to clarify/amend; options shown: (1) complete lead at every size + existing Details, (2) large text only: complete lead + in-place expansion, (3) keep the complete paragraph visible and adapt the layout. **No answer exists; silence and timing are not approval.**
Implementation facts for whichever is chosen: the exact string `tor_network_privacy_limits` is not present in the Network details pane today (options 1/2 would add it or an expander); the notice visibility rule, the pill→guarded dialog, no-reload and all four locales' strings must stay unchanged;
at fontScale >= 1.5 Zorro now draws a one-line status without the scripts pill (its template), so the forms notice's Enable JavaScript button is E's only entry there until the decision settles the large-text first frame. No SPEC text was edited by this record.

## Round 8 resolution — DNS warning presentation APPROVED (2026-10-23)

The human approved option 1 ("compact warning in all sizes, as B and E intended"): complete accurate localized lead sentence with disclosure at every size; the complete unchanged warning in the existing Network details view and as the full accessibility description; VPN and Safe Browsing facts one tap away. Recorded in SPEC U-3 item 7 and the P-053 ticket. Visibility conditions, resources, routing, consent, JS/forms capabilities and no-reload behavior are unchanged; no protection claim was added. The pending record above is resolved.
