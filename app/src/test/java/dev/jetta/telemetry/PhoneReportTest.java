package dev.jetta.telemetry;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PhoneReportTest {
    private static View find(View v, String label) {
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText())) return v;
        if(label.contentEquals(String.valueOf(v.getContentDescription()))) return v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View result=find(group.getChildAt(i),label);
                if(result!=null)return result;
            }
        }
        return null;
    }
    @Test public void touchReportShowsAndEncodesOnlyTheResult() throws Exception {
        org.junit.Assume.assumeFalse("Measurement-only candidate has no updater UI",BuildConfig.TELEMETRY_CANDIDATE);
        Home home=Robolectric.buildActivity(Home.class).create().get();
        View root=home.getWindow().getDecorView();
        View show=find(root,"Show on phone");
        assertEquals(View.GONE,show.getVisibility());
        for(String code:new String[]{"M_HTTP-503","HANDOFF_OK","UP_TO_DATE","APK_VERIFIED","UPDATE_FOUND"}) {
            if(code.startsWith("M_HTTP"))home.showFault(new Fault(Fault.Kind.M_HTTP,503));
            else if(code.equals("HANDOFF_OK"))home.install();
            else home.setReport(code);
            assertEquals(View.VISIBLE,show.getVisibility());
            show.performClick();
            Dialog dialog=ShadowDialog.getLatestDialog();
            View report=dialog.getWindow().getDecorView();
            TextView text=(TextView)find(report,code);
            assertEquals(Color.WHITE,text.getCurrentTextColor());
            assertEquals(1,text.getMaxLines());
            ImageView image=(ImageView)find(report,"QR containing the displayed code");
            Bitmap bitmap=((BitmapDrawable)image.getDrawable()).getBitmap();
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            int[] pixels=new int[w*h];
            bitmap.getPixels(pixels,0,w,0,0,w,h);
            BinaryBitmap qr=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,pixels)));
            assertEquals(code,new QRCodeReader().decode(qr).getText());
            find(report,"Done").performClick();
            assertFalse(dialog.isShowing());
        }
    }
}
