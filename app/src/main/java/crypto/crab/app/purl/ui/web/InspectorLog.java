package crypto.crab.app.purl.ui.web;

import android.app.Dialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Collections;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.ViewUtils;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static crypto.crab.app.purl.ui.web.InspectorWorkspace.full;
import static crypto.crab.app.purl.ui.web.InspectorWorkspace.move;
import static crypto.crab.app.purl.ui.web.ViewerPresentation.setVisible;

/** A window on the current queue, original request fields and full console list. No request commands live here. */
final class InspectorLog {
    static final int QUEUE = 1, CONSOLE = 2, REQUESTS = 3;
    private static final int[] LABELS = {R.string.ux_viewer_queue_view,R.string.ux_viewer_console_view,R.string.ux_viewer_requests_view};
    private final InspectorWorkspace owner;
    final LinearLayout queue;
    private final LinearLayout stored, queuePage, requestsPage;
    private final TextView emptyQueue, queueCount;
    private Dialog dialog;
    private AlertDialog choices;
    private View shortcutOpener;
    private Runnable cancelPendingFocusReturn;
    private TextView picker, emptyConsole, copy;
    private LinearLayout pages;
    private ScrollView detailScroll;
    private RecyclerView console;
    private WebConsoleRecycleAdapter adapter;
    private List<WebConsoleItem> entries = Collections.emptyList();
    private int selection = REQUESTS;

    InspectorLog(InspectorWorkspace owner) {
        this.owner = owner;
        View root = owner.root;
        LinearLayout advanced = root.findViewById(R.id.advanced_layout);
        queue = root.findViewById(R.id.debug_queue);
        stored = owner.column(); stored.setVisibility(View.GONE);
        advanced.addView(stored,full());
        queuePage = owner.column(); requestsPage = owner.column();
        stored.addView(queuePage,full()); stored.addView(requestsPage,full());
        queueCount = owner.label(R.id.ux_viewer_workspace_queue_count,14,R.attr.purlText,true);
        queuePage.addView(queueCount,full());
        emptyQueue = owner.label(View.NO_ID,14,R.attr.purlMuted,false);
        emptyQueue.setText(R.string.ux_viewer_queue_empty); queuePage.addView(emptyQueue,full());
        move(queuePage,queue,full());
        // WebActivity binds these objects before the pane is opened and always updates those same references.
        move(requestsPage,root.findViewById(R.id.request_layout),full());
        move(requestsPage,root.findViewById(R.id.response_layout),full());
    }

    void bindConsole(List<WebConsoleItem> rows) { entries = rows; dataChanged(); }
    void dataChanged() {
        owner.eventCount(entries.size());
        if (adapter != null) adapter.notifyDataSetChanged();
        refresh();
    }
    void refresh() {
        if (dialog == null) return;
        queueCount.setText(owner.context.getString(R.string.ux_viewer_queue_count,queue.getChildCount()));
        setVisible(emptyQueue,queue.getChildCount()==0);
        setVisible(console,selection==CONSOLE && !entries.isEmpty());
        setVisible(emptyConsole,selection==CONSOLE && entries.isEmpty());
        ConsoleCopy.refresh(copy,entries);
    }
    int selected() { return selection; }
    void select(int value) {
        selection = value >= QUEUE && value <= REQUESTS ? value : REQUESTS;
        if (dialog == null) return;
        move(stored,queuePage,full()); move(stored,requestsPage,full());
        if (selection != CONSOLE) move(pages,selection == QUEUE ? queuePage : requestsPage,full());
        setVisible(detailScroll,selection != CONSOLE);
        setVisible(console,selection == CONSOLE && !entries.isEmpty());
        setVisible(copy,selection == CONSOLE);
        picker.setText(LABELS[selection-1]);
        picker.setContentDescription(owner.context.getString(R.string.ux_viewer_inspector_view)+", "+picker.getText());
        detailScroll.scrollTo(0,0);
        refresh();
    }
    void open(int value) {
        open(value, null);
    }

    void openConsole(View opener) {
        open(CONSOLE, opener);
    }

    private void open(int value, View shortcut) {
        if (dialog != null) { select(value); return; }
        cancelFocusReturn();
        final int logSelection = selection;
        shortcutOpener = shortcut;
        Dialog current = new Dialog(owner.context);
        current.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog = current;
        LinearLayout body = owner.dialogColumn(R.string.debugger_log);
        LinearLayout bar = new LinearLayout(owner.context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        picker = owner.label(R.id.ux_viewer_workspace_picker,14,R.attr.purlText,true);
        picker.setMinimumHeight(owner.dp(48)); picker.setFocusable(true);
        picker.setBackground(owner.clickFace(android.graphics.Color.TRANSPARENT,4,0));
        owner.setArrow(picker,owner.zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s);
        picker.setOnClickListener(v -> choose());
        bar.addView(picker,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        copy = owner.label(R.id.console_copy,14,R.attr.purlPrimary,true);
        copy.setText(R.string.design_copy); copy.setContentDescription(owner.context.getText(R.string.console_copy_description));
        copy.setMinimumHeight(owner.dp(48)); copy.setMinWidth(owner.dp(48)); copy.setGravity(Gravity.CENTER); copy.setFocusable(true);
        bar.addView(copy,new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT));
        ClipboardManager clipboard = (ClipboardManager)owner.context.getSystemService(Context.CLIPBOARD_SERVICE);
        ConsoleCopy.bind(copy,entries,() -> dialog == current && current.isShowing() && selection==CONSOLE
                        && ViewUtils.isSafeContext(owner.context),clipboard==null ? null : clipboard::setPrimaryClip);
        body.addView(bar,full()); owner.divider(body,owner.lineColor());
        detailScroll = new ScrollView(owner.context);
        detailScroll.setId(R.id.debugger_dialog_body);
        pages = owner.column(); detailScroll.addView(pages);
        body.addView(detailScroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        console = new RecyclerView(owner.context); console.setId(R.id.dialog_console_log);
        console.setLayoutManager(new LinearLayoutManager(owner.context));
        adapter = new WebConsoleRecycleAdapter(entries); console.setAdapter(adapter);
        body.addView(console,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        emptyConsole = owner.label(R.id.console_empty,14,R.attr.purlMuted,false);
        emptyConsole.setText(R.string.console_empty);
        body.addView(emptyConsole,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        owner.closeFooter(body,current);
        current.setContentView(body);
        current.setOnDismissListener(d -> {
            if (choices != null) choices.dismiss();
            move(stored,queuePage,full()); move(stored,requestsPage,full());
            console.setAdapter(null); adapter=null; console=null; picker=null; copy=null;
            emptyConsole=null; pages=null; detailScroll=null; dialog=null;
            if (shortcut == null) {
                View opener = owner.root.findViewById(R.id.debugger_log_bar);
                if (opener.isShown()) opener.requestFocus();
            } else {
                selection = logSelection;
                if (shortcutOpener == shortcut) restoreShortcutFocus(shortcut);
            }
            shortcutOpener = null;
        });
        select(value);
        owner.showDialog(current,R.string.debugger_log,owner.dialogWidth(),
                owner.dp(owner.context.getResources().getConfiguration().fontScale>=1.5f ? 494 : 354));
    }
    private void choose() {
        CharSequence[] labels = new CharSequence[LABELS.length];
        for (int i=0;i<labels.length;i++) labels[i]=owner.context.getText(LABELS[i]);
        choices = new AlertDialog.Builder(owner.context).setTitle(R.string.ux_viewer_inspector_view)
                .setSingleChoiceItems(labels,selection-1,(d,i) -> { select(i+1); d.dismiss(); })
                .setNegativeButton(android.R.string.cancel,null).create();
        choices.setOnDismissListener(d -> { choices=null; if (picker!=null) picker.requestFocus(); });
        ScreenCapturePolicy.showDialog(choices,owner.context);
        ViewerPresentation.adaptDialog(choices,owner.context);
    }
    private void restoreShortcutFocus(View opener) {
        if (!opener.isShown()) return;
        final Runnable restore = () -> {
            cancelPendingFocusReturn = null;
            if (dialog != null || !opener.isShown() || !opener.hasWindowFocus()) return;
            if (!opener.isInTouchMode()) opener.requestFocus();
            opener.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        };
        if (opener.hasWindowFocus()) {
            postFocusReturn(opener, restore);
            return;
        }

        final var observer = opener.getViewTreeObserver();
        final ViewTreeObserver.OnWindowFocusChangeListener listener = hasFocus -> {
            if (!hasFocus) return;
            cancelFocusReturn();
            postFocusReturn(opener, restore);
        };
        cancelPendingFocusReturn = () -> {
            if (observer.isAlive()) observer.removeOnWindowFocusChangeListener(listener);
        };
        observer.addOnWindowFocusChangeListener(listener);
    }

    private void postFocusReturn(View opener, Runnable restore) {
        // Let the Activity window finish restoring its keyboard mode and focus first.
        if (opener.post(restore)) cancelPendingFocusReturn = () -> opener.removeCallbacks(restore);
    }

    void cancelFocusReturn() {
        if (cancelPendingFocusReturn != null) {
            cancelPendingFocusReturn.run();
            cancelPendingFocusReturn = null;
        }
    }

    void workspaceHidden() {
        cancelFocusReturn();
        shortcutOpener = null;
    }

    void close() {
        workspaceHidden();
        if (choices != null) choices.dismiss();
        if (dialog != null) dialog.dismiss();
    }
}
