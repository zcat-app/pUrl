# Archive policy B — approved SPEC amendment

Status: **approved and applied to SPEC**, 2026-10-07; implementation outstanding.
The user authorized independent evaluation, verified corrections and then approval.
Fresh Astra/high found one ambiguity in the implementation plan, corrected after
verification; the exact amendment below needed no change. The actual REWORK verdict,
finding and authorization are recorded in [P-035](../plan/tickets/P-035-archive-online-links.md#independent-proposal-review-and-verified-corrections).
This amendment supersedes the local version-1 and version-2 drafts and is now in
[SPEC](../SPEC.md). It does not establish implementation compliance.

The user selected B: every native Links action explicitly means **Open online**,
with a destination/route confirmation before a fresh request. Clicking within the
snapshot never automatically falls back to online browsing. Resolvable HTTP(S)
links remain eligible even when they point to the source page or contain a section
fragment; no same-document classification is needed for the online list.

The remaining policy text retains MHT/MHTML and standalone HTML import under the
same snapshot restrictions. It does not silently remove HTML support. Scripts,
forms, network resources and neighboring-file access in imported documents must
be disabled; existing HTML behavior depending on those features will change.
Ordinary browsing keeps its controls and cookies. These consequences are part of
the approved amendment below, not inferred from selecting B alone.

Approved addition to SPEC B-3's first paragraph:

> Imported archives use B-4's script, image, form and navigation policy. The selected
> Safe Browsing setting and B-2's routing requirements still apply.

Approved replacement of SPEC B-4:

> Opening the viewer with a URL selects browsing. Opening it without a URL selects
> archive import. Support MHT/MHTML and standalone HTML import as document snapshots,
> and preserve MHT export. Other import formats must be rejected visibly. Apply
> the same byte-based format acceptance policy to file and content-provider imports;
> filenames and declared MIME types alone are insufficient.
>
> Imported archives are local document snapshots. Page JavaScript remains disabled
> regardless of browsing preferences or previous consent. Enable supported embedded
> images independently of browsing preferences. Missing content must not be fetched.
> Block HTTP(S) network resource loads through both WebView and the application's
> HTTP adapter. Embedded resources may use HTTP(S) identifiers without authorizing
> network access. Archive content must not access unrelated local files or
> content-provider documents, or launch external applications. Standalone HTML
> must not load neighboring files merely because its original base directory
> previously made them accessible. These document controls do not promise all-process
> offline operation; B-2's unverified paths remain unverified.
>
> Provide a native Links list of supported HTTP(S) anchor destinations extracted
> from the saved main HTML document. Extract from the same app-owned snapshot bytes
> used for display, without running page scripts or fetching resources. Resolve
> supported relative links from unambiguous saved document and HTML base information;
> omit destinations whose identity cannot be established. Do not list forms,
> resource loads or automatic navigation as links. Explain that the list can include
> hidden links and can omit duplicates, unsupported links or unsaved links. Distinguish
> no supported links from unavailable, failed or limited extraction.
>
> Every Links-list action means opening the live website online, not the saved
> copy. Label the list and its confirmation accordingly. Selecting a destination
> opens an “Open online?” confirmation displaying the resolved URL and route, with
> “Open online” and “Cancel” actions. Listing, selecting, or cancelling must not send
> a request to the destination. Only confirming “Open online” authorizes a fresh
> request in a separate in-app browsing viewer using the archive viewer's selected
> route, ordinary browsing controls and its own required consent.
> Start a fresh GET without forwarding archive request bodies or headers; ordinary
> browsing cookies may still apply. Back returns to the archive while its viewer
> remains available. The separate viewer is not an isolated browser profile.
>
> Refuse in-document navigation to network pages, archive forms, automatic redirects
> or refreshes, and external application launches. Network content must not replace
> the archive. Section navigation activated inside the snapshot may remain local
> where supported without network access; failure must not fall back to an online
> visit. The online Links list may include resolved HTTP(S) destinations pointing
> back to the source page or one of its sections. Do not exclude such destinations
> merely because they refer to that page. Omit destinations that cannot be resolved
> unambiguously; never invent an online origin from a cache filename. Subsequent
> browsing redirects follow the ordinary browsing policy.
>
> Preserve B-2's Tor readiness, shared proxy ownership, route-conflict and
> no-direct-fallback requirements. Local snapshot display does not require Tor
> readiness. Refused navigation is not queued; recovery never follows it automatically.
>
> Enforce a documented finite input limit during staging, before rendering, and
> documented parsing limits before publishing link results, including decoded HTML,
> MIME structure and link counts. Reject unsupported or ambiguous format structures
> visibly. Keep import and extraction off the UI thread, support cancellation, and
> prevent stale results or confirmations
> from opening a destination after its archive has been replaced or closed.
>
> Explain that saving may omit content and state, viewing cannot restore unsaved
> scripts or resources, and archives may retain sensitive information. Opening a
> listed website sends a fresh request using the selected route and can send
> ordinary browsing cookies. The URL fragment is not part of the HTTP request, but
> may be available to scripts allowed in the browsing viewer. Confirmation is not
> a safety or anonymity claim.
