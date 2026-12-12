package dev.jetta.telemetry;

import android.content.ComponentName;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class Stock {
    static final String PACKAGE="com.hcn.autocan";
    static final ComponentName SERVICE=new ComponentName(PACKAGE, PACKAGE+".service.CanService");

    static PackageInfo installed(PackageManager pm) throws PackageManager.NameNotFoundException {
        return pm.getPackageInfo(PACKAGE,0);
    }
    static List<File> files(PackageInfo info) throws IOException {
        if (!PACKAGE.equals(info.packageName) || info.applicationInfo==null || info.applicationInfo.sourceDir==null)
            throw new IOException("Package files unavailable");
        List<String> paths=new ArrayList<>();
        paths.add(info.applicationInfo.sourceDir);
        if (info.applicationInfo.splitSourceDirs!=null) Collections.addAll(paths,info.applicationInfo.splitSourceDirs);
        List<File> result=new ArrayList<>();
        for (String path:paths) {
            if (path==null) throw new IOException("Missing package path");
            File file=new File(path);
            if (!file.isFile() || !file.canRead()) throw new IOException("APK unavailable");
            result.add(file);
        }
        return result;
    }
    static void archive(List<File> files,OutputStream out) throws IOException {
        try (ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))) {
            zip.setLevel(0);
            byte[] buf=new byte[32768];
            for (int i=0;i<files.size();i++) {
                zip.putNextEntry(new ZipEntry(i==0?"base.apk":"split-"+i+".apk"));
                try (InputStream in=new FileInputStream(files.get(i))) {
                    int n; while ((n=in.read(buf))!=-1) zip.write(buf,0,n);
                }
                zip.closeEntry();
            }
        }
    }
}
