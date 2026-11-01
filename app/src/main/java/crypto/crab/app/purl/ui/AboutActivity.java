package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.CustomTabsUtils.initChromeTabs;
import static crypto.crab.app.purl.utils.RequestUtils.BTC_MAXI_URL;
import static crypto.crab.app.purl.utils.RequestUtils.DEFI_URL;
import static crypto.crab.app.purl.utils.RequestUtils.SYMBOL_SWAP_URL;
import static crypto.crab.app.purl.utils.RequestUtils.TAPROT_URL;
import static crypto.crab.app.purl.utils.RequestUtils.TWITTER_URL;
import static crypto.crab.app.purl.utils.RequestUtils.WEBSITE_URL;
import static crypto.crab.app.purl.utils.RequestUtils.WITCHER_URL;
import static crypto.crab.app.purl.utils.RequestUtils.ZCAT_URL;

import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import com.google.android.material.button.MaterialButton;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;


public class AboutActivity extends TorActivity {
    private static final String CONTACT_EMAIL = "zcat-app@tuta.io";
    private static final String STATE_DIALOG = "about.dialog";
    private static final int DIALOG_NONE = 0;
    private static final int DIALOG_APPS = 1;
    private static final int DIALOG_CREDITS = 2;
    private static final int DIALOG_NOTICES = 3;
    /**
     * Selected read-only licence texts shipped as assets: the app's own folder, the live-delivery module's folder and the two licence
     * texts of the bundled I2P router. Other bundled files (provenance notes, inventories, certificates) are not licence texts.
     */
    private static final String[] NOTICE_SOURCES = {"licenses", "purl-live-delivery-notices",
            "third-party/i2p/LICENSE-BSD.txt", "third-party/i2p/LICENSE-Bouncycastle.txt"};
    private static final String[] NOTICE_LABEL_ROOTS = {"licenses", "purl-live-delivery-notices", "third-party"};
    private static final int NOTICE_MAX_BYTES = 256 * 1024;
    private static final String KEEP_UNHYPHENATED = "about.keepUnhyphenated";

    /** The developer's other apps; each row keeps its original id, its own logo and the same route-owned link command. */
    private record App(int rowId, int logo, int name, int description, String url) { }

    private static final App[] APPS = {
            new App(R.id.about_zcat_ad, R.mipmap.zcat_round, R.string.about_app_zcat, R.string.ad_zcat_desc, ZCAT_URL),
            new App(R.id.about_defi_ad, R.mipmap.defi_round, R.string.about_app_defi, R.string.ad_defi_overview_desc, DEFI_URL),
            new App(R.id.about_btc_maxi_ad, R.mipmap.maxi_round, R.string.about_app_btc_maxi, R.string.ad_btc_maxi_desc, BTC_MAXI_URL),
            new App(R.id.about_taprot_ad, R.mipmap.taprot_round, R.string.about_app_taprot, R.string.ad_taprot_desc, TAPROT_URL),
            new App(R.id.about_witcher_ad, R.mipmap.witcher_round, R.string.about_app_witcher, R.string.ad_witcher_desc, WITCHER_URL),
            new App(R.id.about_symbol_ad, R.mipmap.symbol_round, R.string.about_app_symbol, R.string.ad_symbol_swap_desc, SYMBOL_SWAP_URL),
    };

    private Dialog dialog;
    private int shownDialog = DIALOG_NONE;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        initChromeTabs(context);

        setContentView(R.layout.about_activity);

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });

        bindFacts();
        hyphenateWhereAWordCannotFit(findViewById(android.R.id.content));
        keepWordsWhole(findViewById(R.id.user_guide));
        keepSettingsRailOnTop();
        widenRailForLargeText();

        findViewById(R.id.twitter_button).setOnClickListener(createOnClickOpenUrl(TWITTER_URL));
        findViewById(R.id.web_button).setOnClickListener(createOnClickOpenUrl(WEBSITE_URL));
        findViewById(R.id.email_button).setOnClickListener(v->{
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("plain/text");
            intent.putExtra(Intent.EXTRA_EMAIL, new String[] { CONTACT_EMAIL });
            intent.putExtra(Intent.EXTRA_SUBJECT, "pURL");
            intent.putExtra(Intent.EXTRA_TEXT, "");
            startActivity(Intent.createChooser(intent, ""));
        });

        findViewById(R.id.user_guide).setOnClickListener(v->{
            final var intent = new Intent(this, UserGuideActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.about_more_apps).setOnClickListener(v -> showAppsDialog());
        // Clear opens credits in a dialog; Zorro draws the same text inline, so only one of the two exists.
        final View credits = findViewById(R.id.about_credits);
        if (credits != null) credits.setOnClickListener(v -> showCreditsDialog());
        final View notices = findViewById(R.id.about_notices);
        if (notices != null) notices.setOnClickListener(v -> showNoticesDialog());

        if (savedInstanceState != null) {
            final int previous = savedInstanceState.getInt(STATE_DIALOG, DIALOG_NONE);
            if (previous == DIALOG_APPS) showAppsDialog();
            else if (previous == DIALOG_CREDITS && credits != null) showCreditsDialog();
            else if (previous == DIALOG_NOTICES) showNoticesDialog();
        }
    }

    @Override
    protected void onSaveInstanceState(final Bundle state) {
        state.putInt(STATE_DIALOG, dialog != null && dialog.isShowing() ? shownDialog : DIALOG_NONE);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        closeDialog();
        super.onDestroy();
    }

    /** Version and contact lines come from the installed package and the same constants the commands use. */
    private void bindFacts() {
        ((TextView) findViewById(R.id.about_version)).setText(versionText());
        ((TextView) findViewById(R.id.about_email_detail)).setText(breakableEmail(CONTACT_EMAIL));
        final String host = Uri.parse(WEBSITE_URL).getHost();
        ((TextView) findViewById(R.id.about_web_detail)).setText(host == null ? WEBSITE_URL : breakableHost(host));
        final String handle = Uri.parse(TWITTER_URL).getLastPathSegment();
        ((TextView) findViewById(R.id.about_twitter_detail)).setText(handle == null ? TWITTER_URL : "@" + handle);
    }

    /**
     * Display only. An address that is too wide for a narrow, large-text screen wraps after the "@", so the local part and the
     * domain each stay whole; the constants used by the commands are unchanged.
     */
    private static String breakableEmail(final String address) {
        return address.replace("@", "@\u200B");
    }

    /** Display only: a host wraps after its first dot (name / rest), never after the last (which would orphan the suffix). */
    private static String breakableHost(final String host) {
        final int dot = host.indexOf('.');
        return dot < 0 || host.indexOf('.', dot + 1) < 0 ? host : host.substring(0, dot + 1) + "\u200B" + host.substring(dot + 1);
    }

    private String versionText() {
        final String name = installedVersionName();
        return name == null ? getString(R.string.about_version_unavailable) : getString(R.string.about_version_format, name);
    }

    /** The installed package's own version, or null when it cannot be read: never a made-up number. Read-only; host tests override it. */
    @Nullable
    String installedVersionName() {
        try {
            final String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return name == null || name.isBlank() ? null : name;
        } catch (PackageManager.NameNotFoundException unavailable) {
            return null;
        }
    }

    /** About is opened from Settings or Home: the wide rail's Settings item returns there instead of stacking another copy. */
    private void keepSettingsRailOnTop() {
        final View settings = findViewById(R.id.nav_settings);
        if (settings != null)
            settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
    }

    /** Clear's wide rail is 96dp; at large text it takes the width of its longest label so no label breaks inside a word. */
    private void widenRailForLargeText() {
        final View settings = findViewById(R.id.nav_settings);
        if (isZorro(this) || getResources().getConfiguration().screenWidthDp < 600 || settings == null) return;
        float longest = 0;
        for (final int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings})
            if (findViewById(id) instanceof TextView label) longest = Math.max(longest, label.getPaint().measureText(label.getText().toString()));
        final int need = Math.round(longest) + Math.round(16 * getResources().getDisplayMetrics().density) + 2;
        View rail = settings;
        for (int depth = 0; depth < 3 && rail.getParent() instanceof View parent; depth++) rail = parent; // button -> group -> scroll -> rail column
        if (rail.getLayoutParams() != null && rail.getLayoutParams().width < need) {
            rail.getLayoutParams().width = need;
            rail.requestLayout();
        }
    }

    /**
     * Text is hyphenated only where a word cannot fit its line whole: a column wide enough for the longest word wraps between words,
     * and a narrower one (large text, small window) breaks at proper hyphenation points instead of a bare mid-word cut. The decision
     * follows the laid-out width, so it adapts to rotation and font size. Wording and copied text are unchanged; buttons are handled
     * separately and file names or licence text, tagged {@link #KEEP_UNHYPHENATED}, are never hyphenated.
     */
    private static void hyphenateWhereAWordCannotFit(final View node) {
        if (node == null) return;
        if (node instanceof TextView text && !(node instanceof android.widget.Button) && !KEEP_UNHYPHENATED.equals(text.getTag())) {
            text.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                final float room = right - left - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
                if (room <= 0) return;
                float longest = 0;
                for (final String word : text.getText().toString().split("[\\s\\u200B]+")) longest = Math.max(longest, text.getPaint().measureText(word));
                final int wanted = longest > room ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE;
                if (text.getHyphenationFrequency() != wanted) text.setHyphenationFrequency(wanted);
            });
        }
        if (node instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) hyphenateWhereAWordCannotFit(group.getChildAt(i));
    }

    private void showAppsDialog() {
        closeDialog();
        final var created = createDialog(R.layout.about_apps_dialog, DIALOG_APPS);
        final ViewGroup list = created.findViewById(R.id.about_apps_list);
        final var inflater = LayoutInflater.from(this);
        for (final App app : APPS) {
            final View row = inflater.inflate(skinLayout(this, R.layout.about_app_row), list, false);
            row.setId(app.rowId);
            ((android.widget.ImageView) row.findViewById(R.id.about_app_logo)).setImageResource(app.logo);
            ((TextView) row.findViewById(R.id.about_app_title)).setText(app.name);
            final TextView description = row.findViewById(R.id.about_app_description);
            description.setText(app.description);
            if (stackedDialogRows()) {
                // Narrow or large-text dialog: the description uses the full width under the logo line instead of a thin column.
                final var margins = (ViewGroup.MarginLayoutParams) description.getLayoutParams();
                margins.setMarginStart(0);
                margins.setMarginEnd(0);
                margins.topMargin = Math.round(6 * getResources().getDisplayMetrics().density);
            }
            row.setOnClickListener(createOnClickOpenUrl(app.url));
            list.addView(row);
        }
        hyphenateWhereAWordCannotFit(list);
        present(created);
    }

    private void showCreditsDialog() {
        closeDialog();
        final var created = createDialog(R.layout.about_credits_dialog, DIALOG_CREDITS);
        if (getResources().getConfiguration().screenWidthDp <= 360) {
            ((TextView) created.findViewById(R.id.about_credits_heading)).setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            ((TextView) created.findViewById(R.id.about_credits_body)).setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        }
        created.findViewById(R.id.about_notices).setOnClickListener(v -> showNoticesDialog());
        keepWordsWhole(created.findViewById(R.id.about_notices));
        present(created);
    }

    /** The dialog is at most 420dp wide and 16dp from each edge; below 340dp, or at large text, rows stack instead of squeezing a column. */
    private boolean stackedDialogRows() {
        final var config = getResources().getConfiguration();
        return config.fontScale >= 1.3f || Math.min(420, config.screenWidthDp - 32) < 340;
    }

    private void showNoticesDialog() {
        closeDialog();
        final var created = createDialog(R.layout.about_notices_dialog, DIALOG_NOTICES);
        final ViewGroup list = created.findViewById(R.id.about_notices_list);
        final var inflater = LayoutInflater.from(this);
        final List<String> notices = noticeAssets();
        if (notices.isEmpty()) {
            final View none = inflater.inflate(skinLayout(this, R.layout.about_notice_empty), list, false);
            ((TextView) none).setText(R.string.about_notices_none);
            list.addView(none);
        }
        for (final String path : notices) {
            final View row = inflater.inflate(skinLayout(this, R.layout.about_notice_row), list, false);
            final TextView title = row.findViewById(R.id.about_notice_title);
            final TextView body = row.findViewById(R.id.about_notice_text);
            title.setText(noticeLabel(path).replace("/", " / ").replace("-", "-\u200B")); // a path wraps between folders and after a hyphen, never inside a name
            // File names and licence text are read as written: neither is hyphenated.
            title.setTag(KEEP_UNHYPHENATED);
            body.setTag(KEEP_UNHYPHENATED);
            final View header = row.findViewById(R.id.about_notice_header);
            row.setTag(path);
            header.setOnClickListener(v -> toggleNotice(list, (ViewGroup) row, body.getVisibility() != View.VISIBLE));
            describeNoticeState(header, row.findViewById(R.id.about_notice_chevron), false);
            ViewCompat.setAccessibilityDelegate(header, new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(final View host, final AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    final boolean open = body.getVisibility() == View.VISIBLE;
                    info.addAction(new AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                            open ? AccessibilityNodeInfoCompat.ACTION_COLLAPSE : AccessibilityNodeInfoCompat.ACTION_EXPAND,
                            getString(open ? R.string.about_notice_action_collapse : R.string.about_notice_action_expand)));
                }

                @Override
                public boolean performAccessibilityAction(final View host, final int action, final Bundle args) {
                    final boolean open = body.getVisibility() == View.VISIBLE;
                    if (action == AccessibilityNodeInfoCompat.ACTION_EXPAND || action == AccessibilityNodeInfoCompat.ACTION_COLLAPSE) {
                        toggleNotice(list, (ViewGroup) row, action == AccessibilityNodeInfoCompat.ACTION_EXPAND);
                        return action == AccessibilityNodeInfoCompat.ACTION_EXPAND != open;
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            });
            list.addView(row);
        }
        hyphenateWhereAWordCannotFit(created.findViewById(android.R.id.content));
        present(created);
    }

    /**
     * One notice is open at a time; opening reads the shipped asset on demand and nothing is fetched or written. The click and the
     * accessibility EXPAND/COLLAPSE actions all come here, so the text, the chevron and the spoken state always agree.
     */
    private void toggleNotice(final ViewGroup list, final ViewGroup openRow, final boolean open) {
        if (open) {
            final TextView body = openRow.findViewById(R.id.about_notice_text);
            final String text = readNotice((String) openRow.getTag());
            body.setText(text == null ? getString(R.string.about_notice_unavailable) : text);
        }
        for (int i = 0; i < list.getChildCount(); i++)
            if (list.getChildAt(i) instanceof ViewGroup row && row.findViewById(R.id.about_notice_header) != null) {
                final boolean on = open && row == openRow;
                row.findViewById(R.id.about_notice_text).setVisibility(on ? View.VISIBLE : View.GONE);
                describeNoticeState(row.findViewById(R.id.about_notice_header), row.findViewById(R.id.about_notice_chevron), on);
            }
    }

    /** The visible cue (chevron) and the spoken state of a notice header change together. */
    private void describeNoticeState(final View header, final View chevron, final boolean open) {
        chevron.setRotation(open ? 180f : 0f);
        ViewCompat.setStateDescription(header, getString(open ? R.string.about_notice_expanded : R.string.about_notice_collapsed));
    }

    /** Every file under the notice roots, sorted; a directory lists children, a file lists none. */
    List<String> noticeAssets() {
        final List<String> found = new ArrayList<>();
        for (final String root : NOTICE_SOURCES) collectNotices(getAssets(), root, found);
        Collections.sort(found);
        return found;
    }

    private static void collectNotices(final AssetManager assets, final String path, final List<String> out) {
        try {
            final String[] children = assets.list(path);
            if (children == null || children.length == 0) {
                try (InputStream ignored = assets.open(path)) {
                    out.add(path); // only a file that opens is listed; an absent folder or file is not
                }
                return;
            }
            for (final String child : children) collectNotices(assets, path + "/" + child, out);
        } catch (IOException unreadable) {
            // an unreadable folder contributes no entries; the list never claims files it could not see
        }
    }

    static String noticeLabel(final String path) {
        for (final String root : NOTICE_LABEL_ROOTS)
            if (path.startsWith(root + "/")) {
                final String rest = path.substring(root.length() + 1);
                return rest.endsWith(".txt") && root.equals(NOTICE_LABEL_ROOTS[0]) ? rest.substring(0, rest.length() - 4) : rest;
            }
        return path;
    }

    /** Bounded UTF-8 read of one shipped asset, or null when it cannot be read whole. */
    @Nullable
    String readNotice(final String path) {
        try (InputStream in = getAssets().open(path)) {
            final var out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > NOTICE_MAX_BYTES) return null;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            return null;
        }
    }

    /**
     * A button label never splits a word because its icon or padding took the room. When the longest word does not fit beside the
     * icon, the icon moves above the text; if the word still does not fit, the side padding gives way (down to 4dp) before the
     * word would. Font size, text and the full-width target stay as authored; wider windows restore the designed padding and icon.
     */
    private static void keepWordsWhole(final View view) {
        if (!(view instanceof MaterialButton button)) return;
        final int designedLeft = button.getPaddingLeft(), designedRight = button.getPaddingRight();
        final int floor = Math.round(4 * button.getResources().getDisplayMetrics().density);
        button.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int width = right - left;
            if (width <= 0 || button.getIcon() == null) return;
            float longest = 0;
            for (final String word : button.getText().toString().split("\\s+")) longest = Math.max(longest, button.getPaint().measureText(word));
            final float besideIcon = width - designedLeft - designedRight - Math.max(button.getIconSize(), button.getIcon().getIntrinsicWidth()) - button.getIconPadding();
            final boolean stacked = longest > besideIcon;
            final int room = (int) ((width - Math.ceil(longest)) / 2) - 1;
            final int padLeft = stacked ? Math.min(designedLeft, Math.max(floor, room)) : designedLeft;
            final int padRight = stacked ? Math.min(designedRight, Math.max(floor, room)) : designedRight;
            final int wanted = stacked ? MaterialButton.ICON_GRAVITY_TEXT_TOP : MaterialButton.ICON_GRAVITY_TEXT_START;
            if (button.getIconGravity() != wanted) {
                // Material only repositions the icon on a gravity change; re-setting it moves it to the matching compound slot.
                final var icon = button.getIcon();
                button.setIconGravity(wanted);
                button.setIcon(null);
                button.setIcon(icon);
            }
            if (button.getPaddingLeft() != padLeft || button.getPaddingRight() != padRight)
                button.setPadding(padLeft, button.getPaddingTop(), padRight, button.getPaddingBottom());
        });
    }

    private Dialog createDialog(final int layout, final int kind) {
        final Dialog created = new Dialog(this);
        created.setContentView(skinLayout(this, layout));
        // The dialog window follows this screen's direction explicitly, so start/end icons resolve the same before and after attachment.
        created.getWindow().getDecorView().setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        hyphenateWhereAWordCannotFit(created.findViewById(android.R.id.content));
        created.setCanceledOnTouchOutside(true);
        created.findViewById(R.id.about_dialog_close).setOnClickListener(v -> closeDialog());
        // A cancel is delivered later: it may only close the dialog it belongs to.
        created.setOnCancelListener(ignored -> {
            if (dialog == created) closeDialog();
        });
        dialog = created;
        shownDialog = kind;
        return created;
    }

    private void present(final Dialog created) {
        // The designed panel carries its own surface: transparent window, at most 420dp wide and 16dp from each screen edge.
        final float density = getResources().getDisplayMetrics().density;
        created.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        final WindowManager.LayoutParams params = created.getWindow().getAttributes();
        params.width = Math.min(Math.round(420 * density), getResources().getDisplayMetrics().widthPixels - Math.round(32 * density));
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        created.getWindow().setAttributes(params);
        ScreenCapturePolicy.showDialog(created, this);
    }

    private void closeDialog() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
        shownDialog = DIALOG_NONE;
    }

    private View.OnClickListener createOnClickOpenUrl(final String url) {
        return v -> visitLink(url);
    }

}
