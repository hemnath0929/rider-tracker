# RIDER TRACKER

Native, offline Android rider log built in this directory. Kotlin, Jetpack Compose Material 3, Room SQLite, MVVM/repository, Coroutines/Flow and Preferences DataStore. No backend, accounts, credentials, ads, analytics, internet permission or runtime network requirement.

The app uses a dark interface with labeled Rapido, Swiggy, Petrol and Earnings accents. Tracking controls are intended for use while safely parked.

## User manuals

- [English user manual](docs/USER-MANUAL-EN.md)
- [Tanglish user manual - Tamil in English letters](docs/USER-MANUAL-TANGLISH.md)

## Build and install

Requirements: Android Studio with SDK 35 and Build Tools 35, Java 17 or 21. The project includes Gradle Wrapper 8.10.2 and uses Android Gradle Plugin 8.7.3 / Kotlin 2.0.21. Dependencies are pinned to stable compatible versions; they are intentionally not unbounded latest versions. Minimum Android 10 (API 29), target/compile API 35. An initial development build needs internet if dependencies are not already cached; the installed application works offline.

1. Open **this directory** in Android Studio.
2. Set `sdk.dir` in your own `local.properties`, or set `ANDROID_HOME`.
3. Run from PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
# With a connected device or booted emulator:
.\gradlew.bat :app:connectedDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Generated APK: `app/build/outputs/apk/debug/app-debug.apk`. APK binaries are built locally and are not included in this source repository.

Build with the debug variant for local installation. The generated APK is signed with the local Android debug certificate, not a Play Store release certificate. Updating an existing installation requires the same signing certificate. Never uninstall to fix an update if you need its local records; export a backup first.

## Use

- Home keeps the four primary shortcuts: Rapido, Swiggy, Petrol and Daily Earnings. Daily and Weekly are the only Home dashboard modes.
- The accessible menu beside the title opens Daily History, Weekly Report, Export / Backup, Settings and offline Help. Android Back closes the drawer or returns Home.
- Start a Rapido shift, then start/stop numbered rides inside it. Swiggy works independently with numbered orders; start an order at acceptance and stop after delivery. Only one work platform shift can run at once. Stopping a shift confirms and safely finalizes an active child record.
- Petrol personal tracking works independently or concurrently with work. It never adds to work distance. Add Petrol Expense has **Amount (₹) as its only editable field**. New expenses use the current local date. The latest completed Petrol Tracking session ending on that date supplies the displayed Start–Stop times; they are saved with the expense. If none exists, the form says so and still accepts a valid amount. No entry time is substituted. Editing retains legacy optional data and recorded tracking times.
- Mileage measurements are separate. Use measured travel and known consumption. For full-tank-to-full-tank, enter odometer readings or measured interval distance and **all** fuel added after the starting full tank, including the final fill and intermediate fills. Exclude the initial fill. Without consumption measurements the dashboard displays **Insufficient data**.
- Save earnings for a selected date. Saving again updates the same date. Blank platform amounts mean zero. Currency is stored in integer paise. Balance after petrol excludes other operating costs.
- Module histories show completed sessions, child details and confirmation before deletion. Manual expenses, mileage and earnings can be edited/deleted. Active sessions must be completed before deletion.
- Weekly periods are Monday–Sunday; averages divide by all seven calendar days. Charts use saved local records. Daily History and module date filters expose historical records.
- Export JSON or CSV using Android's file picker in Export / Backup or Settings. Restore accepts schema 1 and 2 JSON, validates before writing and confirms complete replacement. Finish every active/interrupted session first. Replacement is one database transaction and cannot create duplicate records. A backup is recommended before restoring. CSV is an export/report format, not a restore format. File pickers may offer cloud providers installed on the phone, but local storage works without any network.

## Architecture and accounting

- `RiderApp` owns one Room database and repository. `RiderViewModel` exposes Flow-backed records and UI actions; Compose observes them with lifecycle awareness.
- `RiderRepository` serializes state changes with a mutex and uses Room transactions for related session/slice operations. A discriminated `sessions` table holds Rapido shifts/rides, Swiggy shifts/orders and personal travel. Self-referencing indexed foreign keys bind child records and cascade confirmed shift deletion. Repository and import validation enforce parent platform, numbering and concurrency constraints.
- Each accepted GPS segment is independently assigned to all appropriate active sessions, clipped at their start boundaries. A 32 km Rapido shift containing a 5 km ride stays **32 km**. Dashboards sum only top-level Rapido and Swiggy sessions for work totals; child and personal distances never add to them.
- `DailySlice` stores per-session metres/duration by recorded calendar day. Segments crossing midnight split proportionally between days without duplicating totals. Session timezone is frozen at start so changing device timezone does not rewrite historical attribution. Child counts are attributed to their completion day. Manual records use their stored date. Mileage measurements appear in their measurement-end period.
- `TrackingService` is the only location collector. It uses Fused Location Provider with high accuracy and configurable 2/3/5/10 second updates. Devices without Google Play Services fall back to Android's GPS provider, preserving offline operation. The foreground notification shows active module totals, duration, GPS state and opens the app.
- `GpsFilter` rejects stale/duplicate fixes, accuracy worse than 35 m, invalid coordinates and jumps exceeding 55 m/s. Accuracy-sensitive displacement and speed thresholds suppress stationary drift. More than 30 seconds between usable fixes resets the anchor; unavailable GPS intervals never create fabricated distance. Distance uses a great-circle geodesic and metres internally.
- Live duration is checkpointed from elapsed realtime each second; database writes preserve accumulated totals. New process launch marks unfinished sessions interrupted. Resume restarts the location anchor and excludes the interruption gap. Completing an interrupted session ends it at its last checkpoint, not the reopening time. Force-stop/reboot cannot run a service; reopen to recover saved records. Coordinates are transient and are not stored in backups or database records.
- Database version 2 includes a tested non-destructive migration from v1, adding nullable recorded tracking timestamps to expenses. Both schema JSON files are committed in `app/schemas`. No destructive migration fallback is enabled.

## Permissions and privacy

`ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` are requested together with an explanation; choose **Precise** and **While using the app**. Tracking begins from the visible app and continues as a location foreground service with `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`. No always-on background-location permission is requested. Android 13+ notification permission is optional but recommended. Settings links to Android's Location and app permission/battery pages. Automatic cloud backup and device extraction are disabled; explicit JSON/CSV export remains under your control.

Use tracking controls only while safely parked. GPS needs a usable satellite/location signal; enabling GPS does not guarantee a position indoors. Conservative filtering can omit slow travel or movement with poor accuracy. GPS distance is not an odometer or certified financial measurement.

## Verification and limitations

The presentation applies Rapido yellow, Swiggy orange, Petrol teal and Earnings green to labeled tiles, section headers/cards/controls, dashboard rows and chart legends on the shared dark base. Shared pages stay neutral, primary text stays white, and tracking/error status colors retain their existing meaning.

The initial full validation passed 12 JVM tests and 8 instrumentation tests on an API 36 emulator. The subsequent presentation update passed the 12 JVM tests and 3 navigation/form instrumentation tests, plus the debug build, Android lint (no errors; advisory warnings remain), signature verification and emulator installation. These results are scoped to those executions, not a guarantee on every phone. JVM tests cover geodesics/filtering, platform separation/double-counting, daily/weekly calculations, midnight/DST splitting, paise arithmetic, mileage, backup corruption/relationships, and amount-only expenses with correct session selection. Instrumentation tests cover launcher/menu/forms, Room persistence/migration, concurrent tracking/recovery/restore, and the actual foreground service. Test reports are generated under `app/build/reports` when you run the checks.

Verify physical-device riding, satellite accuracy and manufacturer-specific battery behavior on the intended phone before relying on tracking. Android 10 API compatibility is checked by lint; the recorded runtime instrumentation used an API 36 emulator. Actual SAF providers, denied-permission flows and shutdown/reboot behavior still need a phone acceptance pass. A force-stop or loss of power can lose up to the latest checkpoint and missing GPS data is never invented. Wall-clock changes while a session is active and a midnight GPS segment are handled conservatively; a segment crossing midnight is allocated by time fraction rather than a measured midnight fix. There is no production sample data or seeded history.

Instrumentation tests reset the test installation's database. Use a dedicated emulator or test installation, never a phone installation containing records you need.
