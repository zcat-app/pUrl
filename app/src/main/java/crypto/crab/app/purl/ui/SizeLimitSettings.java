package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.ArchiveLimitSettings;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import java.io.IOException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Independent editors. Reads after recreation queue behind any accepted write. */
final class SizeLimitSettings {
    private static final String STATE = "settings.size.draft";
    private static final ThreadPoolExecutor IO = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), task -> {
                final var thread = new Thread(task, "purl-size-settings");
                thread.setDaemon(true);
                return thread;
            });
    private final SettingsActivity activity;
    private final SettingsSurfaces ui;
    private View archiveRow, fileRow;
    private TextView archiveSummary, fileSummary, feedback, guidance;
    private RadioGroup choices;
    private FileLimitEditor editor;
    private AlertDialog dialog;
    private Integer archive, file, saving;
    private Bundle draft;
    private boolean loading, closed;
    private long generation;

    SizeLimitSettings(SettingsActivity activity, SettingsSurfaces ui) {
        this.activity = activity;
        this.ui = ui;
    }

    void bind(LinearLayout row, boolean forArchive) {
        final var value = ui.text(ui.str(R.string.live_limit_loading), 14, false, ui.muted);
        value.setId(forArchive ? R.id.settings_archive_limit_value : R.id.settings_file_limit_value);
        ui.add((LinearLayout) row.getChildAt(1), value);
        row.setEnabled(false);
        if (forArchive) {
            archiveRow = row;
            archiveSummary = value;
        } else {
            fileRow = row;
            fileSummary = value;
        }
    }

    private boolean active() {
        return !closed && isSafeContext(activity) && !activity.isFinishing();
    }

    private static Integer read(Context context, boolean forArchive) {
        try {
            return forArchive ? ArchiveLimitSettings.read(context) : LiveFileSettings.read(context);
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    void refresh() {
        if (saving != null || loading || !active()) return;
        loading = true;
        render();
        final long request = ++generation;
        final var app = activity.getApplicationContext();
        final boolean withArchive = archiveRow != null;
        try {
            IO.execute(() -> {
                final Integer installedFile = read(app, false);
                final Integer installedArchive = withArchive ? read(app, true) : null;
                activity.runOnUiThread(() -> loaded(request, installedFile, installedArchive));
            });
        } catch (RuntimeException rejected) {
            loaded(request, null, null);
        }
    }

    private void loaded(long request, Integer installedFile, Integer installedArchive) {
        if (!active() || generation != request) return;
        file = installedFile;
        archive = installedArchive;
        loading = false;
        render();
        if (dialog != null) {
            if (choices != null) updateGuidance();
            return;
        }
        final var restore = draft;
        draft = null;
        if (restore == null) return;
        final boolean forArchive = restore.getBoolean("archive");
        if (forArchive && archiveRow == null) return;
        final int submitted = restore.getInt("submitted", 0);
        final Integer current = forArchive ? archive : file;
        // Never resubmit. An accepted write can have finished while the old screen was gone.
        if (submitted != 0 && Integer.valueOf(submitted).equals(current)) return;
        if (forArchive) showArchive(restore.getInt("choice"));
        else showFile(restore);
        if (submitted != 0) failure(forArchive);
    }

    private void render() {
        renderRow(fileRow, fileSummary, file, R.string.size_file_summary);
        if (archiveRow != null) renderRow(archiveRow, archiveSummary, archive, R.string.size_archive_summary);
        if (dialog != null) enableEditor();
    }

    private void renderRow(View row, TextView summary, Integer value, int label) {
        row.setEnabled(!loading && saving == null);
        summary.setText(loading ? ui.str(R.string.live_limit_loading)
                : value == null ? ui.str(R.string.live_limit_unavailable) : activity.getString(label, value));
    }

    private AlertDialog.Builder builder() {
        return new AlertDialog.Builder(activity, ui.zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned);
    }

    void openFile() {
        if (active() && dialog == null && fileRow.isEnabled()) showFile(null);
    }

    private void showFile(Bundle state) {
        editor = new FileLimitEditor(activity, builder(), file == null ? "" : file.toString());
        if (state != null) editor.restore(state);
        show(editor.dialog(), false);
        if (file == null) editor.feedback(ui.str(R.string.live_limit_read_error));
    }

    void openArchive() {
        if (active() && dialog == null && archiveRow != null && archiveRow.isEnabled())
            showArchive(archive == null ? 0 : archive);
    }

    private void showArchive(int selected) {
        final var body = ui.column();
        body.setPadding(0, ui.dp(8), 0, ui.dp(8));
        choices = new RadioGroup(activity);
        option(R.id.archive_limit_64, R.string.size_default);
        option(R.id.archive_limit_128, R.string.size_large);
        if (selected == 64 || selected == 128)
            choices.check(selected == 64 ? R.id.archive_limit_64 : R.id.archive_limit_128);
        ui.add(body, choices);
        feedback = ui.paragraph("", false);
        feedback.setVisibility(View.GONE);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(body, feedback);
        ui.add(body, ui.paragraph(ui.str(R.string.size_archive_scope), false));
        guidance = ui.paragraph("", true);
        guidance.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(body, guidance);
        updateGuidance();
        choices.setOnCheckedChangeListener((group, id) -> {
            updateGuidance();
            enableEditor();
        });
        final var viewport = new ScrollView(activity);
        viewport.addView(body);
        show(builder().setTitle(R.string.size_archive_title).setView(viewport)
                .setPositiveButton(R.string.save, null).setNegativeButton(android.R.string.cancel, null).create(), true);
        if (archive == null) message(ui.str(R.string.size_archive_unreadable));
    }

    private void option(int id, int label) {
        final var button = new RadioButton(activity);
        button.setId(id);
        button.setText(label);
        button.setMinHeight(ui.dp(52));
        button.setTextSize(16);
        button.setTextColor(ui.ink);
        button.setPadding(ui.dp(8), ui.dp(6), 0, ui.dp(6));
        button.setButtonTintList(ColorStateList.valueOf(ui.primary));
        choices.addView(button, new RadioGroup.LayoutParams(-1, -2));
    }

    private int selected() {
        final int id = choices.getCheckedRadioButtonId();
        return id == R.id.archive_limit_64 ? 64 : id == R.id.archive_limit_128 ? 128 : 0;
    }

    private void updateGuidance() {
        final int limit = selected();
        guidance.setText(limit == 0 ? "" : file == null ? ui.str(R.string.size_file_unknown)
                : activity.getString(file > limit ? R.string.size_over
                : file == limit ? R.string.size_equal : R.string.size_under, file, limit));
    }

    private void show(AlertDialog opened, boolean forArchive) {
        dialog = opened;
        opened.setOnDismissListener(ignored -> {
            if (dialog != opened) return;
            dialog = null;
            editor = null;
            choices = null;
            feedback = guidance = null;
        });
        ScreenCapturePolicy.showDialog(opened, activity);
        opened.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!active() || dialog != opened || !opened.isShowing() || loading || saving != null) return;
            final Integer wanted = forArchive ? Integer.valueOf(selected()) : editor.requestedLimit();
            if (wanted != null && wanted > 0) submit(forArchive, wanted);
        });
        enableEditor();
    }

    private void enableEditor() {
        if (dialog == null) return;
        final boolean busy = saving != null;
        if (editor != null) editor.busy(busy);
        else {
            for (int i = 0; i < choices.getChildCount(); i++) choices.getChildAt(i).setEnabled(!busy);
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(!busy);
            dialog.setCancelable(!busy);
        }
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setEnabled(!loading && !busy && (choices == null || selected() != 0));
    }

    private void message(CharSequence text) {
        if (editor != null) editor.feedback(text);
        else {
            feedback.setText(text);
            feedback.setVisibility(View.VISIBLE);
        }
    }

    private void submit(boolean forArchive, int wanted) {
        final var app = activity.getApplicationContext();
        saving = wanted;
        message(ui.str(forArchive ? R.string.size_archive_saving : R.string.live_limit_saving));
        render();
        try {
            IO.execute(() -> {
                boolean written = false;
                try {
                    if (forArchive) ArchiveLimitSettings.save(app, wanted);
                    else LiveFileSettings.save(app, wanted);
                    written = true;
                } catch (IOException | RuntimeException rejected) {
                    // Report what is actually readable after the attempted write.
                }
                final Integer installed = read(app, forArchive);
                final boolean accepted = written && Integer.valueOf(wanted).equals(installed);
                activity.runOnUiThread(() -> complete(forArchive, installed, accepted));
            });
        } catch (RuntimeException rejected) {
            complete(forArchive, forArchive ? archive : file, false);
        }
    }

    private void complete(boolean forArchive, Integer installed, boolean accepted) {
        if (!active()) return;
        saving = null;
        if (forArchive) archive = installed;
        else file = installed;
        render();
        if (accepted) dialog.dismiss();
        else failure(forArchive);
    }

    private void failure(boolean forArchive) {
        final Integer current = forArchive ? archive : file;
        message(current == null ? ui.str(forArchive ? R.string.size_archive_unreadable : R.string.live_limit_read_error)
                : activity.getString(R.string.size_failed, current));
    }

    void restore(Bundle state) {
        draft = state == null ? null : state.getBundle(STATE);
    }

    void save(Bundle state) {
        if (dialog != null && dialog.isShowing()) {
            final Bundle snapshot = editor == null ? new Bundle() : editor.snapshot();
            snapshot.putBoolean("archive", choices != null);
            if (choices != null) snapshot.putInt("choice", selected());
            if (saving != null) snapshot.putInt("submitted", saving);
            state.putBundle(STATE, snapshot);
        } else if (draft != null) state.putBundle(STATE, draft);
    }

    void close() {
        closed = true;
        if (dialog != null) dialog.dismiss();
    }
}
