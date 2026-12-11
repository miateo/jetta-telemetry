package dev.jetta.telemetry;
import android.app.job.*;

public final class UpdateJob extends JobService {
    private volatile Thread worker;
    @Override public boolean onStartJob(JobParameters params) {
        worker = new Thread(() -> {
            boolean retry = false;
            try {
                org.json.JSONObject m = Updates.check(this);
                getSharedPreferences("updates", MODE_PRIVATE).edit()
                    .putLong("available", m == null ? 0 : m.getLong("versionCode")).apply();
            } catch (Exception e) { retry = true; }
            final boolean reschedule = retry;
            Thread current = Thread.currentThread();
            new android.os.Handler(getMainLooper()).post(() -> {
                if (worker == current) { worker = null; jobFinished(params,reschedule); }
            });
        });
        worker.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        Thread t = worker;
        worker = null;
        if (t != null) t.interrupt();
        return true;
    }
}
