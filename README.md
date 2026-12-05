# Internet Speed Meter (Android — Kotlin & Jetpack Compose)

A clean, modern Android Internet Speed Meter app built with **Kotlin**, **Jetpack Compose**, and **Material 3**.

## Features Included
1. **Live Speed Dashboard & Status Bar Meter** (`DashboardScreen`, `SpeedMonitorService`)
   - Real-time 1-second download and upload speeds via `TrafficStats`.
   - Live 30-second traffic graph and unit toggle (`KB/s / MB/s` vs `Kbps / Mbps`).
   - Foreground service that renders the live speed directly into the Android status bar icon and notification shade.
2. **All-Apps Data Transfer & Current Speed** (`PerAppUsageScreen`, `NetworkMonitorRepository`)
   - Lists installed apps with icon, name, current download/upload speed, and total download/upload data transferred.
   - Filters for **Active Now**, **Wi-Fi / Mobile / All**, **Today / 7 Days / 30 Days**, search, and sorting by **Live Speed**, **Total Data**, or **Name**.
3. **On-Demand Speed Test** (`SpeedTestScreen`)
   - Measures Ping, Jitter, Download Mbps, and Upload Mbps using Cloudflare speed test endpoints, with session history.
4. **30-Day Data Usage Tracker** (`DataUsageScreen`)
   - Day-by-day Wi-Fi and Mobile data totals via `NetworkStatsManager`.

## How to Open & Run
1. Unzip `InternetSpeedMeter-Android.zip`.
2. Open **Android Studio** (Ladybug or newer) and choose **Open** -> select the `InternetSpeedMeter` folder.
3. Let Gradle sync (JDK 17, Compile SDK 35, Min SDK 26).
4. Run on a physical Android device (emulators report minimal/zero `NetworkStatsManager` per-app traffic).
5. On first launch:
   - Allow **Notifications** (Android 13+) for the status bar speed meter.
   - Open the **Apps** or **Usage** tab and tap **Open Usage Access Settings** to enable **Usage Access** for `Internet Speed Meter`.

## Note on Per-App Real-Time Speed
This project uses `NetworkStatsManager` + `TrafficStats` so it works safely without blocking other VPNs or requiring a native packet-forwarding stack. On Android 10+, Android batches `NetworkStatsManager` updates periodically, so per-app totals are exact while per-app current speed updates as Android flushes buckets. If you later want true 1-second per-app packet-level speed, you can pair a local `VpnService` with a native forwarding engine such as `tun2socks` / `lwIP`.

## Build APK Online with GitHub Actions (No Android Studio Needed)
1. Create a new repository on [GitHub](https://github.com/new).
2. Unzip `InternetSpeedMeter-Android.zip` and upload all files inside the `InternetSpeedMeter` folder (including the hidden `.github/workflows/build-apk.yml` file) to the root of your repository.
3. Open the **Actions** tab in your repository and click **Build Android APK** (or click **Run workflow**).
4. Once the run finishes (~2–3 minutes), scroll to **Artifacts** and download **InternetSpeedMeter-APK**, unzip it, and install `app-debug.apk` on your Android phone.
