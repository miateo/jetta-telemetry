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
import javax.net.ssl.HttpsURLConnection;

final class Updates {
    static File apk(Context c) { return new File(c.getCacheDir(), "verified-update.apk"); }
    private static void fetch(String name, OutputStream out, int limit) throws IOException {
        HttpsURLConnection conn = (HttpsURLConnection)new URL(Policy.ROOT + name).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setUseCaches(false);
        try {
            if (conn.getResponseCode() != 200) throw new IOException("Update server unavailable");
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[8192];
                int count, total = 0;
                while ((count = in.read(buf)) != -1) {
                    total += count;
                    if (total > limit) throw new IOException("Update exceeds size limit");
                    out.write(buf, 0, count);
                }
            }
        } finally { conn.disconnect(); }
    }
    static JSONObject check(Context c) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        fetch("manifest.json", bytes, 4096);
        JSONObject m = new JSONObject(bytes.toString("UTF-8"));
        Policy.manifest(m.getString("package"), m.getLong("versionCode"), m.getString("sha256"), m.getString("file"));
        return m.getLong("versionCode") > installed(c).getLongVersionCode() ? m : null;
    }
    private static PackageInfo installed(Context c) throws Exception {
        return c.getPackageManager().getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
    }
    private static Set<String> signers(PackageInfo info) {
        Set<String> result = new HashSet<>();
        if (info.signingInfo != null)
            for (Signature s : info.signingInfo.getApkContentsSigners()) result.add(s.toCharsString());
        return result;
    }
    static void download(Context c, JSONObject m) throws Exception {
        File tmp = File.createTempFile("update-", ".apk", c.getCacheDir());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (OutputStream stream = new java.security.DigestOutputStream(new FileOutputStream(tmp), digest)) {
                fetch(m.getString("file"), stream, Policy.LIMIT);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format(java.util.Locale.ROOT,"%02x",b & 255));
            PackageInfo archive = c.getPackageManager().getPackageArchiveInfo(tmp.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (archive == null) throw new IOException("Unreadable APK");
            PackageInfo own = installed(c);
            Policy.archive(archive.packageName, archive.getLongVersionCode(), m.getLong("versionCode"),
                    own.getLongVersionCode(), m.getString("sha256"), hex.toString(), signers(own), signers(archive));
            android.system.Os.rename(tmp.getPath(), apk(c).getPath());
        } finally { tmp.delete(); }
    }
}
