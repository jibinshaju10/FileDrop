# FileDrop

**A free, open-source Android app for sending files to any nearby device over Wi-Fi.**

FileDrop turns your phone into a temporary file server. The other device scans a QR code or
opens a link and downloads in its browser: no app, no cloud, no cables, no accounts. It has no
ads or tracking, and sharing works without an internet connection.

Released under the [MIT License](LICENSE). [Contributions are welcome](#contributing).

## Screenshots

| Start | Pick files | Share | Dark mode |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/start.png" width="200" alt="Start screen with an Add files to share button"> | <img src="docs/screenshots/files.png" width="200" alt="List of three files ready to share"> | <img src="docs/screenshots/sharing.png" width="200" alt="Sharing screen with a QR code, link and countdown"> | <img src="docs/screenshots/sharing-dark.png" width="200" alt="Sharing screen in dark mode"> |

What the other device sees in its browser (sample files):

<img src="docs/screenshots/web-page.png" width="270" alt="Web page listing files, with one downloaded and one in progress">

## Features

- **Nothing to install on the other device.** Any modern browser works.
- **Direct transfers.** Files stream straight from your phone over Wi-Fi or its hotspot and
  are never uploaded to a server or copied into app storage.
- **Download files one by one**, with live progress, or all together as a .zip.
- **Keeps sharing when the screen locks**, using a foreground service.
- **Stops by itself** after 10 minutes, with a countdown in the notification.
- **No storage permission.** You choose files with Android's own file picker.
- **Dark mode** in both the app and the web page.

## How to use it

1. Open the app, tap **Add files to share** and pick one or more files.
2. Tap **Start share**. On Android 13+ the app asks for notification permission so it can
   show the sharing notification; sharing still works if you decline.
3. On a device on the **same Wi-Fi network**, or connected to the phone's hotspot, scan the
   QR code or open the `http://ip:port/token/` URL.
4. Tap a file to download it, or use **Download all as .zip**.
5. Tap **Stop sharing** when you're done, or let the timer end the share.

If neither Wi-Fi nor a hotspot is on, the app shows a **Turn on Hotspot** button. The link
appears once a network is available, without restarting the share.

## Security and privacy

- Each share gets a new random 8-character token in its URL. Requests without it get a 404.
- **Anyone with the link can download the files** while sharing is on. There is no password.
- **Traffic is plain HTTP and is not encrypted**, so someone able to monitor the network
  could see the link and the files. Use a network you trust, or your own hotspot, for
  anything sensitive.
- The share URL only ever uses a Wi-Fi, hotspot or tethering address, never a mobile-data
  one. The embedded server itself listens on all network interfaces (see
  [NetworkUtils.kt](app/src/main/java/com/filedrop/NetworkUtils.kt)).

## Building from source

You need:

- A version of Android Studio that supports Android Gradle Plugin 9.4
- A **physical device** running Android 8.0 (API 26) or newer. An emulator has no real Wi-Fi
  address to share.

```bash
git clone https://github.com/jibinshaju10/FileShare.git
cd FileShare
./gradlew installDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. You can also open the folder in Android
Studio and run it from there. The first build needs internet access to download Gradle and
the dependencies.

Command-line builds need `JAVA_HOME` to point at a JDK, such as the one bundled with Android
Studio.

### Release builds

Create a `keystore.properties` file in the repo root. It is gitignored, along with `*.jks`
and `*.keystore` files. Never commit any of them.

```properties
# Relative paths are resolved from app/
storeFile=../release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then run `./gradlew bundleRelease`. Without `keystore.properties`, release builds are left
unsigned.

If you publish your own version, change `applicationId` in
[app/build.gradle](app/build.gradle).

## How it works

Built with Kotlin, Jetpack Compose, [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) and
[ZXing](https://github.com/zxing/zxing).

```
app/src/main/java/com/filedrop/
├── MainActivity.kt        Compose UI: idle / files-selected / sharing screens
├── ShareService.kt        Foreground service hosting the HTTP server + auto-stop timer
├── FileShareServer.kt     NanoHTTPD subclass: index page, file streaming, zip-all
├── WebUi.kt               Builds the self-contained HTML page served to browsers
├── SharedFileStore.kt     Process-wide StateFlow of shared files + connected clients
├── NetworkUtils.kt        Local IP lookup (Wi-Fi or hotspot)
├── QrUtils.kt             ZXing QR bitmap generation
├── Utils.kt               File-size formatting, file-type detection, image thumbnails
└── ui/theme/              Compose color scheme + theme (mirrors the web palette)
```

[PLAN.md](PLAN.md) holds the original design. Phases 1 to 3 are implemented; Phase 4
(mDNS/NSD discovery and Wi-Fi Aware) is not. Files are removed with a ✕ button rather than the
planned swipe, because Material3's `SwipeToDismissBox` API has kept changing between releases.

## Known limitations

- Single-file downloads are held in the receiving browser's memory until they finish, so very
  large files may fail on devices with little memory.
- The launcher icon is a placeholder, not final art.
- Automated tests only cover how the share address is chosen.

## Contributing

Bug reports, ideas and pull requests are welcome. For a larger change, please open an
[issue](https://github.com/jibinshaju10/FileShare/issues) first so we can agree on the
approach.

Before opening a pull request:

1. Run `./gradlew assembleDebug testDebugUnitTest lint`.
2. Try the change on a physical device, downloading from a second device's browser.
3. Say in the pull request what you changed and which devices you tested on.

The web page's colors in `WebUi.kt` mirror the app's in `ui/theme/`, so update both together.

## License

FileDrop is released under the [MIT License](LICENSE).
