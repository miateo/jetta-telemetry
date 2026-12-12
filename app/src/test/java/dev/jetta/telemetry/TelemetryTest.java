package dev.jetta.telemetry;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Looper;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.time.Duration;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class TelemetryTest {
    static final VehicleFeed.Metric RPM=VehicleFeed.Metric.RPM, V=VehicleFeed.Metric.VOLTAGE;
    static final class Fixture implements VehicleFeed {
        Listener listener;
        public boolean supports(Metric m){return true;}
        public void start(Listener l){listener=l;}
        public void stop(){listener=null;}
    }
    Context context=RuntimeEnvironment.getApplication();
    private static TextView find(View v,String text) {
        if (v instanceof TextView && ((TextView)v).getText().toString().contains(text)) return (TextView)v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                TextView found=find(group.getChildAt(i),text);
                if(found!=null)return found;
            }
        }
        return null;
    }
    @Test public void launcherWithoutSourceNeverCreatesSamples() {
        org.junit.Assume.assumeFalse(BuildConfig.UPDATE_DOCTOR);
        org.robolectric.android.controller.ActivityController<Home> controller=Robolectric.buildActivity(Home.class).setup();
        View root=controller.get().getWindow().getDecorView();
        assertNotNull(find(root,"RPM source unavailable"));
        assertNotNull(find(root,"Vehicle 12 V source unavailable"));
        find(root,"Start trip").performClick();
        find(root,"End trip").performClick();
        assertNotNull(find(root,"0 retained samples"));
        controller.pause().stop().destroy();
    }
    @Test public void testOnlyFeedIndependentSignalsRateLimitFreshnessAndLifecycle() {
        try (Trips t=new Trips(context)) {
            Fixture source=new Fixture();
            TextView rpm=new TextView(context), voltage=new TextView(context);
            TelemetryPanel panel=new TelemetryPanel(source,t,rpm,voltage);
            panel.start();
            assertTrue(voltage.getText().toString().contains("waiting"));
            source.listener.observed(V,Double.NaN);
            source.listener.observed(V,48);
            assertTrue(voltage.getText().toString().contains("waiting"));
            t.start(); panel.recording(true);
            source.listener.observed(V,12.34);
            source.listener.observed(V,12.33);
            source.listener.observed(RPM,0);
            assertEquals("RPM 0 rpm",rpm.getText().toString());
            assertTrue(t.recent().contains("2 retained samples"));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6));
            assertEquals("Vehicle 12 V stale",voltage.getText().toString());
            source.listener.observed(V,12.11);
            assertTrue(t.recent().contains("12.11–12.34 V"));
            VehicleFeed.Listener late=source.listener;
            panel.stop(); late.observed(V,12.6);
            t.stop(); panel.recording(false);
            panel.start(); source.listener.observed(V,12.8);
            assertTrue(t.recent().contains("3 retained samples"));
            panel.stop();
        }
    }
    @Test public void migrationPreservesOpenTripAndRetentionDropsOldSamples() {
        SQLiteDatabase old=context.openOrCreateDatabase("trips.db",0,null);
        old.execSQL("CREATE TABLE trip(id INTEGER PRIMARY KEY,start_ms INTEGER NOT NULL,end_ms INTEGER)");
        old.execSQL("CREATE UNIQUE INDEX one_open ON trip((1)) WHERE end_ms IS NULL");
        old.execSQL("INSERT INTO trip VALUES(1,1000,NULL)");
        old.setVersion(1);old.close();
        try (Trips t=new Trips(context)) {
            assertTrue(t.active()); t.record(V,12.4,2000);
            t.getWritableDatabase().execSQL("INSERT INTO observation VALUES(20001,1,'VOLTAGE',12.2,3000)");
            assertTrue(t.recent().contains("1 retained samples"));
            assertTrue(t.recent().contains("12.20–12.20 V"));
        }
    }
}
