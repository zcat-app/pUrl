# pURL interface design rules

Read this before proposing, implementing or reviewing a screen in Clear or Zorro. These rules record the owner's standing principles, requested directions and historical findings. A prepared implementation requires its own approval of the rendered result. The product SPEC governs behavior. A walkthrough complaint identifies a user experience worth investigating. It does not establish its technical cause.

## Approval and fidelity

1. Identify the approved mockup or revision for **each skin**, the Activity, and its connected sheets, dialogs, menus and states. Record the specific reference. The latest implementation or a reviewer score cannot substitute for the owner's approval.
2. Keep the agreed hierarchy, typography, artwork, spacing, control shapes, navigation, interactions and features when translating a mockup into XML. Shared callbacks and resources can serve two distinct layouts. Ask before giving the skins a common layout or removing a theme feature. The approved bookmark-editor D-2 contract illustrates why: Clear disables Save, Visit and Copy for a non-empty invalid URL; Zorro disables Save while Visit and Copy can explain the refusal. Preserve each skin's accepted behavior.
3. If you see an improvement, show the existing design and a concrete example of the proposed change. Highlight exactly what moves, why, which skins and sizes it affects, and any consequence for features or accessibility. Ask **before implementing the deviation**.
4. If faithful implementation hits a real obstacle, document the failing state and available options. Wait for the owner's choice on that point. A long translation, a host-test assumption or an inconvenient widget is never permission to shrink, omit or redesign a control. Obtain separate explicit approval for any SPEC amendment.
5. Show the resulting complete screens before independent review. Include the decision state that is hardest to use and the relevant normal and 200% previews. An approved proposal authorizes implementation. Only approval of the resulting revision opens the review gate. Repeat that gate when the UI changes.

## Home directions and approval status

| Surface | Direction and reason |
|---|---|
| Clear Home | Keep the Clean landing screen with explicit entry into editing and the Clean, Saved, Visit and Library navigation. Preserve its own help and overflow. Restore the correct selected destination after return or recreation. Keep its selected navigation label readable in compact Czech/Russian and at large text. |
| Returning Home | Make Home discoverable after leaving it. Return to the existing Home and its draft. Keep Android Back and external cleaning-editor entry semantics. |
| Zorro Home | The user could see cleaning but could not discover browsing. Put **Clean** and **Visit** together at equal prominence beside the shared link task. Paste is explicit. Keep the Zorro masthead and its single Settings entry. |
| Secondary tools | The long inline “Další nástroje” panel overwhelmed the phone. Use a recognizable Tools button opening Zorro’s themed bottom sheet. Preserve Saved, Offline archive, Private Library, Send/receive, Guide, About and Exit. Give Exit button affordance. Let the rows scroll and keep Close reachable. |
| Editing and size | Preserve the exact link, draft and selection across dismiss and recreation. The prepared Home uses up to five visible editable lines and internal scrolling. Its wide Zorro version uses a readable task column. These are prepared implementation choices awaiting approval of their rendered result. They establish no universal line limit or column count. |

The Clean/Visit emphasis and Tools bottom-sheet direction were requested. Equal prominence, fixed Tools placement, the exact sheet composition and the wide single column are prepared Home proposals. The recorded handoff still required approval of the rendered result. Identify an explicit later approval before treating any of these prepared details as the agreed baseline.

## Cleaning: approved decisions, 2026-11-14

The owner approved the populated Cleaning design, empty states, menu, collapsible heading and corrected native previews. These decisions apply to Cleaning and its connected surfaces. They do not prescribe one common layout for other screens. The prepared implementation belongs to the composed UX worktree; design approval does not establish main integration, device acceptance or universal AAA conformance. C01 remains deferred.

| Surface | Keep the agreed result |
|---|---|
| Clear result | Preserve the strong blue result card, editable exact link and pencil. Keep Share, Copy and Save balanced; Share remains primary. Put Original link below as its own disclosure. Keep parameter counts and adjustments outside the blue area. |
| Clear sections | Give Visit and the Parameters heading/counts/history controls separate rounded outlines and the same pale blue-grey fill, `#F0F2F8` in light appearance. The parameter list stays outside the heading card; each row has its own outline and tint. Use the owning dark counterpart. |
| Zorro result | Preserve comic frames, serif headings, palette and illustrations. Use a comic speech bubble for Zorro's short result message when that message is truthful. Retain the three circular Copy/Share/Save dock actions, with Copy primary. Do not turn Zorro into Clear with different colours. |
| Opening | Group the explicit Web, Tor and Browser commands. They start their respective opening flows; do not add a second Open button after this row. Browser means another app; its Info explains that app's control of its connection/privacy and the approved in-app fallback. When local classification fixes the route, show only the applicable Tor or I2P action. Keep the original later confirmation, consent, Start/Load and admission gates. These are per-visit commands, not changes to the saved default. |
| Parameters heading | The title/chevron toggles the source list; Info is a separate target. Start expanded for a fresh editor. Retain the same-session choice across recreation. Counts, Undo and Reset remain visible when collapsed. Clearing the edited output must not block access to the original occurrences. |
| Parameter rows | Use a light kept/removed tint, written state, occurrence/location and exact key/value. Clear keeps its switch. Zorro uses equally sized smiling/check and X-eyed/minus portraits, retaining the written state and native checked/action semantics. The approved portrait target is 64 dp with a 56 dp frame. Avoid a second Keep/Drop button beside the state control. |
| Parameter explanations | A short reason and chevron open the existing full reason sheet. Do not add a repeated Info button to every row or invent a dictionary of arbitrary parameter meanings. Explain the actual bundled rule or manual/default choice, including duplicate/fragment distinctions and the rule's actual first-occurrence policy. A default drop is not proof of tracking. |
| Help and spacing | Keep Help inside the surface it explains, aligned with its heading and the other Help column. The approved Cleaning Help face is 28 dp, glyph 18 dp and hit target 48 dp. The pencil is a separate full 48 dp edit control. Balance visible top/bottom space at normal and 200% text. Retain the 14 dp gap before the first parameter row, 12 dp between rows and the rows' 14 dp horizontal/12 dp top insets in phone and wide layouts. |
| Clear empty state | Match Home's link-entry panel (`Link` label, outlined field with `https://...` hint, full-width outlined Paste, clipboard note and full-width filled Clean) while retaining the three-step introduction. Tapping Clean on an empty Home stays on Home with the inline empty-input refusal; confirmed Clear from a Home-opened Cleaning screen returns to cleared Home. Clear keeps Clean disabled while empty on standalone entry; Zorro retains its enabled command and explicit empty-input refusal. Do not silently give the skins identical admission behaviour. |
| Zorro empty state | Match Home's link-entry panel (`Link` label, field, full-width outlined Paste, clipboard note and full-width filled Clean) while keeping the yellow mascot backdrop and bulb Tip inside its comic bubble. Use the compact side-by-side composition at normal text and the approved full-width stacked bubble when the reading column becomes narrow at large text. Preserve the original Other ways in instructions. Hide that panel as soon as entry contains text, before Clean; show it again when entry is cleared. The result dock is hidden in entry mode. |
| Cleaning navigation | Clear retains its Guide, Settings and Clean/Saved/Visit/Library navigation. Zorro uses Back, title and a comic Menu with Home and Guide. Back may return to another app; Home returns to the existing Home and draft. Do not restore an ambiguous decorative Home portrait, duplicate Home command or unrelated menu entries. |

Undo restores the last editing step. Reset reapplies cleaning rules to the original link, replacing manual choices and direct output edits. Original link reveals the source and retains its explicit editing path. These are different operations; there is no Redo. Keep the short visible labels and fuller spoken context:

| Action | English | Czech | Spanish | Russian |
|---|---|---|---|---|
| Undo | Undo | Zpět | Deshacer | Отменить |
| Reset | Reset | Výchozí | Restablecer | Сбросить |

Use the approved Czech wording “Uložená pravidla webu ponechají potřebné parametry.” It identifies rules stored by the app; it does not mean the website controls the user's selection. Info and clipboard notices must name the actual localized button, with its role distinguishable in speech. Paste remains the explicit clipboard read on this screen. The user declined a separate Copy full action. C01 does not authorize a new copy flow, smaller admitted inputs or a selection rewrite. Distinguish realistic app defects from platform behaviour and synthetic benchmark costs before proposing a fix.

Preserve bounded, scrollable URL viewports, exact text and native editing/selection. Cleaning currently allows up to five visible lines and fewer in a short usable viewport. This is a scoped composition, not a universal line-count rule or permission to reduce admitted URL sizes. Optimize the ordinary 100% composition. Keep 200% usable through reflow and scrolling rather than smaller text. Reflow complete localized actions within their available pane. Keep a wrapped last row balanced; retain the wide composition rather than stretching a phone layout across the window.

### Lessons verified while implementing Cleaning

- **Check every entry and return path.** A correctly rendered typed result can hide a wrong incoming/resumed state. Verify visible labels, spoken labels, icons and the actual dispatched action together, with both saved Tor defaults. Give those labels one presentation owner; a legacy resume binder must not overwrite them.
- **Close the editing step when another control is used.** Info and Menu count too. Do not rely on touch-mode focus moving, a dialog taking window focus or a best-effort focus request on dismissal. Preserve the existing Undo owner; opening help adds no history entry.
- **Keep view disclosure separate from value admission.** A source list remains readable when the edited output is empty or unsupported. Keep dispatch refusals with the dispatch command.
- **Move accessibility semantics with the interaction.** If the heading text is excluded to prevent duplication, the reachable disclosure parent must carry the heading, action and expanded state. Keep its Info button independently reachable.
- **Measure actual gaps after inclusion.** An XML include can override the included root's margins. Check header/list spacing, row insets, painted alignment and both width layouts; a declaration alone is not proof.
- **Audit references after shortening labels.** An existing sentence can still name a removed button. Use the exact runtime caption, not a copied translation of a former name. Check all four languages.
- **Verify review advice against the approved design.** The proposed Open-only correction was withdrawn after the Tor/I2P references and later confirmation owners were checked. Keep the observed defect separate from an unsupported prescribed fix. Adapt obsolete test expectations without dropping exact-output, consent, cancellation, no-replay or saved-preference checks.
- **Keep evidence scopes honest.** Distinguish approved drawings, actual host renders, lifecycle assertions and device/TalkBack proof. Settle capture scrolling and label the viewport/focus state. Preserve failed-before/passed-after checks. Review a bounded correction within its Activity/dialog context; do not restart a whole-project audit or rerun unchanged builds merely because visual approval arrives.


## Zorro illustration backdrops: approved direction, 2026-11-15

The owner approved the puzzled no-results portrait and asked to apply role-based
backdrops to already approved layouts. This authorizes updating the mockups;
it does not authorize app implementation or an independent review. Preserve the
approved originals and show the resulting preview revision before review.

| Illustration role | Backdrop |
|---|---|
| Neutral information and guidance | Muted parchment `#C7B790`, round |
| Warning or caution | Amber `#D5AC62`, comic burst |
| Error or refused operation/category | Coral `#CC9486`, octagon |
| Menu destination or sorting choice | Blue-grey `#9CB3C1`, rounded tile |

Use the role of the illustration in its current context, not just its filename.
Keep the existing written state, warnings and recognizable props; backdrop color
is not the only cue. This is a small decorative surface behind Zorro, not a new
button, whole-screen tint or reason to change a speech bubble. Preserve the
costume, expressions, framing, controls, text and layout. Branding and existing
keep/remove state controls retain their own approved treatment.

The owner rejected a visible strip of backdrop below a straight-cut chest. Give
the torso and backdrop one continuous lower edge; do not leave background peeking
out beneath the crop. Keep hands, hats, documents and other meaningful props
visible. The no-results Zorro is puzzled, with a hand holding his hat/head, rather
than smiling. These drawings do not establish native contrast, TalkBack or AAA
conformance; retain the ordinary approval and validation gates.

## Zorro Dark speech bubbles

Use light gray `#E4E2DF` for the body and tail of neutral Zorro speech bubbles
across the theme. Use dark ink `#1C1517` for the text and icons inside the bubble
and muted tan `#A8977E` for the outline. Keep the approved bubble shape, layout
and artwork at both 100% and 200% text scale.

Keep existing dedicated bubble colors for error, failure and warning states.
Use the neutral treatment for states that already use a neutral bubble. Apply
this rule to Zorro's speech. Other panels and portrait backdrops follow their
existing rules.

## Saved: approved decisions, 2026-11-15

These decisions cover the Saved list, Add/Edit and Import/Export with their connected menus, dialogs and states. Their proposal pass is approved. Native implementation has separate resulting-preview approval before a single topic-level review; do not start a reviewer after each small alignment correction.

- Retain the original list/search/card character. Keep topic and timestamp separated; stack the metadata into complete rows when the actual text no longer fits. Use Back, title and overflow in both skins, with the same menu order: Home, Add, Import/Export, Sort, Settings. Clear uses utility icons; Zorro uses approved task-specific portraits. The record overflow remains a separate menu for Visit, Copy, Edit and Delete.
- Topics is a bounded, scrollable **multiselect** dropdown. A single-choice replacement would lose a feature. Keep the original topic grouping and offer the approved name/time sorting modes without changing records, timestamps or the transfer format. Do not infer saved sort preferences from an illustration.
- Clear’s editable Topic field uses one outline and the Material field’s internal dropdown action. Do not wrap it in another outlined container or place a second arrow beside it. Check the floating label, arrow alignment and full touch target at100/200% while preserving free typing and topic selection.
- Distinguish a genuinely empty book, no matching filters and unreadable storage. A storage error does not mean data was deleted. Keep the explicit retry and Import/Export entry; the transfer owner checks storage itself. Disabled Add retains its reason.
- Keep required Name/Link prominent, optional Topic/Description in their own disclosure, and exact long values inside bounded scrollable fields. In Edit, keep one outlined Delete above Save in the fixed footer, with a12dp gap; Add has Save only. Confirm deletion of the stored original, never an unsaved edited URL. Preserve competing drafts and replace Zorro's normal guidance with the contextual failure speech rather than stacking another explanation below it.
- Show Import and Export as distinct flows: analyze/select/confirm Import; prepare Export locally, then choose its destination, then report completion only after successful write/close. Keep results separate from entry choices. Explain cloud-provider access without claiming pURL opens saved websites.
- Preview all six row classifications plus unsupported-field count before any write. Unsupported fields are skipped, not a blanket refusal of an otherwise valid record. Put explanations behind the agreed plain question-mark help control. Keep original selection and atomic transaction owners.
- Presentation must reflect the operation's actual state. Waiting can still be cancelled; accepted saving cannot. Preserve incomplete-export, retained-worker and lost-feedback warnings. Unknown feedback does not establish that an earlier authorized import failed. Do not invent percentage or remaining-time estimates.
- Use contextual Zorro expressions and approved role backdrops: puzzled cancellation has the Warning burst, genuine errors use the Error treatment. Keep speech bubbles aligned and the continuous portrait/backdrop edge. A normal empty state is not an error.
- In the approved stacked large-text Saved message component, center Zorro horizontally above the bubble and align the top tail beneath him. Keep the text left-aligned, existing dimensions and the normal side-by-side composition. This does not reposition standalone editor/list speech layouts or menu portraits. Resulting native previews need approval before review.

### Saved verification lessons

- Alphabetical sorting follows the selected app language. Retain a theme-visible check and its spoken selected state.
- Check the empty-suggestions case as well as populated dropdowns. Keep free typing; an unavailable chooser must not open a blank modal.
- When an operation fails, its heading and consequences must match Import versus Export. Check both directions, including preparation before any file is written.
- A storage failure must reveal recovery controls, dismiss an obscuring menu, and give disabled menu actions a visible state and accessible reason.
- Preserve wider-screen navigation when replacing a phone composition. Verify the visible menu and real scrolling gestures; a hidden proxy or compiling test source does not establish reachability.
- Apply the themed background before final container padding. Inset drawables can replace that padding. Measure the clear gap from the painted border to cards and the fixed footer at100/200%, not just from the View edge.
- Every newly bounded text field needs an ordinary-drag check through the Activity root while its outer form can scroll. Direct child dispatch does not test interception; retain native selection, editing and edge handoff.
- Check warnings across delayed and returning states, not just the initial decision. A slow operation must retain its current cancellation consequence. Success copy must distinguish newly added records from preserved existing ones.
- After approved wording or node changes, update the native acceptance paths too. Verify that tests reach the original data, exact-byte, cleanup and no-replay assertions instead of stopping at obsolete presentation checks.

- When replacing a status layout, move its polite accessibility semantics to one current status owner. Repeated unmatched keystrokes must not hide and re-show the same status or steal Search focus. Check phone, wider and responsive fallback layouts; host node properties do not prove installed TalkBack speech.
- Inventory original behavioral tests when replacing controls. Port successful filtering through the visible dropdown, retaining All/subset, null/empty-topic and search intersection assertions. New galleries or failure-only fixtures do not replace those checks.
- Cover lost feedback separately for Import and Export as well as active/delayed/cancelled outcomes. Use the saved operation direction; an unknown Export can leave an incomplete destination file and must not claim that bookmarks changed. Never replay provider work to resolve presentation uncertainty.

## Rules across screens

- **Lead with the user's task.** A first-time user should see what this screen is for, what is happening and what to do next. Give optional diagnostics and background a secondary place. Split long setup sequences into meaningful steps with an explicit final action. Preserve drafts and a clear way back.
- **Write for the decision in front of the user.** Prefer one familiar verb when the heading or selected item supplies its object: Edit, Replace, Delete, Cancel, Load, Enable, Disable. Remove decorative ellipses. Keep a qualifier when ambiguity would change the user's decision, especially internal versus external browsing. Give spoken labels enough context to distinguish repeated actions.
- **Keep explanations short.** Use short sentences and one instruction at a time. Put recommendations in the introduction. When help refers to a button, distinguish its exact localized label from the surrounding sentence. Translate meaning independently in English, Czech, Spanish and Russian. Check actual words with runtime substitutions.
- **Identify button labels in prose and speech.** Name the control before explaining its effect: `The “Open” button prepares I2P.` / `Tlačítko „Otevřít“ připraví I2P.` Avoid a bare button verb followed by an explanatory verb, such as “Otevřít připraví…”. Quotes or bold alone may not make that distinction audible. Keep the button itself short; “button” belongs in the explanation. Use the exact current label without changing or inflecting it, write natural sentences in all four languages, and check the complete sentence with TalkBack.
- **Group actions by purpose.** Related buttons should share a baseline, padding and deliberate visual weight. Give paired peer actions balanced widths. Center a wrapped group and its last row. Full-width buttons with margins can suit a narrow screen. On wide screens keep the group within its content column. Avoid both a cluster stuck to one edge and giant buttons stretched across unused space.
- **Structure long screens with section widgets.** Give each logical section its own themed container, keeping related rows and fields together with clear gaps between sections. Follow Clear's card language and Zorro's comic-panel language. Avoid an unrelated box around every row or unnecessary nested borders. This is not permission to change an already approved layout or force both skins into one composition; show the proposed change first.
- **Use icons consistently.** Related text actions generally use icons on both or neither. A lone decorative logo beside Online adds noise. Icon-only commands need distinct glyphs, accessible names, keyboard focus and generous targets. Place contextual Info inside the surface it explains with a recognizable themed button background. Keep it away from switches and command groups when it explains the screen as a whole.
- **Adapt the composition.** Measure the available pane after rails, insets, keyboard and margins. Reflow columns, place Details underneath or use a sheet when needed. Center short compact introductions where they read well. Long legal text, editable values and lists need predictable reading alignment. Preserve useful breathing room. Avoid accidental gaps, clipped words, missing padding and global size reductions. A wide window alone proves nothing about a fold or hinge.
- **Preserve each visual language.** Use Clear’s cards and controls and Zorro’s own shapes, palette, illustrations and emphasis. Use a comic bubble for speech attributed to Zorro. Render ordinary app instructions as app text. Align the icon vertically with its content. Check the whole bubble, including background, tail, dark-mode brightness and text contrast.
- **Make state and consequences visible.** A selected item is a state, not a second button. Retain a non-colour cue and announce selection once. Distinguish status from an action. Say why a capability is unavailable and give the next possible action when known. Keep mandatory warnings and consent at the decision. Put optional detail one tap away and preserve its full accessible text.
- **Distinguish capability from availability.** Use “unsupported in this version” for an unimplemented feature. Use “unavailable” for a supported feature blocked by current conditions, explaining the reason when known. Keep “not tested”, “unknown” and “failed” distinct. Explain what an external status reports and what it does not verify; Android reporting a VPN is not a test of its protection.
- **Design for accessibility at the outset.** Keep readable theme contrast, visible focus, complete text and at least 48 dp interactive targets. Check focus order, modal titles, scroll reachability, dismissal and return focus. Bound long editable or selectable values while retaining the full value, native selection and scrolling. Verify the real viewport at normal and 200% text. Host previews alone do not establish TalkBack speech or AAA conformance.

## Recurring problems by screen

| Screen | What to preserve or correct when touching it |
|---|---|
| Cleaning | Follow the [approved Cleaning decisions](#cleaning-approved-decisions-2026-11-14): preserve each skin, explicit Web/Tor/Browser flows, collapsible Parameters, one state control per row, contextual Help and existing feature owners. |
| Visit and I2P | Say where Open goes and which route the address requires. Distinguish preparation, Start and Load. A newcomer should understand onion and I2P entry. Put optional explanations in contextual Info and alternative tools in a bottom sheet. The owner requested matching full-width primary and Tools buttons for this Visit revision. Preserve that scoped choice without applying it to every screen. Prefer concrete names such as “I2P adresy” and “Offline archiv”. Keep route, DNS and consent warnings accurate. |
| Viewer and snapshots | Give the page the viewport. An import panel must not squeeze an already opened snapshot to the top. Keep a short safety summary, Details, Links and access to reopening. Check the real picker opens and Back returns once. Keep summary and helper text readable in dark mode. |
| JavaScript decisions | Use Enable and Disable in context. Put the recommended choice in the native dialog introduction. Preserve the full warning, consent and visible compact disclosure. |
| Inspector and debugger | The owner accepted the direction of commands in one line and requested balanced alignment, Help away from the switch and command group, and clear TalkBack labels. Preserve ordinary and reminder target identities and Run/response-side Drop consequences. The prepared request-first card, view picker, header arrangement and switch position remain unapproved. The owner rejected the whole assembled screen. Show a new example before changing its hierarchy or treating any latest gallery as an approved baseline. |
| Saved and bookmark editor | Balance Visit and Copy. Use the overflow for record actions and keep Delete confirmation. Make every menu item reachable in landscape at 200%. Distinguish required fields from optional Topic. Preserve Import/Export access on storage error and retain competing drafts on conflict. |
| Trusted I2P names | Use Edit, Replace, Delete and Cancel in context. Explain which name changes. For a valid changed draft, Replace opens and announces the old/new review. Accept authorizes the write. Cancel restores the draft. Unchanged input receives its existing refusal. A long destination must not consume the whole screen. Cancel returns to the same draft. |
| Library and sharing | Lead with the next available task. Distinguish empty, unsupported and failed. Stage selection, optional details, preview and explicit action. Keep the Keep/Discard pair balanced and ordering actions padded. Explain real restrictions briefly, including provider and scanning limits. |
| Guide, Settings and About | Teach practical cleaning, routing, archive and debugging tasks using current themed visuals and actual button names. Apply appearance changes when safe and explain pending changes. Keep licence texts available offline with Close outside the scroller. No cross-promotion or email. Use the project GitHub and approved Bluesky contact. |

## Lessons from failed implementation and evaluation

Read both skins' reference designs before choosing a shared helper. A helper must preserve their distinct appearance and accepted actions.

Inspect the bounded viewport and the whole screen, including the artwork, panel outline and visual hierarchy. Text fitting and reachable buttons alone do not establish usable design. Keep explanations coherent and avoid repeated status, duplicated URLs and competing emphasis.

Use the actual rendered layout to resolve sizing questions. A full-content image, browser reconstruction or arithmetic estimate can hide clipped controls, short landscape height and internal scroll problems. Allow useful scrolling; an invented requirement that every control be visible at once can damage the layout.

Verify each reported failure against the app's real state and its test fixture before changing production behavior. Keep test-artifact findings distinct from user observations. Check both skins even if one cell fails. Capture enough source and artifact identity to identify the revision, package and configuration actually tested.

If numeric comparison is requested, give explicit scores for both originals and the edited screens using the same stated rubric, scope and evidence. Keep historical scores attached to their original revisions. Never invent previous scores or substitute a JavaScript-only result for a whole-Activity assessment. The owner's rejection takes precedence over a favorable score or passing check.

Keep the approved Activity and its connected surfaces as the unit of work. Respect round limits and review authorization. Stop for the required decision when a cap is exhausted. Avoid restarting a whole batch to fix one bounded issue.

## What to show the owner

Present the whole Activity with its connected decision surfaces. Label skin, appearance, locale, viewport and font scale separately. Compare to the approved design. Show the first viewport and the scrolled state if actions depend on scrolling. Check empty, populated, disabled, error or reminder states when the change affects them. Record what a user can actually read, reach and activate. Keep a reported defect, a test artifact, a proposed correction and an approved result distinct.

## Walkthrough decision index

Snapshot date: 2026-11-13. The following entries preserve the scoped dispositions from the W01–W80 walkthrough. They describe the planned response or investigation, not proof of completion or approval.

- **W01** Return to the existing Home owner without changing external-entry Back or duplicating drafts.
- **W02** Retain the successful current-package controls. Reopen the historical Library refusal only with a current cause.
- **W03** Close the promotion report for the publication source. Identify the installed package during artifact verification.
- **W04** Remove email from both About screens and verify the prepared GitHub and Bluesky bindings in the intended APK.
- **W05** Give Clean and Visit primary positions on Zorro Home.
- **W06** Test whether a new user can identify a task from the hierarchy. Visual density is user evidence.
- **W07** Offer task-based Guide topics. Inspect the specific illustration before replacing artwork.
- **W08** Keep the successful Library launch as a control. Improve the hierarchy of its empty state separately.
- **W09** Give Exit a recognizable action treatment while keeping it secondary.
- **W10** Use the existing explicit Visit flow from Zorro Home. Clear already has Visit navigation.
- **W11** Keep idle/saving/pending/error status truthful. Follow U-3.6 in the checkout being changed. Canonical main currently requires visible safe-boundary deferral when immediate activation would disrupt work. The composed UX worktree records the approved 2026-11-10 Apply/Cancel amendment with existing safe-stop ownership and fallback deferral. Do not port that amendment or behavior through this rules document.
- **W12** Distinguish in-app Visit from the Browser command; explain where Direct goes and when special routes stay inside pURL.
- **W13** Show ordinary default and per-visit override only when their distinction matters.
- **W14** Balance wrapped route actions within the available pane. Keep complete text and touch targets.
- **W15** Make Detail meaningful when rows are already shown. Preserve its field-closing behavior while editing.
- **W16** Give Czech Undo and navigation Back distinct names.
- **W17** Remove repeated reasons while preserving the distinction between site rules and manual overrides.
- **W18** Shorten Edit within Original; keep its accessible name distinct from editing cleaned output.
- **W19** Identify required Name and URL and optional Topic. Retain validation.
- **W20** Reveal Done with the Original editor when the keyboard opens.
- **W21** Dismiss the keyboard upon successful Done. Preserve the exact draft and active-edit behavior.
- **W22** Shorten empty-state actions while making Add, Import and the separate Export capability reachable.
- **W23** Deduplicate empty-state actions only after checking everything the toolbar transfer entry opens.
- **W24** Lead with the Library task. Keep actual scan status and residual-risk disclosure at required stages.
- **W25** Describe the Android local-only picker request accurately in Czech, including provider control.
- **W26** Give an untouched URL a neutral state. Keep the approved invalid/unsupported action states.
- **W27** Correct Czech no-topic grammar in group, filter and row.
- **W28** Correct the Czech Visit spelling in both skins.
- **W29** Split live transfer into direction, setup, review and explicit action within the existing session.
- **W30** Keep required protection limitations beside the switch. Put optional background in Details.
- **W31** Bound selected Destination presentation while retaining full exact value and accessible comparison.
- **W32** Show the effective in-app route and name the actual Visit action.
- **W33** The later approved Visit revision removed the ambiguous focus-only I2P shortcut. Enter .i2p addresses in the shared address field and use explicit Open. Tools opens the separate I2P-address editor. Input and classification never start the router. Preserve this outcome rather than restoring the old shortcut.
- **W34** Lead the empty Library with its next available action. Keep quota and failure details accessible.
- **W35** Investigate Material field announcements in both Official and Custom states with TalkBack before editing.
- **W36** Render the effective route on input/edit/restore; distinguish route classification, admission and readiness.
- **W37** Assess the disabled Load affordance separately in the empty snapshot state.
- **W38** Separate setup from final Connect; preserve visible disabled Receive later and its explanation.
- **W39** Report what the cleaner found about parameters. Avoid implying a broader privacy judgment.
- **W40** Drop the overwritten debugger placeholder from active copy work. Check reachable I2P refusal messages individually.
- **W41** Give route/privacy facts priority within Details and group diagnostic limits separately.
- **W42** Translate reachable refusal states into actionable language, retaining distinctions between causes.
- **W43** Drop the unused live-capture message from copy work. Improve the reachable Library closing notice.
- **W44** Shorten only labels that are verbose after runtime substitutions; preserve record-specific spoken labels.
- **W45** Inspect painted Visit/Copy alignment on Zorro and compare Clear at matched settings before adjusting.
- **W46** Present unsupported input before clean/parameter status. Preserve manual output and local text actions.
- **W47** Close duplicate browser entries as a two-package installation artifact.
- **W48** Return Zorro Cancel to the editing position and draft that initiated review.
- **W49** Keep exact Names comparisons reachable with predictable decision placement. Preserve Zorro's mapping-only reading gate.
- **W50** Observe the first settled review and focus before changing it. A host frame scrolled to top is insufficient.
- **W51** Check first visible and reachable debugger commands at short landscape heights before moving commands.
- **W52** Make tall prompt decisions discoverable while retaining full warning, URL and Cancel.
- **W53** Shorten reachable Viewer recovery/script labels where their different effects remain clear.
- **W54** Balance Library decisions and give the preview room while retaining required warnings and quotas.
- **W55** The bookmark-specific P-062 source correction exists in the bookmark and composed UX worktrees. Canonical main still uses the earlier nested-list layout in this snapshot. The bookmark ticket records manual acceptance and integration as pending. Preserve the prepared implementation and its evidence in the matching checkout. Verify first/last checkbox changes and exact subset import when affected. Identify the linked bookmark-selection ticket by path; a separate licensing/signing ticket also uses P-062.
- **W56** Reduce optional server prose and check Save/Restore styling at the actual viewport.
- **W57** Clarify I2P Load status. Preserve the dock command's additional paused-work handling.
- **W58** Make the I2P identity explanation readable with large Czech text; keep consent unchecked and explicit.
- **W59** Label the duplicate-conflict action for editing the existing record. Retain the competing draft on return.
- **W60** Use a short cancellation label accurate for loading, navigation and recovery states.
- **W61** Lead mailbox errors with the specific correction, preserving all validation and failure outcomes.
- **W62** Use input-neutral Czech wording for HTML/MHT. Scope image explanations to relevant preview states.
- **W63** No storage leak was confirmed. The 65,536-byte delta is consistent with the deliberately charged process pool; historical allocation identity and retirement remain unproved. Preserve charges and ownership. Any further disposable-fixture investigation requires its own selected scope.
- **W64** Use Paste for the explicit clipboard read; keep entry free of implicit clipboard access.
- **W65** Distinguish bookmark creation from archive export with short visible labels.
- **W66** Use distinct setup and final transfer verbs. Keep exact route, content, server and explicit consent.
- **W67** Correct selected/imported counts in both Czech contexts, including plural forms.
- **W68** Label selected images as items; reserve Add for candidate actions.
- **W69** Identify the invalid metadata field. Keep separate handling for invalid text and empty selection.
- **W70** Give ordering controls adequate painted padding and contextual short Up/Down labels.
- **W71** Balance Keep/Discard in the pane. Keep destructive emphasis, full review and keyboard order.
- **W72** Use one primary task per view. Keep required warnings adjacent and supplementary help reachable.
- **W73** Stage long workflows within the current owner. Verify Back, cancellation, recreation and no replay.
- **W74** Adapt Zorro tools to measured space and task priority. Existing code already conditionally stacks tiles.
- **W75** Evaluate the single icon in the JavaScript choice without weakening the explicit recommended-off message.
- **W76** Clarify Viewer Load and script state while preserving distinct debugger and form-consent behavior.
- **W77** Use concise Copy in the wide selected-record pane with full spoken context.
- **W78** Make browsing discoverable on Zorro Home and distinguish Tor/onion from I2P Start then Load.
- **W79** Explain missing consent at the control; distinguish missing Receive code. Retain the final explicit confirmation.
- **W80** Localize originating menu labels and align Guide references. Describe cleaned-link copying without implying a cut.
- **M01** Snapshot helper contrast / Zorro tip panel too bright. actual old isolated Nokia dark/day mismatch confirmed; scoped helper semantic pair source fixed; 16 host contrast cells pass; changed-device artifact check pending
- **M02** Tools labels: Offline archiv / I2P adresy; short, clear counterparts all four languages. source implemented all four languages; actual Visit/Info host controls pass; current artifact native gate pending
- **M03** TalkBack activation mismatch / reported Zorro crash. No recorded process crash; normal finish. Native/injectedtouch/keyboard controls pass. Do not invent crash fix; retain uncertain activation observation.
- **M04** Previously reported Zorro parameter Why glyph looks smaller than Clear. Recorded existing observation only. Both trigger targets are 48dp. Source artwork/inner padding differ by skin; no functional accessibility defect or need for a new layout is established. Preserve the styles rather than inventing a new issue.

## Sources and status

Tracked original inputs are historical design anchors. Later explicit approvals govern their specific changes. Local evidence under .scratch preserves reports and prepared or rejected revisions; it is unavailable in a fresh public clone and grants no new approval. Historical Home/walkthrough branch status describes the inspected 2026-11-13 snapshot. The Cleaning section records the later 2026-11-14 approvals and verified lessons; it does not establish runtime or integration completion. Recheck the active SPEC and later decisions before implementation.

- Selected presentation inputs (local `P-054/README.md`)
- Clear design (local `P-054/option-b-clear-cards/DESIGN.md`)
- Zorro design (local `P-054/option-e-zorro/DESIGN.md`)
- Approved editor D-2 amendment (local `P-054/screen-reviews/editor-approved-d2-amendment-handoff.md`)
- Tracked Trusted names controls (local `../verification/P-054-trusted-names-controls.md`)
- [Canonical U-3.6](../SPEC.md)


## Settings: approved batch, 2026-11-24

The owner approved Settings proposal v2, implementation and the corrected native preview batch on 2026-11-24. Later visible corrections still require their own resulting-preview approval before re-review. This is a Settings-scoped composition, not a global palette or navigation change.

- Group the seven landing entries into Connection and App. Browsing, Appearance and Screen protection are focused pages; Language and Guide/About/Exit use themed bottom sheets. Keep all original feature destinations and Back.
- Clear keeps its rounded card/blue utility language. Light Zorro uses white/off-white comic panels against parchment; dark Zorro keeps its own palette. Give Info widgets and sheets distinct theme-aligned surfaces.
- Appearance uses very mild alternate table rows. Radio marks selection; stripes do not. Zorro's message is above Style and Mode. Preserve independently remembered modes and deferred activation/write-failure ownership.
- Zorro guidance, contextual Info and successful server feedback use approved role-specific artwork with a speech bubble. At large text, place the same illustration above the bubble; retain readable text and the aligned tail. Do not turn ordinary labels into mascot messages.
- Use drawn selector chevrons rather than font glyphs. Official/Custom labels stay short. Retain original bounded fields, exact effective addresses, admission, atomic Save/Restore, pending/failure states and Zorro's saved composition. Successful feedback comes from the save owner.
- Keep complete localized protection warnings next to their switch. Other complete setting/provider warnings remain in contextual Info, with Close outside the scroller. Help retains the 28dp face/18dp glyph/48dp target distinction.
- Preserve the existing Clear wide navigation and already approved Nym child screens; opening Settings grants no route, consent or connection authority. Host previews and contrast measurements do not establish universal AAA or native TalkBack acceptance.

### Settings fidelity checks

- Match the approved component geometry, not just the View's minimum size: painted switch track/thumb/tick, masthead rule, overflow shape, row dividers, field labels and selector corners all matter. Keep native checked, editing and accessibility semantics.
- Preserve existing state information within the row it describes. A known I2P count and saved server mode belong with their own navigation labels. Do not invent zero while the count is unknown. Visible replacement feedback needs one live announcement owner.
- Measure the actual available window for short-window/keyboard reflow. Keep the server Save area inline under the existing short-height criteria and pinned in the approved tall-phone layout. Reflow must not reset a draft or change admission.
- Info has one content scroller and a separate Close footer. Avoid stacking framework dialog chrome and repeated container insets. Capture the actual inner scroller's top and end; a missing bottom image from the wrong wrapper is not an app scrolling defect.
- Compare saved layouts using the same actual mode. Official saved results retain the operator and disclaimer. Custom results must not claim the official operator. Keep short result text and the approved gap between Edit and Restore.
