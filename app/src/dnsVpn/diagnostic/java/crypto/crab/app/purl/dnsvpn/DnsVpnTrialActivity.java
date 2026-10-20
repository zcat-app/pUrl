package crypto.crab.app.purl.dnsvpn;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.VpnService;
import android.os.Bundle;
import android.os.IBinder;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import crypto.crab.app.purl.utils.LanguageUtils;

/** Fixed English diagnostic UI in the excluded trial source set only. */
public final class DnsVpnTrialActivity extends Activity {
    private DnsVpnTrialService.LocalBinder binder;
    private boolean bound;
    public DnsVpnTrialService.Session session;
    public boolean prepared, denied;
    private TextView status;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            binder = (DnsVpnTrialService.LocalBinder) service;
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            binder = null; if (session != null) session.stop();
        }
    };
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LanguageUtils.updateBaseContextLocale(base));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final var rows = new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setText("P-053 disposable DNS-only VPN trial. Occupies the VPN slot. No production protection claim.");
        rows.addView(status);
        final var prepare = new Button(this); prepare.setText("Prepare trial VPN");
        prepare.setOnClickListener(ignored -> prepareTrial()); rows.addView(prepare);
        final var start = new Button(this); start.setText("Start DNS trial");
        start.setOnClickListener(ignored -> {
            try { beginTrial(); } catch (Exception error) { status.setText(error.toString()); }
        }); rows.addView(start);
        final var stop = new Button(this); stop.setText("Stop DNS trial");
        stop.setOnClickListener(ignored -> { if (session != null) session.stop(); }); rows.addView(stop);
        setContentView(rows);
        bound = bindService(new Intent(this, DnsVpnTrialService.class), connection, BIND_AUTO_CREATE);
    }
    public void prepareTrial() {
        final Intent consent = VpnService.prepare(this);
        if (consent == null) prepared = true;
        else startActivityForResult(consent, 53);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 53) { prepared = result == RESULT_OK; denied = !prepared; }
    }
    public boolean connected() { return binder != null; }
    public void beginTrial() throws Exception {
        if (!prepared || binder == null || session != null) throw new IllegalStateException("Fresh prepared trial binding required");
        session = binder.begin();
        status.setText("DNS trial active; automatic deadline 120 seconds. Stop explicitly after observations.");
    }
    @Override protected void onDestroy() {
        // The original Service retires its reader after the final real binding
        // is released. An instrumentation application-context binding may retain
        // this same trial while ActivityScenario replaces its UI Activity.
        if (bound) unbindService(connection);
        super.onDestroy();
    }
}
