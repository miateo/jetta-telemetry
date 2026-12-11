package dev.jetta.telemetry;

/** Safe user-facing diagnostics. Never include response bodies, file paths or exception messages. */
final class Fault extends RuntimeException {
    enum Kind {
        M_NET("Manifest connection failed"), M_TLS("Manifest HTTPS certificate or session failed"),
        M_TIME("Manifest request timed out"), M_HTTP("Manifest server returned HTTP"),
        M_SIZE("Manifest exceeds size limit"), M_DATA("Manifest contents are invalid"),
        A_NET("APK transfer failed"), A_TLS("APK HTTPS certificate or session failed"),
        A_TIME("APK transfer timed out"), A_HTTP("APK server returned HTTP"), A_SIZE("APK exceeds size limit"),
        DIGEST("APK checksum differs from manifest"), PARSE("Android could not read APK metadata"),
        INST_INFO("Installed preview metadata unavailable"), PACKAGE("Unexpected APK package"),
        VERSION("APK version differs from the newer version offered"),
        INST_CERT("Installed preview signer unavailable"), APK_CERT("Downloaded APK signer unavailable"),
        SIGNER("APK signer differs from installed preview"), STORAGE("Could not save verified update in app storage"),
        INSTALL("Android installer unavailable or restricted"), INTERNAL("Unexpected updater error");
        final String text;
        Kind(String text) { this.text = text; }
    }
    final String code;
    Fault(Kind kind) { super(kind.text); code = kind.name(); }
    Fault(Kind kind, int http) { super(kind.text + " " + http); code = kind.name() + "-" + http; }
    String display() { return getMessage() + " [" + code + "]"; }
}
