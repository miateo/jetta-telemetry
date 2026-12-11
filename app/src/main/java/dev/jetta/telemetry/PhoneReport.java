package dev.jetta.telemetry;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

final class PhoneReport extends Dialog {
    private final String code;
    PhoneReport(Activity owner, String code) {
        super(owner, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.code = code;
    }
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout page = new LinearLayout(getContext());
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setBackgroundColor(Color.BLACK);
        page.setPadding(8,8,8,8);
        TextView text = new TextView(getContext());
        text.setText(code);
        text.setTextColor(Color.WHITE);
        text.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        text.setGravity(Gravity.CENTER);
        text.setSingleLine(true);
        text.setHorizontallyScrolling(false);
        text.setAutoSizeTextTypeUniformWithConfiguration(16,84,1,TypedValue.COMPLEX_UNIT_SP);
        page.addView(text,new LinearLayout.LayoutParams(-1,0,2));
        try {
            BitMatrix matrix = new QRCodeWriter().encode(code,BarcodeFormat.QR_CODE,256,256);
            int[] pixels = new int[256*256];
            for (int y=0;y<256;y++)
                for (int x=0;x<256;x++) pixels[y*256+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
            Bitmap bitmap=Bitmap.createBitmap(pixels,256,256,Bitmap.Config.ARGB_8888);
            BitmapDrawable qr=new BitmapDrawable(getContext().getResources(),bitmap);
            qr.setFilterBitmap(false);
            ImageView image=new ImageView(getContext());
            image.setImageDrawable(qr);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription("QR containing the displayed code");
            page.addView(image,new LinearLayout.LayoutParams(-1,0,3));
        } catch (WriterException ignored) {
            // The large text remains usable when QR creation fails.
        }
        Button done=new Button(getContext());
        done.setText("Done");
        done.setOnClickListener(v -> dismiss());
        page.addView(done);
        setContentView(page);
    }
}
