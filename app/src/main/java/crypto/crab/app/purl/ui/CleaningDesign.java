package crypto.crab.app.purl.ui;

import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatDialog;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.ViewUtils;

/** Approved Cleaning presentation only. The Activity/session and shared dispatchers own every command. */
final class CleaningDesign {
    private final PurlActivity owner;
    private final boolean zorro;
    private Dialog current;

    CleaningDesign(PurlActivity owner,boolean zorro) {
        this.owner=owner;this.zorro=zorro;
        owner.findViewById(R.id.clean_open_help).setOnClickListener(this::openingHelp);
        owner.findViewById(R.id.clean_open_help).setContentDescription(owner.getString(R.string.clean_open_help_title));
        owner.findViewById(R.id.clean_open_help).setTooltipText(owner.getString(R.string.clean_open_help_title));
        owner.findViewById(R.id.clean_params_help).setOnClickListener(this::parameterHelp);
        owner.findViewById(R.id.clean_params_help).setContentDescription(owner.getString(R.string.clean_params_help_title));
        owner.findViewById(R.id.clean_params_help).setTooltipText(owner.getString(R.string.clean_params_help_title));
        View disclosure=owner.findViewById(R.id.clean_params_disclosure);
        disclosure.setClickable(true);disclosure.setFocusable(true);
        ViewCompat.setAccessibilityHeading(disclosure,true);
        disclosure.setOnClickListener(v->owner.findViewById(R.id.action_detail).performClick());
        owner.findViewById(R.id.cleaning_actions_label).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ViewCompat.setAccessibilityDelegate(disclosure,new AccessibilityDelegateCompat(){@Override public void onInitializeAccessibilityNodeInfo(View host,AccessibilityNodeInfoCompat info){super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());}});
        if(zorro)owner.findViewById(R.id.action_info).setOnClickListener(this::menu);
    }

    void disclosure(boolean expanded) {
        View trigger=owner.findViewById(R.id.clean_params_disclosure);
        trigger.setContentDescription(owner.getString(expanded?R.string.ux_cleaning_hide_details:R.string.ux_cleaning_show_details));
        ViewCompat.setStateDescription(trigger,owner.getString(expanded?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed));
        TextView title=owner.findViewById(R.id.cleaning_actions_label);
        var arrow=androidx.appcompat.content.res.AppCompatResources.getDrawable(owner,zorro
                ?(expanded?R.drawable.e_ic_expand_less:R.drawable.e_ic_expand_more)
                :(expanded?R.drawable.b_ic_expand_less:R.drawable.b_ic_expand_more));
        if(arrow!=null){arrow.setBounds(0,0,dp(18),dp(18));arrow.setTint(color(R.attr.purlText));}
        title.setCompoundDrawablesRelative(null,null,arrow,null);title.setCompoundDrawablePadding(dp(10));
    }

    private final java.util.Map<Integer, Runnable> restoreOpening = new java.util.HashMap<>();

    private void openingEnabled(MaterialButton button, boolean enabled) {
        if (button.isEnabled() == enabled) return;
        if (enabled) {
            // Restore stateful selectors before Material propagates the enabled state.
            final Runnable restore = restoreOpening.remove(button.getId());
            if (restore != null) restore.run();
            button.setEnabled(true);
            return;
        }
        final var ink = button.getTextColors();
        final var fill = button.getBackgroundTintList();
        final var stroke = button.getStrokeColor();
        final int width = button.getStrokeWidth();
        final var foreground = button.getForeground();
        restoreOpening.put(button.getId(), () -> {
            button.setTextColor(ink);
            button.setBackgroundTintList(fill);
            button.setStrokeColor(stroke);
            button.setStrokeWidth(width);
            button.setForeground(foreground);
        });
        button.setEnabled(false);
        if (zorro) {
            button.setStrokeWidth(0);
            button.setForeground(owner.getDrawable(R.drawable.e_editor_button_off_outline));
        } else {
            button.setTextColor(owner.getColorStateList(R.color.b_on_disabled));
            button.setBackgroundTintList(owner.getColorStateList(R.color.b_disabled_container));
            button.setStrokeColor(owner.getColorStateList(R.color.b_disabled_outline));
            button.setStrokeWidth(dp(1));
        }
    }

    void opening(OpeningPresentation shown, String address) {
        final MaterialButton web = owner.findViewById(R.id.action_preview);
        final MaterialButton nym = owner.findViewById(R.id.clean_open_nym);
        final boolean fixed = shown.fixedByDestination();
        web.setText(fixed
                ? (shown.route() == OpeningPresentation.Route.I2P ? R.string.design_route_i2p : R.string.archive_route_tor)
                : R.string.clean_route_web);
        web.setContentDescription(web.getText());
        for (int id : new int[]{R.id.clean_open_tor, R.id.clean_open_nym, R.id.action_open_link}) {
            final TextView action = owner.findViewById(id);
            action.setVisibility(fixed ? View.GONE : View.VISIBLE);
            action.setContentDescription(action.getText());
        }
        openingEnabled(web, shown.supported());
        openingEnabled(owner.findViewById(R.id.clean_open_tor), shown.supported() && !fixed);
        openingEnabled(owner.findViewById(R.id.action_open_link), shown.supported() && !fixed);
        final boolean nymEligible = shown.supported() && !fixed && NymDestinationPolicy.permitsExplicitVisit(address);
        if (nym.isEnabled() != nymEligible) {
            nym.setIcon(nymEligible ? null : owner.getDrawable(zorro ? R.drawable.e_ic_lock : R.drawable.b_ic_lock));
            if (zorro) {
                nym.setStrokeWidth(nymEligible ? owner.getResources().getDimensionPixelSize(R.dimen.e_stroke_ink) : 0);
                nym.setForeground(nymEligible ? null : owner.getDrawable(R.drawable.e_editor_button_off_outline));
            } else {
                // Clear's disabled boundary must remain opaque against both the Visit card and the button.
                final var disabledInk = owner.getColorStateList(R.color.b_on_disabled);
                nym.setStrokeWidth(nymEligible ? web.getStrokeWidth() : dp(2));
                nym.setStrokeColor(nymEligible ? web.getStrokeColor() : owner.getColorStateList(R.color.b_outline));
                nym.setBackgroundTintList(nymEligible ? ColorStateList.valueOf(color(R.attr.purlSurface))
                        : owner.getColorStateList(R.color.b_disabled_container));
                nym.setTextColor(nymEligible ? web.getTextColors() : disabledInk);
                nym.setIconTint(nymEligible ? web.getIconTint() : disabledInk);
            }
            nym.setEnabled(nymEligible);
        }
        // The same localized reason remains on the button for accessibility, without a second spoken stop.
        owner.findViewById(R.id.clean_nym_unavailable).setVisibility(!fixed && !nymEligible ? View.VISIBLE : View.GONE);
        ViewCompat.setStateDescription(nym, nymEligible ? null : owner.getText(R.string.nym_destination_unavailable));
        final TextView required = owner.findViewById(R.id.clean_open_required_hint);
        required.setVisibility(fixed ? View.VISIBLE : View.GONE);
        required.setText(shown.route() == OpeningPresentation.Route.I2P
                ? R.string.clean_i2p_required : R.string.clean_onion_required);
    }

    void render(boolean entry,String source,boolean showSpeech) {
        View ways=owner.findViewById(R.id.clean_entry_ways);if(ways!=null)ways.setVisibility(entry && source.isEmpty()?View.VISIBLE:View.GONE);
        View speech=owner.findViewById(R.id.clean_result_speech);if(speech!=null)speech.setVisibility(showSpeech?View.VISIBLE:View.GONE);
    }

    private void openingHelp(View trigger) {
        info(trigger,R.string.clean_open_help_title,new String[][]{
            {owner.getString(R.string.clean_inside_title),owner.getString(R.string.clean_inside_body,owner.getString(R.string.clean_route_web),owner.getString(R.string.archive_route_tor),owner.getString(R.string.nym_route_name)) + "\n\n" + owner.getString(R.string.nym_destination_unavailable)},
            {owner.getString(R.string.clean_outside_title),owner.getString(R.string.clean_outside_body,owner.getString(R.string.clean_browser))+"\n\n"+owner.getString(R.string.clean_browser_fallback)},
            {owner.getString(R.string.clean_scope_title),owner.getString(R.string.clean_scope_body)}});
    }

    private void parameterHelp(View trigger) {
        info(trigger,R.string.clean_params_help_title,new String[][]{
            {owner.getString(R.string.clean_keep_title),owner.getString(R.string.clean_defaults_help)+"\n\n"+owner.getString(zorro?R.string.clean_keep_portrait:R.string.clean_keep_switch)},
            {owner.getString(R.string.clean_undo_title),owner.getString(R.string.clean_undo_body,owner.getString(R.string.ux_cleaning_undo))},
            {owner.getString(R.string.clean_reset_title),owner.getString(R.string.clean_reset_body,owner.getString(R.string.clean_reset_short))}});
    }

    private void info(View trigger,int title,String[][] sections) {
        if(!ViewUtils.isSafeContext(owner))return;
        owner.finishCleaningFieldStep();
        AppCompatDialog dialog=new AppCompatDialog(owner);
        LinearLayout root=column();root.setPadding(dp(20),dp(20),dp(20),dp(20));
        GradientDrawable face=new GradientDrawable();face.setColor(color(R.attr.purlSurface));face.setCornerRadius(dp(zorro?6:24));face.setStroke(dp(1),color(R.attr.purlOutline));root.setBackground(face);
        TextView heading=label(owner.getString(title),20,true);heading.setAccessibilityHeading(true);if(zorro)heading.setTypeface(Typeface.SERIF,Typeface.BOLD_ITALIC);root.addView(heading,full());
        ScrollView scroll=new ScrollView(owner);scroll.setFillViewport(false);LinearLayout body=column();body.setPadding(0,dp(20),0,dp(12));scroll.addView(body,full());root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        for(String[] section:sections) {
            TextView sectionTitle=label(section[0],16,true);sectionTitle.setAccessibilityHeading(true);body.addView(sectionTitle,full());
            TextView text=label(section[1],16,false);LinearLayout.LayoutParams lp=full();lp.topMargin=dp(8);lp.bottomMargin=dp(20);body.addView(text,lp);
        }
        MaterialButton close=new MaterialButton(owner);close.setText(R.string.close);close.setTextSize(16);close.setMinHeight(dp(48));close.setAllCaps(false);
        close.setBackgroundTintList(ColorStateList.valueOf(color(zorro?R.attr.purlPrimary:R.attr.purlSurface)));close.setTextColor(color(zorro?R.attr.purlOnPrimary:R.attr.purlPrimary));close.setStrokeColor(ColorStateList.valueOf(color(R.attr.purlOutline)));close.setStrokeWidth(dp(1));close.setCornerRadius(dp(zorro?6:32));root.addView(close,full());
        dialog.setContentView(root);close.setOnClickListener(v->{if(current==dialog && dialog.isShowing())dialog.dismiss();});
        register(dialog,trigger);ScreenCapturePolicy.showDialog(dialog,owner);
        if(dialog.getWindow()!=null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width=Math.min(dp(560),owner.getResources().getDisplayMetrics().widthPixels-dp(40)),max=(int)(owner.getResources().getDisplayMetrics().heightPixels*.88f);
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST));
            dialog.getWindow().setLayout(width,Math.min(max,root.getMeasuredHeight()));
        }
    }

    private void menu(View trigger) {
        if(!ViewUtils.isSafeContext(owner))return;
        owner.finishCleaningFieldStep();
        BottomSheetDialog dialog=new BottomSheetDialog(owner);View content=owner.getLayoutInflater().inflate(R.layout.e_clean_menu,null);dialog.setContentView(content);
        bindMenu(content.findViewById(R.id.clean_menu_home),dialog,()->owner.returnToExistingHome());
        bindMenu(content.findViewById(R.id.clean_menu_guide),dialog,()->owner.startActivity(new Intent(owner,UserGuideActivity.class)));
        content.findViewById(R.id.clean_menu_close).setOnClickListener(v->{if(current==dialog && dialog.isShowing())dialog.dismiss();});
        dialog.getBehavior().setMaxWidth(dp(640));dialog.getBehavior().setMaxHeight((int)(owner.getResources().getDisplayMetrics().heightPixels*.9f));dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        register(dialog,trigger);ScreenCapturePolicy.showDialog(dialog,owner);
    }

    private void bindMenu(View row,Dialog dialog,Runnable action) {
        ViewCompat.setAccessibilityDelegate(row,new AccessibilityDelegateCompat(){@Override public void onInitializeAccessibilityNodeInfo(View host,AccessibilityNodeInfoCompat info){super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());}});
        row.setOnClickListener(v->{if(current!=dialog || !dialog.isShowing() || !ViewUtils.isSafeContext(owner))return;dialog.dismiss();action.run();});
    }

    private void register(Dialog dialog,View trigger) {
        if(current!=null && current.isShowing())current.dismiss();current=dialog;owner.trackCleaningSheet(dialog,trigger);
    }
    private LinearLayout column(){LinearLayout value=new LinearLayout(owner);value.setOrientation(LinearLayout.VERTICAL);return value;}
    private LinearLayout.LayoutParams full(){return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);}
    private TextView label(String text,int sp,boolean bold){TextView value=new TextView(owner);value.setText(text);value.setTextSize(sp);value.setTextColor(color(R.attr.purlText));value.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return value;}
    private int color(int attr){return AppearanceResources.color(owner,attr);}
    private int dp(int value){return Math.round(value*owner.getResources().getDisplayMetrics().density);}
}
