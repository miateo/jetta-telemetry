# Jetta Telemetry preview

Android 9 (API 28) or newer. While parked, install distribution/jetta-1.apk through the radio's permitted installer, then open Jetta Telemetry. Start a trip offline, close and reopen the app, then end it. The latest ten sessions appear on screen. Timestamps stay in the app's local SQLite database. Clearing app data or uninstalling erases them. There is no RPM reader or trip upload.

With internet available, the open app checks the fixed GitHub manifest automatically. Android may also schedule a background check every six hours while connectivity is available. Tap Check for update to retry, then Download and review update. Android controls approval and installation. If policy blocks it, leave the policy in place. After installing build 2, reopen the app; existing sessions should remain and Check should report Up to date.

The two preview APKs share one app-specific signing identity and the distinct package dev.jetta.telemetry.preview. The temporary signing key was not retained. Build 2 is the last update for this preview identity. A production edition needs a durable, access-controlled release signing facility and a new bootstrap. No trip migration between package identities is provided.

Build with JDK 17, Gradle 8.9, Android SDK 35 and build-tools 35.0.0: run `gradle :app:assembleRelease`. Source on this branch targets build 2. Build 1 differs only in versionCode and versionName. An independently signed build cannot replace the published APKs. The verification policy test in checks/PolicyCheck.java is a standalone Java runner; compile it with Policy.java and invoke dev.jetta.telemetry.PolicyCheck with the update SHA-256 and the two verified signer certificate fingerprints.
