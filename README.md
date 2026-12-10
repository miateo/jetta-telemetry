# jetta-telemetry
Read-only Android telemetry logger for the Jetta head unit. Save trips offline and sync when connected.


## First milestone

Test whether a regular Android app can read live RPM on this head unit through an interface the firmware already exposes. CarInfo displays live RPM; third-party access is not confirmed. Test while parked. No root, ADB, factory password, firmware changes, or CAN writes.

## Later

Once the read path is proven, save timestamped trips locally while the radio is offline during wireless CarPlay. Upload pending trips over authenticated HTTPS to Hetzner once the radio is back online. Verify the home Wi-Fi upload window separately. Keep credentials and real trip logs out of Git.
