package dev.jetta.telemetry;

import android.app.Activity;
import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.Bundle;
import android.widget.*;
import org.json.JSONObject;

public final class Home extends Activity {
    private Trips trips;
    private TelemetryPanel telemetry;
    private LinearLayout panel;
    private TextView sessions, status;
    private Button tripButton, download, copy, phone;
    private String diagnosticCode;
    private boolean busy, visible;
    private JSONObject proposal;
    private ConnectivityManager network;
    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                runOnUiThread(() -> { if (visible && !busy && !checkedOnline && !(BuildConfig.UPDATE_DOCTOR && diagnosticCode != null)) check(false); });
        }
        @Override public void onLost(Network n) { runOnUiThread(() -> checkedOnline = false); }
    };
    private boolean checkedOnline;
    private TextView label(String text) {
        TextView v = new TextView(this);
        v.setTextSize(18);
        v.setText(text);
        panel.addView(v);
        return v;
    }
    private Button button(String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        panel.addView(b);
        return b;
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        trips = new Trips(this);
        network = getSystemService(ConnectivityManager.class);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        scroll.addView(panel);
        setContentView(scroll);
        if (BuildConfig.UPDATE_DOCTOR) {
            label("Check the installed Jetta preview update").setTextSize(24);
            label("Tests the published build 2 against your installed preview. Android handles installation.");
        } else {
        TextView rpm=label("");
        rpm.setTextSize(26);
        telemetry=new TelemetryPanel(VehicleFeed.UNAVAILABLE,trips,rpm,label(""));
        label("Samples require a verified vehicle feed and an open trip while this screen is active. Voltage and gaps cannot measure parked current draw.");
        tripButton = button("Start trip", () -> {
            if (trips.active()) trips.stop(); else trips.start();
            refreshTrips();
        });
        sessions = label("");
        refreshTrips();
        }
        if (BuildConfig.TELEMETRY_CANDIDATE) return;
        button("Check for update", () -> check(false));
        long available = getSharedPreferences("updates", MODE_PRIVATE).getLong("available",0);
        status = label(available > 0 ? "Previously found build " + available + ". Check online to verify." : "Waiting for internet");
        download = button("Download and review update", () -> check(true));
        download.setEnabled(false);
        phone = button("Show on phone", () -> new PhoneReport(this,diagnosticCode).show());
        phone.setVisibility(android.view.View.GONE);
        copy = button("Copy diagnostic code", () -> {
            if (diagnosticCode != null) getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("Update diagnostic",diagnosticCode));
        });
        copy.setVisibility(android.view.View.GONE);
        if (saved != null && saved.getString("reportCode") != null) {
            setReport(saved.getString("reportCode"));
            status.setText(saved.getString("reportStatus"));
        }
        if (BuildConfig.UPDATE_DOCTOR) return;
        JobScheduler jobs = getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(73) == null)
            jobs.schedule(new JobInfo.Builder(73, new ComponentName(this, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(6*60*60*1000L).build());
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (diagnosticCode != null) {
            state.putString("reportCode",diagnosticCode);
            state.putString("reportStatus",status.getText().toString());
        }
    }
    private void refreshTrips() {
        boolean active=trips.active();
        telemetry.recording(active);
        tripButton.setText(active ? "End trip" : "Start trip");
        sessions.setText("Recent trips\n" + trips.recent());
    }
    @Override protected void onStart() {
        super.onStart();
        visible = true;
        checkedOnline = false;
        if (!BuildConfig.TELEMETRY_CANDIDATE) network.registerDefaultNetworkCallback(callback);
    }
    @Override protected void onStop() {
        visible = false;
        if (!BuildConfig.TELEMETRY_CANDIDATE) network.unregisterNetworkCallback(callback);
        super.onStop();
    }
    @Override protected void onResume() {
        super.onResume();
        if (telemetry!=null) telemetry.start();
    }
    @Override protected void onPause() {
        if (telemetry!=null) telemetry.stop();
        super.onPause();
    }
    @Override protected void onDestroy() { trips.close(); super.onDestroy(); }

    private void check(boolean retrieve) {
        if (busy) return;
        diagnosticCode = null;
        phone.setVisibility(android.view.View.GONE);
        copy.setVisibility(android.view.View.GONE);
        busy = true;
        checkedOnline = true;
        status.setText(retrieve ? "Downloading and verifying…" : "Checking GitHub…");
        download.setEnabled(false);
        new Thread(() -> {
            try {
                JSONObject m = Updates.check(this);
                if (retrieve && m != null) Updates.download(this,m);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    busy = false;
                    proposal = m;
                    download.setEnabled(m != null);
                    status.setText(m == null ? "Up to date" : "Update available: build " + m.optLong("versionCode"));
                    setReport(m == null ? "UP_TO_DATE" : (retrieve ? "APK_VERIFIED" : "UPDATE_FOUND"));
                    if (retrieve && m != null && visible) install();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    busy = false;
                    download.setEnabled(proposal != null);
                    showFault(e instanceof Fault ? (Fault)e : new Fault(Fault.Kind.INTERNAL));
                });
            }
        }, "jetta-update").start();
    }
    void showFault(Fault failure) {
        setReport(failure.code);
        status.setText(failure.display());
        copy.setVisibility(android.view.View.VISIBLE);
    }

    void setReport(String code) {
        diagnosticCode = code;
        phone.setVisibility(android.view.View.VISIBLE);
    }
    void install() {
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateFile.uri(this),"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(i);
            setReport("HANDOFF_OK");
            status.setText("Update verified and sent to Android's installer.");
        }
        catch (ActivityNotFoundException | SecurityException e) { showFault(new Fault(Fault.Kind.INSTALL)); }
    }
}
