package dev.jetta.probe;

import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

public final class ProbeActivity extends Activity {
    private static final ComponentName SERVICE = new ComponentName(
            "com.hcn.autocan", "com.hcn.autocan.service.CanService");
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        status = new TextView(this);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        status.setPadding(padding, padding, padding, padding);
        status.setTextSize(22);
        scroll.addView(status);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        status.setText("Live RPM unavailable\nUnsupported by this probe\n\n"
                + "HCN service check\n" + serviceStatus()
                + "\n\nA verified read-only RPM interface is needed for this firmware.");
    }

    private String serviceStatus() {
        PackageManager pm = getPackageManager();
        try {
            ServiceInfo info = pm.getServiceInfo(SERVICE, 0);
            if (!info.exported) return "Service found. Access is internal to the vendor app.";
            if (info.permission != null && pm.checkPermission(info.permission, getPackageName())
                    != PackageManager.PERMISSION_GRANTED) {
                return "Service found. This app lacks its required permission.";
            }
            return "Enabled, exported service found. RPM support is unverified.";
        } catch (PackageManager.NameNotFoundException e) {
            return "No enabled matching service visible to this app.";
        } catch (SecurityException e) {
            return "Android restricted the service lookup.";
        }
    }
}
