# P-033: Current-document accessibility activation

2026-10-07. Test-only HTML/MHT investigation; production and SPEC unchanged.
API36 x86_64, WebView153.0.8010.36, NVIDIA host GLES/Vulkan disabled.

## Evidence and limits

The new probe uses unique document/action labels, cache clearing through the public
UiAutomation API34+ method, current package/document lookup, focused Activity and
paint/title checks. A native Button in the same Activity must actually increment
its counter. The WebView remains scripts-off with native network blocked and all
HTTP/navigation callbacks refused. This does not measure TalkBack end-to-end or
all providers, and does not independently prove every WebView action was delivered.

First run `local-test-OQjcqUD2`: XML2/2 failures, timestamp12:58:36Z,
mtime12:58:38.273641Z. Both stopped at native button lookup. No current-boot ANR at
admission or final. The test's raw mixed-case Button label was replaced with an
explicit contentDescription identity; Android themes can transform displayed text.
This was a control-harness correction, not an archive capability result. Exact
cause of the original lookup miss was not observed, since the first source omitted
failure-tree diagnostics; those are now retained on failure.

Second run `local-test-keXQrZZN`: **2 tests / 0 failures / 0 errors / 0 skipped**,
XML timestamp2026-10-07T13:03:13Z; mtime13:03:14.535651Z. Both native controls were
found and each click incremented its own Activity's counter to1. Unique document
markers and current controls were found. These prove the controls/identities below
were present; an accepted WebView action still is not proof of a navigation result.

| Document / control | Exposed enabled | ACTION_CLICK | Observable result |
| --- | --- | --- | --- |
| HTML checkbox | true | true | Remained unchecked in a fresh node lookup; no callback. |
| HTML anchor | true | true | No navigation callback. |
| HTML GET-form button | true | true | No navigation callback. |
| Saved MHT checkbox | false | false | Remained unchecked; no callback. |
| Saved MHT anchor | true | true | No navigation callback. |
| Saved MHT GET-form button | false | false | No navigation callback. |

Records include node class, text/contentDescription, window ID, visible bounds,
enabled/checked state and callback lists. HTML controls used window10, MHT window18;
current native click counters and per-document random labels were independently
checked. No accepted WebView action is reported as a working link/form activation.

The saved MIME was reconstructed from ordered synthetic Base64 log chunks and
parsed with Python's MIME parser. Main HTML retains the anchor, form action,
button and checkbox, without `disabled` attributes. The hidden input is omitted.
Thus complete removal of form/checkbox markup does not explain their disabled
accessibility state on MHT load. This is evidence of provider behavior when viewing
the saved archive, not proof of pURL-enforced form isolation or all-producer behavior.
It does not establish why enabled HTML actions produced no observable result.

Raw source/XML/per-test logs: `.scratch/P-033-probe-1` and `P-033-probe-2`.
The latter also holds decoded records, `fixture.mht`, and decoded `serialized.html`.
No further action-flag/workaround iteration was performed after this result.

## Conclusion and recommended direction

Fresh unique identities/cache clearing plus a working native action do not recover
WebView action effects in this probe. Stale previous-document identity is therefore
insufficient as an explanation. WebView/provider action delivery or harness interaction
remains unresolved; do not label accessibility generally unsupported. The checkbox
failed as a WebView action positive, so absent anchor/form callbacks cannot establish
safe navigation provenance. A green investigation class records this limitation.

Together with P032's indistinguishable GET-form/link request flags, these results
leave no established, usable callback/node-based authorization rule for every input
method. Stop trying to turn that uncertain rule into an archive security boundary.

Recommend evaluating an app-owned **Links** list: keep network navigation disabled
inside the archive; extract only anchor destinations from the saved main document
and let the user select a labelled destination in native UI, then confirm/open the
separate browsing viewer. This is an alternative to investigate, not an implemented
or verified design. It avoids requiring WebView callbacks to prove whether a request
came from a hyperlink. It adds a UI step and needs bounded MIME/HTML parsing, URL/base
resolution, format acceptance and accessible native-list validation. Do not extract
forms as links, execute page scripts or fetch missing resources to populate the list.
The simpler alternative is snapshots without outbound links, an explicit capability
choice for the user. Both require exact SPEC approval before product changes.

## Validation

Assembly passed; JVM181/0/0/0 was up-to-date for unchanged JVM code; lint0 errors /
267 warnings. Device class2/0 as above. Health gate admitted a responsive application
window with no current-boot ANR. No later ANR was observed in per-test logs; a final
ANR dump was not captured on this successful run, so this is not a full-boot guarantee.
Pre-emulator admission8435MiB, minimum5359MiB during run; memory-high events occurred,
zero memory-max/OOM. Renderer checked in emulator.log, owned cleanup completed.
No full product suite, other APIs/providers, TalkBack, DNS/UDP/Tor/privacy containment
or new product policy validation. Independent review APPROVE is recorded below.


## Independent review

Fresh Astra/high Codex CLI thread `01a11679-5cb7-7b92-9eb5-b648c298a89f`
returned **APPROVE**, no blocking findings, on patch
`6c98f838f88899e51ebe6a3969410c7e15ab3e99d30ef2c8c467b82b7f65abce`.
The reviewer checked all six raw action records, MIME reconstruction, source/patch
identity and supplied validation. No required check was missing for this bounded
investigation. Its optional aggregate-hash clarification was documented and the
aggregate recomputed; individual probe source matched the retained passing source.
All326 original manifest entries matched after review. No executable changes followed.
This approves retaining the evidence/test, not the unselected Links-list proposal.
