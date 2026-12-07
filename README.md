# Grabber

Share any link (Instagram, Reddit, X, Pinterest, YouTube...) to this app and it
tries yt-dlp, then gallery-dl, then cobalt (optional) until one works.
Files are saved to Movies / Pictures / Downloads in a "Grabber" folder.

## Build the APK without a PC

1. Create a GitHub repo and upload this whole folder (keep `.github/workflows/build.yml`).
2. Open the repo's Actions tab, pick "Build APK", wait ~5 minutes.
3. Download the `Grabber-debug-apk` artifact, unzip, install the .apk.

## Build with Android Studio

Open this folder, let Gradle sync, press Run. Needs JDK 17.

## Using it

- Share a link to Grabber from any app. Download starts automatically.
- Engines tab: tap "Update engines" to pull the newest yt-dlp / gallery-dl.
- Instagram and private posts need cookies: import a cookies.txt in the Engines tab.
- Cobalt is optional: paste your own instance URL in the Engines tab.

## Moving to a server later

All download logic is in `app/src/main/python/engine.py`. The same file can run
behind a small web API; the app would then send the link there instead of
calling it on-device.

## Known limits

- No ffmpeg, so yt-dlp grabs a single pre-merged file (often up to 720p on YouTube).
- Downloads run while the app is open (no background service yet).
- If Gradle sync complains about plugin versions, bump the Chaquopy version in
  `build.gradle.kts` to match your Android Gradle plugin.
