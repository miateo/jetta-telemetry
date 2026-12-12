package dev.jetta.telemetry;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CarInfoDiagnostics extends Activity {
    private static final int SAVE=21;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private TextView result;
    private Button bind, save, share;
    private ServiceConnection connection;
    private Runnable timeout;
    private Export job;
    private Uri shared;

    // Retain only operation state across rotation. Workers use application context.
    private static final class Export {
        CarInfoDiagnostics owner;
        boolean busy;
        String status;
        Uri destination;
    }
    private Button button(LinearLayout panel,String title,Runnable click) {
        Button b=new Button(this);
        b.setText(title);
        b.setOnClickListener(v->click.run());
        panel.addView(b);
        return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        job=(Export)getLastNonConfigurationInstance();
        if (job==null) job=new Export();
        job.owner=this;
        ScrollView scroll=new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(16*getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        scroll.addView(panel);
        setContentView(scroll);
        TextView info=new TextView(this);
        info.setTextSize(20); panel.addView(info);
        try {
            PackageInfo stock=Stock.installed(getPackageManager());
            info.setText(Stock.PACKAGE+"  ·  "+stock.versionName);
        } catch (PackageManager.NameNotFoundException | SecurityException e) { info.setText("CarInfo package unavailable"); }
        setTitle("CarInfo Diagnostics");
        result=new TextView(this); result.setTextSize(30); panel.addView(result);
        result.setText("Ready");
        TextView rpm=new TextView(this);
        rpm.setTextSize(20);
        rpm.setText("RPM unavailable. This check only confirms whether Android connects. To save a copy, choose Downloads. Share only with someone you trust.");
        panel.addView(rpm);
        bind=button(panel,"Check service connection",this::check);
        save=button(panel,"Save CarInfo APK files",this::pick);
        share=button(panel,"Share saved ZIP privately",this::share);
        if (state!=null) {
            shared=state.getParcelable("savedDocument");
            result.setText(state.getBoolean("binding")?"Check stopped":state.getString("result","Ready"));
            if (state.getBoolean("writing") && getLastNonConfigurationInstance()==null)
                result.setText("Export interrupted · discard incomplete ZIP");
        }
        if (job.destination!=null) shared=job.destination;
        if (job.status!=null) result.setText(job.status);
        controls();
    }
    private void controls() {
        bind.setEnabled(!job.busy && connection==null);
        save.setEnabled(!job.busy && connection==null);
        share.setVisibility(shared==null?View.GONE:View.VISIBLE);
        share.setEnabled(!job.busy && connection==null);
    }
    @Override public Object onRetainNonConfigurationInstance(){ return job; }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable("savedDocument",shared);
        state.putString("result",result.getText().toString());
        state.putBoolean("writing",job.busy);
        state.putBoolean("binding",connection!=null);
    }
    @Override protected void onDestroy(){ if(job.owner==this)job.owner=null; super.onDestroy(); }
    @Override protected void onStop() {
        if (connection!=null) finishCheck(connection,"Check stopped");
        super.onStop();
    }
    private void check() {
        if (connection!=null || job.busy) return;
        try {
            ServiceInfo s=getPackageManager().getServiceInfo(Stock.SERVICE,0);
            if (!s.exported || (s.permission!=null && checkSelfPermission(s.permission)!=PackageManager.PERMISSION_GRANTED)) {
                result.setText("Access restricted"); return;
            }
        } catch (PackageManager.NameNotFoundException | SecurityException e) {
            result.setText("Service unavailable"); return;
        }
        ServiceConnection c=new ServiceConnection() {
            public void onServiceConnected(ComponentName n,IBinder unused) { finishCheck(this,"Connected · released"); }
            public void onNullBinding(ComponentName n) { finishCheck(this,"No interface returned"); }
            public void onBindingDied(ComponentName n) { finishCheck(this,"Binding ended"); }
            public void onServiceDisconnected(ComponentName n) { finishCheck(this,"Service disconnected"); }
        };
        connection=c;
        job.status=null;
        result.setText("Connecting…"); controls();
        timeout=()->finishCheck(c,"Connection timed out");
        ui.postDelayed(timeout,3000);
        try {
            if (!bindService(new Intent().setComponent(Stock.SERVICE),c,BIND_AUTO_CREATE))
                finishCheck(c,"Bind declined");
        } catch (SecurityException e) { finishCheck(c,"Access restricted"); }
        catch (RuntimeException e) { finishCheck(c,"Bind unavailable"); }
    }
    private void finishCheck(ServiceConnection c,String status) {
        if(connection!=c)return;
        connection=null; ui.removeCallbacks(timeout);
        try { unbindService(c); } catch (IllegalArgumentException ignored) { /* No registration. */ }
        result.setText(status); controls();
    }
    private void pick() {
        try {
            Stock.files(Stock.installed(getPackageManager()));
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"CarInfo-APKs.zip")
                    .putExtra(Intent.EXTRA_LOCAL_ONLY,true);
            startActivityForResult(intent,SAVE);
        } catch (ActivityNotFoundException e) {result.setText("Save picker unavailable");}
        catch (PackageManager.NameNotFoundException | IOException | SecurityException e) {result.setText("APK files unavailable");}
    }
    @Override protected void onActivityResult(int request,int code,Intent data) {
        super.onActivityResult(request,code,data);
        if(request!=SAVE)return;
        job.status=null;
        if(code!=RESULT_OK || data==null || data.getData()==null){result.setText("Save cancelled");return;}
        final Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){result.setText("Unsupported destination");return;}
        // A new output may replace an earlier user-selected document. Disable stale sharing.
        shared=null; job.destination=null;
        job.busy=true; job.status="Saving APK files…"; result.setText(job.status); controls();
        final Export work=job;
        final Context app=getApplicationContext();
        IO.execute(()->{
            String message;
            boolean success=false;
            try {
                PackageInfo before=Stock.installed(app.getPackageManager());
                List<File> files=Stock.files(before);
                try (OutputStream out=app.getContentResolver().openOutputStream(uri,"wt")) {
                    if(out==null)throw new IOException();
                    Stock.archive(files,out);
                }
                PackageInfo after=Stock.installed(app.getPackageManager());
                if(before.lastUpdateTime!=after.lastUpdateTime || !files.equals(Stock.files(after)))
                    throw new IOException();
                success=true; message="Saved · "+files.size()+" APK file(s)";
            } catch (Exception e) { message="Export failed · discard incomplete ZIP"; }
            final String status=message; final Uri document=success?uri:null;
            new Handler(Looper.getMainLooper()).post(()->{
                work.busy=false; work.status=status; work.destination=document;
                CarInfoDiagnostics a=work.owner;
                if(a!=null){a.shared=document;a.result.setText(status);a.controls();}
            });
        });
    }
    private void share() {
        if(shared==null || job.busy)return;
        Intent send=new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,shared)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("CarInfo APK files",shared));
        try { startActivity(Intent.createChooser(send,"Choose a private destination")); }
        catch (ActivityNotFoundException | SecurityException e){result.setText("Sharing unavailable");}
    }
}
