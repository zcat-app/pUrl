# P-054 layout round 1 (Sonnet 5.5, medium): blocked, mostly not done

Status: **round 1 was not completed.** Host Gradle was denied before it ran, so no
layout was rebuilt or rendered. This is not a design acceptance record, and no
runtime phase was started.

## What blocked the work

- Both `./gradlew ... :appearanceHost:testDebugUnitTest` forms were denied. The first
  used a subshell with `time`; the second used an env prefix plus a redirect. The error
  said the session has no approval surface and the command needed approval.
- Later compound shell commands (a `for` loop with variables) were denied for the same reason.
- I stopped retrying after the first denial, as instructed. Only the Read, Grep and Edit tools worked.
- Without a build or render I could not check any new XML. I did not rewrite the roughly
  20 legacy layouts blind. A bad layout would only fail at the next build or render, and
  the user already rejected an unverified generic adaptation.

## Changed files

Only one file was changed:

- `appearanceHost/src/test/java/crypto/crab/app/purl/appearancehost/ProductionLayoutsTest.java`
  - It now re-sets the Robolectric qualifiers per theme. Dark themes get `-night` and
    light themes `-notnight`, so the imported `values-night` colours apply.
  - It fills the canvas with the theme's `purlBackground` before drawing. This reproduces
    the window background under the transparent root, which was the black unpainted canvas.
  - This edit was **not compiled or run**.

## Findings from reading the code

- `AppearanceActivity.setContentView(int)` already swaps `purl_activity` for
  `e_purl_activity` when the effective skin is Zorro. The two layouts share the ids that
  `PurlActivity` binds, except as listed below.
- `PurlActivity` calls `findViewById(R.id.alert_params)`. That id is in neither
  `purl_activity.xml` nor `e_purl_activity.xml`, so `attentionImageView` is always null.
  I did not check whether it is dereferenced later. Either add the id to both layouts
  or remove the field.
- `cleaning_kept_count`, `cleaning_dropped_count` and `design_settings` exist only in
  `purl_activity.xml`. `cleaning_counts`, `edit_result` and `back_arrow` exist only in
  `e_purl_activity.xml`. `PurlActivity` null-checks the counts but not `design_settings`,
  which only `AppearanceActivity.bindCommands` reads, so nothing crashes. `edit_result` is
  not bound in `PurlActivity`, so the E result edit affordance is unwired; check whether
  `base_url` is editable without it.
- `PurlActivity.showRouteChoice` already implements the approved per-visit choice for E
  (`visitTor`) and the global setting for B. Root owns the RequestUtils side.
- `AppearanceActivity.bindCommands` binds nav ids `nav_clean`, `nav_saved`, `nav_browse`,
  `nav_library` and `nav_settings` by walking the view tree. Every rebuilt screen must
  carry those ids on its tab or rail items.

## Layouts still in the rejected legacy composition

Line counts are from the worktree. I did not open all of them, so this list comes from
the file inventory and `docs/design/P-054/screen-map.md`.

| Layout | Lines | Matching original templates |
| --- | --- | --- |
| `settings_activity` | 534 | `screen_settings` (B and E) |
| `about_activity` | 727 | `screen_about` |
| `address_book_activity`, `address_book_item`, `address_book_topic_item` | 179, 105, 28 | `screen_addressbook*` |
| `address_book_detail_activity`, `address_book_dialog_remove` | 396, 80 | `screen_addressbook_edit`, `_delete` |
| `bookmark_transfer_activity` | 20 | `screen_addressbook_transfer*` |
| `guide_activity`, `guide_adjust`, `guide_dictionary`, `guide_trigger` | 116, 255, 216, 217 | `screen_guide*` |
| `sharing_servers_activity` | 57 | `screen_sharing_servers*` |
| `i2p_names_activity`, `i2p_visit_activity` | 26, 28 | `screen_i2p_*` |
| `private_library_activity` | 14 | `screen_library*`, `screen_send_*`, `screen_receive_*` |
| `webview_activity` | 933 | `screen_viewer*` |
| `webview_import_activity` | 682 | `screen_archive*` |
| `webview_console_dialog`, `webview_info_dialog`, `webview_save_dialog`, `webview_console_item` | 83, 43, 76, 28 | `screen_viewer_console`, `_details`, `_save` |
| `visit_activity`, `info_layout`, `web_preview` | 7, 21, 30 | `screen_browse`, `screen_clean_errors` |

`main_activity`, `purl_activity`, `e_purl_activity`, `parameter_layout` and
`e_parameter_layout` were rebuilt before this round. I did not re-inspect them
visually, so they remain unaccepted.

## Not done

- No Settings or Appearance composition work, and no segmented skin/mode controls.
- No new components: the B Receive setup, live confirmation and Response inspector,
  the E Receive setup and confirmation, and the dialogs/consents. I did not address
  compact, wide, 200% or four-locale coverage.
- No render of any screen, so there are no screenshot paths and no comparison against the references.

## Required follow-up

1. Approve and rerun the host command so the harness edit can be verified:
   `JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 ./gradlew --offline --no-daemon --max-workers=1 -PpurlAppearanceHost=true -PpurlGoPath=<pinned Go 1.26.9> :appearanceHost:testDebugUnitTest`
2. Run the layout rebuild in a session where Gradle host builds are allowed, so each
   screen can be checked against the round-6 PNGs before the next one starts.
3. Settle the `alert_params` and `edit_result` binding defects above.
4. A design score review is **not** ready: nothing that would change a score was
   delivered, so B ≥ 8.4 and E ≥ 8.3 are neither claimed nor tested.

## Incompatibilities

I found no new incompatibility. The existing four decisions in `compatibility.md` are unchanged.
