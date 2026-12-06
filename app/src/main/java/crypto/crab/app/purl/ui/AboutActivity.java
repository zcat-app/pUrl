package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.CustomTabsUtils.initChromeTabs;
import static crypto.crab.app.purl.utils.RequestUtils.BLUESKY_URL;
import static crypto.crab.app.purl.utils.RequestUtils.PROJECT_GITHUB_URL;

import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;


public class AboutActivity extends TorActivity {
    private static final String STATE_DIALOG = "about.dialog";
    private static final int DIALOG_NONE = 0;
    private static final int DIALOG_CREDITS = 2;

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

        findViewById(R.id.about_bluesky).setOnClickListener(createOnClickOpenUrl(BLUESKY_URL));
        findViewById(R.id.about_github).setOnClickListener(createOnClickOpenUrl(PROJECT_GITHUB_URL));

        findViewById(R.id.user_guide).setOnClickListener(v->{
            final var intent = new Intent(this, UserGuideActivity.class);
            startActivity(intent);
        });

        // Clear opens credits in a dialog; Zorro draws the same text inline, so only one of the two exists.
        final View credits = findViewById(R.id.about_credits);
        if (credits != null) credits.setOnClickListener(v -> showCreditsDialog());
        final View notices = findViewById(R.id.about_notices);
        if (notices != null) notices.setOnClickListener(createOnClickOpenUrl(licencesUrl()));

        if (savedInstanceState != null) {
            final int previous = savedInstanceState.getInt(STATE_DIALOG, DIALOG_NONE);
            if (previous == DIALOG_CREDITS && credits != null) showCreditsDialog();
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
        ((TextView) findViewById(R.id.about_github_detail)).setText(Uri.parse(PROJECT_GITHUB_URL).getHost());
        final String handle = Uri.parse(BLUESKY_URL).getLastPathSegment();
        final int firstDot = handle.indexOf('.');
        ((TextView) findViewById(R.id.about_bluesky_detail)).setText(
                "@" + handle.substring(0, firstDot + 1) + "\u200B" + handle.substring(firstDot + 1));
    }

    private String licencesUrl() {
        final String version = installedVersionName();
        final String ref = version == null || version.isBlank() ? "main" : "purl-v" + Uri.encode(version);
        return PROJECT_GITHUB_URL + "/blob/" + ref + "/docs/licensing.md";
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
     * separately so clickable labels follow the button layout.
     */
    private static void hyphenateWhereAWordCannotFit(final View node) {
        if (node == null) return;
        if (node instanceof TextView text && !(node instanceof android.widget.Button)) {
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

    private void showCreditsDialog() {
        closeDialog();
        final var created = createDialog(R.layout.about_credits_dialog, DIALOG_CREDITS);
        if (getResources().getConfiguration().screenWidthDp <= 360) {
            ((TextView) created.findViewById(R.id.about_credits_heading)).setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            ((TextView) created.findViewById(R.id.about_credits_body)).setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        }
        created.findViewById(R.id.about_notices).setOnClickListener(createOnClickOpenUrl(licencesUrl()));
        keepWordsWhole(created.findViewById(R.id.about_notices));
        present(created);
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
            final int iconWidth = button.getIconSize() > 0 ? button.getIconSize() : button.getIcon().getIntrinsicWidth();
            final float besideIcon = width - designedLeft - designedRight - iconWidth - button.getIconPadding();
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
