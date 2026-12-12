package dev.jetta.telemetry;
import android.widget.*;
import android.view.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class HomeTest {
    private TextView find(View v,String text) {
        if (v instanceof TextView && ((TextView)v).getText().toString().contains(text)) return (TextView)v;
        if (v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                TextView hit=find(group.getChildAt(i),text);
                if(hit!=null)return hit;
            }
        }
        return null;
    }
    @Test public void sessionSurvivesLauncherRecreation() {
        ActivityController<Home> c=Robolectric.buildActivity(Home.class).setup();
        View root=c.get().getWindow().getDecorView();
        if (BuildConfig.UPDATE_DOCTOR) {
            assertNotNull(find(root,"Check the installed Jetta preview update"));
            assertNull(find(root,"Start trip"));
            c.pause().stop().destroy();
            return;
        }
        assertNotNull(find(root,"RPM source unavailable"));
        assertNotNull(find(root,"No trips yet"));
        find(root,"Start trip").performClick();
        assertNotNull(find(root,"In progress"));
        c.pause().stop().destroy();
        c=Robolectric.buildActivity(Home.class).setup();
        root=c.get().getWindow().getDecorView();
        find(root,"End trip").performClick();
        assertNull(find(root,"In progress"));
        assertNotNull(find(root,"Start trip"));
        assertEquals(!BuildConfig.TELEMETRY_CANDIDATE,find(root,"Check for update")!=null);
        c.pause().stop().destroy();
    }
}
