package dev.jetta.telemetry;

import java.util.Set;

final class Policy {
    static final String PACKAGE = BuildConfig.UPDATE_PACKAGE;
    static final String ROOT = "https://raw.githubusercontent.com/miateo/jetta-telemetry/" + BuildConfig.UPDATE_BRANCH + "/distribution/";
    static final int LIMIT = 32 * 1024 * 1024;
    static void manifest(String pkg, long version, String digest, String file) {
        if (!PACKAGE.equals(pkg) || version <= 0 || !digest.matches("[0-9a-f]{64}") ||
                !file.equals("jetta-" + version + ".apk")) throw new Fault(Fault.Kind.M_DATA);
    }
    static void archive(String pkg, long version, long proposed, long installed, String digest,
            String actual, Set<String> installedSigners, Set<String> archiveSigners) {
        if (!actual.equals(digest)) throw new Fault(Fault.Kind.DIGEST);
        if (!PACKAGE.equals(pkg)) throw new Fault(Fault.Kind.PACKAGE);
        if (installed >= proposed || version != proposed) throw new Fault(Fault.Kind.VERSION);
        if (installedSigners.isEmpty()) throw new Fault(Fault.Kind.INST_CERT);
        if (archiveSigners.isEmpty()) throw new Fault(Fault.Kind.APK_CERT);
        if (!installedSigners.equals(archiveSigners)) throw new Fault(Fault.Kind.SIGNER);
    }
}
