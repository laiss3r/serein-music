# Serein for Android — development build

Serein is an **incomplete, unverified development project**, not a production release. It is a native Kotlin/Compose music player targeting Android 8.0 and later. The repository started empty. It is intended as a foundation for open-licensed music discovery and personal listening; it does not include any music files or proprietary artwork.

## What is implemented in code

- One provider adapter: Wikimedia Commons Action API audio search. No account or API key is required. Search sends the entered query to Commons. Provider errors are shown instead of invented tracks.
- Track source, creator, license and attribution fields; links to the source page. Commons license metadata is not authoritative legal advice and may be incomplete or inaccurate; consult the source page and applicable law.
- Media3 ExoPlayer and MediaSessionService, audio focus and noisy-output handling, a mini-player, playback queue, seek, shuffle and repeat. Background behavior depends on Android OS notification/foreground-service policy.
- Room storage for metadata, favorites, playlists, download records and a last-played timestamp. Playlist creation, deletion and song membership are implemented. History is a last-played list, not a complete event log.
- Storage Access Framework audio import with persistable URI permissions (no blanket storage permission). Availability of imported media depends on the original document provider.
- WorkManager downloads for Commons items only when conservative licensing, attribution and origin checks pass. Downloads use app-private storage and are selected in preference to remote URLs for playback. Duplicate jobs use unique WorkManager names. Wi-Fi-only means **unmetered** network and applies to newly enqueued jobs.
- DataStore appearance and download-network settings. A GitHub Actions workflow builds and uploads a debug APK artifact; a manually dispatched run also creates a development prerelease.

The art shown by the app is an abstract built-in gradient, not album artwork. The software must not be represented as having completed acceptance testing until it is built, installed and exercised on actual Android devices.

## Major gaps / release blockers

This is not the 69-screen, production-quality application in the project brief. No Jamendo, Internet Archive or other provider is implemented; no user account, album/artist/genre navigation, licensed lyrics, recommendations, real album artwork, automatic tagging, album/playlist downloads, pause/resume downloads, quality selector, download artwork, output picker, crossfade, dynamic artwork colors, full queue editing or advanced data controls are implemented. A cancelled download restarts from the beginning if requested again. Playback history only updates when a track is explicitly played from this UI. WorkManager jobs are not implemented as foreground downloads, so large/long downloads may be interrupted by platform limits. The app does not automatically recheck the source license immediately before a later retry; source license changes and Commons metadata limitations need further policy/design work. Error handling, background recovery, accessibility, security review and automated tests are incomplete. No release signing or GitHub release has been configured.

## Build and install

1. Install Android Studio and Android SDK Platform 35, Build Tools 35.0.0 and JDK 17. Open this folder as a project. Gradle downloads dependencies from Google and Maven Central. Internet access is required.
2. Run `./gradlew testDebugUnitTest assembleDebug` (Windows: `gradlew.bat testDebugUnitTest assembleDebug`).
3. Install `app/build/outputs/apk/debug/app-debug.apk` with `adb install -r app/build/outputs/apk/debug/app-debug.apk` or use Android Studio Run. Android 13+ may ask for notification permission; the system may still show a media session in its task manager if permission is denied.
4. On a connected device, search a composer or title; Commons may rate-limit or return service errors. Open a track's details to inspect licensing before downloading. Import personal audio via Library → Import audio.

Do not distribute a debug APK as a signed production release. For release, provision your own signing key securely, configure release signing outside source control, complete legal and security reviews, run device/instrumentation tests, and configure a release workflow with appropriately scoped credentials and protected environments. No credentials are embedded here.

## Provider configuration & privacy

Commons endpoint: `https://commons.wikimedia.org/w/api.php`; the media origin is restricted to `https://upload.wikimedia.org`. Requests contain a placeholder project identification URL, which **must be replaced by a real operator contact** before public deployment, consistent with Wikimedia's user-agent policy. The app sends search terms and media requests to Wikimedia; imported file URIs and playlists remain local. It has no analytics or account backend. Data is deleted when the app is uninstalled (Android OS and provider policies may affect backups or copies).

Downloads are permitted only when a supported public-domain or CC BY/CC BY-SA/CC0 license and attribution metadata are present. This is a conservative heuristic, not a comprehensive legal determination: Commons' API documentation notes that multi-license metadata can be unreliable. Some eligible works will be rejected, and source-page review remains important. Only original source bytes are stored; no redistribution service is included. Local imports must be lawfully held by the user.

## Automation

`.github/workflows/android.yml` runs unit tests and `assembleDebug`, then uploads the APK to the workflow run. A successful manually dispatched run creates a development prerelease with the debug APK; the `v0.1.0-dev` workflow run completed successfully on a GitHub runner. The Gradle wrapper distribution is checksum-pinned.

## Version choices

Dependencies are pinned to a compatible-looking Android 35 / AGP 8.9.2 / Kotlin 2.1.20 generation rather than claiming to be the latest 2026 stable releases. Compatibility still requires a successful build and device testing. Update and retest dependencies before production.

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [STATUS.md](STATUS.md).
