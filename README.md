# Impulse Remote for Android

A lightweight, open-source native Android companion app (Kotlin + Jetpack Compose) for controlling **[Impulse](https://github.com/tweak-for-me/impulse)** trainers over your local Wi-Fi network without tabbing out of your game.

It speaks directly to Impulse's built-in LAN Remote Server (`port 8742`) using `/pair` cookie authentication and the live `/ws` WebSocket protocol (v2).

## Features
- **1-Tap QR Code Pairing:** Built-in offline camera QR scanner (ZXing, zero Google Play Services required) that pairs directly with Impulse's title-bar Phone QR code and persists your session cookie across restarts.
- **LAN Auto-Discovery:** Scans your local subnet for port `8742` if your PC's IP changes, plus manual `IP:Port` entry.
- **Full Native Trainer Controls:**
  - Toggles (whole-row tap target + animated switch)
  - Sliders + `−` / `+` fine-step controls
  - Number inputs + optional `Apply` button
  - Selection dropdowns
  - Trigger buttons
  - Pin / unpin favorite mods, collapsible sections with active counts, live search, collections/presets, and **Reset All**
- **Game Library Sheet:** Browse your Impulse library with cover art (`/art/<id>`), favorites, running badge, live session timer, and **Play / Stop** game & trainer controls.
- **Gaming Quality-of-Life:**
  - OLED dark Material 3 UI that dynamically follows Impulse's live accent color (`hello.accent`)
  - **Keep Screen Awake** toggle (`FLAG_KEEP_SCREEN_ON`) so your phone stays on beside your monitor
  - **Haptic feedback** on toggles and triggers
  - Automatic WebSocket reconnect with backoff when Impulse starts or restarts

## Quick Start
1. Download `ImpulseRemote-v1.0.2.apk` from the [Releases](https://github.com/SLYVERRR/impulse-remote-android/releases) page and install it on Android 8.0+ (API 26+).
2. On your PC, open **Impulse** → click the **Phone** icon in the title bar → enable **Phone access**.
3. Open **Impulse Remote** on your Android device → tap **Scan Impulse QR Code** and point it at the QR code in Impulse.
4. Keep both devices on the same local network.

## Protocol Notes (for Impulse Developers)
- Pairs via `POST http://<host>:8742/pair` with `Origin: http://<host>:8742` and the raw pairing token from the QR URL fragment (`#<token>`).
- Persists the returned `impulse` session cookie and connects to `ws://<host>:8742/ws` with `Origin` and `Cookie` headers.
- Handles `hello`, `library`, `trainer`, `values`, `run`, and `note` server events, and sends `open`, `start`, `stop`, `favorite`, `set`, `press`, `pin`, `reset`, `collect`, `apply`, and `forget` commands while preserving exact JSON types for `game` and `sheet` identifiers.

## Build From Source
Requirements: JDK 17+, Android SDK Platform 35, Android SDK Build-Tools 34.0.0+.

```bash
./gradlew assembleRelease
```

By default, release builds sign with the debug keystore unless you create a gitignored `keystore.properties` in the project root:

```properties
storeFile=my-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## License
MIT — see [LICENSE](LICENSE).
