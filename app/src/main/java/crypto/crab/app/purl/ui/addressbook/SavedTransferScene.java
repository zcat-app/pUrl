package crypto.crab.app.purl.ui.addressbook;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferCodec;

/** The approved transfer scenes. This class never performs I/O or decides transaction admission. */
final class SavedTransferScene {
    private final BookmarkTransferActivity activity;
    private String shownKey;
    SavedTransferScene(BookmarkTransferActivity activity){this.activity=activity;}
    private String exportMessage(BookmarkTransferCoordinator.ExportIssue issue) {
        if (issue.reason() == BookmarkTransferCodec.ExportReason.ROW_COUNT)
            return activity.getString(R.string.saved_export_rows, BookmarkTransferCodec.MAX_ROWS);
        if (issue.reason() == BookmarkTransferCodec.ExportReason.DOCUMENT_BYTES)
            return activity.getString(R.string.saved_export_size, BookmarkTransferCodec.MAX_BYTES / (1024 * 1024));
        if (issue.field() == null || issue.ordinal() < 1)
            return activity.getString(R.string.saved_ui_export_format_body);
        final int label;
        final int limit;
        switch (issue.field()) {
            case URL -> {
                label = SavedUi.z(activity) ? R.string.editor_url_zorro : R.string.editor_link_clear;
                limit = BookmarkTransferCodec.MAX_URL;
            }
            case NAME -> { label = R.string.editor_name; limit = BookmarkTransferCodec.MAX_NAME; }
            case TOPIC -> { label = R.string.editor_topic; limit = BookmarkTransferCodec.MAX_TOPIC; }
            case DESCRIPTION -> { label = R.string.editor_description_clear; limit = BookmarkTransferCodec.MAX_DESCRIPTION; }
            default -> { return activity.getString(R.string.saved_ui_export_format_body); }
        }
        final String field = activity.getString(label);
        final String bookmarkName = issue.label().isEmpty() ? activity.getString(R.string.saved_export_unnamed) : issue.label();
        return issue.reason() == BookmarkTransferCodec.ExportReason.MALFORMED_UNICODE
                ? activity.getString(R.string.saved_export_unicode, bookmarkName, field)
                : activity.getString(R.string.saved_export_field, bookmarkName, field, limit);
    }

    void render(BookmarkTransferCoordinator.Snapshot s,boolean lost,int picker,boolean exportOperation){
        var state=s.state;
        boolean settled=state==BookmarkTransferCoordinator.State.IDLE||state==BookmarkTransferCoordinator.State.COMPLETE||state==BookmarkTransferCoordinator.State.FAILED||state==BookmarkTransferCoordinator.State.CANCELLED;
        boolean complete=state==BookmarkTransferCoordinator.State.COMPLETE&&s.failure==BookmarkTransferCoordinator.Failure.NONE;
        boolean ready=state==BookmarkTransferCoordinator.State.PICK_EXPORT;
        boolean active=!settled;
        boolean cancellable=active&&state!=BookmarkTransferCoordinator.State.APPLYING;
        boolean startable=settled&&picker==0&&!s.busy;
        for(int id:new int[]{R.id.transfer_import,R.id.transfer_export}){View button=activity.findViewById(id);button.setEnabled(startable);button.setStateDescription(startable?null:activity.getString(R.string.transfer_unavailable_now));}
        activity.findViewById(R.id.saved_transfer_entries).setVisibility(settled&&!complete?View.VISIBLE:View.GONE);
        activity.findViewById(R.id.transfer_destination_panel).setVisibility(ready?View.VISIBLE:View.GONE);
        activity.findViewById(R.id.transfer_destination).setEnabled(ready&&picker==0);
        var cancel=activity.findViewById(R.id.transfer_cancel);cancel.setVisibility(active?View.VISIBLE:View.GONE);cancel.setEnabled(cancellable);cancel.setStateDescription(cancellable?null:activity.getString(R.string.transfer_cancel_unavailable));
        activity.findViewById(R.id.transfer_done).setVisibility(complete?View.VISIBLE:View.GONE);
        activity.findViewById(R.id.transfer_bar).setVisibility(active||complete?View.VISIBLE:View.GONE);
        boolean working=state==BookmarkTransferCoordinator.State.READING||state==BookmarkTransferCoordinator.State.WRITING||state==BookmarkTransferCoordinator.State.EXPORTING||state==BookmarkTransferCoordinator.State.APPLY_PENDING||state==BookmarkTransferCoordinator.State.APPLYING;
        activity.findViewById(R.id.transfer_progress).setVisibility(working?View.VISIBLE:View.GONE);
        String key=state+"/"+s.failure+"/"+lost+"/"+(working&&s.slow)+"/"+s.legacyInvalid+"/"+s.added+"/"+exportOperation
                +"/"+s.exportIssue+"/"+s.stageFailed;
        if(key.equals(shownKey))return;shownKey=key;
        var column=activity.findViewById(R.id.saved_transfer_content);var params=(androidx.constraintlayout.widget.ConstraintLayout.LayoutParams)column.getLayoutParams();params.verticalBias=active&&!ready||complete?.5f:0;column.setLayoutParams(params);
        ((android.widget.ScrollView)activity.findViewById(R.id.transfer_scroll)).scrollTo(0,0);
        int title=0,body=R.string.saved_ui_entry_notice,portrait=R.drawable.e_saved_alert_warning;
        boolean warning=false;
        int heading=R.string.saved_ui_transfer;
        if(lost){title=R.string.saved_ui_lost;body=exportOperation?R.string.saved_ui_export_lost_body:R.string.saved_ui_lost_body;warning=true;}
        else if(s.failure!=BookmarkTransferCoordinator.Failure.NONE){
            switch(s.failure){
                case STORAGE:
                    title=R.string.saved_ui_storage;
                    body=!exportOperation ? R.string.saved_ui_storage_body
                            : s.stageFailed ? R.string.saved_export_stage : R.string.saved_ui_export_storage_body;
                    break;
                case FORMAT:title=exportOperation?R.string.saved_ui_export_format:R.string.saved_ui_format;body=exportOperation?R.string.saved_ui_export_format_body:R.string.saved_ui_format_body;break;
                case BUSY:title=R.string.saved_ui_busy;body=R.string.saved_ui_busy_body;warning=true;break;
                default:title=exportOperation?R.string.saved_ui_provider_error:R.string.saved_ui_import_provider_error;body=exportOperation?R.string.saved_ui_provider_error_body:R.string.saved_ui_import_provider_error_body;
            }
            portrait=warning?R.drawable.e_saved_alert_warning:R.drawable.e_saved_stop_error;
        }else switch(state){
            case READING:case PICK_IMPORT:heading=R.string.saved_ui_import_title;title=R.string.saved_ui_reading;body=R.string.saved_ui_reading_body;portrait=R.drawable.e_saved_import_info;break;
            case EXPORTING:heading=R.string.saved_ui_export_title;title=R.string.saved_ui_exporting;body=R.string.saved_ui_exporting_body;portrait=R.drawable.e_saved_export_info;break;
            case WRITING:heading=R.string.saved_ui_export_title;title=R.string.saved_ui_writing;body=R.string.saved_ui_writing_body;portrait=R.drawable.e_saved_export_info;break;
            case APPLY_PENDING:heading=R.string.saved_ui_import_title;title=R.string.saved_ui_pending;body=R.string.saved_ui_pending_body;portrait=R.drawable.e_saved_import_info;break;
            case APPLYING:heading=R.string.saved_ui_import_title;title=R.string.saved_ui_applying;body=R.string.saved_ui_applying_body;portrait=R.drawable.e_saved_import_info;break;
            case PICK_EXPORT:heading=R.string.saved_ui_export_title;title=R.string.saved_ui_ready;body=R.string.saved_ui_ready_body;portrait=R.drawable.e_saved_export_info;break;
            case CANCELLED:title=R.string.saved_ui_cancelled;body=R.string.saved_ui_cancelled_body;portrait=R.drawable.e_saved_confused_warning;break;
            case COMPLETE:title=s.preview==null?R.string.saved_ui_export_done:R.string.saved_ui_import_done;body=R.string.saved_ui_done_body;portrait=s.preview==null?R.drawable.e_saved_export_info:R.drawable.e_saved_import_info;break;
            default:break;
        }
        if(working&&s.slow&&state!=BookmarkTransferCoordinator.State.APPLYING){title=R.string.saved_ui_slow;body=state==BookmarkTransferCoordinator.State.WRITING?R.string.saved_ui_slow_writing_body:R.string.saved_ui_slow_body;warning=true;portrait=R.drawable.e_saved_alert_warning;}
        ((TextView)activity.findViewById(R.id.transfer_title_text)).setText(heading);
        CharSequence copy=activity.getString(body);
        if (!lost && exportOperation && s.failure == BookmarkTransferCoordinator.Failure.FORMAT
                && s.exportIssue != null) copy = exportMessage(s.exportIssue);
        if (complete && s.candidate != null) {
            copy = activity.getString(R.string.saved_export_counts, s.candidate.included(),
                    s.candidate.omissions().size()) + "\n" + copy;
        }
        if(complete&&s.preview!=null)copy=activity.getResources().getQuantityString(R.plurals.transfer_imported_bookmarks,s.added,s.added);
        var host=(LinearLayout)activity.findViewById(R.id.saved_transfer_message);host.removeAllViews();
        final boolean blockedExport = exportOperation && state == BookmarkTransferCoordinator.State.FAILED
                && switch (s.failure) {
                    case STORAGE, FORMAT, PROVIDER -> true;
                    case BUSY, NONE -> false;
                };
        SavedUi.MessageKind kind = warning ? SavedUi.MessageKind.WARNING
                : blockedExport ? SavedUi.MessageKind.EXPORT_ERROR
                : s.failure != BookmarkTransferCoordinator.Failure.NONE || state == BookmarkTransferCoordinator.State.CANCELLED
                    || state == BookmarkTransferCoordinator.State.IDLE ? SavedUi.MessageKind.STATUS
                : SavedUi.MessageKind.NEUTRAL;
        View message=SavedUi.message(activity,title,copy,portrait,kind);
        if(!SavedUi.z(activity)&&state==BookmarkTransferCoordinator.State.IDLE&&!lost&&s.failure==BookmarkTransferCoordinator.Failure.NONE){
            var notice=new LinearLayout(activity);notice.setGravity(android.view.Gravity.TOP);notice.setPadding(SavedUi.dp(activity,14),SavedUi.dp(activity,14),SavedUi.dp(activity,14),SavedUi.dp(activity,14));notice.setBackgroundResource(R.drawable.b_bg_round12);notice.setBackgroundTintList(android.content.res.ColorStateList.valueOf(activity.getColor(R.color.b_surface_container)));
            var icon=SavedUi.art(activity,R.drawable.b_ic_info,20);icon.setImageTintList(android.content.res.ColorStateList.valueOf(activity.getColor(R.color.b_on_surface_variant)));notice.addView(icon);var text=SavedUi.text(activity,copy,false);text.setTextSize(14);text.setTag("saved.message.body");var lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(SavedUi.dp(activity,12));text.setLayoutParams(lp);notice.addView(text);message=notice;
        }
        message.findViewWithTag("saved.message.body").setId(R.id.transfer_info);host.addView(message);
        LinearLayout warningSlot = activity.findViewById(R.id.saved_transfer_provider_warning);
        if (warningSlot != null) warningSlot.removeAllViews();
        if(ready){
            final TextView contents = activity.findViewById(R.id.saved_export_scope);
            contents.setText(s.candidate == null || s.candidate.omissions().isEmpty()
                    ? activity.getString(R.string.saved_ui_all_links)
                    : activity.getString(R.string.saved_export_counts, s.candidate.included(),
                            s.candidate.omissions().size()));
            var warningText = SavedUi.message(activity, 0, activity.getString(R.string.saved_ui_provider),
                    R.drawable.e_saved_alert_warning,
                    warningSlot == null ? SavedUi.MessageKind.WARNING : SavedUi.MessageKind.LIMIT);
            SavedUi.space(warningText, 16, 0);
            (warningSlot == null ? host : warningSlot).addView(warningText);
            if(s.legacyInvalid){var legacy=SavedUi.text(activity,activity.getString(R.string.transfer_export_legacy),false);SavedUi.space(legacy,12,0);host.addView(legacy);}
            ((TextView)activity.findViewById(R.id.transfer_destination_hint)).setText("purl-bookmarks.json");
        }
        if(complete&&s.preview!=null){var unchanged=SavedUi.text(activity,activity.getString(R.string.saved_ui_import_done_body),false);SavedUi.space(unchanged,12,0);host.addView(unchanged);}
    }
}
