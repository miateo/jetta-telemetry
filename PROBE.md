# Parked RPM capability check

CarInfo can display engine speed on the Jetta. The package behind CarInfo and its interface for other apps are unknown. On a related head unit, [issue 13](https://github.com/dylanneve1/cardash/issues/13) identifies an exported HCN service. [PR 14](https://github.com/dylanneve1/cardash/pull/14) describes a different vehicle and decoder. Neither establishes a read-only engine-speed contract for the AJ build and HiWorld decoder here.

Jetta RPM probe checks Android package metadata for that specific service whenever the launcher screen opens or resumes. An exported service can still impose runtime restrictions. Even a positive result establishes only that its declaration is visible. Other vendor interfaces may exist. The app never binds, issues commands, records samples or connects to a network. There is no simulated display.

## Build

Use JDK 17, Gradle 8.9 and the Android SDK with platform 35 and build-tools 35.0.0. Set ANDROID_HOME to the SDK directory. From the repository root run:

```sh
gradle --version
gradle :app:assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`. On a development computer, open the project in Android Studio with Gradle 8.9 and run the app on a normal Android emulator (API 21 or later). Launch **Jetta RPM probe** from the launcher. Expect **Live RPM unavailable** and **No enabled matching service visible to this app** on a stock image. Leave and reopen the app to repeat the check.

## On the radio

1. Park with the parking brake set. The engine may stay off for this metadata check.
2. Install the APK only through the radio's already permitted installation process. If installation is blocked, stop and record “installation blocked.”
3. Open **Jetta RPM probe** from the launcher. Note the HCN service message and the firmware build privately. No numeric RPM should appear even if CarInfo shows engine speed.
4. To verify actual RPM, obtain the vendor's app-facing read-only API documentation for this exact build, including permissions, field units, validity and update timing. A later reader can then compare fresh samples with CarInfo while parked and clear the displayed value when samples stop.
