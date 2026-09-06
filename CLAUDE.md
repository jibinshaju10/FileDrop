# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

FileDrop — an Android app (Kotlin, Jetpack Compose) that turns the phone into a temporary
Wi-Fi file server. The receiver needs no app: they open a URL or scan a QR code in any
browser and download directly from the phone (no cloud, no cables, no accounts). See
[PLAN.md](PLAN.md) for the full original design/spec and [README.md](README.md) for what's
actually implemented vs. deferred (Phase 4 discovery is not implemented).

## Commands

There is no test suite in this repo (no unit or instrumented tests exist yet).

```bash
# Build debug APK
./gradlew assembleDebug

# Install on a connected/attached physical device (emulators have no real Wi-Fi IP - see below)
./gradlew installDebug

# Lint
./gradlew lint

# Clean
./gradlew clean
```

On Windows use `gradlew.bat` instead of `./gradlew`.

**Must run on a physical device**, not an emulator — `NetworkUtils` reads the device's real
Wi-Fi/hotspot IP to build the share URL, which an emulator doesn't have.

The Gradle wrapper jar (`gradle/wrapper/gradle-wrapper.jar`) is intentionally not committed
as a binary; Android Studio regenerates it on first sync, or run
`gradle wrapper --gradle-version 8.7` locally if invoking Gradle directly fails with a
missing-wrapper error.

## Architecture

Everything lives in `app/src/main/java/com/example/filedrop/` (flat package, no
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
- **The auto-stop timer lives in `ShareService`** as a coroutine counting down
  `remainingSeconds`, driving both the live notification countdown text and the actual
  `stopSharing()` call at zero. Default is 10 minutes (`DEFAULT_TIMEOUT_MINUTES`).
- **`WebUi.kt` generates the entire page served to the browser as one HTML string** —
  inline CSS/JS, dark-mode via `prefers-color-scheme`, no external requests. Per-file
  download progress and the "download all" flow are implemented in that inlined JS using
  `fetch` + `ReadableStream`, not by the Kotlin side. When changing the served page's
  behavior, edit this file, not the Compose UI.
- **File type emoji / size formatting is centralized in `Utils.kt`**, used by both the
  Compose file list and (indirectly, via data passed to `WebUi`) the web page, so the two
  UIs' file-type icons should be kept in sync there.
- The Compose `ui/theme/` color scheme is intentionally kept visually consistent with the
  web palette hardcoded in `WebUi.kt` (see the palette table in [PLAN.md](PLAN.md) section 8)
  — a change to one should usually be mirrored in the other.

## Known placeholders (don't "fix" without being asked)

- `com.example.filedrop` is a placeholder package/applicationId, not a real one.
- The launcher icon is a minimal placeholder vector, not final art.
- "Swipe to remove a file" from the plan was deliberately implemented as a plain ✕ button
  instead of `SwipeToDismissBox`, because that Material3 API has been unstable across
  recent releases (see [README.md](README.md)).
