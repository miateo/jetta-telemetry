package dev.jetta.telemetry;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class CarInfoTest {
    public static class Stub extends CarInfoDiagnostics {
        ServiceConnection bound;
        int released;
        @Override public boolean bindService(Intent i,ServiceConnection c,int flags) {
            assertEquals(Stock.SERVICE,i.getComponent());
            bound=c;
            return true;
        }
        @Override public void unbindService(ServiceConnection c) {
            assertSame(bound,c);
            released++;
        }
    }
    private TextView find(View v,String text) {
        if(v instanceof TextView && ((TextView)v).getText().toString().startsWith(text)) return (TextView)v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                TextView found=find(group.getChildAt(i),text);
                if(found!=null)return found;
            }
        }
        return null;
    }
    private TextView label(Activity a,String text){return find(a.getWindow().getDecorView(),text);}
    private void installStub() throws Exception {
        PackageInfo p=new PackageInfo();
        p.packageName=Stock.PACKAGE;
        p.versionName="synthetic";
        ApplicationInfo app=new ApplicationInfo();
        app.packageName=p.packageName;
        Path dir=Files.createTempDirectory("fixture");
        app.sourceDir=Files.write(dir.resolve("base.apk"),new byte[]{11}).toString();
        app.splitSourceDirs=new String[]{Files.write(dir.resolve("split.apk"),new byte[]{22}).toString()};
        p.applicationInfo=app;
        ServiceInfo service=new ServiceInfo();
        service.packageName=p.packageName;
        service.name=Stock.SERVICE.getClassName();
        service.exported=true;
        service.applicationInfo=app;
        p.services=new ServiceInfo[]{service};
        shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).installPackage(p);
    }
    @Test public void stableLauncherOpensOptionalScreen() {
        Assume.assumeFalse(BuildConfig.UPDATE_DOCTOR);
        Home home=Robolectric.buildActivity(Home.class).setup().get();
        assertNull(shadowOf(home).getNextStartedActivity());
        label(home,"CarInfo Diagnostics").performClick();
        assertEquals(CarInfoDiagnostics.class.getName(),shadowOf(home).getNextStartedActivity().getComponent().getClassName());
    }
    @Test public void bindReleasesOnCallbackAndStop() throws Exception {
        installStub();
        org.robolectric.android.controller.ActivityController<Stub> controller=Robolectric.buildActivity(Stub.class).setup();
        Stub a=controller.get();
        assertNull(a.bound);
        label(a,"Check service connection").performClick();
        a.bound.onServiceConnected(Stock.SERVICE,new Binder());
        assertNotNull(label(a,"Connected · released"));
        assertEquals(1,a.released);
        label(a,"Check service connection").performClick();
        controller.pause().stop();
        assertEquals(2,a.released);
    }
    @Test public void timeoutReleasesOnceAndIgnoresLateCallback() throws Exception {
        installStub();
        Stub a=Robolectric.buildActivity(Stub.class).setup().get();
        label(a,"Check service").performClick();
        ServiceConnection pending=a.bound;
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4));
        assertNotNull(label(a,"Connection timed out"));
        pending.onServiceConnected(Stock.SERVICE,new Binder());
        assertEquals(1,a.released);
        assertNotNull(label(a,"Connection timed out"));
    }
    @Test public void missingPackageDoesNotStartExportOrBind(){
        Stub a=Robolectric.buildActivity(Stub.class).setup().get();
        label(a,"Save CarInfo").performClick();
        assertNotNull(label(a,"APK files unavailable"));
        label(a,"Check service").performClick();
        assertNotNull(label(a,"Service unavailable"));
        assertNull(a.bound);
    }
    @Test public void pickerCancelSaveAndShare() throws Exception {
        installStub();
        Stub a=Robolectric.buildActivity(Stub.class).setup().get();
        label(a,"Save CarInfo").performClick();
        org.robolectric.shadows.ShadowActivity.IntentForResult pick=shadowOf(a).getNextStartedActivityForResult();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT,pick.intent.getAction());
        assertTrue(pick.intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false));
        a.onActivityResult(pick.requestCode,Activity.RESULT_CANCELED,null);
        assertNotNull(label(a,"Save cancelled"));
        label(a,"Save CarInfo").performClick();
        pick=shadowOf(a).getNextStartedActivityForResult();
        Uri uri=Uri.parse("content://fixture/document/stock");
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        shadowOf(a.getContentResolver()).registerOutputStreamSupplier(uri,()->output);
        a.onActivityResult(pick.requestCode,Activity.RESULT_OK,new Intent().setData(uri));
        for(int i=0;i<100 && label(a,"Saved ·")==null;i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertNotNull(label(a,"Saved · 2"));
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals("base.apk",zip.getNextEntry().getName()); assertEquals(11,zip.read());
            assertEquals("split-1.apk",zip.getNextEntry().getName()); assertEquals(22,zip.read());
            assertNull(zip.getNextEntry());
        }
        label(a,"Share saved").performClick();
        Intent chooser=shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());
        Intent send=chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals(uri,send.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,send.getFlags());
    }
}
