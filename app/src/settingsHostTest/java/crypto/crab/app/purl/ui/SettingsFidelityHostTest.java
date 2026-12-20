package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.widget.SwitchCompat;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/** Native component/state checks for the confirmed fidelity findings, not device acceptance. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsFidelityHostTest {
    static int tagged(View v,String tag){int n=tag.equals(v.getTag())?1:0;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)n+=tagged(g.getChildAt(i),tag);return n;}
    static boolean inside(View child,View parent){for(View v=child;v!=null;v=v.getParent() instanceof View p?p:null)if(v==parent)return true;return false;}
    static void assertLandingOrder(SettingsActivity screen) {
        var connection = assertDividedRows(screen, R.string.settings_section_connection, R.id.settings_browsing_open, R.id.web_dns_open, R.id.nym_settings_open,
                R.id.i2p_names_open, R.id.sharing_servers_open);
        var limits = assertDividedRows(screen, R.string.size_limits, R.id.settings_archive_limit, R.id.settings_file_limit);
        var app = assertDividedRows(screen, R.string.settings_section_app, R.id.settings_appearance_open, R.id.settings_language_open, R.id.settings_protection_open);
        ViewGroup body = (ViewGroup) connection.getParent();
        assertSame(body, limits.getParent());
        assertSame(body, app.getParent());
        assertEquals(body.indexOfChild(connection) + 1, body.indexOfChild(limits));
        assertEquals(body.indexOfChild(limits) + 1, body.indexOfChild(app));
        TextView dns = screen.findViewById(R.id.web_dns_summary);
        assertTrue(dns.isShown());
        assertTrue(inside(dns, screen.findViewById(R.id.web_dns_open)));
        assertFalse(dns.getText().toString().isBlank());
    }
    private static ViewGroup assertDividedRows(SettingsActivity screen, int title, int... ids) {
        View first = screen.findViewById(ids[0]);
        ViewGroup group = (ViewGroup) first.getParent();
        ViewGroup section = (ViewGroup) group.getParent();
        TextView heading = section.findViewWithTag("settings.group.heading");
        assertEquals(screen.getString(title), heading.getText().toString());
        assertTrue(heading.isAccessibilityHeading());
        int start = group.indexOfChild(first);
        assertEquals(heading.getParent() == group ? 1 : 0, start);
        assertEquals(start + 2 * ids.length - 1, group.getChildCount());
        for (int i = 1; i < ids.length; i++) {
            assertEquals("settings.row.divider", group.getChildAt(start + 2*i - 1).getTag());
            assertSame(screen.findViewById(ids[i]), group.getChildAt(start + 2*i));
        }
        return section;
    }
    @Test public void landingRowsKeepDividersAndOwnedSummaries()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,1);var c=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{var a=c.get();var p=settings(a);layout(root(a));assertEquals(7,tagged(p.screens.get(SettingsPresentation.Page.HOME),"settings.row.divider"));
                assertLandingOrder(a);
                View names=a.findViewById(R.id.i2p_names_summary),summary=a.findViewById(R.id.sharing_servers_summary);
                assertTrue(inside(names,a.findViewById(R.id.i2p_names_open)));assertTrue(inside(summary,a.findViewById(R.id.sharing_servers_open)));
                long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(summary.getVisibility()!=View.VISIBLE&&System.nanoTime()<end){Thread.sleep(5);ShadowLooper.idleMainLooper(20,TimeUnit.MILLISECONDS);}assertEquals(View.VISIBLE,summary.getVisibility());
                if(skin==Appearance.Skin.ZORRO){
                    Bitmap b=Bitmap.createBitmap(822,1782,Bitmap.Config.ARGB_8888);root(a).draw(new Canvas(b));int rule=a.getColor(R.color.e_header_rule);int count=0;for(int y=0;y<p.header.getHeight();y++)if(b.getPixel(411,y)==rule)count++;assertTrue("Red masthead rule",count>=p.ui.dp(2));b.recycle();
                }
            }finally{c.pause().stop().destroy();}
        }
    }
    @Test public void switchesKeepNativeStateAndApprovedPaintedDimensions()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("en",skin,Appearance.Mode.LIGHT,1);var c=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{var a=c.get();var p=settings(a);p.show(SettingsPresentation.Page.BROWSING);layout(root(a));SwitchCompat toggle=a.findViewById(R.id.tor_switch);
                assertEquals(p.ui.dp(52),toggle.getTrackDrawable().getIntrinsicWidth());assertEquals(p.ui.dp(32),toggle.getTrackDrawable().getIntrinsicHeight());assertEquals(p.ui.dp(22),toggle.getThumbDrawable().getIntrinsicWidth());assertTrue(toggle.getHeight()>=p.ui.dp(48));
                // Exercise the drawable's checked paint without writing a preference.
                var d=toggle.getThumbDrawable();d.setBounds(0,0,p.ui.dp(22),p.ui.dp(32));d.setState(new int[]{android.R.attr.state_checked});Bitmap b=Bitmap.createBitmap(p.ui.dp(22),p.ui.dp(32),Bitmap.Config.ARGB_8888);d.draw(new Canvas(b));int ticks=0;for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)if(b.getPixel(x,y)==p.ui.panel)ticks++;assertTrue("Checked thumb contains visible tick",ticks>8);b.recycle();
                assertNotNull(toggle.getContentDescription());assertTrue(toggle.isClickable());
            }finally{c.pause().stop().destroy();}
        }
    }
    @Test public void pendingAppearanceHasOneAnnouncementOwnerAndClearNoticeCard()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);var c=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{var a=c.get();var p=settings(a);p.show(SettingsPresentation.Page.APPEARANCE);a.findViewById(skin==Appearance.Skin.CLEAR?R.id.skin_zorro:R.id.skin_clear).performClick();await(a,"savingAppearance");layout(root(a));
                View status=a.findViewById(R.id.appearance_status),message=a.findViewById(R.id.settings_appearance_message);
                if(skin==Appearance.Skin.ZORRO){assertEquals(View.GONE,status.getVisibility());assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,message.getAccessibilityLiveRegion());}
                else{assertEquals(View.VISIBLE,status.getVisibility());assertNotNull(status.getBackground());assertEquals(p.ui.dp(16),status.getPaddingLeft());}
            }finally{c.pause().stop().destroy();}
        }
    }
    @Test public void infoHasOneScrollerFullReadingWidthAndPinnedClose()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.DARK,2);var c=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{var a=c.get();await(a,"loading");layout(root(a));var p=servers(a);p.info();dialogLayout(p.ui.dialog);View decor=p.ui.dialog.getWindow().getDecorView();assertEquals(a.getString(R.string.settings_section_servers),p.ui.dialog.getWindow().getAttributes().getTitle().toString());ScrollView s=scroll(decor);
                assertEquals("settings.modal.scroll",s.getTag());assertEquals(1,tagged(decor,"settings.modal.scroll"));assertTrue("Full width minus just 16dp on each side",s.getChildAt(0).getWidth()-s.getChildAt(0).getPaddingLeft()-s.getChildAt(0).getPaddingRight()>=p.ui.dp(340));assertTrue("Long provider Info really overflows",range(s)>0);
                s.scrollTo(0,range(s));assertFalse(s.canScrollVertically(1));assertTrue(text(s).contains(a.getString(R.string.settings_section_controls)));
                ViewGroup frame=decor.findViewWithTag("settings.modal.frame");View footer=frame.getChildAt(frame.getChildCount()-1);assertTrue(footer.getBottom()<=frame.getHeight());assertTrue(footer.getHeight()>=p.ui.dp(48));assertFalse(inside(footer,s));p.ui.dismiss();
            }finally{c.pause().stop().destroy();}
        }
    }
    @Test public void savedModesAndResponsiveSaveRetainOriginalFields()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);var c=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{var a=c.get();await(a,"loading");var p=servers(a);layout(root(a));assertEquals(p.ui.dp(p.ui.zorro?6:12),((android.graphics.drawable.GradientDrawable)p.selector.getBackground()).getCornerRadius(),.1f);((CompoundButton)a.findViewById(R.id.sharing_official)).setChecked(true);a.findViewById(R.id.sharing_save).performClick();await(a,"saving");layout(root(a));
                if(skin==Appearance.Skin.ZORRO){String shown=visibleText(p.saved);assertTrue(shown.contains(a.getString(R.string.settings_section_official_operator)));assertTrue(shown.contains(a.getString(R.string.settings_section_official_limits)));View edit=a.findViewById(R.id.sharing_edit),restore=a.findViewById(R.id.sharing_restore);assertTrue(restore.getTop()-edit.getBottom()>=p.ui.dp(12));a.findViewById(R.id.sharing_edit).performClick();}
                ((CompoundButton)a.findViewById(R.id.sharing_custom)).setChecked(true);layout(root(a));EditText port=a.findViewById(R.id.sharing_port);assertNotNull(port.getKeyListener());port.setText("40x01");assertEquals("40x01",port.getText().toString());assertFalse(a.findViewById(R.id.sharing_save).isEnabled());
                assertEquals(View.VISIBLE,a.findViewById(R.id.sharing_port_error_row).getVisibility());assertTrue(((TextView)a.findViewById(R.id.sharing_port_error)).getText().length()>0);
                if(skin==Appearance.Skin.CLEAR){var node=port.createAccessibilityNodeInfo();assertTrue(node.isContentInvalid());assertNotNull(node.getError());}
                assertEquals(R.id.sharing_port,((TextView)a.findViewById(R.id.sharing_port_label)).getLabelFor());
                p.root.measure(View.MeasureSpec.makeMeasureSpec(822,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.EXACTLY));p.root.layout(0,0,822,900);assertSame("Short available window moves Save inline",p.body,p.actions.getParent());layout(root(a));assertSame("Tall window restores pinned Save",p.root,p.actions.getParent());assertEquals("40x01",port.getText().toString());
                port.setText("4001");a.findViewById(R.id.sharing_save).performClick();await(a,"saving");if(skin==Appearance.Skin.ZORRO)assertFalse(visibleText(p.saved).contains(a.getString(R.string.settings_section_official_operator)));
            }finally{c.pause().stop().destroy();}
        }
    }
}
