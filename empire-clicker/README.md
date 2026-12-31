# Empire Clicker (isolated Android project)

This project lives in `empire-clicker/` so it does not change the existing Hisab Kitab application.

## Features
- Screen editor overlay: tap to add up to 10 target points and drag circles to reposition them.
- Single-point or all-points mode.
- CPS is configured per point (1–30). In multi-point mode, all selected points are tapped on each interval.
- Run duration (1–3600 seconds), auto-stop, pause/resume, and stop.
- Floating status control: tap to pause/resume; long-press to stop.
- No root and no network permission. Gestures are dispatched by Android AccessibilityService.

## Build APK

The build workflow runs from the repository root and can be triggered by pushing changes under this folder.
Open GitHub Actions and run **Build Empire Clicker APK**, or push changes under this directory on the feature branch. Download the artifact `empire-clicker-debug-apk`; it contains `app-debug.apk`.

## Install and configure
1. Install the APK.
2. Open Empire Clicker and enable **Empire Clicker control service** in Android Settings → Accessibility.
3. Return to the app and choose **Edit target points on screen**.
4. The screen editor temporarily covers the game: tap empty locations to add points, drag circles to adjust, then tap **DONE**.
5. Choose single/all-points mode, CPS per point, and duration; tap Start.
6. A small floating status pill appears. Tap it to pause/resume; long-press it to stop.

Android may restrict accessibility services or overlays according to device vendor settings. The service must remain enabled while using the clicker. The app has no internet permission and works offline after installation.

## Safety limits
CPS is capped at 30 per point to reduce missed gestures and device load. Multi-point taps are issued as simultaneous accessibility gesture strokes. Actual tap throughput depends on Android/device scheduling and the target game's response.
