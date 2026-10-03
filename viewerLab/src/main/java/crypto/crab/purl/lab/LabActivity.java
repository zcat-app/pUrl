package crypto.crab.purl.lab;

import android.app.Activity;
import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Shared diagnostic UI. Checkpoint identity belongs to each backend, never to row position. */
public abstract class LabActivity extends Activity implements LabBackend.Listener {
    public static final String SCRIPTS = "lab.scripts", PROXY = "lab.proxy", UNAVAILABLE = "lab.unavailable";
    public static final String PROXY_ONLY_HOST = "lab.proxyOnlyHost";
    LabBackend backend;
    LabFixture fixture;
    volatile boolean ready;
    volatile String pageTitle = "", lastStatus = "starting";
    final LinkedHashMap<String, Checkpoint> pending = new LinkedHashMap<>();
    final List<Checkpoint> history = new ArrayList<>();
    private final List<String> rows = new ArrayList<>();
    private final List<String> rowIds = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private String selected;
    private boolean ended;
    static final class Checkpoint {
        final String id, stage, method, url, details;
        Checkpoint(String id, String stage, String method, String url, String details) {
            this.id=id; this.stage=stage; this.method=method; this.url=url; this.details=details;
        }
    }
    protected abstract LabBackend createBackend();
    protected abstract int engineName();
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.lab_activity);
        ((TextView)findViewById(R.id.engine)).setText(engineName());
        ((TextView)findViewById(R.id.details)).setMovementMethod(new ScrollingMovementMethod());
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_activated_1, rows);
        ListView list = findViewById(R.id.events);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            selected = rowIds.get(position);
            showSelected();
        });
        try { fixture = new LabFixture(getIntent().getBooleanExtra(PROXY_ONLY_HOST, getIntent().getBooleanExtra(PROXY, true))); }
        catch (IOException error) { status("Fixture could not start: " + error.getClass().getSimpleName()); return; }
        backend = createBackend();
        findViewById(R.id.home).setOnClickListener(v -> { if (ready) backend.load(fixture.home()); });
        findViewById(R.id.back).setOnClickListener(v -> { if (ready) backend.back(); });
        findViewById(R.id.reload).setOnClickListener(v -> { if (ready) backend.reload(); });
        ((Switch)findViewById(R.id.pause)).setOnCheckedChangeListener((button, checked) -> backend.setPaused(checked));
        findViewById(R.id.step).setOnClickListener(v -> decideSelected(true));
        findViewById(R.id.drop).setOnClickListener(v -> decideSelected(false));
        findViewById(R.id.run).setOnClickListener(v -> runAll());
        findViewById(R.id.disconnect).setOnClickListener(v -> {
            backend.disconnect(); ready = false; status(getString(R.string.lost));
            v.setEnabled(false);
        });
        int port = getIntent().getBooleanExtra(PROXY, true) ? fixture.proxyPort() : 0;
        if (getIntent().getBooleanExtra(UNAVAILABLE, false)) port = fixture.unavailablePort();
        backend.attach(this, (FrameLayout)findViewById(R.id.browser),
                new LabBackend.Config("127.0.0.1", port, getIntent().getBooleanExtra(SCRIPTS, true)), this);
    }
    void pause() { ((Switch)findViewById(R.id.pause)).setChecked(true); }
    void runAll() { ((Switch)findViewById(R.id.pause)).setChecked(false); backend.setPaused(false); }
    private void decideSelected(boolean allow) { if (selected != null) backend.decide(selected, allow); }
    @Override public void ready() { ui(() -> { ready=true; lastStatus="Ready"; render(); backend.load(fixture.home()); }); }
    @Override public void checkpoint(String id, String stage, String method, String url, String details) {
        ui(() -> {
            var event = new Checkpoint(id, stage, method, url, details);
            pending.put(id, event); history.add(event);
            if (history.size() > 300) history.remove(0);
            if (selected == null) selected=id;
            render(); showSelected();
        });
    }
    @Override public void resolved(String id) {
        ui(() -> {
            pending.remove(id);
            if (id.equals(selected)) selected = pending.isEmpty() ? null : pending.keySet().iterator().next();
            render(); showSelected();
        });
    }
    @Override public void status(String text) { ui(() -> { lastStatus=text; render(); }); }
    @Override public void title(String title) { ui(() -> { pageTitle=title; render(); }); }
    private void ui(Runnable action) { runOnUiThread(() -> { if (!ended && !isFinishing() && !isDestroyed()) action.run(); }); }
    private void render() {
        ((TextView)findViewById(R.id.status)).setText(getString(R.string.summary,
                lastStatus, pageTitle, fixture == null ? 0 : fixture.receipts.size(), pending.size()));
        rows.clear(); rowIds.clear();
        for (var event : pending.values()) {
            rowIds.add(event.id);
            rows.add(getString(R.string.event, event.stage, event.method, event.url));
        }
        adapter.notifyDataSetChanged();
        if (selected != null) ((ListView)findViewById(R.id.events)).setItemChecked(rowIds.indexOf(selected), true);
    }
    private void showSelected() {
        var event = pending.get(selected);
        ((TextView)findViewById(R.id.details)).setText(event == null ? getString(R.string.select)
                : getString(R.string.details, event.id, event.method, event.url, event.details));
    }
    @Override protected void onDestroy() {
        ended = true;
        if (backend != null) backend.close();
        if (fixture != null) fixture.close();
        super.onDestroy();
    }
}
