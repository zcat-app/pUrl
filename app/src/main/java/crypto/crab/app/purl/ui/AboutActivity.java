package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.CustomTabsUtils.initChromeTabs;
import static crypto.crab.app.purl.utils.RequestUtils.BLUESKY_URL;
import static crypto.crab.app.purl.utils.RequestUtils.PROJECT_GITHUB_URL;
import static crypto.crab.app.purl.utils.RequestUtils.websiteVisitRequest;
import static crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;


public class AboutActivity extends TorActivity {
    // Keep the fallback route for an explicit link, without starting Tor to read About.
    @Override protected boolean shouldStartTor() {
        return !crypto.crab.app.purl.utils.SharedPreferencesUtils.didBrowsingLoadFail(this);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!crypto.crab.app.purl.utils.SharedPreferencesUtils.didBrowsingLoadFail(this)) initChromeTabs(context);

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

        findViewById(R.id.about_notices).setOnClickListener(createOnClickOpenUrl(licencesUrl()));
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

    private View.OnClickListener createOnClickOpenUrl(final String url) {
        // Each tap starts a new visit. The route saved with this About window may be stale.
        return v -> websiteVisitRequest(this, url, isAppUseTor(this));
    }

}
