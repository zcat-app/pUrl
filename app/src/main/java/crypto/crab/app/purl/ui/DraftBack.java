package crypto.crab.app.purl.ui;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ViewerPresentation;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Protect only Back. A completed save or delete still finishes through its original owner. */
public final class DraftBack extends OnBackPressedCallback implements DefaultLifecycleObserver {
    private final AppearanceActivity owner;
    private final BooleanSupplier changed;
    private AlertDialog prompt;

    public DraftBack(AppearanceActivity owner, BooleanSupplier changed) {
        super(true);
        this.owner = owner;
        this.changed = changed;
        owner.getLifecycle().addObserver(this);
        owner.getOnBackPressedDispatcher().addCallback(owner, this);
    }

    @Override public void handleOnBackPressed() {
        if (prompt != null || owner.isFinishing()) return;
        if (!changed.getAsBoolean()) {
            owner.finish();
            return;
        }
        final int style = AppearanceActivity.isZorro(owner) ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned;
        prompt = new AlertDialog.Builder(owner, style)
                .setTitle(R.string.discard_draft_title)
                .setNegativeButton(R.string.draft_keep_editing, null)
                .setPositiveButton(R.string.draft_discard, (dialog, which) -> {
                    if (dialog == prompt) owner.finish();
                }).create();
        prompt.setOnDismissListener(dialog -> { if (prompt == dialog) prompt = null; });
        ScreenCapturePolicy.showDialog(prompt, owner);
        ViewerPresentation.adaptDialog(prompt, owner);
    }

    @Override public void onDestroy(LifecycleOwner source) {
        if (prompt != null) prompt.dismiss();
        prompt = null;
    }
}
