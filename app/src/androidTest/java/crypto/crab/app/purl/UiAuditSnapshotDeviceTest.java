package crypto.crab.app.purl;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import crypto.crab.app.purl.model.AddressBookDatabase;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/** End-to-end producer verification for UiAuditSnapshot on real Android Views, selectors and activities. */
@RunWith(AndroidJUnit4.class)
public final class UiAuditSnapshotDeviceTest {

    private static String apkSha256(Context context) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(Path.of(context.getApplicationInfo().sourceDir))) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) digest.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder(64);
        for (byte b : digest.digest()) sb.append(String.format("%02x", b & 0xFF));
        return sb.toString();
    }

    @Test
    public void producerSnapshotsMatchComplianceEngine() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        final String build = apkSha256(context);
        var previous = SharedPreferencesUtils.getAppearance(context);
        var show = SettingsActivity.class.getDeclaredMethod("showPreferenceMessage", TextView.class, int.class);
        show.setAccessible(true);

        File tempDir = Files.createTempDirectory(context.getCacheDir().toPath(), "audit-bookmark-").toFile();
        var cfgMethod = AddressBookDatabase.class.getDeclaredMethod("configuration", File.class, String.class);
        cfgMethod.setAccessible(true);
        RealmConfiguration tempRealm = (RealmConfiguration) cfgMethod.invoke(null, tempDir, "fixture.realm");
        RealmConfiguration previousRealm = Realm.getDefaultConfiguration();
        Realm.setDefaultConfiguration(tempRealm);
        final File snapshotDir = new File(context.getExternalFilesDir(null), "ui-audit");
        if (snapshotDir.exists()) {
            File[] prior = snapshotDir.listFiles();
            if (prior != null) for (File f : prior) f.delete();
        }
        try {
            // 1. Settings Clear Light: help geometry, back geometry, painted warning, interactive target.
            assertTrue(SharedPreferencesUtils.updateAppearance(context,
                    a -> a.select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            try (var scenario = ActivityScenario.launch(SettingsActivity.class)) {
                scenario.onActivity(a -> assertTrue(a.findViewById(R.id.settings_browsing_open).performClick()));
                scenario.onActivity(a -> {
                    try {
                        show.invoke(a, a.findViewById(R.id.settings_browsing_error), R.string.preference_load_failed);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View back = a.findViewById(R.id.back_arrow);
                    ViewGroup header = (ViewGroup) back.getParent();
                    View title = header.getChildAt(1);
                    ImageButton help = a.getWindow().getDecorView().findViewWithTag("settings.help." + R.id.tor_switch);
                    TextView msg = a.findViewById(R.id.settings_browsing_error);

                    var meta = new UiAuditSnapshot.Meta(build, "settings-clear-light", "sess1", "shown", "device");
                    var snap = UiAuditSnapshot.begin(a, meta, "clear", "light", "settings", "preference_warning")
                            .helpGeometry("help", help)
                            .headerBackGeometry("back_geometry", back, header, title)
                            .paint("preference_warning", msg)
                            .interactive("help_target", help)
                            .interactiveTree(a.getWindow().getDecorView());
                    writeSnapshot(snapshotDir, "settings-clear-light.json", snap);
                    Log.i("UiAuditSnapshot", "SETTINGS_CLEAR_LIGHT=" + snap.toCompactJson());
                    try {
                        JSONObject nodes = new JSONObject(snap.toCompactJson()).getJSONObject("nodes");
                        for (String sw : new String[]{"tor_switch", "js_switch", "safe_browsing_switch"}) {
                            JSONObject n = nodes.getJSONObject(sw);
                            assertFalse(sw + " must not be clipped", n.getBoolean("clipped"));
                            assertFalse(sw + " must not be ellipsized", n.getBoolean("ellipsized"));
                            assertTrue(sw + " label-less switch must pass textFits", n.getBoolean("textFits"));
                            assertTrue(sw + " width >= 48dp", n.getInt("widthPx") >= Math.round(48 * a.getResources().getDisplayMetrics().density));
                            assertTrue(sw + " height >= 48dp", n.getInt("heightPx") >= Math.round(48 * a.getResources().getDisplayMetrics().density));
                        }
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
            }

            // 2. Cleaning Clear Light: real 3-phase restoration + enabled-only selector mutation + transparent stroke check.
            var populated = new Intent(context, PurlActivity.class)
                    .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.org/a?utm_source=1&x=2&y=3");
            try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(populated)) {
                instrumentation.waitForIdleSync();
                final String[] beforeJson = new String[1];
                scenario.onActivity(a -> {
                    MaterialButton share = a.findViewById(R.id.action_share);
                    var m1 = new UiAuditSnapshot.Meta(build, "share-initial", "sess2", "initial", "device");
                    var s1 = UiAuditSnapshot.begin(a, m1, "clear", "light", "cleaning", "populated")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-initial.json", s1);
                    beforeJson[0] = s1.toCompactJson();
                    Log.i("UiAuditSnapshot", "SHARE_INITIAL=" + beforeJson[0]);
                    a.<EditText>findViewById(R.id.base_url).setText("");
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    MaterialButton share = a.findViewById(R.id.action_share);
                    var m2 = new UiAuditSnapshot.Meta(build, "share-changed", "sess2", "changed", "device");
                    var s2 = UiAuditSnapshot.begin(a, m2, "clear", "light", "cleaning", "empty")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-changed.json", s2);
                    Log.i("UiAuditSnapshot", "SHARE_CHANGED=" + s2.toCompactJson());
                    a.<EditText>findViewById(R.id.base_url).setText("https://example.org/a");
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    MaterialButton share = a.findViewById(R.id.action_share);
                    var m3 = new UiAuditSnapshot.Meta(build, "share-returned", "sess2", "returned", "device");
                    var s3 = UiAuditSnapshot.begin(a, m3, "clear", "light", "cleaning", "populated")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-returned.json", s3);
                    Log.i("UiAuditSnapshot", "SHARE_RETURNED=" + s3.toCompactJson());

                    ColorStateList mutated = new ColorStateList(
                            new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                            new int[]{a.getColor(R.color.b_surface_high), 0xFF123456});
                    share.setBackgroundTintList(mutated);
                    var m4 = new UiAuditSnapshot.Meta(build, "share-mutated", "sess2", "returned", "device");
                    var s4 = UiAuditSnapshot.begin(a, m4, "clear", "light", "cleaning", "populated")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-mutated.json", s4);
                    Log.i("UiAuditSnapshot", "SHARE_MUTATED=" + s4.toCompactJson());
                    try {
                        JSONArray arr1 = new JSONObject(beforeJson[0]).getJSONObject("nodes")
                                .getJSONObject("share").getJSONObject("selectors").getJSONArray("backgroundTint");
                        JSONArray arr4 = new JSONObject(s4.toCompactJson()).getJSONObject("nodes")
                                .getJSONObject("share").getJSONObject("selectors").getJSONArray("backgroundTint");
                        assertNotEquals("enabled vs disabled must differ", arr1.getString(0), arr1.getString(3));
                        assertNotEquals("enabled-only mutation must change serialized selector", arr1.getString(0), arr4.getString(0));
                        assertEquals("disabled branch stays identical", arr1.getString(3), arr4.getString(3));

                        // Verify transparent MaterialButton stroke is NOT counted as outlined.
                        share.setStrokeWidth(4);
                        share.setStrokeColor(ColorStateList.valueOf(Color.TRANSPARENT));
                        var sTrans = UiAuditSnapshot.begin(a, m4, "clear", "light", "cleaning", "populated")
                                .actionRestoreState("share", share);
                        assertFalse("transparent stroke must not be outlined",
                                new JSONObject(sTrans.toCompactJson()).getJSONObject("nodes")
                                        .getJSONObject("share").getBoolean("outlined"));
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
            }

            // 3. Cleaning Zorro Dark: 3-row parameter spacing (all rows & gaps) + first-line cue.
            assertTrue(SharedPreferencesUtils.updateAppearance(context,
                    a -> a.select(Appearance.Skin.ZORRO).mode(Appearance.Mode.DARK)));
            try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(populated)) {
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    ScrollView scroll = a.findViewById(R.id.cleaning_scroll);
                    View head = a.findViewById(R.id.cleaning_head);
                    if (scroll != null && head != null) scroll.scrollTo(0, head.getTop());
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View head = a.findViewById(R.id.cleaning_head);
                    ViewGroup rows = a.findViewById(R.id.dynamicLayout);
                    var meta = new UiAuditSnapshot.Meta(build, "zorro-spacing", "sess3", "shown", "device");
                    var snap = UiAuditSnapshot.begin(a, meta, "zorro", "dark", "cleaning", "populated")
                            .spacing("params", head, rows);
                    writeSnapshot(snapshotDir, "zorro-spacing.json", snap);
                    Log.i("UiAuditSnapshot", "ZORRO_SPACING=" + snap.toCompactJson());
                    try {
                        JSONObject p = new JSONObject(snap.toCompactJson()).getJSONObject("nodes").getJSONObject("params");
                        assertEquals(3, p.getInt("rowCount"));
                        assertEquals(2, p.getJSONArray("betweenGapsPx").length());
                        assertEquals(3, p.getJSONArray("horizontalInsetsPx").length());
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
            }

            var invalid = new Intent(context, PurlActivity.class)
                    .putExtra(ViewUtils.URL_TO_PROCESS, "not-a-url");
            try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(invalid)) {
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View icon = a.findViewById(R.id.cleaning_error_icon);
                    TextView msg = a.findViewById(R.id.cleaning_input_feedback);
                    var meta = new UiAuditSnapshot.Meta(build, "zorro-invalid", "sess4", "shown", "device");
                    var snap = UiAuditSnapshot.begin(a, meta, "zorro", "dark", "cleaning", "invalid")
                            .firstLineCue("icon", icon, msg);
                    writeSnapshot(snapshotDir, "zorro-invalid.json", snap);
                    Log.i("UiAuditSnapshot", "ZORRO_INVALID=" + snap.toCompactJson());
                });
            }

            // 4. AddressBookDetailActivity: Edit mode Delete fixed footer + Clear & Zorro D-2 actions + Add mode hidden actions.
            final String seededUrl = "https://example.invalid/bookmark";
            final var record = new UrlRecord();
            record.url = seededUrl;
            record.name = "Audit bookmark";
            record.topic = "audit";
            record.description = "desc";
            record.timestamp = 123;
            assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record));

            // 4a. Clear Light Edit mode: delete_action + invalid_nonempty D-2 actions.
            assertTrue(SharedPreferencesUtils.updateAppearance(context,
                    a -> a.select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            var editIntent = new Intent(context, AddressBookDetailActivity.class)
                    .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, seededUrl)
                    .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
            try (ActivityScenario<AddressBookDetailActivity> scenario = ActivityScenario.launch(editIntent)) {
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View del = a.findViewById(R.id.remove_address);
                    View save = a.findViewById(R.id.add_save);
                    View footer = a.findViewById(R.id.add_footer);
                    var metaDel = new UiAuditSnapshot.Meta(build, "bookmark-clear-edit", "sess5", "shown", "device");
                    var snapDel = UiAuditSnapshot.begin(a, metaDel, "clear", "light", "bookmark_editor", "edit")
                            .deleteActionGeometry("delete_action", del, save, footer);
                    writeSnapshot(snapshotDir, "bookmark-clear-edit.json", snapDel);
                    Log.i("UiAuditSnapshot", "BOOKMARK_CLEAR_EDIT=" + snapDel.toCompactJson());
                    a.<EditText>findViewById(R.id.add_url).setText("not-a-url");
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View save = a.findViewById(R.id.add_save);
                    View visit = a.findViewById(R.id.add_visit);
                    View copy = a.findViewById(R.id.add_clipboard);
                    var metaD2 = new UiAuditSnapshot.Meta(build, "bookmark-clear-d2", "sess5", "shown", "device");
                    var snapD2 = UiAuditSnapshot.begin(a, metaD2, "clear", "light", "bookmark_editor", "invalid_nonempty")
                            .actionStates("actions", save, visit, copy);
                    writeSnapshot(snapshotDir, "bookmark-clear-d2.json", snapD2);
                    Log.i("UiAuditSnapshot", "BOOKMARK_CLEAR_D2=" + snapD2.toCompactJson());
                });
            }

            // 4b. Zorro Dark Edit mode: invalid_nonempty D-2 actions (Save disabled, Visit & Copy enabled & visible).
            assertTrue(SharedPreferencesUtils.updateAppearance(context,
                    a -> a.select(Appearance.Skin.ZORRO).mode(Appearance.Mode.DARK)));
            try (ActivityScenario<AddressBookDetailActivity> scenario = ActivityScenario.launch(editIntent)) {
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> a.<EditText>findViewById(R.id.add_url).setText("not-a-url"));
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View save = a.findViewById(R.id.add_save);
                    View visit = a.findViewById(R.id.add_visit);
                    View copy = a.findViewById(R.id.add_clipboard);
                    var metaZ = new UiAuditSnapshot.Meta(build, "bookmark-zorro-d2", "sess6", "shown", "device");
                    var snapZ = UiAuditSnapshot.begin(a, metaZ, "zorro", "dark", "bookmark_editor", "invalid_nonempty")
                            .actionStates("actions", save, visit, copy);
                    writeSnapshot(snapshotDir, "bookmark-zorro-d2.json", snapZ);
                    Log.i("UiAuditSnapshot", "BOOKMARK_ZORRO_D2=" + snapZ.toCompactJson());
                });
            }

            // 4c. Add mode: verify hidden Visit/Copy report shown=false.
            var addIntent = new Intent(context, AddressBookDetailActivity.class);
            try (ActivityScenario<AddressBookDetailActivity> scenario = ActivityScenario.launch(addIntent)) {
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    View save = a.findViewById(R.id.add_save);
                    View visit = a.findViewById(R.id.add_visit);
                    View copy = a.findViewById(R.id.add_clipboard);
                    var metaAdd = new UiAuditSnapshot.Meta(build, "bookmark-add", "sess7", "shown", "device");
                    var snapAdd = UiAuditSnapshot.begin(a, metaAdd, "zorro", "dark", "bookmark_editor", "add")
                            .actionStates("actions", save, visit, copy);
                    writeSnapshot(snapshotDir, "bookmark-add.json", snapAdd);
                    try {
                        JSONObject acts = new JSONObject(snapAdd.toCompactJson())
                                .getJSONObject("nodes").getJSONObject("actions").getJSONObject("actions");
                        assertTrue(acts.getJSONObject("save").getBoolean("shown"));
                        assertFalse(acts.getJSONObject("visit").getBoolean("shown"));
                        assertFalse(acts.getJSONObject("copy").getBoolean("shown"));
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
            Realm.setDefaultConfiguration(previousRealm);
            Realm.deleteRealm(tempRealm);
            File[] files = tempDir.listFiles();
            if (files != null) for (File f : files) f.delete();
            tempDir.delete();
        }
    }

    @Test
    public void isClippedDistinguishesScrollFoldFromIntermediateAndHorizontalClipping() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        final String build = apkSha256(context);
        final File snapshotDir = new File(context.getExternalFilesDir(null), "ui-audit");
        try (var scenario = ActivityScenario.launch(SettingsActivity.class)) {
            final TextView[] targets = new TextView[4];
            final RecyclerView[] hRecyclerRef = new RecyclerView[1];
            final RecyclerView[] vRecyclerRef = new RecyclerView[1];
            final ScrollView[] reversedScrollRef = new ScrollView[1];
            final ScrollView[] marginScrollRef = new ScrollView[1];
            scenario.onActivity(a -> {
                final float d = a.getResources().getDisplayMetrics().density;
                final int px = Math.round(48 * d);
                final var root = new LinearLayout(a);
                root.setOrientation(LinearLayout.VERTICAL);

                // Case 1: Genuine vertical scroll-fold cutoff inside a vertically scrollable ScrollView.
                final var scrollFold = new ScrollView(a);
                final var scrollContent = new LinearLayout(a);
                scrollContent.setOrientation(LinearLayout.VERTICAL);
                final var spacer = new View(a);
                scrollContent.addView(spacer, new LinearLayout.LayoutParams(px * 4, Math.round(170 * d)));
                final var foldButton = new TextView(a);
                foldButton.setText("Fold");
                foldButton.setClickable(true);
                foldButton.setFocusable(true);
                scrollContent.addView(foldButton, new LinearLayout.LayoutParams(px * 4, px));
                final var tail = new View(a);
                scrollContent.addView(tail, new LinearLayout.LayoutParams(px * 4, Math.round(200 * d)));
                scrollFold.addView(scrollContent, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                root.addView(scrollFold, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(200 * d)));
                targets[0] = foldButton;

                // Case 2: 48dp view clipped to 24dp by a non-scrollable intermediate parent inside a ScrollView.
                final var outerScroll = new ScrollView(a);
                final var outerContent = new LinearLayout(a);
                outerContent.setOrientation(LinearLayout.VERTICAL);
                final var fixedClip = new FrameLayout(a);
                fixedClip.setClipChildren(true);
                final var clippedInBox = new TextView(a);
                clippedInBox.setText("Clip");
                clippedInBox.setClickable(true);
                clippedInBox.setFocusable(true);
                fixedClip.addView(clippedInBox, new FrameLayout.LayoutParams(px * 4, px));
                outerContent.addView(fixedClip, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(24 * d)));
                final var scrollTail = new View(a);
                outerContent.addView(scrollTail, new LinearLayout.LayoutParams(px * 4, Math.round(300 * d)));
                outerScroll.addView(outerContent, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                root.addView(outerScroll, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(100 * d)));
                targets[1] = clippedInBox;

                // Case 3: 48dp chip clipped vertically to 24dp inside a horizontal-only RecyclerView.
                final var hRecycler = new RecyclerView(a);
                hRecycler.setLayoutManager(new LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false));
                hRecycler.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
                    @Override public void onChildViewAttachedToWindow(View view) {
                        view.getLayoutParams().height = px;
                        view.requestLayout();
                    }
                    @Override public void onChildViewDetachedFromWindow(View view) {}
                });
                hRecycler.setAdapter(new crypto.crab.app.purl.ui.addressbook.AddressTopicRecycleAdapter(
                        a, java.util.List.of("Horiz"), java.util.Set.of(), topic -> {}));
                root.addView(hRecycler, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(24 * d)));
                hRecyclerRef[0] = hRecycler;

                // Case 4 (Reversed nesting): 48dp target inside a 96dp vertical ScrollView scrolled
                // upward by 24dp, where the ScrollView itself is clipped by a fixed 24dp outer parent.
                final var outerFixedClip = new FrameLayout(a);
                outerFixedClip.setClipChildren(true);
                final var innerScroll = new ScrollView(a);
                final var innerContent = new LinearLayout(a);
                innerContent.setOrientation(LinearLayout.VERTICAL);
                final var reversedTarget = new TextView(a);
                reversedTarget.setText("Rev");
                reversedTarget.setClickable(true);
                reversedTarget.setFocusable(true);
                innerContent.addView(reversedTarget, new LinearLayout.LayoutParams(px * 4, px));
                innerContent.addView(new View(a), new LinearLayout.LayoutParams(px * 4, Math.round(160 * d)));
                innerScroll.addView(innerContent, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                outerFixedClip.addView(innerScroll, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(96 * d)));
                root.addView(outerFixedClip, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(24 * d)));
                reversedScrollRef[0] = innerScroll;
                targets[2] = reversedTarget;

                // Case 5 (Child-margin insufficient scroll distance): 120dp ScrollView containing a
                // 130dp child with 18dp topMargin and a 48dp target ending cleanly inside the child
                // (at [82dp..130dp]). The child does NOT clip the target, so this genuinely reaches
                // canScrollEnough(): required travel is 28dp while ScrollView clamps maxScrollY to 10dp.
                final var marginScroll = new ScrollView(a);
                final var marginContent = new LinearLayout(a);
                marginContent.setOrientation(LinearLayout.VERTICAL);
                marginContent.addView(new View(a), new LinearLayout.LayoutParams(px * 4, Math.round(82 * d)));
                final var marginTarget = new TextView(a);
                marginTarget.setText("Margin");
                marginTarget.setClickable(true);
                marginTarget.setFocusable(true);
                marginContent.addView(marginTarget, new LinearLayout.LayoutParams(px * 4, px));
                final var marginLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                marginLp.topMargin = Math.round(18 * d);
                marginScroll.addView(marginContent, marginLp);
                root.addView(marginScroll, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(120 * d)));
                marginScrollRef[0] = marginScroll;
                targets[3] = marginTarget;

                // Case 6 (Vertical RecyclerView insufficient remaining travel): 120dp vertical
                // RecyclerView with two items (82dp spacer + 48dp target, total layout height 130dp)
                // both shifted +18dp via translationY so the 48dp target (48dp < 120dp viewport)
                // sits at [100dp..148dp]. Required travel is 28dp while RecyclerView can only
                // scroll 10dp, genuinely reaching canScrollEnough() and discriminating R4 from R3.
                final var vRecycler = new RecyclerView(a);
                vRecycler.setLayoutManager(new LinearLayoutManager(a, LinearLayoutManager.VERTICAL, false));
                vRecycler.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
                    @Override public void onChildViewAttachedToWindow(View view) {
                        final int pos = vRecycler.getChildAdapterPosition(view);
                        view.getLayoutParams().height = pos == 0 ? Math.round(82 * d) : px;
                        view.setTranslationY(Math.round(18 * d));
                        view.requestLayout();
                    }
                    @Override public void onChildViewDetachedFromWindow(View view) {}
                });
                vRecycler.setAdapter(new crypto.crab.app.purl.ui.addressbook.AddressTopicRecycleAdapter(
                        a, java.util.List.of("Spacer", "Vert"), java.util.Set.of(), topic -> {}));
                root.addView(vRecycler, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(120 * d)));
                vRecyclerRef[0] = vRecycler;

                a.setContentView(root);
                targets[3] = marginTarget;
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(a -> {
                final float d = a.getResources().getDisplayMetrics().density;
                reversedScrollRef[0].scrollTo(0, Math.round(24 * d));
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(a -> {
                final float d = a.getResources().getDisplayMetrics().density;
                final View hChild = hRecyclerRef[0].getChildAt(0);
                final View vTarget = vRecyclerRef[0].getChildAt(1);
                assertNotNull("Horizontal RecyclerView laid out its item", hChild);
                assertNotNull("Vertical RecyclerView laid out its 48dp second item", vTarget);
                assertTrue("Horizontal item taller than its 24dp RecyclerView",
                        hChild.getHeight() > hRecyclerRef[0].getHeight());
                assertTrue("Reversed-nesting ScrollView actually scrolled upward",
                        reversedScrollRef[0].getScrollY() > 0 && reversedScrollRef[0].canScrollVertically(-1));
                assertTrue("Margin ScrollView can scroll downward slightly (10dp)",
                        marginScrollRef[0].canScrollVertically(1));
                assertEquals("Margin target sits cleanly inside its 130dp parent child",
                        ((View) targets[3].getParent()).getHeight(), targets[3].getBottom());
                assertTrue("Vertical RecyclerView can scroll downward slightly (10dp)",
                        vRecyclerRef[0].canScrollVertically(1));
                assertTrue("Vertical RV target fits inside 120dp viewport so it reaches canScrollEnough()",
                        vTarget.getHeight() < vRecyclerRef[0].getHeight());
                var meta = new UiAuditSnapshot.Meta(build, "clip-regression", "sess-clip", "shown", "device");
                var snap = UiAuditSnapshot.begin(a, meta, "clear", "light", "settings", "clip_check")
                        .interactive("scroll_fold", targets[0])
                        .interactive("intermediate_clip", targets[1])
                        .interactive("horizontal_rv_clip", hChild)
                        .interactive("reversed_nesting_clip", targets[2])
                        .interactive("margin_scroll_clip", targets[3])
                        .interactive("vertical_rv_insufficient_scroll_clip", vTarget);
                writeSnapshot(snapshotDir, "clip-regression.json", snap);
                // Verify on real Android that scrolling marginScroll all the way to max still leaves marginTarget clipped.
                marginScrollRef[0].scrollTo(0, 100_000);
                final int clampedScrollY = marginScrollRef[0].getScrollY();
                assertTrue("ScrollView clamps maxScrollY near 10dp (excluding 18dp topMargin), got " + clampedScrollY,
                        clampedScrollY <= Math.round(12 * d));
                final var afterMaxScrollVis = new android.graphics.Rect();
                assertTrue(targets[3].getGlobalVisibleRect(afterMaxScrollVis));
                assertTrue("Target remains permanently clipped even at max scroll",
                        afterMaxScrollVis.height() < targets[3].getHeight());
                // Verify on real Android that scrolling vRecycler to its maximum still leaves vTarget clipped.
                vRecyclerRef[0].scrollBy(0, 100_000);
                final var afterMaxRvVis = new android.graphics.Rect();
                assertTrue(vTarget.getGlobalVisibleRect(afterMaxRvVis));
                assertTrue("Vertical RV target remains clipped even at max scroll",
                        afterMaxRvVis.height() < vTarget.getHeight());
                try {
                    JSONObject nodes = new JSONObject(snap.toCompactJson()).getJSONObject("nodes");
                    assertFalse("Genuine vertical scroll-fold cutoff must not report clipped",
                            nodes.getJSONObject("scroll_fold").getBoolean("clipped"));
                    assertTrue("Intermediate fixed-height parent inside ScrollView must report clipped",
                            nodes.getJSONObject("intermediate_clip").getBoolean("clipped"));
                    assertTrue("Horizontal-only RecyclerView clipping vertically must report clipped",
                            nodes.getJSONObject("horizontal_rv_clip").getBoolean("clipped"));
                    assertTrue("Reversed nesting (scroller clipped by fixed outer parent) must report clipped",
                            nodes.getJSONObject("reversed_nesting_clip").getBoolean("clipped"));
                    assertTrue("Child-margin insufficient ScrollView travel must report clipped",
                            nodes.getJSONObject("margin_scroll_clip").getBoolean("clipped"));
                    assertTrue("Vertical RecyclerView insufficient remaining travel must report clipped",
                            nodes.getJSONObject("vertical_rv_insufficient_scroll_clip").getBoolean("clipped"));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
        }
    }

    @Test
    public void shareRestorationSnapshotsForCurrentFontScale() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        final String build = apkSha256(context);
        var previous = SharedPreferencesUtils.getAppearance(context);
        final File snapshotDir = new File(context.getExternalFilesDir(null), "ui-audit");
        try {
            assertTrue(SharedPreferencesUtils.updateAppearance(context,
                    a -> a.select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            var populated = new Intent(context, PurlActivity.class)
                    .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.org/a?utm_source=1&x=2&y=3");
            try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(populated)) {
                instrumentation.waitForIdleSync();
                final boolean is200 = context.getResources().getConfiguration().fontScale >= 1.9f;
                final String suffix = is200 ? "-200" : "";
                final String profile = is200 ? "font200" : "device";
                final String session = is200 ? "sess2-200" : "sess2";
                scenario.onActivity(a -> {
                    MaterialButton share = a.findViewById(R.id.action_share);
                    var m1 = new UiAuditSnapshot.Meta(build, "share-initial" + suffix, session, "initial", profile);
                    var s1 = UiAuditSnapshot.begin(a, m1, "clear", "light", "cleaning", "populated")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-initial" + suffix + ".json", s1);
                    a.<EditText>findViewById(R.id.base_url).setText("");
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    MaterialButton share = a.findViewById(R.id.action_share);
                    var m2 = new UiAuditSnapshot.Meta(build, "share-changed" + suffix, session, "changed", profile);
                    var s2 = UiAuditSnapshot.begin(a, m2, "clear", "light", "cleaning", "empty")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-changed" + suffix + ".json", s2);
                    a.<EditText>findViewById(R.id.base_url).setText("https://example.org/a");
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(a -> {
                    MaterialButton share = a.findViewById(R.id.action_share);
                    var m3 = new UiAuditSnapshot.Meta(build, "share-returned" + suffix, session, "returned", profile);
                    var s3 = UiAuditSnapshot.begin(a, m3, "clear", "light", "cleaning", "populated")
                            .actionRestoreState("share", share);
                    writeSnapshot(snapshotDir, "share-returned" + suffix + ".json", s3);
                });
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, ignored -> previous);
        }
    }

    @Test
    public void hintFitAndNestedScrollMarginRegression() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        final String build = apkSha256(context);
        final File snapshotDir = new File(context.getExternalFilesDir(null), "ui-audit");
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            instrumentation.waitForIdleSync();
            final EditText[] hintViews = new EditText[2];
            final SwitchCompat[] switchRef = new SwitchCompat[1];
            final NestedScrollView[] nestedRefs = new NestedScrollView[2];
            final View[] nestedTargets = new View[2];
            scenario.onActivity(a -> {
                final float d = a.getResources().getDisplayMetrics().density;
                final int px = Math.round(48 * d);
                final var root = new LinearLayout(a);
                root.setOrientation(LinearLayout.VERTICAL);

                // 1. Empty EditText with a short hint that fits inside its box.
                final var fittingHint = new EditText(a);
                fittingHint.setSingleLine(true);
                fittingHint.setHint("https://");
                fittingHint.setTextSize(14f);
                root.addView(fittingHint, new LinearLayout.LayoutParams(Math.round(240 * d), px));
                hintViews[0] = fittingHint;

                // 2. Empty EditText with a long single-line hint that overflows a narrow box.
                final var crampedHint = new EditText(a);
                crampedHint.setSingleLine(true);
                crampedHint.setHint("https://very-long-placeholder-address.example/path/to/page");
                crampedHint.setTextSize(16f);
                root.addView(crampedHint, new LinearLayout.LayoutParams(Math.round(96 * d), px));
                hintViews[1] = crampedHint;

                // 3. Empty SwitchCompat (no text, no hint) must still report textFits=true.
                final var sw = new SwitchCompat(a);
                sw.setText("");
                root.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px));
                switchRef[0] = sw;

                // 4. NestedScrollView (120dp viewport) with 130dp content + 18dp topMargin:
                // NestedScrollView.getScrollRange() includes topMargin (maxScrollY=28dp), so
                // the 48dp target at [100dp..148dp] IS reachable by scrolling (clipped=false).
                final var nestedMargin = new NestedScrollView(a);
                final var marginContent = new LinearLayout(a);
                marginContent.setOrientation(LinearLayout.VERTICAL);
                marginContent.addView(new View(a), new LinearLayout.LayoutParams(px * 4, Math.round(82 * d)));
                final var marginTarget = new TextView(a);
                marginTarget.setText("Reachable");
                marginTarget.setClickable(true);
                marginTarget.setFocusable(true);
                marginContent.addView(marginTarget, new LinearLayout.LayoutParams(px * 4, px));
                final var marginLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                marginLp.topMargin = Math.round(18 * d);
                nestedMargin.addView(marginContent, marginLp);
                root.addView(nestedMargin, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(120 * d)));
                nestedRefs[0] = nestedMargin;
                nestedTargets[0] = marginTarget;

                // 5. NestedScrollView (120dp viewport) with 130dp content shifted +18dp via
                // translationY (NOT part of getScrollRange(); maxScrollY=10dp < 28dp needed):
                // target remains permanently clipped at max scroll (clipped=true).
                final var nestedTranslated = new NestedScrollView(a);
                final var transContent = new LinearLayout(a);
                transContent.setOrientation(LinearLayout.VERTICAL);
                transContent.addView(new View(a), new LinearLayout.LayoutParams(px * 4, Math.round(82 * d)));
                final var transTarget = new TextView(a);
                transTarget.setText("Clipped");
                transTarget.setClickable(true);
                transTarget.setFocusable(true);
                transContent.addView(transTarget, new LinearLayout.LayoutParams(px * 4, px));
                transContent.setTranslationY(Math.round(18 * d));
                nestedTranslated.addView(transContent, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                root.addView(nestedTranslated, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(120 * d)));
                nestedRefs[1] = nestedTranslated;
                nestedTargets[1] = transTarget;

                a.setContentView(root);
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(a -> {
                final float d = a.getResources().getDisplayMetrics().density;
                var meta = new UiAuditSnapshot.Meta(build, "hint-nested-regression", "sess-hn", "shown", "device");
                var snap = UiAuditSnapshot.begin(a, meta, "clear", "light", "settings", "hint_nested_check")
                        .interactive("fitting_hint", hintViews[0])
                        .interactive("cramped_hint", hintViews[1])
                        .interactive("empty_switch", switchRef[0])
                        .interactive("nested_margin_reachable", nestedTargets[0])
                        .interactive("nested_translation_clipped", nestedTargets[1]);
                writeSnapshot(snapshotDir, "hint-nested-regression.json", snap);

                // Verify on real Android that NestedScrollView scrolls all 28dp and reveals the target.
                nestedRefs[0].scrollTo(0, 100_000);
                final int nestedMaxY = nestedRefs[0].getScrollY();
                assertTrue("NestedScrollView includes topMargin in scroll range (~28dp), got " + nestedMaxY,
                        nestedMaxY >= Math.round(26 * d));
                final var reachableVis = new android.graphics.Rect();
                assertTrue(nestedTargets[0].getGlobalVisibleRect(reachableVis));
                assertEquals("NestedScrollView margin target becomes fully visible at max scroll",
                        nestedTargets[0].getHeight(), reachableVis.height());

                // Verify on real Android that translationY is not part of scroll range (clamps ~10dp).
                nestedRefs[1].scrollTo(0, 100_000);
                final int transMaxY = nestedRefs[1].getScrollY();
                assertTrue("NestedScrollView clamps translated child near 10dp, got " + transMaxY,
                        transMaxY <= Math.round(12 * d));
                final var clippedVis = new android.graphics.Rect();
                assertTrue(nestedTargets[1].getGlobalVisibleRect(clippedVis));
                assertTrue("Translated NestedScrollView target remains clipped at max scroll",
                        clippedVis.height() < nestedTargets[1].getHeight());

                try {
                    JSONObject nodes = new JSONObject(snap.toCompactJson()).getJSONObject("nodes");
                    assertTrue("Fitting empty-EditText hint must report textFits=true",
                            nodes.getJSONObject("fitting_hint").getBoolean("textFits"));
                    assertFalse("Fitting empty-EditText hint must not report ellipsized",
                            nodes.getJSONObject("fitting_hint").getBoolean("ellipsized"));
                    assertFalse("Overflowing empty-EditText hint must report textFits=false",
                            nodes.getJSONObject("cramped_hint").getBoolean("textFits"));
                    assertTrue("Empty SwitchCompat without hint must report textFits=true",
                            nodes.getJSONObject("empty_switch").getBoolean("textFits"));
                    assertFalse("NestedScrollView child-margin target is reachable and must not report clipped",
                            nodes.getJSONObject("nested_margin_reachable").getBoolean("clipped"));
                    assertTrue("NestedScrollView translated target exceeds scroll range and must report clipped",
                            nodes.getJSONObject("nested_translation_clipped").getBoolean("clipped"));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
        }
    }

    private static void writeSnapshot(File dir, String name, UiAuditSnapshot snapshot) {
        try {
            snapshot.writeTo(new File(dir, name));
        } catch (Exception e) {
            throw new AssertionError("Failed writing snapshot " + name, e);
        }
    }
}
