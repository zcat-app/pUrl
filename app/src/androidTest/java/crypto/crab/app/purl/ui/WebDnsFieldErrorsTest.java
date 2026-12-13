package crypto.crab.app.purl.ui;

import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.WebDnsEditor;

import static org.junit.Assert.*;

/** Invalid Save stays offline. Both drafts and each field’s independent error remain local to the dialog. */
@RunWith(AndroidJUnit4.class)
public final class WebDnsFieldErrorsTest {
    @Test public void collapsedCustomDraftOpensAtTheInvalidFieldsWithoutSavingOrEchoingInput() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (var scenario = ActivityScenario.<SettingsActivity>launch(new Intent(context, SettingsActivity.class))) {
            scenario.onActivity(owner -> {
                var dialog = WebDnsPicker.show(owner, WebDnsEditor.Scope.SETTINGS, null,
                        () -> fail("An invalid draft must not be saved"));
                try {
                    EditText url = dialog.findViewById(R.id.web_dns_address);
                    EditText ip = dialog.findViewById(R.id.web_dns_ip);
                    TextView addressMessage = dialog.findViewById(R.id.web_dns_address_error);
                    TextView ipMessage = dialog.findViewById(R.id.web_dns_ip_error);
                    View advanced = dialog.findViewById(R.id.web_dns_advanced);
                    if (((View) url.getParent()).getVisibility() == View.GONE) advanced.performClick();
                    String endpoint = "https://resolver.purl-fixture.org/dns-query";
                    String invalid = endpoint + "?private=value";
                    url.setText(invalid);
                    ip.setText("192.168.1.1");
                    advanced.performClick();
                    dialog.findViewById(R.id.web_dns_save).performClick();
                    assertTrue(dialog.isShowing());
                    assertEquals(View.VISIBLE, ((View) url.getParent()).getVisibility());
                    assertEquals(invalid, url.getText().toString());
                    assertEquals("192.168.1.1", ip.getText().toString());
                    assertEquals(owner.getString(R.string.web_dns_query_error), addressMessage.getText().toString());
                    assertEquals(owner.getString(R.string.web_dns_ip_remedy), ipMessage.getText().toString());
                    assertTrue(url.createAccessibilityNodeInfo().isContentInvalid());
                    assertEquals(addressMessage.getText().toString(),
                            url.createAccessibilityNodeInfo().getError().toString());
                    assertFalse(addressMessage.getContentDescription().toString().contains("private"));
                    url.setText(endpoint);
                    assertEquals(View.GONE, addressMessage.getVisibility());
                    assertFalse(url.createAccessibilityNodeInfo().isContentInvalid());
                    assertEquals(View.VISIBLE, ipMessage.getVisibility());
                    assertTrue(ip.createAccessibilityNodeInfo().isContentInvalid());
                    ip.setText("11.0.0.82");
                    assertEquals(View.GONE, ipMessage.getVisibility());
                    assertEquals(endpoint, url.getText().toString());
                } finally {
                    dialog.dismiss();
                }
            });
        }
    }
}
