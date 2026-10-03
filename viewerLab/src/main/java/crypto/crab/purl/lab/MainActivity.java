package crypto.crab.purl.lab;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Separate application, with no access to pURL preferences or saved data. */
public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        var layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 48, 24, 24);
        layout.setFitsSystemWindows(true);
        var notice = new TextView(this);
        notice.setText(R.string.scope);
        layout.addView(notice);
        var scripts = new Switch(this);
        scripts.setText(R.string.scripts);
        scripts.setChecked(true);
        layout.addView(scripts);
        var proxy = new Switch(this);
        proxy.setText(R.string.proxy);
        proxy.setChecked(true);
        layout.addView(proxy);
        add(layout, R.string.adapter, AdapterActivity.class, scripts, proxy);
        add(layout, R.string.cdp, CdpActivity.class, scripts, proxy);
        add(layout, R.string.gecko, GeckoActivity.class, scripts, proxy);
        add(layout, R.string.original_fit, OriginalFitActivity.class, scripts, proxy);
        setContentView(layout);
    }
    private void add(LinearLayout layout, int label, Class<? extends Activity> type,
                     Switch scripts, Switch proxy) {
        var button = new Button(this);
        button.setText(label);
        button.setOnClickListener(v -> startActivity(new Intent(this, type)
                .putExtra(LabActivity.SCRIPTS, scripts.isChecked())
                .putExtra(LabActivity.PROXY, proxy.isChecked())));
        layout.addView(button);
    }
}
