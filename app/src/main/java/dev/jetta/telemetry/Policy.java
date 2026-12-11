package dev.jetta.telemetry;

import java.util.Set;

final class Policy {
    static final String PACKAGE = "dev.jetta.telemetry.preview";
    static final String ROOT = "https://raw.githubusercontent.com/miateo/jetta-telemetry/telemetry-release/distribution/";
    static final int LIMIT = 32 * 1024 * 1024;
    static void manifest(String pkg, long version, String digest, String file) {
        if (!PACKAGE.equals(pkg) || version <= 0 || !digest.matches("[0-9a-f]{64}") ||
                !file.equals("jetta-" + version + ".apk")) throw new IllegalArgumentException("Invalid update manifest");
    }
    static void archive(String pkg, long version, long proposed, long installed, String digest,
            String actual, Set<String> installedSigners, Set<String> archiveSigners) {
        if (!PACKAGE.equals(pkg) || installed >= proposed || version != proposed ||
                !actual.equals(digest) || installedSigners.isEmpty() || !installedSigners.equals(archiveSigners))
            throw new IllegalArgumentException("Update verification failed");
    }
}
