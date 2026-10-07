# Archive snapshot policy — revised proposal

Current direction: the user selected explicit **Open online** Links-list behavior
on 2026-10-07. See the [B amendment](archive-policy-B-amendment.md) and
[P-035 plan](../plan/tickets/P-035-archive-online-links.md). The exact text below is
historical proposal evidence, superseded by the approved B amendment now in SPEC.
Production implementation and verification remain outstanding in P-035.

Historical status: **proposed, not approved**, 2026-10-07. This document does not amend
[SPEC](../SPEC.md). It supersedes the original amendment in
[P-030](../plan/tickets/P-030-archive-safety.md).

## Recommendation and consequences

Keep imported MHT/MHTML as a script-disabled document, display embedded images,
and open confirmed hyperlinks in a separate ordinary browsing viewer. Do not add
Allow/Disable/Ask yet: [P-030](../verification/P-030-archive-capability.md) found no
interactive benefit from enabling scripts in the tested MHTs. That is a measured
provider limitation, not proof that all MHTs or future providers are inert.

This choice removes standalone HTML import, including its currently working file
base-directory behavior. It also removes archive script consent controls. These
are explicit capability changes requiring the user's decision. Ordinary browsing
controls remain available in the separate viewer; Back returns to the archive
while its Activity remains available. The second viewer is not a separate browser
profile or independent network stack.

The [P-032 partial probe results](../verification/P-032-archive-policy-probes.md)
support the image/network direction on the measured provider, but do not yet
establish accessible hyperlink identification. Two runs were obstructed
by a System UI ANR before tests began. After diagnosis and a bounded runner health
check, the complete current probe class passed; accessibility actions still produced
no navigation callbacks. The exact amendment below remains a draft,
not ready to treat as a verified implementation approach.

The [P-033 current-document probe](../verification/P-033-archive-accessible-activation.md)
found working native button actions but no observable WebView action effects even
with fresh unique nodes. MHT form controls survived serialization but were exposed
disabled. This does not establish safe hyperlink provenance. The current recommended
alternative to evaluate is a native **Links** list with in-document network navigation
refused, or explicitly link-free snapshots. That changes the selection UX and requires
bounded archive parsing analysis and the user's decision. The exact amendment below
has not yet been revised to select that alternative; neither proposal is approved.

## Independent assessment and verification

The user requested this design assessment; it was not a routine pre-review.
Fresh-context Codex CLI agent: `gpt-6-astra`, high effort, thread
`01a115e3-2bc1-7230-ab89-7211fa75d329`, read-only repository snapshot
`/tmp/purl-archive-policy-6rkrf1kj`. It completed successfully and recommended
**the snapshot direction with revised wording before a user decision**. This is
neither user approval nor an implementation APPROVE verdict.

Raw prompt/events/assessment: ignored `.scratch/archive-policy-assessment-1/`.
Assessment SHA-256:
`352fbfd42e07defde8757da88d37dbfc5440e049a88ec09f661e9f34e3298856`.
The snapshot contained the P-031 source subsequently approved and integrated as
`6be43f8`; that implementation review was separate.

The implementer checked each finding against current source, recorded P-030
measurements and the official sources below. Neither researcher nor implementer
ran new runtime tests for this assessment.

| Finding | Verification and disposition |
| --- | --- |
| B-3 exception could also remove Safe Browsing | Confirmed against B-3 and `WebActivity.configureViewer`. Specify the exceptions and retain Safe Browsing. Archive mode already excludes native form forwarding; this is a future policy boundary, not a P-031 regression. |
| WebView blocking alone does not govern app HTTP calls | Confirmed separate settings and adapter path in `getTorWebViewClient`/`printRequestAndCreateCall`. Retain both controls; put archive refusal before adapter, retained responses and native forwarding. No all-process offline claim. |
| A navigation callback is not proof of a clicked hyperlink | Android excludes POST and permits subframe/redirect callbacks; gesture metadata is not element identity. A GET form can encode archived fields into its URL. Accept the requirement to refuse ambiguous navigation; do not claim reliable anchor identification is already implemented. |
| A new viewer may choose a different route | Confirmed `TorActivity.onCreate` reads current global preference for new viewers. Specify inheritance of the archive's fixed route. `NativeFormProxyCoordinator` rejects incompatible routes and releases ownership only after destruction. Preserve that lifetime across both viewers. |
| MHT-only removes real behavior | Confirmed unrestricted picker, direct file URI load, content staging without classification, and P-031's file HTML regression. Explicitly disclose the reduction; require consistent byte-based acceptance rather than trusting suffix/MIME. Recognition does not certify safe content. |
| An HTTP identifier can refer to embedded bytes | Confirmed P-030 multipart fixtures use HTTP Content-Location. Clarify network fetch refusal rather than rejecting embedded identifiers. P-030's image probe already combined native blocking and interception refusal; actual transport and missing-resource observations remained unmeasured. |
| Local files/providers/external schemes were unspecified | Confirmed file access is enabled for import and current navigation is not limited to archive resources. Add an explicit document boundary as a proposed requirement, not a claim of an observed exploit or proven containment. |
| MHT script behavior is provider-specific | Confirmed recorded script denial and capture omissions are distinct. Chromium source also contains feature-enabled MHTML script execution tests. Retain explicit page-script disablement without universal claims about archive inertness. |
| Images, capture omissions and sensitive values are different concerns | Confirmed P-030's image matrix, scripts-off capture omission and retained original input value. Do not fetch missing content at export or call saving sanitization. Size/rendering limits remain unresolved. |

Official sources checked on 2026-10-07:

- [WebViewClient](https://developer.android.com/reference/android/webkit/WebViewClient):
  override/interception callback exclusions and redirect behavior.
- [WebResourceRequest](https://developer.android.com/reference/android/webkit/WebResourceRequest#hasGesture()):
  gesture metadata can be absent even for user-initiated activity.
- [WebSettings](https://developer.android.com/reference/android/webkit/WebSettings):
  separate network, image, script and local-access controls.
- [ProxyController](https://developer.android.com/reference/androidx/webkit/ProxyController):
  app-wide proxy override and completion before loading.
- [Chromium MHTML tests](https://chromium.googlesource.com/chromium/src/+/main/content/browser/navigation_mhtml_browsertest.cc#1054):
  `kMHTML_Improvements` allows script execution in that upstream test configuration;
  this does not establish its availability in the measured Android provider.

## Exact amendment proposed for approval

Append to B-3's first paragraph:

> Imported archives use B-4's script, form and navigation policy. The selected
> Safe Browsing setting and B-2's routing requirements still apply.

Replace B-4's current paragraph with:

> Opening the viewer with a URL selects browsing. Opening it without a URL selects
> archive import. Preserve MHT/MHTML import and MHT export.
>
> Imported archives are local document snapshots. Page JavaScript remains disabled
> regardless of browsing preferences or previous consent. Enable supported images
> embedded in the archive independently of browsing preferences. Missing content
> must not be fetched to complete the snapshot.
>
> Block HTTP(S) network resource loads through both WebView and the application's
> HTTP adapter. Embedded resources may use HTTP(S) identifiers without authorizing
> network access. Archive content must not access unrelated local files or
> content-provider documents, or launch external applications. Navigation within
> the current document may remain available.
>
> An explicitly selected HTTP(S) hyperlink opens only after confirmation showing
> its resolved destination and route. Open a separate in-app browsing viewer using
> the archive viewer's selected route, ordinary browsing controls and its own
> required consent. Start a fresh GET without forwarding archive request bodies
> or headers. Back returns to the archive while its viewer remains available.
>
> Do not forward archive forms, automatic redirects or refreshes, frame loads or
> script-driven navigation as hyperlinks. Refuse ambiguous activation. Network
> content must not replace the archive in its viewer. Subsequent browsing redirects
> follow the ordinary browsing policy.
>
> Preserve B-2's Tor readiness, shared proxy ownership, route-conflict and
> no-direct-fallback requirements. Local snapshot display does not require Tor
> readiness. Refused navigation is not queued; recovery never follows it automatically.
>
> Explain that saving may omit content and state, viewing cannot restore unsaved
> scripts or resources, and archives may retain sensitive information. These
> document controls do not promise all-process offline operation or anonymity;
> B-2's unverified paths remain unverified.
>
> Other import formats, including standalone HTML, must be rejected visibly.
> Apply the same format acceptance policy to file and content-provider imports;
> filenames and declared MIME types alone are insufficient. Import-size and
> rendering-resource limits remain proposed work in the data and archive design.

## Analysis and test sequence before implementation

The architectural change is an immutable archive document policy, established
before loading. It must not be another condition patched into every browsing
callback. Archive controls must remain separate from mutable global browsing
preferences, while transfer ownership, retained staging and shared route ownership
remain intact. Exact component extraction follows the feasibility results below.

1. **Discriminate feasibility first.** The user authorized these probes as
   [P-032](../plan/tickets/P-032-archive-policy-probes.md). In an isolated synthetic device probe,
   combine scripts off, images on, native network blocking and adapter refusal.
   Require visible embedded images alongside zero missing-resource connections;
   include working network observer controls. Cover HTTP Content-Location, base and
   relative URLs, CSS/fonts, frames, media and unrelated file/content references.
   Reuse fresh URI isolation from P-030. Do not substitute adapter counters for
   native network observations or infer universal provider support from one run.
2. **Establish an accessible link selection mechanism.** Compare actual anchor
   taps, image links, keyboard/accessibility activation and `_blank` against GET/POST
   forms, refreshes and frames. Do not use main-frame + GET + gesture as proof of an
   anchor. If reliable selection cannot be established, evaluate explicit app link
   selection or return the capability decision; do not silently ship inert links.
3. **Choose format acceptance and ownership together.** Cross valid/malformed MHT
   and HTML bytes with misleading suffix/MIME labels through both import paths.
   Validate the bytes subsequently rendered, not a mutable external file that can
   change after checking. Preserve existing files and cancellation guarantees.
   Do not grow this into a new general MIME renderer or use classification as the
   network/security boundary. External producer compatibility remains to measure.
4. **Then write the implementation ticket.** Fix archive settings before inspector
   construction/load and across resume/recreation/preferences. Establish refusal
   before adapter/handoff/native paths. Make link confirmation create one fresh
   browsing request, preserving the parent's file lifetime and fixed route. Cover
   cancellation, duplicate actions, destination disclosure, independent consent,
   global route changes, unavailable Tor, proxy conflicts, Back and destruction.
5. **Verify and review.** Meaningful helper tests, focused real UI/device checks,
   affected transfer/Tor/redirect/debugger regressions, full debug suite, assembly
   and lint. Brief correction check, then fresh Astra implementation review; only
   APPROVE permits integration. Use the guarded runner sequentially. Neither this
   assessment nor the previous passing suite proves the proposed policy works.

Alternatives remain: retain current policy (P-031 reliability repair is already
integrated), ship static snapshots with outbound links disabled by an explicit
product choice, or design a separate interactive local-HTML feature. If the first
two probes contradict the proposed boundary or usable link behavior, reassess here
before building compensating workarounds.
