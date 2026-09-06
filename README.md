# FileDrop

Send files from your Android phone to any nearby device — receiver just opens a URL (or
scans a QR code) in a browser, no app, no cloud, no cables. See [PLAN.md](PLAN.md) for the
full design.

This repo implements **Phase 1, 2 and 3** of the plan:

- File picker via the Storage Access Framework — no storage permission needed.
- Embedded NanoHTTPD server, run inside a foreground service so it survives screen-lock.
- Jetpack Compose UI with the three animated screens from the plan (idle → files selected →
  sharing), staggered list animations, a spring-scaled QR code, a pulsing "LIVE" indicator.
- Self-contained web page (inline CSS/JS, dark-mode aware, zero external requests) with
  per-file download progress via `fetch` + `ReadableStream`, plus a "download all as .zip"
  endpoint.
- Security: a random 8-character token in the URL path so guessing it isn't feasible, an
  auto-stop timer (default 10 min) with a live notification countdown, and a share URL that
  is only ever built from a Wi-Fi/hotspot/local-tether address — never from a mobile-data
  interface, even though the embedded server listens on all interfaces (see
  [NetworkUtils.kt](app/src/main/java/com/example/filedrop/NetworkUtils.kt)). If neither
  Wi-Fi nor a hotspot is on, the sharing screen shows a warning with a **Turn on Hotspot**
  button (jumps straight to tethering settings) and updates itself automatically once one
  comes up — no need to restart sharing.

Phase 4 (mDNS/NSD discovery, Wi-Fi Aware) is not implemented — it's genuinely optional/v2
per the plan.

One deliberate deviation from the plan: "swipe to remove a file" was simplified to a plain
✕ button (the mockup already includes one) rather than `SwipeToDismissBox`, since that API
has shifted across recent Material3 releases and a wrong version guess would break the
build; the ✕ button is fully functional and animated in the same way.

## Project layout

```
app/src/main/java/com/example/filedrop/
├── MainActivity.kt        Compose UI: idle / files-selected / sharing screens
├── ShareService.kt        Foreground service hosting the HTTP server + auto-stop timer
├── FileShareServer.kt     NanoHTTPD subclass: index page, file streaming, zip-all
├── WebUi.kt               Builds the self-contained HTML page served to browsers
├── SharedFileStore.kt     Process-wide StateFlow of shared files + connected clients
├── NetworkUtils.kt        Local IP lookup (Wi-Fi or hotspot)
├── QrUtils.kt             ZXing QR bitmap generation
├── Utils.kt               File-size formatting, file-type emoji
└── ui/theme/              Compose color scheme + theme (mirrors the web palette)
```

## Opening the project

1. Open this folder (`FileShare`) directly in Android Studio (Iguana or newer) — it will
   detect the Gradle project automatically.
2. On first sync, Android Studio will offer to generate the Gradle wrapper jar
   (`gradle/wrapper/gradle-wrapper.jar` is intentionally not committed as a binary here);
   accept that, or run `gradle wrapper --gradle-version 8.7` yourself if you have a local
   Gradle install.
3. Let Gradle sync — it needs internet access the first time, to download the AGP/Kotlin
   plugins and the three runtime dependencies (NanoHTTPD, ZXing, Compose).
4. Run on a **physical device** (an emulator has no real Wi-Fi IP to hand out) on
   Android 8.0 (API 26) or newer.

## Trying it out

1. Launch the app, tap **Add files to share**, pick one or more files.
2. Tap **Start share**. The app asks for notification permission (Android 13+) so the
   "sharing" foreground notification can show; sharing still works if you decline.
3. On another device connected to the **same Wi-Fi network** (or to this phone's personal
   hotspot), scan the QR code or open the printed `http://ip:port/token/` URL in any
   browser.
4. Tap a file to download it with a live progress bar, or use **Download all as .zip**
   when there's more than one file.
5. Sharing stops automatically after 10 minutes (countdown shown in the notification), or
   tap **Stop** in the app at any time.

## Known limitations

- No package name is registered anywhere; `com.example.filedrop` is a placeholder — change
  `namespace`/`applicationId` in `app/build.gradle` before publishing anything.
- The launcher icon is a minimal vector placeholder, not final art.
- Large files: the whole point of streaming from a content:// Uri is that nothing is
  copied to disk first, but a very large "download all" zip is still bounded by how fast
  the *slowest* step (network vs. the phone's own storage read speed) can produce bytes —
  that's expected for a peer-to-peer tool like this.
