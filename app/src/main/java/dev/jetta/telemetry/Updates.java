package dev.jetta.telemetry;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import javax.net.ssl.SSLException;
import static dev.jetta.telemetry.Fault.Kind.*;
import javax.net.ssl.HttpsURLConnection;

final class Updates {
    static File apk(Context c) { return new File(c.getCacheDir(), "verified-update.apk"); }
    interface Connection {
        HttpsURLConnection open(URL url) throws IOException;
    }
    private static final Connection HTTPS = url -> (HttpsURLConnection) url.openConnection();
    static void fetch(Connection source, String name, OutputStream out, int limit) throws IOException {
        boolean manifest = name.equals("manifest.json");
        HttpsURLConnection conn = null;
        try {
            conn = source.open(new URL(Policy.ROOT + name));
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setUseCaches(false);
            int http = conn.getResponseCode();
            if (http != 200) throw new Fault(manifest ? M_HTTP : A_HTTP,http);
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[8192];
                int total = 0, count;
                while ((count = in.read(buf)) != -1) {
                    total += count;
                    if (total > limit) throw new Fault(manifest ? M_SIZE : A_SIZE);
                    try { out.write(buf,0,count); }
                    catch (IOException e) { throw new Fault(STORAGE); }
                }
            }
        } catch (SocketTimeoutException e) { throw new Fault(manifest ? M_TIME : A_TIME); }
        catch (SSLException e) { throw new Fault(manifest ? M_TLS : A_TLS); }
        catch (IOException | SecurityException e) { throw new Fault(manifest ? M_NET : A_NET); }
        finally { if (conn != null) conn.disconnect(); }
    }
    static JSONObject check(Context c) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        fetch(HTTPS, "manifest.json", bytes, 4096);
        try {
        JSONObject m = new JSONObject(bytes.toString("UTF-8"));
        Policy.manifest(m.getString("package"), m.getLong("versionCode"), m.getString("sha256"), m.getString("file"));
        return m.getLong("versionCode") > installed(c).getLongVersionCode() ? m : null;
        } catch (org.json.JSONException e) { throw new Fault(M_DATA); }
    }
    private static PackageInfo installed(Context c) throws Exception {
        try { return c.getPackageManager().getPackageInfo(Policy.PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES); }
        catch (PackageManager.NameNotFoundException | SecurityException e) { throw new Fault(INST_INFO); }
    }
    private static Set<String> signers(PackageInfo info) {
        Set<String> result = new HashSet<>();
        if (info.signingInfo != null && info.signingInfo.getApkContentsSigners() != null)
            for (Signature s : info.signingInfo.getApkContentsSigners()) result.add(s.toCharsString());
        return result;
    }
    // Android 9's original archive parser checks GET_SIGNATURES before verifying the APK.
    // Keep reading only SigningInfo.getApkContentsSigners(), including on Pie.
    @SuppressWarnings("deprecation")
    static int archiveFlags(int sdk) {
        int flags = PackageManager.GET_SIGNING_CERTIFICATES;
        return sdk == android.os.Build.VERSION_CODES.P ? flags | PackageManager.GET_SIGNATURES : flags;
    }
    static void download(Context c, JSONObject m) throws Exception {
        download(c,m,HTTPS,new Metadata() {
            public PackageInfo installed() throws Exception { return Updates.installed(c); }
            public PackageInfo archive(File file) {
                return c.getPackageManager().getPackageArchiveInfo(file.getPath(), archiveFlags(android.os.Build.VERSION.SDK_INT));
            }
        });
    }
    interface Metadata {
        PackageInfo installed() throws Exception;
        PackageInfo archive(File file);
    }
    static void download(Context c, JSONObject m, Connection source, Metadata metadata) throws Exception {
        File tmp;
        try { tmp = File.createTempFile("update-", ".apk", c.getCacheDir()); }
        catch (IOException | SecurityException e) { throw new Fault(STORAGE); }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (OutputStream stream = new java.security.DigestOutputStream(new FileOutputStream(tmp), digest)) {
                fetch(source, m.getString("file"), stream, Policy.LIMIT);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format(java.util.Locale.ROOT,"%02x",b & 255));
            if (!hex.toString().equals(m.getString("sha256"))) throw new Fault(DIGEST);
            PackageInfo archive;
            try { archive = metadata.archive(tmp); }
            catch (RuntimeException e) { throw new Fault(PARSE); }
            if (archive == null) throw new Fault(PARSE);
            PackageInfo own = metadata.installed();
            Policy.archive(archive.packageName, archive.getLongVersionCode(), m.getLong("versionCode"),
                    own.getLongVersionCode(), m.getString("sha256"), hex.toString(), signers(own), signers(archive));
            java.nio.file.Files.move(tmp.toPath(), apk(c).toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | SecurityException e) { throw new Fault(STORAGE); }
        finally { tmp.delete(); }
    }
}
