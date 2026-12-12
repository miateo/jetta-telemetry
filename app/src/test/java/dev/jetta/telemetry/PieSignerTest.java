package dev.jetta.telemetry;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import java.io.File;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, shadows={PieSignerTest.HostFileReader.class,PieSignerTest.PlatformSigningInfo.class})
public class PieSignerTest {
    // Use the platform's populated SigningInfo; Robolectric's default shadow stores
    // certificates in a separate test-only field.
    @org.robolectric.annotation.Implements(android.content.pm.SigningInfo.class)
    public static class PlatformSigningInfo {}

    // Android's DirectByteBuffer constructor is not public on the host JDK. Adapt only
    // file reads; the Pie parser, signature verification and digest computation run normally.
    @org.robolectric.annotation.Implements(className="android.util.apk.MemoryMappedFileDataSource", isInAndroidSdk=false)
    public static class HostFileReader {
        @org.robolectric.annotation.RealObject Object source;
        static final ThreadLocal<File> file = new ThreadLocal<>();
        @org.robolectric.annotation.Implementation
        protected void feedIntoDataDigester(@org.robolectric.annotation.ClassName("android.util.apk.DataDigester") Object digester,
                long offset, int size) throws Exception {
            long base=org.robolectric.util.ReflectionHelpers.getField(source,"mFilePosition");
            byte[] bytes=new byte[size];
            try (java.io.RandomAccessFile input=new java.io.RandomAccessFile(file.get(),"r")) {
                input.seek(base+offset);
                input.readFully(bytes);
            }
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(digester,"consume",
                    ClassParameter.from(java.nio.ByteBuffer.class,java.nio.ByteBuffer.wrap(bytes)));
        }
    }
    // Run the Android framework method, bypassing Robolectric's synthetic archive metadata.
    private PackageInfo parse(File apk, int flags) {
        PackageManager pm=RuntimeEnvironment.getApplication().getPackageManager();
        HostFileReader.file.set(apk);
        try { return Shadow.directlyOn(pm,PackageManager.class,"getPackageArchiveInfo",
            ClassParameter.from(String.class,apk.getAbsolutePath()),ClassParameter.from(int.class,flags));
        } finally { HostFileReader.file.remove(); }
    }
    private static Set<String> current(PackageInfo pkg) {
        Set<String> certs=new HashSet<>();
        if(pkg!=null && pkg.signingInfo!=null && pkg.signingInfo.getApkContentsSigners()!=null)
            for(Signature s:pkg.signingInfo.getApkContentsSigners()) certs.add(s.toCharsString());
        return certs;
    }
    private static File fixture(String path) {
        File file=new File("../"+path);
        assertTrue("Missing repository fixture "+path,file.isFile());
        return file;
    }
    @Test public void originalArchiveFlagsAndSignedPair() {
        File two=fixture("distribution/jetta-2.apk");
        assertEquals(PackageManager.GET_SIGNING_CERTIFICATES,Updates.archiveFlags(29));
        PackageInfo old=parse(two,PackageManager.GET_SIGNING_CERTIFICATES);
        assertNotNull(old);
        assertNull(old.signingInfo);
        PackageInfo installed=parse(fixture("distribution/jetta-1.apk"),Updates.archiveFlags(28));
        PackageInfo archive=parse(two,Updates.archiveFlags(28));
        assertFalse(current(installed).isEmpty());
        assertEquals(current(installed),current(archive));
        assertEquals(Policy.PACKAGE,archive.packageName);
        assertEquals(2,archive.getLongVersionCode());
        assertEquals(1,installed.getLongVersionCode());
    }
    @Test public void publishedUpdateReachesInstallerHandoff() throws Exception {
        org.junit.Assume.assumeFalse("Measurement-only candidate has no updater UI",BuildConfig.TELEMETRY_CANDIDATE);
        Home home=org.robolectric.Robolectric.buildActivity(Home.class).create().get();
        byte[] bytes=Files.readAllBytes(fixture("distribution/jetta-2.apk").toPath());
        org.json.JSONObject manifest=new org.json.JSONObject(new String(
                Files.readAllBytes(fixture("distribution/manifest.json").toPath()),java.nio.charset.StandardCharsets.UTF_8));
        Updates.Metadata platform=new Updates.Metadata() {
            public PackageInfo installed() { return parse(fixture("distribution/jetta-1.apk"),Updates.archiveFlags(28)); }
            public PackageInfo archive(File file) { return parse(file,Updates.archiveFlags(28)); }
        };
        Updates.download(home,manifest,url->DiagnosticsTest.response(url,200,bytes),platform);
        assertArrayEquals(bytes,Files.readAllBytes(Updates.apk(home).toPath()));
        home.install();
        android.content.Intent intent=org.robolectric.Shadows.shadowOf(home).getNextStartedActivity();
        assertEquals(android.content.Intent.ACTION_VIEW,intent.getAction());
        assertEquals(UpdateFile.uri(home),intent.getData());
    }
    @Test public void rejectsTamperedAndWrongKey() throws Exception {
        File original=fixture("distribution/jetta-2.apk");
        byte[] bytes=Files.readAllBytes(original.toPath());
        // Flip a byte in compressed classes.dex data. Leave ZIP metadata and the manifest intact.
        int offset=0;
        java.nio.ByteBuffer zip=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        boolean changed=false;
        for(int pos=0;pos+46<bytes.length;pos++) {
            if(zip.getInt(pos)!=0x02014b50) continue;
            int len=Short.toUnsignedInt(zip.getShort(pos+28));
            if(pos+46+len>bytes.length) continue;
            String name=new String(bytes,pos+46,len,java.nio.charset.StandardCharsets.UTF_8);
            if(!name.equals("classes.dex")) continue;
            offset=zip.getInt(pos+42);
            int data=offset+30+Short.toUnsignedInt(zip.getShort(offset+26))+Short.toUnsignedInt(zip.getShort(offset+28));
            bytes[data+2]^=1;
            changed=true;
            break;
        }
        assertTrue(changed);
        File tmp=File.createTempFile("tampered-", ".apk",RuntimeEnvironment.getApplication().getCacheDir());
        try {
            Files.write(tmp.toPath(),bytes);
            assertTrue(current(parse(tmp,Updates.archiveFlags(28))).isEmpty());
        } finally { tmp.delete(); }
        Set<String> real=current(parse(original,Updates.archiveFlags(28)));
        Set<String> other=current(parse(fixture("diagnostic/jetta-update-check.apk"),Updates.archiveFlags(28)));
        assertFalse(real.isEmpty());
        assertFalse(other.isEmpty());
        try {
            Policy.archive(Policy.PACKAGE,2,2,1,"matching","matching",real,other);
            fail("Accepted a different verified certificate");
        } catch(Fault expected) { assertEquals("SIGNER",expected.code); }
    }
}
