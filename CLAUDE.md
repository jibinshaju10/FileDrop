# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

FileDrop — an Android app (Kotlin, Jetpack Compose) that turns the phone into a temporary
Wi-Fi file server. The receiver needs no app: they open a URL or scan a QR code in any
browser and download directly from the phone (no cloud, no cables, no accounts). See
[PLAN.md](PLAN.md) for the full original design/spec and [README.md](README.md) for what's
actually implemented vs. deferred (Phase 4 discovery is not implemented).

## Commands

The only tests are JVM unit tests for the share-address selection (`NetworkUtilsTest`).

```bash
# Build debug APK
./gradlew assembleDebug

# Install on a connected/attached physical device (emulators have no real Wi-Fi IP - see below)
./gradlew installDebug

# Unit tests: all, or a single class
./gradlew testDebugUnitTest
./gradlew testDebugUnitTest --tests com.filedrop.NetworkUtilsTest

# Lint
./gradlew lint

# Clean
./gradlew clean

# Play Store bundle (needs keystore.properties, see below)
./gradlew bundleRelease
```

On Windows use `gradlew.bat` instead of `./gradlew`. If Gradle reports that `JAVA_HOME` is not
set, point it at Android Studio's bundled JDK (usually
`C:\Program Files\Android\Android Studio\jbr`).

**Release signing** reads `storeFile`, `storePassword`, `keyAlias` and `keyPassword` from a
gitignored `keystore.properties` in the repo root (`storeFile` resolves relative to `app/`).
Without that file, release builds are left unsigned; debug builds don't need it.

**Must run on a physical device**, not an emulator — `NetworkUtils` reads the device's real
Wi-Fi/hotspot IP to build the share URL, which an emulator doesn't have.

The Gradle wrapper (9.6.0, with AGP 9.4.0) is committed, jar included. The
`com.example.filedrop` package name and paths in PLAN.md are out of date; it is `com.filedrop`.

## Architecture

Everything lives in `app/src/main/java/com/filedrop/` (flat package, no
sub-packages except `ui/theme/`). The core design is a **StateFlow-mediated pipeline**
between three layers that don't otherwise call each other directly:

```
MainActivity (Compose UI)
   │  starts/stops, reads SharedFileStore + ShareService.* StateFlows to render state
   ▼
ShareService (foreground LifecycleService)
   │  owns the FileShareServer instance + auto-stop countdown; exposes isRunning /
   │  serverUrl / remainingSeconds as companion-object StateFlows (process-wide, not
   │  bound-service IPC)
   ▼
FileShareServer (NanoHTTPD subclass)
   │  reads/writes SharedFileStore directly from the request thread
   ▼
SharedFileStore (singleton object)
      MutableStateFlow<List<SharedFile>> (files) + MutableStateFlow<List<ConnectedClient>>
      — the only shared mutable state between the UI, the service, and the HTTP server.
```

Key points that aren't obvious from any single file:

- **No file bytes are ever copied to app storage.** `SharedFile.uri` is a SAF
  `content://` Uri; `FileShareServer.serveFile` streams straight from
  `ContentResolver.openInputStream()` per request, including HTTP Range support for
  resumable/partial downloads. `serveAllAsZip` builds a zip on the fly with a
  `PipedInputStream`/`PipedOutputStream` + background thread, never touching disk either.
- **Every server route is namespaced under a random 8-char token** generated per share
  session (`ShareService.generateToken`), e.g. `http://ip:8080/<token>/files/<id>`. This is
  the only access control — there are no accounts. The token is embedded in the URL
  printed/copied and the QR code (`QrUtils`); `FileShareServer.serve` 404s anything that
  doesn't start with it.
- **The foreground service, not the Activity, owns the server**, specifically so the
  socket survives screen-lock/backgrounding. Starting a share means sending an intent to
  `ShareService`, not calling into it directly. It retries on the next port (8080, 8081, …)
  up to 10 times if binding fails.
- **The share URL must never use a mobile-data address.** NanoHTTPD listens on all
  interfaces, so `NetworkUtils` only returns a private IPv4 address, on an interface with a
  known Wi-Fi/hotspot/tether name that Android doesn't report as mobile data or VPN. Hotspot
  interface names vary by manufacturer; add new ones there, with a test. `serverUrl` is therefore null while sharing with no such network; the UI
  then shows a "turn on hotspot" warning. The service re-checks the IP every second, so the
  URL updates without restarting the share.
- **The auto-stop timer lives in `ShareService`** as a coroutine counting down
  `remainingSeconds`, driving both the live notification countdown text and the actual
  `stopSharing()` call at zero. Default is 10 minutes (`DEFAULT_TIMEOUT_MINUTES`).
- **`WebUi.kt` generates the entire page served to the browser as one HTML string** —
  inline CSS/JS, dark-mode via `prefers-color-scheme`, no external requests. Per-file
  download progress is implemented in that inlined JS using `fetch` + `ReadableStream`, which
  buffers the whole file in the browser as a Blob before saving. "Download all" is just a
  plain link to the `download-all` route. When changing the served page's
  behavior, edit this file, not the Compose UI.
- **File type detection / size formatting is centralized in `Utils.kt`**. `fileKindFor` returns
  a `FileKind`, which `MainActivity.kt` maps to a Material icon and `WebUi.kt` to an inline SVG,
  so a new kind needs an icon in both.
- **`ui/theme/Color.kt` is the source of truth for the palette**, and the CSS variables in
  `WebUi.kt` mirror it, so change both together. Text/background pairs are meant to meet WCAG AA.
  The palette table in PLAN.md is the original one. "Success" green is the M3 tertiary role.

## Known placeholders (don't "fix" without being asked)

- The launcher icon is a minimal placeholder vector, not final art.
- "Swipe to remove a file" from the plan was deliberately implemented as a plain ✕ button
  instead of `SwipeToDismissBox`, because that Material3 API has been unstable across
  recent releases (see [README.md](README.md)).
