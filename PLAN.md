# FileDrop — Project Plan

> Send files from your Android phone to any device nearby.  
> No app needed on the other side. Just a browser.

---

## 1. Concept in One Line

An Android app that turns your phone into a temporary Wi-Fi file server — the receiver opens a URL (or scans a QR code) and downloads straight from your phone, with no accounts, no cloud, no cables.

---

## 2. Architecture Overview

```
┌─────────────────────────────────────┐
│          Android App (Sender)       │
│                                     │
│  ┌──────────┐   ┌─────────────────┐ │
│  │ File     │   │  Foreground     │ │
│  │ Picker   │──▶│  Service +      │ │
│  │ (SAF)    │   │  HTTP Server    │ │
│  └──────────┘   │  (NanoHTTPD)    │ │
│                 └────────┬────────┘ │
│  ┌──────────┐            │          │
│  │ Main UI  │◀───────────┘          │
│  │ + QR     │  IP:port              │
│  └──────────┘                       │
└─────────────────────────────────────┘
            │  Same Wi-Fi / Hotspot
            ▼
┌─────────────────────────────────────┐
│     Receiver (iPhone / browser)     │
│                                     │
│  Safari / Chrome opens URL          │
│  → sees animated file list page     │
│  → taps file → browser downloads    │
└─────────────────────────────────────┘
```

**No internet required.** Works on home Wi-Fi, office Wi-Fi, or Android personal hotspot.

---

## 3. Tech Stack

| Layer | Choice | Why |
|---|---|---|
| Android language | Kotlin | Modern, concise, coroutine support |
| Min SDK | 26 (Android 8.0) | Wi-Fi Aware baseline; broad coverage |
| Target SDK | 35 | Latest Play Store requirement |
| HTTP server | NanoHTTPD 2.3.1 | Tiny, embedded, no extra process |
| QR generation | ZXing Core 3.5.3 | Lightweight, no Play Services needed |
| Android UI | Jetpack Compose | Animations, state management, modern |
| Web UI (served HTML) | Vanilla HTML/CSS/JS | No framework; loads instantly on any phone |
| File access | Storage Access Framework | No storage permission required |
| Background | Foreground Service | Keeps server alive when screen locks |
| Discovery (optional v2) | NSD / mDNS | Auto-discover in app without typing URL |

---

## 4. Project Structure

```
app/
├── src/main/
│   ├── java/com/example/filedrop/
│   │   ├── MainActivity.kt          ← Compose UI, file picker, QR
│   │   ├── ShareService.kt          ← Foreground service hosting the server
│   │   ├── FileShareServer.kt       ← NanoHTTPD subclass, serves files + HTML
│   │   ├── SharedFileStore.kt       ← Singleton list of currently shared files
│   │   ├── NetworkUtils.kt          ← Local IP detection
│   │   └── QrUtils.kt               ← ZXing bitmap generation
│   ├── res/
│   │   ├── layout/                  ← (empty if full Compose)
│   │   ├── drawable/                ← App icon assets
│   │   └── values/
│   │       ├── strings.xml
│   │       ├── colors.xml
│   │       └── themes.xml
│   └── AndroidManifest.xml
├── build.gradle
└── PLAN.md                          ← this file
```

---

## 5. Dependencies  (`app/build.gradle`)

```gradle
dependencies {
    // Core Android
    implementation 'androidx.core:core-ktx:1.13.1'
    implementation 'androidx.lifecycle:lifecycle-runtime-ktx:2.8.4'
    implementation 'androidx.activity:activity-compose:1.9.1'

    // Jetpack Compose (BOM pins all versions together)
    implementation platform('androidx.compose:compose-bom:2024.06.00')
    implementation 'androidx.compose.ui:ui'
    implementation 'androidx.compose.ui:ui-tooling-preview'
    implementation 'androidx.compose.material3:material3'
    implementation 'androidx.compose.animation:animation'

    // HTTP server
    implementation 'org.nanohttpd:nanohttpd:2.3.1'

    // QR code
    implementation 'com.google.zxing:core:3.5.3'
}
```

---

## 6. AndroidManifest.xml Additions

```xml
<!-- Networking -->
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

<!-- Keeps server alive with a notification when screen is off -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<!-- Declare the foreground service -->
<service
    android:name=".ShareService"
    android:foregroundServiceType="dataSync"
    android:exported="false" />
```

> No `READ_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE` needed — SAF handles access.

---

## 7. Android App UI  (Jetpack Compose)

### Screen: Home (idle)

```
┌─────────────────────────────────┐
│  ≡  FileDrop              [•••] │  ← TopAppBar
├─────────────────────────────────┤
│                                 │
│        📡  (pulsing icon)       │  ← AnimatedVisibility / pulse anim
│                                 │
│   "Pick files and share them    │
│    with anyone on your Wi-Fi"   │
│                                 │
│  ┌───────────────────────────┐  │
│  │   + Add files to share    │  │  ← FilledTonalButton
│  └───────────────────────────┘  │
│                                 │
└─────────────────────────────────┘
```

### Screen: Files selected (ready to share)

```
┌─────────────────────────────────┐
│  ≡  FileDrop                    │
├─────────────────────────────────┤
│  3 files ready                  │
│                                 │
│  ┌─────────────────────────┬──┐ │
│  │ 📄 report.pdf   2.1 MB  │✕ │ │  ← LazyColumn, swipe-to-remove
│  ├─────────────────────────┼──┤ │
│  │ 🖼 photo.jpg    4.7 MB  │✕ │ │
│  ├─────────────────────────┼──┤ │
│  │ 🎵 song.mp3    11.2 MB  │✕ │ │
│  └─────────────────────────┴──┘ │
│                                 │
│  ┌──────────┐  ┌─────────────┐  │
│  │+Add more │  │▶ Start share│  │
│  └──────────┘  └─────────────┘  │
└─────────────────────────────────┘
```

### Screen: Sharing active

```
┌─────────────────────────────────┐
│  ≡  FileDrop          [■ Stop]  │
├─────────────────────────────────┤
│                                 │
│   ● LIVE  (animated green dot)  │
│                                 │
│  ┌───────────────────────────┐  │
│  │   [QR CODE — 260×260dp]   │  │  ← scales in with spring animation
│  └───────────────────────────┘  │
│                                 │
│   http://192.168.1.42:8080      │  ← selectable, tap-to-copy
│                                 │
│  ┌───────────────────────────┐  │
│  │   📋 Copy link            │  │
│  └───────────────────────────┘  │
│                                 │
│  Waiting for connections…       │  ← shimmer / breathing text
│  ─────────────────────          │
│  When someone connects,         │
│  their device appears here:     │
│                                 │
│  (empty: greyed placeholder)    │
└─────────────────────────────────┘
```

### Animation spec (Android)

| Element | Animation |
|---|---|
| Pulsing radar icon (idle) | `InfiniteTransition` scale 1.0→1.15, 1200ms ease-in-out |
| File rows appearing | `AnimatedVisibility` + staggered `fadeIn` + `slideInVertically` |
| Swipe to remove a file | `SwipeToDismiss` with red background reveal |
| QR code entrance | `spring(stiffness=200)` scale 0→1 + fade |
| Live dot | `InfiniteTransition` alpha 1→0.3, 800ms |
| Status text | `Crossfade` between state strings |
| Start button → active state | `animateColorAsState` (primary → green) |

---

## 8. Web UI (served by the Android phone, opened in Safari/Chrome)

Completely self-contained HTML/CSS/JS string inside `FileShareServer.kt`. No CDN, no external fonts — everything inline so it works with zero internet.

### Layout

```
┌────────────────────────────────┐
│  ◉ FileDrop                    │  ← sticky header, blurred backdrop
│  3 files from Arjun's phone    │
├────────────────────────────────┤
│                                │
│  ┌──────────────────────────┐  │
│  │ 📄  report.pdf           │  │  ← card, tap anywhere to download
│  │     2.1 MB               │  │
│  │     [━━━━━━━━░░░] 60%    │  │  ← progress bar (JS fetch + ReadableStream)
│  └──────────────────────────┘  │
│                                │
│  ┌──────────────────────────┐  │
│  │ 🖼  photo.jpg            │  │
│  │     4.7 MB               │  │
│  └──────────────────────────┘  │
│                                │
│  ┌──────────────────────────┐  │
│  │ 🎵  song.mp3             │  │
│  │     11.2 MB              │  │
│  └──────────────────────────┘  │
│                                │
│  ● Served by FileDrop          │
└────────────────────────────────┘
```

### Animation spec (Web)

| Element | CSS / JS technique |
|---|---|
| Page load | Cards slide up + fade in, staggered 80ms each (`animation-delay`) |
| Header blur | `backdrop-filter: blur(12px)` on scroll |
| Card hover | `transform: translateY(-3px)` + shadow lift, 180ms ease |
| Card tap / active | `transform: scale(0.97)` tactile press feel |
| Download progress | JS `fetch()` + `ReadableStream` → animated `<progress>` bar |
| Download complete | Card background flashes green, checkmark icon fades in |
| Idle pulse on header dot | CSS `@keyframes` opacity pulse, 2s infinite |
| Dark mode | `prefers-color-scheme: dark` — full dark palette, no extra JS |

### Web colour palette

```
Light mode:
  Background:   #F6F7F9
  Surface:      #FFFFFF
  Primary:      #3D6FFF
  Text:         #1A1A1A
  Subtle text:  #6B7280
  Success:      #22C55E

Dark mode:
  Background:   #0F1117
  Surface:      #1C1F2A
  Primary:      #5B8AFF
  Text:         #F0F1F3
  Subtle text:  #9CA3AF
  Success:      #4ADE80
```

---

## 9. Security

| Concern | Mitigation |
|---|---|
| Anyone on the network guesses the URL | Random 8-char token in path: `http://ip:8080/ab3f9c21/` — QR carries it |
| Transfer interrupted by screen lock | Foreground service keeps server alive |
| Client isolation on public Wi-Fi | Hotspot mode always works; show warning if no LAN IP found |
| Leaving server running accidentally | Auto-stop after configurable timeout (default: 10 min), with notification countdown |

---

## 10. Build & Run Steps

```bash
# 1. Clone / create project in Android Studio (Empty Compose Activity)
#    Package: com.example.filedrop   Min SDK: 26   Language: Kotlin

# 2. Drop in the source files:
#    MainActivity.kt  →  app/src/main/java/com/example/filedrop/
#    FileShareServer.kt  →  same folder
#    ShareService.kt     →  same folder (to be built in Phase 2)

# 3. Update app/build.gradle with dependencies from Section 5

# 4. Update AndroidManifest.xml with permissions from Section 6

# 5. Run on a physical device (emulator has no real Wi-Fi IP)
#    adb run or use Android Studio's Run button

# 6. On the other phone: connect to same Wi-Fi, scan QR or type URL in browser
```

---

## 11. Phased Roadmap

### Phase 1 — Working MVP (now)
- [x] File picker (Storage Access Framework)
- [x] Embedded HTTP server (NanoHTTPD)
- [x] Index page served as HTML
- [x] QR code generation (ZXing)
- [ ] Compose UI replacing the placeholder XML layout
- [ ] Animated file list rows

### Phase 2 — Solid & Safe
- [ ] Move server into Foreground Service
- [ ] Random URL token (security)
- [ ] Auto-stop timer with notification countdown
- [ ] Hotspot detection / client isolation warning

### Phase 3 — Polished Web UI
- [ ] Full animated web interface (cards, progress bars, dark mode)
- [ ] JS fetch-based download with progress
- [ ] "Download all as ZIP" endpoint

### Phase 4 — Discovery (optional)
- [ ] mDNS / NSD broadcast so receiver app (if any) can find the phone without QR
- [ ] Wi-Fi Aware for direct device-to-device (no router needed), targeting Android 8+/iOS 26+

---

## 12. Key Files Delivered So Far

| File | Description |
|---|---|
| `MainActivity.kt` | Activity with file picker, IP detection, QR bitmap, start/stop logic |
| `FileShareServer.kt` | NanoHTTPD server serving file index and streamed downloads |
| `activity_main.xml` | Placeholder XML layout (to be replaced by Compose in Phase 2) |

---

*Plan last updated: September 2026*
