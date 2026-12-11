package dev.jetta.telemetry;

import java.util.Collections;
import java.util.Set;

public final class PolicyCheck {
    static void reject(Runnable r) {
        try { r.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Accepted invalid update");
    }
    public static void main(String[] args) {
        String pkg = Policy.PACKAGE, sha = args[0];
        Set<String> installed = Collections.singleton(args[1]), candidate = Collections.singleton(args[2]);
        Policy.manifest(pkg, 2, sha, "jetta-2.apk");
        Policy.archive(pkg, 2, 2, 1, sha, sha, installed, candidate);
        reject(() -> Policy.manifest("other",2,sha,"jetta-2.apk"));
        reject(() -> Policy.manifest(pkg,2,sha,"https://example.org/x.apk"));
        reject(() -> Policy.manifest(pkg,2,"broken","jetta-2.apk"));
        reject(() -> Policy.archive(pkg,2,2,2,sha,sha,installed,candidate));
        reject(() -> Policy.archive(pkg,1,1,2,sha,sha,installed,candidate));
        reject(() -> Policy.archive("other",2,2,1,sha,sha,installed,candidate));
        reject(() -> Policy.archive(pkg,3,2,1,sha,sha,installed,candidate));
        reject(() -> Policy.archive(pkg,2,2,1,sha,"changed",installed,candidate));
        reject(() -> Policy.archive(pkg,2,2,1,sha,sha,installed,Collections.singleton("different")));
        reject(() -> Policy.archive(pkg,2,2,1,sha,sha,Collections.emptySet(),Collections.emptySet()));
        System.out.println("Accepted bootstrap-to-update pair; rejected 10 invalid inputs.");
    }
}
