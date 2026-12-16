# Security and local data handling

ShareParser parses and transforms shared text locally. It has no analytics, ads, trackers, remote profile service or background synchronization.

## Permissions

- `POST_NOTIFICATIONS` supports warnings, errors and action selection.
- `READ_CALENDAR` allows calendar discovery. Binding a target calendar can use `WRITE_CALENDAR` to insert an event directly.
- `INTERNET` supports webhooks, the optional WebView and manual release checks via GitHub. Always-run webhooks can transmit extracted content automatically. Review imported profiles before sharing data.
- `SYSTEM_ALERT_WINDOW` enables optional overlay selection.
- Broad storage permissions are intentionally not requested.

## In-app WebView

The optional WebView is not exported and accepts only `http` and `https` URLs. JavaScript, DOM storage, file access, content access, geolocation, mixed content and third-party cookies are disabled. The WebView is stopped, detached and destroyed when its Activity is destroyed.

Users can instead configure each URL action to open in the system browser.

## Local data

- Profiles and app settings are stored in the app-private internal files directory.
- Saved profile examples can include original shared text. They remain local and are excluded from profile exports.
- The latest processing failure report is stored in the same app-private directory.
- Incoming share intents are cleared after they are converted into the active UI payload.
- Long-lived helpers retain only the Android application context, not an Activity context.

## Uninstall behavior

Android app backup is disabled with `allowBackup=false` and `fullBackupContent=false`. ShareParser also sets `hasFragileUserData=false`, so it does not ask Android to preserve its private data during uninstall.

Files explicitly exported by the user, calendar entries the user saves, URLs opened in other apps, and messages sent to other apps are external user-owned data and are not deleted by uninstalling ShareParser.

## Continuous checks

CI verifies backup and uninstall protections, rejects broad storage permissions, runs unit tests, Android Lint and a debug APK build. `StaticFieldLeak` is configured as a fatal lint issue.

Runtime memory profiling on physical devices is still recommended before releases because static analysis cannot prove the absence of every possible runtime leak.
