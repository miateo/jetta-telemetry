package dev.jetta.telemetry;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.security.cert.Certificate;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk=28)
public class DiagnosticsTest {
    private static final byte[] BYTES = {97,98,99};
    private static final String HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static TextView find(View v,String text) {
        if (v instanceof TextView && ((TextView)v).getText().toString().equals(text)) return (TextView)v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup)v;
            for (int i=0;i<g.getChildCount();i++) {
                TextView hit=find(g.getChildAt(i),text);
                if (hit!=null) return hit;
            }
        }
        return null;
    }
    interface Check { void run() throws Exception; }
    static void fails(String code, Check c) throws Exception {
        try { c.run(); fail("Expected " + code); }
        catch (Fault e) { assertEquals(code,e.code); }
    }
    static HttpsURLConnection response(URL url,int status,byte[] bytes) {
        return new HttpsURLConnection(url) {
            public void connect() {}
            public void disconnect() {}
            public boolean usingProxy() { return false; }
            public String getCipherSuite() { return ""; }
            public Certificate[] getLocalCertificates() { return null; }
            public Certificate[] getServerCertificates() { return null; }
            public int getResponseCode() { return status; }
            public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
        };
    }
    @Test public void networkStages() throws Exception {
        for (String file : new String[]{"manifest.json","jetta-2.apk"}) {
            String p = file.equals("manifest.json") ? "M_" : "A_";
            OutputStream out = new ByteArrayOutputStream();
            fails(p+"HTTP-403",()->Updates.fetch(url->response(url,403,BYTES),file,out,20));
            fails(p+"TIME",()->Updates.fetch(url->{throw new SocketTimeoutException();},file,out,20));
            fails(p+"TLS",()->Updates.fetch(url->{throw new SSLHandshakeException("test");},file,out,20));
            fails(p+"NET",()->Updates.fetch(url->{throw new UnknownHostException();},file,out,20));
            fails(p+"SIZE",()->Updates.fetch(url->response(url,200,BYTES),file,out,2));
        }
        fails("STORAGE",()->Updates.fetch(url->response(url,200,BYTES),"jetta-2.apk",
                new OutputStream(){public void write(int b)throws IOException{throw new IOException();}},20));
    }
    @Test public void displayedAndCopied() {
        org.junit.Assume.assumeFalse("Measurement-only candidate has no updater UI",BuildConfig.TELEMETRY_CANDIDATE);
        Home home=Robolectric.buildActivity(Home.class).create().get();
        View root=home.getWindow().getDecorView();
        for (Fault.Kind k : Fault.Kind.values()) {
            Fault e = (k==Fault.Kind.M_HTTP || k==Fault.Kind.A_HTTP) ? new Fault(k,503) : new Fault(k);
            home.showFault(e);
            assertNotNull(find(root,e.display()));
            find(root,"Copy diagnostic code").performClick();
            assertEquals(e.code,home.getSystemService(ClipboardManager.class).getPrimaryClip().getItemAt(0).getText().toString());
        }
    }
    static PackageInfo metadata(int version) {
        PackageInfo p=new PackageInfo();
        p.packageName=Policy.PACKAGE;
        p.setLongVersionCode(version);
        p.signingInfo=new SigningInfo();
        Shadows.shadowOf(p.signingInfo).setSignatures(new Signature[]{new Signature("ab")});
        return p;
    }
    @Test public void verificationAndHandoff() throws Exception {
        org.junit.Assume.assumeFalse("Measurement-only candidate has no updater UI",BuildConfig.TELEMETRY_CANDIDATE);
        Home home=Robolectric.buildActivity(Home.class).create().get();
        PackageInfo own=metadata(1), archive=metadata(2);
        // Simulate the metadata returned by Android and feed deterministic transfer bytes.
        Updates.Metadata meta=new Updates.Metadata() {
            public PackageInfo installed() { return own; }
            public PackageInfo archive(File file) { return archive; }
        };
        Context context=home;
        JSONObject m=new JSONObject().put("file","jetta-2.apk").put("versionCode",2).put("sha256",HASH);
        Updates.Connection conn=url->response(url,200,BYTES);
        Updates.download(context,m,conn,meta);
        assertArrayEquals(BYTES, java.nio.file.Files.readAllBytes(Updates.apk(context).toPath()));
        home.install();
        Intent intent=Shadows.shadowOf(home).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW,intent.getAction());
        assertEquals(UpdateFile.uri(home),intent.getData());
        assertTrue((intent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
        fails("DIGEST",()->Updates.download(context,m,url->response(url,200,new byte[]{0}),meta));
        archive.packageName="wrong";
        fails("PACKAGE",()->Updates.download(context,m,conn,meta));
        archive.packageName=Policy.PACKAGE;
        archive.setLongVersionCode(3);
        fails("VERSION",()->Updates.download(context,m,conn,meta));
        archive.setLongVersionCode(2);
        Shadows.shadowOf(archive.signingInfo).setSignatures(new Signature[]{new Signature("cd")});
        fails("SIGNER",()->Updates.download(context,m,conn,meta));
        archive.signingInfo=null;
        fails("APK_CERT",()->Updates.download(context,m,conn,meta));
        own.signingInfo=null;
        fails("INST_CERT",()->Updates.download(context,m,conn,meta));
    }
}
