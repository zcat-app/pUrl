package crypto.crab.app.purl;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.Checkable;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Collections;

/**
 * Generic runtime UI snapshot emitter for design compliance evaluation.
 * Every emitted node carries a typed `kind` and complete View-derived measurements,
 * working identically for XML layouts and imperative Java UI without screen-specific IDs.
 */
public final class UiAuditSnapshot {
    /** Capture-level provenance binding every snapshot to build, capture, session, transition and profile. */
    public record Meta(String build, String capture, String session, String transition, String profile) {
        public Meta {
            requireNonBlank(build, "build");
            requireNonBlank(capture, "capture");
            requireNonBlank(session, "session");
            requireNonBlank(transition, "transition");
            requireNonBlank(profile, "profile");
        }
    }

    // Explicit positive state_enabled ensures selectors placing state_enabled=false first
    // resolve the actual enabled states rather than falling into the disabled branch.
    private static final int[][] STATE_SPECS = new int[][]{
            new int[]{android.R.attr.state_enabled},
            new int[]{android.R.attr.state_enabled, android.R.attr.state_pressed},
            new int[]{android.R.attr.state_enabled, android.R.attr.state_focused},
            new int[]{-android.R.attr.state_enabled}
    };

    private final JSONObject root;
    private final JSONObject nodes;

    private UiAuditSnapshot(JSONObject root, JSONObject nodes) {
        this.root = root;
        this.nodes = nodes;
    }

    public static UiAuditSnapshot begin(Activity activity, Meta meta,
                                        String skin, String mode, String screen, String state) {
        if (meta == null) throw new IllegalArgumentException("meta is required");
        requireNonBlank(skin, "skin");
        requireNonBlank(mode, "mode");
        requireNonBlank(screen, "screen");
        requireNonBlank(state, "state");
        var dm = activity.getResources().getDisplayMetrics();
        var cfg = activity.getResources().getConfiguration();
        View decor = activity.getWindow().getDecorView();
        boolean rtl = decor.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        try {
            JSONObject root = new JSONObject();
            root.put("format", "ui-audit-snapshot");
            root.put("version", 1);
            root.put("build", meta.build());
            root.put("capture", meta.capture());
            root.put("session", meta.session());
            root.put("transition", meta.transition());
            root.put("profile", meta.profile());
            root.put("skin", skin.toLowerCase(Locale.ROOT));
            root.put("mode", mode.toLowerCase(Locale.ROOT));
            root.put("screen", screen);
            root.put("state", state);
            root.put("density", dm.density);
            root.put("fontScale", cfg.fontScale);
            root.put("rtl", rtl);
            JSONObject viewport = new JSONObject();
            viewport.put("widthPx", decor.getWidth());
            viewport.put("heightPx", decor.getHeight());
            root.put("viewport", viewport);
            JSONObject nodes = new JSONObject();
            root.put("nodes", nodes);
            return new UiAuditSnapshot(root, nodes);
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to initialize UiAuditSnapshot", e);
        }
    }

    /** Record button target, background face, and image glyph bounds in raw pixels. */
    public UiAuditSnapshot helpGeometry(String instance, ImageView button) {
        try {
            JSONObject node = baseView("help_geometry", button);
            Drawable bg = button.getBackground();
            if (bg instanceof InsetDrawable inset && inset.getDrawable() != null) {
                Rect face = inset.getDrawable().getBounds();
                node.put("faceWidthPx", face.width());
                node.put("faceHeightPx", face.height());
            } else if (bg != null) {
                Rect face = bg.getBounds();
                node.put("faceWidthPx", face.width());
                node.put("faceHeightPx", face.height());
            }
            if (button.getDrawable() != null) {
                RectF glyph = new RectF(button.getDrawable().getBounds());
                button.getImageMatrix().mapRect(glyph);
                node.put("glyphWidthPx", Math.round(glyph.width()));
                node.put("glyphHeightPx", Math.round(glyph.height()));
            }
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Record leading header Back target, logical start inset, and title gap in raw pixels. */
    public UiAuditSnapshot headerBackGeometry(String instance, View back, ViewGroup header, View title) {
        try {
            boolean rtl = header.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            JSONObject node = baseView("back_geometry", back);
            int inset = rtl ? header.getWidth() - back.getRight() : back.getLeft();
            int gap = rtl ? back.getLeft() - title.getRight() : title.getLeft() - back.getRight();
            node.put("leadingInsetPx", inset);
            node.put("titleGapPx", gap);
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Record Delete-above-Save geometry, gap, visible painted outline, and fixed footer status.
     * Walks the live ancestor chain to verify `footerContainer` is not inside any scrollable container.
     */
    public UiAuditSnapshot deleteActionGeometry(String instance, View deleteButton, View saveButton,
                                                View footerContainer) {
        try {
            JSONObject node = baseView("delete_action", deleteButton);
            sampleBackground(deleteButton, node);
            int[] delLoc = new int[2];
            int[] saveLoc = new int[2];
            deleteButton.getLocationOnScreen(delLoc);
            saveButton.getLocationOnScreen(saveLoc);
            int delBottom = delLoc[1] + deleteButton.getHeight();
            int saveTop = saveLoc[1];
            node.put("aboveSave", deleteButton.isShown() && saveButton.isShown() && delBottom <= saveTop);
            node.put("gapPx", saveTop - delBottom);
            boolean fixed = footerContainer != null
                    && footerContainer.isShown()
                    && footerContainer.isLaidOut()
                    && !hasScrollableAncestor(footerContainer)
                    && isDescendantOf(deleteButton, footerContainer)
                    && isDescendantOf(saveButton, footerContainer);
            node.put("fixedFooter", fixed);
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Record raw icon & first-line typographic metrics for any icon + TextView pair. */
    public UiAuditSnapshot firstLineCue(String instance, View icon, TextView message) {
        try {
            int[] cue = new int[2];
            int[] text = new int[2];
            icon.getLocationOnScreen(cue);
            message.getLocationOnScreen(text);
            Rect visible = new Rect();
            icon.getGlobalVisibleRect(visible);
            int baseline = text[1] + message.getBaseline() - message.getScrollY();
            var metrics = message.getPaint().getFontMetrics();
            Layout layout = message.getLayout();
            float firstLineWidth = (layout != null && message.getLineCount() > 0) ? layout.getLineWidth(0) : 0f;

            JSONObject node = baseView("first_line_cue", icon);
            node.put("shown", icon.isShown() && icon.isLaidOut() && message.isShown() && message.isLaidOut());
            node.put("iconScreen", array(cue[0], cue[1]));
            node.put("iconSize", array(icon.getWidth(), icon.getHeight()));
            node.put("iconVisibleInRoot", array(visible.left, visible.top, visible.right, visible.bottom));
            node.put("textScreen", array(text[0], text[1]));
            node.put("textSize", array(message.getWidth(), message.getHeight()));
            node.put("lines", message.getLineCount());
            node.put("firstLineWidthPx", firstLineWidth);
            node.put("baselineY", baseline);
            node.put("ascent", metrics.ascent);
            node.put("descent", metrics.descent);
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sample painted background fill/edge, resolved ink color, drawable shape flags, and compound icon gap. */
    public UiAuditSnapshot paint(String instance, View view) {
        try {
            JSONObject node = baseView("paint", view);
            sampleBackground(view, node);
            if (view instanceof TextView tv) {
                node.put("inkArgb", argb(tv.getCurrentTextColor()));
                boolean hasIcon = hasCompoundDrawable(tv);
                node.put("hasCompoundIcon", hasIcon);
                if (hasIcon) {
                    node.put("iconGapPx", tv.getCompoundDrawablePadding());
                }
            }
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Record painted bubble fill/outline/ink plus tail sample for speech components. */
    public UiAuditSnapshot speechPaint(String instance, TextView bubble, int tailSampleX, int tailSampleY) {
        try {
            JSONObject node = baseView("paint", bubble);
            sampleBackground(bubble, node);
            if (node.has("edgeArgb")) node.put("outlineArgb", node.getString("edgeArgb"));
            node.put("inkArgb", argb(bubble.getCurrentTextColor()));
            Drawable bg = bubble.getBackground();
            if (bg != null && bubble.getWidth() > 0 && bubble.getHeight() > 0
                    && tailSampleX >= 0 && tailSampleX < bubble.getWidth()
                    && tailSampleY >= 0 && tailSampleY < bubble.getHeight()) {
                Bitmap bmp = Bitmap.createBitmap(bubble.getWidth(), bubble.getHeight(), Bitmap.Config.ARGB_8888);
                try {
                    bg.draw(new Canvas(bmp));
                    node.put("tailArgb", argb(bmp.getPixel(tailSampleX, tailSampleY)));
                } finally {
                    bmp.recycle();
                }
            }
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Record a header bar icon button's bounds and resolved runtime tint color.
     * Works for both XML `app:tint` / `android:tint` and imperative `ImageViewCompat.setImageTintList`.
     */
    public UiAuditSnapshot headerIcon(String instance, ImageView icon) {
        try {
            JSONObject node = baseView("header_icon", icon);
            ColorStateList tint = ImageViewCompat.getImageTintList(icon);
            if (tint == null) tint = icon.getImageTintList();
            if (tint != null) {
                int resolved = tint.getColorForState(icon.getDrawableState(), tint.getDefaultColor());
                node.put("tintArgb", argb(resolved));
            }
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Record a Zorro/speech bubble's actual painted fill, outline, tail, ink, and clear start padding
     * (measured from the painted body inner edge, immune to side tails, top tails, and rounded corners).
     */
    public UiAuditSnapshot speechBubble(String instance, View bubble, TextView text) {
        try {
            JSONObject node = baseView("speech_bubble", bubble);
            if (text != null) {
                node.put("inkArgb", argb(text.getCurrentTextColor()));
            }
            Drawable bg = bubble.getBackground();
            int w = bubble.getWidth();
            int h = bubble.getHeight();
            if (bg != null && w > 0 && h > 0) {
                Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                try {
                    bg.draw(new Canvas(bmp));
                    int cx = w / 2;
                    int cy = h / 2;
                    int fill = bmp.getPixel(cx, cy);
                    if (Color.alpha(fill) > 0) {
                        node.put("fillArgb", argb(fill));
                        // Top border scan at horizontal center (require opaque pixel so 45-deg AA tail tips are skipped).
                        int bodyTopFillY = -1;
                        Integer outline = null;
                        for (int y = 0; y <= cy; y++) {
                            int p = bmp.getPixel(cx, y);
                            if (Color.alpha(p) == 0) continue;
                            if (p == fill) {
                                bodyTopFillY = y;
                                break;
                            } else if (outline == null && Color.alpha(p) == 0xFF) {
                                outline = p;
                            }
                        }
                        if (outline != null) node.put("outlineArgb", argb(outline));
                        int bodyBottomFillY = cy;
                        for (int y = h - 1; y >= cy; y--) {
                            if (bmp.getPixel(cx, y) == fill) {
                                bodyBottomFillY = y;
                                break;
                            }
                        }
                        if (bodyTopFillY >= 0 && bodyBottomFillY >= bodyTopFillY) {
                            boolean rtl = bubble.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                            int dx = rtl ? 1 : -1;
                            Map<Integer, Integer> distFreq = new HashMap<>();
                            int[] rowStartDist = new int[h];
                            for (int y = bodyTopFillY; y <= bodyBottomFillY; y++) {
                                if (bmp.getPixel(cx, y) != fill) {
                                    rowStartDist[y] = -1;
                                    continue;
                                }
                                int x = cx;
                                while (x + dx >= 0 && x + dx < w && bmp.getPixel(x + dx, y) == fill) {
                                    x += dx;
                                }
                                int dist = rtl ? (w - 1 - x) : x;
                                rowStartDist[y] = dist;
                                distFreq.put(dist, distFreq.getOrDefault(dist, 0) + 1);
                            }
                            int bodyStartInset = -1;
                            int bestCount = -1;
                            for (var entry : distFreq.entrySet()) {
                                if (entry.getValue() > bestCount) {
                                    bestCount = entry.getValue();
                                    bodyStartInset = entry.getKey();
                                }
                            }
                            if (bodyStartInset >= 0) {
                                node.put("bodyStartInsetPx", bodyStartInset);
                                node.put("clearStartPx", bubble.getPaddingStart() - bodyStartInset);
                                // Check for side tail protruding past the body start edge.
                                List<Integer> tailRows = new ArrayList<>();
                                for (int y = bodyTopFillY; y <= bodyBottomFillY; y++) {
                                    if (rowStartDist[y] >= 0 && rowStartDist[y] <= bodyStartInset - 2) {
                                        tailRows.add(y);
                                    }
                                }
                                if (!tailRows.isEmpty()) {
                                    int midY = tailRows.get(tailRows.size() / 2);
                                    int sampleDist = Math.max(0, bodyStartInset - 2);
                                    int sampleX = rtl ? (w - 1 - sampleDist) : sampleDist;
                                    int tp = bmp.getPixel(sampleX, midY);
                                    if (Color.alpha(tp) > 0) node.put("tailArgb", argb(tp));
                                } else if (bodyTopFillY > 2) {
                                    // Check for stacked top tail protruding above the body top edge.
                                    outer:
                                    for (int y = 0; y < bodyTopFillY - 1; y++) {
                                        for (int x = 0; x < w; x++) {
                                            if (bmp.getPixel(x, y) == fill) {
                                                node.put("tailArgb", argb(fill));
                                                break outer;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    bmp.recycle();
                }
            }
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Record whether a portrait/mascot ImageView renders a non-transparent backdrop drawable
     * and sample its center backdrop color when opaque.
     */
    public UiAuditSnapshot portraitBackdrop(String instance, ImageView portrait) {
        try {
            JSONObject node = baseView("portrait_backdrop", portrait);
            Drawable bg = portrait.getBackground();
            int w = portrait.getWidth();
            int h = portrait.getHeight();
            boolean hasBackdrop = false;
            if (bg != null && w > 0 && h > 0) {
                Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                try {
                    bg.draw(new Canvas(bmp));
                    int center = bmp.getPixel(w / 2, h / 2);
                    if (Color.alpha(center) > 0) {
                        hasBackdrop = true;
                        node.put("backdropArgb", argb(center));
                    } else {
                        scan:
                        for (int y = 0; y < h; y += Math.max(1, h / 16)) {
                            for (int x = 0; x < w; x += Math.max(1, w / 16)) {
                                if (Color.alpha(bmp.getPixel(x, y)) > 0) {
                                    hasBackdrop = true;
                                    break scan;
                                }
                            }
                        }
                    }
                } finally {
                    bmp.recycle();
                }
            }
            node.put("hasBackdrop", hasBackdrop);
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Walk a live View hierarchy and automatically record every visible interactive target,
     * including AdapterView/ListView item rows whose clicks are owned by OnItemClickListener
     * or choiceMode rather than row.isClickable().
     */
    public UiAuditSnapshot interactiveTree(View root) {
        Map<String, Integer> seen = new HashMap<>();
        Set<View> captured = Collections.newSetFromMap(new IdentityHashMap<>());
        walkInteractive(root, seen, captured);
        return this;
    }

    private void walkInteractive(View v, Map<String, Integer> seen, Set<View> captured) {
        if (v == null || !v.isShown() || !v.isLaidOut() || v.getWidth() <= 0 || v.getHeight() <= 0) return;
        boolean isScroll = v instanceof ScrollView || v instanceof NestedScrollView
                || v instanceof HorizontalScrollView || v instanceof RecyclerView || v instanceof AdapterView;
        boolean isDirectInteractive = !isScroll
                && (v.isClickable() || v instanceof CompoundButton || v instanceof EditText || v instanceof Checkable);
        if (isDirectInteractive && captured.add(v)) {
            interactive(uniqueNodeKey(v, null, seen), v);
        }
        if (v instanceof AdapterView<?> av) {
            boolean handlesRowClicks = av.getOnItemClickListener() != null
                    || (av instanceof AbsListView alv && alv.getChoiceMode() != AbsListView.CHOICE_MODE_NONE);
            if (handlesRowClicks) {
                String listBase = viewBaseName(av);
                for (int i = 0; i < av.getChildCount(); i++) {
                    View row = av.getChildAt(i);
                    if (row != null && row.isShown() && row.isLaidOut()
                            && row.getWidth() > 0 && row.getHeight() > 0 && captured.add(row)) {
                        interactive(uniqueNodeKey(row, listBase + "_row", seen), row);
                    }
                }
            }
        }
        if (v instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                walkInteractive(vg.getChildAt(i), seen, captured);
            }
        }
    }

    private static String viewBaseName(View v) {
        if (v.getId() != View.NO_ID) {
            try {
                return v.getResources().getResourceEntryName(v.getId());
            } catch (Exception ignored) {
            }
        }
        return v.getClass().getSimpleName();
    }

    private static String uniqueNodeKey(View v, String fallbackPrefix, Map<String, Integer> seen) {
        String base = (v.getId() != View.NO_ID || fallbackPrefix == null) ? viewBaseName(v) : fallbackPrefix;
        int idx = seen.getOrDefault(base, 0) + 1;
        seen.put(base, idx);
        return idx == 1 ? base : base + "_" + idx;
    }

    /** Measure list/section spacing across EVERY visible laid-out row and every neighboring gap. */
    public UiAuditSnapshot spacing(String instance, View headerView, ViewGroup rowContainer) {
        try {
            JSONObject node = new JSONObject();
            node.put("kind", "spacing");
            List<View> visibleRows = new ArrayList<>();
            for (int i = 0; i < rowContainer.getChildCount(); i++) {
                View child = rowContainer.getChildAt(i);
                if (child.isShown() && child.isLaidOut() && child.getHeight() > 0) {
                    visibleRows.add(child);
                }
            }
            boolean shown = headerView.isShown() && headerView.isLaidOut() && !visibleRows.isEmpty();
            node.put("shown", shown);
            node.put("rowCount", visibleRows.size());
            if (shown) {
                int[] headLoc = new int[2];
                headerView.getLocationOnScreen(headLoc);
                int[][] rowLocs = new int[visibleRows.size()][2];
                for (int i = 0; i < visibleRows.size(); i++) {
                    visibleRows.get(i).getLocationOnScreen(rowLocs[i]);
                }
                node.put("firstGapPx", rowLocs[0][1] - (headLoc[1] + headerView.getHeight()));
                JSONArray betweenGaps = new JSONArray();
                for (int i = 0; i + 1 < visibleRows.size(); i++) {
                    betweenGaps.put(rowLocs[i + 1][1] - (rowLocs[i][1] + visibleRows.get(i).getHeight()));
                }
                node.put("betweenGapsPx", betweenGaps);
                JSONArray hInsets = new JSONArray();
                JSONArray tInsets = new JSONArray();
                for (View row : visibleRows) {
                    int ps = row.getPaddingStart();
                    int pe = row.getPaddingEnd();
                    hInsets.put(ps == pe ? ps : -1);
                    tInsets.put(row.getPaddingTop());
                }
                node.put("horizontalInsetsPx", hInsets);
                node.put("topInsetsPx", tInsets);
            }
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Record interactive target visibility, size, outer clipping, ellipsis and layout fit
     * for the target itself and every visible descendant TextView when the target is a container.
     */
    public UiAuditSnapshot interactive(String instance, View view) {
        try {
            JSONObject node = baseView("interactive", view);
            boolean clipped = isClipped(view);
            boolean ellipsized = false;
            boolean textFits = true;
            List<TextView> texts = new ArrayList<>();
            collectVisibleTextViews(view, texts);
            for (TextView tv : texts) {
                if (isClipped(tv)) clipped = true;
                if (tv.length() == 0) {
                    CharSequence hint = tv.getHint();
                    if (hint == null || hint.length() == 0) continue;
                    int availW = tv.getWidth() - tv.getTotalPaddingLeft() - tv.getTotalPaddingRight();
                    int availH = tv.getHeight() - tv.getTotalPaddingTop() - tv.getTotalPaddingBottom();
                    if (availW <= 0 || availH <= 0) {
                        textFits = false;
                        continue;
                    }
                    StaticLayout.Builder builder = StaticLayout.Builder
                            .obtain(hint, 0, hint.length(), tv.getPaint(), availW)
                            .setLineSpacing(tv.getLineSpacingExtra(), tv.getLineSpacingMultiplier())
                            .setIncludePad(tv.getIncludeFontPadding())
                            .setBreakStrategy(tv.getBreakStrategy())
                            .setHyphenationFrequency(tv.getHyphenationFrequency());
                    int maxLines = tv.getMaxLines();
                    if (maxLines > 0 && maxLines < Integer.MAX_VALUE) builder.setMaxLines(maxLines);
                    if (tv.getEllipsize() != null) builder.setEllipsize(tv.getEllipsize());
                    StaticLayout hintLayout = builder.build();
                    if (hintLayout.getHeight() > availH) textFits = false;
                    int lineCount = hintLayout.getLineCount();
                    for (int i = 0; i < lineCount; i++) {
                        if (hintLayout.getEllipsisCount(i) > 0) ellipsized = true;
                        if (hintLayout.getLineWidth(i) > availW + 0.5f) textFits = false;
                    }
                    if (lineCount == 0) {
                        textFits = false;
                    } else {
                        int renderedEnd = hintLayout.getLineEnd(lineCount - 1);
                        if (renderedEnd < hint.length()
                                && !hint.subSequence(renderedEnd, hint.length()).toString().trim().isEmpty()) {
                            textFits = false;
                        }
                    }
                    continue;
                }
                Layout layout = tv.getLayout();
                if (layout == null) {
                    textFits = false;
                } else {
                    int availW = tv.getWidth() - tv.getTotalPaddingLeft() - tv.getTotalPaddingRight();
                    int availH = tv.getHeight() - tv.getTotalPaddingTop() - tv.getTotalPaddingBottom();
                    if (layout.getHeight() > availH) textFits = false;
                    for (int i = 0; i < layout.getLineCount(); i++) {
                        if (layout.getEllipsisCount(i) > 0) ellipsized = true;
                        if (layout.getLineWidth(i) > availW + 0.5f) textFits = false;
                    }
                }
            }
            node.put("clipped", clipped);
            node.put("ellipsized", ellipsized);
            node.put("textFits", textFits);
            node.put("checkedTextCount", texts.size());
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Record visibility, bounds and enabled state for grouped actions (e.g., Save / Visit / Copy). */
    public UiAuditSnapshot actionStates(String instance, View save, View visit, View copy) {
        try {
            JSONObject actions = new JSONObject();
            if (save != null) actions.put("save", actionEntry(save));
            if (visit != null) actions.put("visit", actionEntry(visit));
            if (copy != null) actions.put("copy", actionEntry(copy));
            JSONObject node = new JSONObject();
            node.put("kind", "action_states");
            node.put("actions", actions);
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Record enabled-state selectors, enabled flag, and current painted fill/ink/stroke for return restoration. */
    public UiAuditSnapshot actionRestoreState(String instance, View button) {
        try {
            JSONObject node = baseView("action_restore", button);
            sampleBackground(button, node);
            JSONObject selectors = new JSONObject();
            putSelectorIfPresent(selectors, "backgroundTint", button.getBackgroundTintList());
            if (button instanceof TextView tv) {
                node.put("inkArgb", argb(tv.getCurrentTextColor()));
                putSelectorIfPresent(selectors, "textColors", tv.getTextColors());
            }
            if (button instanceof MaterialButton mb) {
                ColorStateList stroke = mb.getStrokeColor();
                putSelectorIfPresent(selectors, "strokeColor", stroke);
                putSelectorIfPresent(selectors, "iconTint", mb.getIconTint());
                int sw = mb.getStrokeWidth();
                if (stroke != null) {
                    int currentStroke = stroke.getColorForState(mb.getDrawableState(), stroke.getDefaultColor());
                    node.put("strokeArgb", argb(currentStroke));
                    node.put("outlined", sw > 0 && Color.alpha(currentStroke) > 0);
                } else {
                    node.put("outlined", false);
                }
                node.put("strokeWidthPx", sw);
            }
            node.put("selectors", selectors);
            nodes.put(instance, node);
            return this;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    public String toJson() {
        try {
            return root.toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    public String toCompactJson() {
        return root.toString();
    }

    public void writeTo(File file) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        Files.writeString(file.toPath(), toJson() + "\n", StandardCharsets.UTF_8);
    }

    private static JSONObject baseView(String kind, View view) throws JSONException {
        JSONObject node = new JSONObject();
        node.put("kind", kind);
        node.put("shown", view.isShown() && view.isLaidOut());
        node.put("widthPx", view.getWidth());
        node.put("heightPx", view.getHeight());
        node.put("enabled", view.isEnabled());
        node.put("clickable", view.isClickable());
        node.put("focusable", view.isFocusable());
        return node;
    }

    private static JSONObject actionEntry(View view) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("shown", view.isShown() && view.isLaidOut());
        item.put("widthPx", view.getWidth());
        item.put("heightPx", view.getHeight());
        item.put("enabled", view.isEnabled());
        return item;
    }

    private static boolean isClipped(View view) {
        if (!view.isShown() || !view.isLaidOut() || view.getWidth() <= 0 || view.getHeight() <= 0) return true;
        Rect vis = new Rect();
        if (!view.getGlobalVisibleRect(vis)) return true;
        if (vis.width() < view.getWidth()) return true;
        if (vis.height() >= view.getHeight()) return false;
        // Only exempt vertical clipping when every clipping ancestor is a genuinely vertically
        // scrollable container with enough remaining scroll range to reveal the entire cut-off
        // portion AND whose own viewport aperture is not clipped by any higher non-scrollable
        // ancestor (preventing reversed-nesting false negatives).
        float boxTop = 0f;
        float boxBottom = view.getHeight();
        boolean explainedByVerticalScroll = false;
        View child = view;
        ViewParent vp = view.getParent();
        while (vp instanceof ViewGroup parent) {
            float offsetY = child.getTop() + child.getTranslationY() - parent.getScrollY();
            boxTop += offsetY;
            boxBottom += offsetY;
            boolean verticalScroller = isVerticalScrollContainer(parent);
            boolean clips = verticalScroller || parent.getClipChildren() || parent.getClipToOutline();
            if (clips) {
                boolean clipPad = parent.getClipToPadding();
                float clipTop = clipPad ? parent.getPaddingTop() : 0f;
                float clipBottom = clipPad ? parent.getHeight() - parent.getPaddingBottom() : parent.getHeight();
                boolean overflowTop = boxTop < clipTop - 0.5f;
                boolean overflowBottom = boxBottom > clipBottom + 0.5f;
                if (overflowTop || overflowBottom) {
                    if (!verticalScroller) return true;
                    if (view.getHeight() > (clipBottom - clipTop) + 0.5f) return true;
                    Rect scrollerVis = new Rect();
                    if (!parent.getGlobalVisibleRect(scrollerVis) || scrollerVis.height() < view.getHeight()) return true;
                    if (overflowTop && !canScrollEnough(parent, -1, clipTop, clipBottom, clipTop - boxTop)) return true;
                    if (overflowBottom && !canScrollEnough(parent, 1, clipTop, clipBottom, boxBottom - clipBottom)) return true;
                    explainedByVerticalScroll = true;
                    // Check higher ancestors against the scroller's full viewport aperture rather
                    // than only the currently visible slice, so a fixed outer parent clipping the
                    // scroller fails closed even if the target is partly scrolled.
                    boxTop = clipTop;
                    boxBottom = clipBottom;
                }
            }
            child = parent;
            vp = parent.getParent();
        }
        return !explainedByVerticalScroll;
    }

    private static boolean canScrollEnough(ViewGroup scroller, int direction, float clipTop, float clipBottom, float neededPx) {
        if (!scroller.canScrollVertically(direction)) return false;
        if (scroller instanceof ScrollView || scroller instanceof NestedScrollView) {
            if (direction < 0) {
                return scroller.getScrollY() + 0.5f >= neededPx;
            }
            if (scroller.getChildCount() == 0) return false;
            View content = scroller.getChildAt(0);
            // Match Android ScrollView.getScrollRange() (excludes child margins) vs
            // androidx NestedScrollView.getScrollRange() (includes child topMargin + bottomMargin).
            int childSize = content.getHeight();
            if (scroller instanceof NestedScrollView
                    && content.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp) {
                childSize += lp.topMargin + lp.bottomMargin;
            }
            int viewport = Math.max(0, scroller.getHeight() - scroller.getPaddingTop() - scroller.getPaddingBottom());
            int maxScrollY = Math.max(0, childSize - viewport);
            int remainDown = Math.max(0, maxScrollY - scroller.getScrollY());
            return remainDown + 0.5f >= neededPx;
        }
        // For vertical RecyclerView / AdapterView, only accept when laid-out children directly
        // prove at least neededPx of travel in the required direction; fail closed otherwise.
        if (scroller.getChildCount() == 0) return false;
        if (direction > 0) {
            float maxChildBottom = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < scroller.getChildCount(); i++) {
                View c = scroller.getChildAt(i);
                if (c.getVisibility() != View.GONE) maxChildBottom = Math.max(maxChildBottom, c.getBottom());
            }
            return (maxChildBottom - clipBottom) + 0.5f >= neededPx;
        } else {
            float minChildTop = Float.POSITIVE_INFINITY;
            for (int i = 0; i < scroller.getChildCount(); i++) {
                View c = scroller.getChildAt(i);
                if (c.getVisibility() != View.GONE) minChildTop = Math.min(minChildTop, c.getTop());
            }
            return (clipTop - minChildTop) + 0.5f >= neededPx;
        }
    }

    private static boolean isVerticalScrollContainer(ViewGroup group) {
        if (group instanceof ScrollView || group instanceof NestedScrollView || group instanceof AdapterView<?>) {
            return true;
        }
        if (group instanceof RecyclerView rv) {
            RecyclerView.LayoutManager lm = rv.getLayoutManager();
            return lm != null && lm.canScrollVertically();
        }
        return false;
    }

    private static void collectVisibleTextViews(View view, List<TextView> out) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView tv) {
            out.add(tv);
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectVisibleTextViews(group.getChildAt(i), out);
            }
        }
    }

    private static void sampleBackground(View view, JSONObject node) throws JSONException {
        Drawable bg = view.getBackground();
        if (bg == null || view.getWidth() <= 0 || view.getHeight() <= 0) return;
        Bitmap bmp = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            bg.draw(new Canvas(bmp));
            int cx = bmp.getWidth() / 2;
            int cy = bmp.getHeight() / 2;
            node.put("fillArgb", argb(bmp.getPixel(cx, cy)));
            node.put("edgeArgb", argb(bmp.getPixel(cx, 0)));
        } finally {
            bmp.recycle();
        }
        if (view instanceof MaterialButton mb) {
            ColorStateList stroke = mb.getStrokeColor();
            int currentStroke = stroke == null ? 0
                    : stroke.getColorForState(mb.getDrawableState(), stroke.getDefaultColor());
            node.put("outlined", mb.getStrokeWidth() > 0 && stroke != null && Color.alpha(currentStroke) > 0);
            return;
        }
        Drawable inner = bg instanceof InsetDrawable inset && inset.getDrawable() != null ? inset.getDrawable() : bg;
        if (inner instanceof GradientDrawable gd) {
            node.put("rounded", gd.getCornerRadius() > 0f);
            node.put("outlined", !node.optString("fillArgb").equals(node.optString("edgeArgb")));
        }
    }

    private static boolean hasCompoundDrawable(TextView tv) {
        for (Drawable d : tv.getCompoundDrawablesRelative()) if (d != null) return true;
        for (Drawable d : tv.getCompoundDrawables()) if (d != null) return true;
        return false;
    }

    private static boolean hasScrollableAncestor(View view) {
        ViewParent parent = view.getParent();
        while (parent != null) {
            if (parent instanceof ScrollView || parent instanceof NestedScrollView
                    || parent instanceof RecyclerView || parent instanceof HorizontalScrollView) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    private static boolean isDescendantOf(View child, View ancestor) {
        if (child == ancestor) return true;
        ViewParent parent = child.getParent();
        while (parent != null) {
            if (parent == ancestor) return true;
            parent = parent.getParent();
        }
        return false;
    }

    private static void putSelectorIfPresent(JSONObject target, String key, ColorStateList list) throws JSONException {
        if (list == null) return;
        JSONArray out = new JSONArray();
        int fallback = list.getDefaultColor();
        for (int[] spec : STATE_SPECS) {
            out.put(argb(list.getColorForState(spec, fallback)));
        }
        target.put(key, out);
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }

    private static JSONArray array(int... values) {
        JSONArray arr = new JSONArray();
        for (int v : values) arr.put(v);
        return arr;
    }

    private static String argb(int color) {
        return String.format(Locale.ROOT, "%08X", color);
    }
}
