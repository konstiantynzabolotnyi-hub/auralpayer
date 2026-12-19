# Aura Player — Android source

An offline local-audio Android player prototype (Java, Android SDK 35, min SDK 26).

## Build on GitHub
1. Create a new GitHub repository and upload the **contents** of this ZIP to its root (including `.github/workflows/build.yml`).
2. Open **Actions** → **Build Android APK** → **Run workflow** (or push to `main`).
3. After the workflow finishes successfully, download the **Aura-debug-apk** artifact and extract `app-debug.apk`.
4. Install the debug APK on Android and allow audio permission.

## Current scope
Local music scanning, search, play/pause, next/previous, foreground playback notification.

## Not yet implemented / not verified
Album artwork, playlists, favorites, shuffle, repeat, sleep timer, MediaSession integration, polished Apple Music-like design, runtime device tests. This project has not been compiled in this environment because Android SDK/Gradle are unavailable. The GitHub workflow is provided but has not been run.

No INTERNET permission is requested.
