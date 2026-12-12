package dev.jetta.telemetry;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.TextView;
import java.util.Arrays;
import java.util.Locale;

final class TelemetryPanel {
    private static final long FRESH_MS=5000, INTERVAL_MS=1000;
    private final VehicleFeed feed;
    private final TextView[] labels;
    private final Trips trips;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final long[] seen={-1,-1}, stored={-1,-1};
    private final double[] values=new double[2];
    private boolean recording;
    private int generation;
    private final Runnable expire=this::refresh;

    TelemetryPanel(VehicleFeed feed, Trips trips, TextView rpm, TextView voltage) {
        this.feed=feed; this.trips=trips; labels=new TextView[]{rpm,voltage};
    }
    void start() {
        int session=++generation;
        refresh();
        if (feed.supports(VehicleFeed.Metric.RPM) || feed.supports(VehicleFeed.Metric.VOLTAGE)) {
            feed.start((metric,value)->{
                if (generation!=session || !feed.supports(metric) || !metric.valid(value)) return;
                long now=SystemClock.elapsedRealtime();
                int i=metric.ordinal();
                seen[i]=now;
                values[i]=value;
                if (recording && (stored[i]<0 || now-stored[i]>=INTERVAL_MS)) {
                    trips.record(metric,value,System.currentTimeMillis());
                    stored[i]=now;
                }
                refresh();
            });
        }
    }
    void recording(boolean active) {
        if (active!=recording) Arrays.fill(stored,-1);
        recording=active;
    }
    void stop() {
        generation++;
        feed.stop();
        ui.removeCallbacks(expire);
        Arrays.fill(seen,-1);
    }
    private void refresh() {
        ui.removeCallbacks(expire);
        long now=SystemClock.elapsedRealtime(), next=Long.MAX_VALUE;
        for (VehicleFeed.Metric metric:VehicleFeed.Metric.values()) {
            int i=metric.ordinal();
            String text;
            if (!feed.supports(metric)) text=metric.label+" source unavailable";
            else if (seen[i]<0) text=metric.label+" waiting for data";
            else if (now-seen[i]>=FRESH_MS) text=metric.label+" stale";
            else {
                text=metric.label+String.format(Locale.ROOT,metric==VehicleFeed.Metric.RPM?" %.0f rpm":" %.2f V",values[i]);
                next=Math.min(next,FRESH_MS-(now-seen[i]));
            }
            labels[i].setText(text);
        }
        if (next!=Long.MAX_VALUE) ui.postDelayed(expire,next);
    }
}
