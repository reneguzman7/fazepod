<p align="center">
  <img src="docs/assets/logo.svg" width="88" alt="" />
</p>
<h1 align="center">FazePod</h1>
<p align="center">Battery levels, noise control and automatic pause for AirPods on Android.</p>
<p align="center">
  <a href="LICENSE"><img src="docs/assets/badges/license.svg" alt="GPL-3.0" /></a>
  <a href="https://github.com/reneguzman7/fazepod/releases"><img src="docs/assets/badges/release.svg" alt="v0.7.0" /></a>
  <img src="docs/assets/badges/size.svg" alt="APK ~3.3 MB" />
  <a href="docs/PRIVACY_POLICY.md#english"><img src="docs/assets/badges/privacy.svg" alt="Zero INTERNET permission" /></a>
</p>
<p align="center"><a href="README.es.md">Español</a></p>

<p align="center">
  <img src="docs/assets/screenshots/dashboard.png" width="205" align="middle" alt="Dashboard with noise controls" />
  <img src="docs/assets/screenshots/popup.png" width="205" align="middle" alt="Battery popup for both earbuds and the case" />
  <img src="docs/assets/screenshots/widget.png" width="205" align="middle" alt="Battery and noise control widgets" />
</p>

## Install

Requires Android 12 or later. FazePod is free software with no ads, purchases or accounts.

1. Open the latest release on [GitHub Releases](https://github.com/reneguzman7/fazepod/releases) and download the file ending in `-release.apk`. The `.sha256` file is for verifying the download.
2. Open the APK and tap **Install**. If Android prompts you, allow installation from that source.
3. Pair your AirPods in Android’s Bluetooth settings and open FazePod.

**Automatic updates with Obtainium** — Tap **Add app**, paste `https://github.com/reneguzman7/fazepod` and confirm. Enable background checks and automatic update installation. Android may ask you to confirm an install.

A Google Play release is planned. If it uses a different signing key, uninstall one version before installing the other.

## What it does

- Battery of each earbud and the case, in the app, a notification and two widgets.
- Noise cancellation, transparency, adaptive and off, depending on the model. Also from a Quick Settings tile.
- Conversation awareness.
- Pause when you take an earbud out and, if you want, resume when you put it back.
- A battery popup when you open the case or connect.
- Low battery alerts, and a tone to find an earbud nearby.
- English, Spanish, German, Brazilian Portuguese, Simplified Chinese, French and Italian. Light, dark and pure black themes.

Every feature is available to everyone.

## Compatibility

Version 0.7 was validated on a **Google Pixel 11 Pro with AirPods Pro 2**.

“Expected” means FazePod recognizes the model, but we haven’t tested it on hardware. If you try another combination, [tell us how it went](https://github.com/reneguzman7/fazepod/issues/new?template=device_compatibility.yml).

| AirPods | Battery | Noise modes | Conversation awareness | Status |
|---|---|---|---|---|
| Pro 2 | Yes | Off, cancellation, transparency, adaptive | Yes | Tested |
| Pro 3, AirPods 4 (ANC), AirPods 5, Max 2 | Yes | Off, cancellation, transparency, adaptive | Yes | Expected |
| Pro 1, Max (1st generation) | Yes | Off, cancellation, transparency | No | Expected |
| AirPods 1, 2, 3 and 4 (without ANC) | Yes | None | No | Expected |
| Beats | No | No | No | Not supported |

Full control depends on a non-public Android Bluetooth interface. When it’s available, FazePod can read exact battery levels, change noise modes and pause playback automatically. An Android update can affect access.

Otherwise, FazePod estimates battery levels from nearby Bluetooth broadcasts. Estimates are marked with ≈ and may come from another pair. No root access is required.

## FAQ

**Can I make the AirPods Pro 2 case play a sound?**

FazePod can play a tone on the earbuds, but it cannot ring the case speaker. That feature uses Apple’s proprietary, encrypted Find My protocol linked to iCloud.

## Privacy

**No tracking.** FazePod processes earbud data on your phone. It has no analytics, telemetry, third-party tracking SDKs, accounts or ads. The app declares no `INTERNET` permission, so Android prevents it from opening internet connections.

**Permissions.** FazePod asks you only for access needed by the features you use. Reconnection and display over other apps are optional. It requests no location, internet, shared storage, contacts or accessibility access.

The release APK declares the following permissions. AndroidX adds the last four automatically. Most permissions do not show a prompt.

| Permission | Purpose |
|---|---|
| `BLUETOOTH_SCAN` | Detect nearby battery broadcasts and case openings. Scans use `neverForLocation`. |
| `BLUETOOTH_CONNECT` | List paired devices and exchange readings and commands with the selected pair. |
| `POST_NOTIFICATIONS` | Show battery status and low battery alerts. |
| `FOREGROUND_SERVICE` | Keep the Bluetooth session active when you leave the app. |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Run that service for a connected Bluetooth device. |
| `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE` | Receive Android presence events for the earbuds you associate. |
| `REQUEST_COMPANION_RUN_IN_BACKGROUND` | Handle reconnection in the background. |
| `REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND` | Restart the Bluetooth service when the associated pair returns. |
| `SYSTEM_ALERT_WINDOW` | Show the optional battery popup over other apps. |
| `WAKE_LOCK` | WorkManager can keep the CPU awake while a task runs. |
| `ACCESS_NETWORK_STATE` | WorkManager can check connectivity for task scheduling. This grants no internet access. |
| `RECEIVE_BOOT_COMPLETED` | WorkManager can reschedule pending tasks after a reboot. |
| `dev.fazepod.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX restricts internal broadcasts to apps signed with the same key. |

You choose whether to share diagnostics or open links in your browser. See the [privacy policy](docs/PRIVACY_POLICY.md#english).

## Build

You need JDK 21 and the Android SDK with platform 36 and build tools 35.0.0.

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :core:model:test :core:protocol:test
./gradlew lintDebug
```

The debug build has a simulator in **Settings → Advanced → Diagnostics**, so you can work on the interface without earbuds. GitHub Actions runs the same steps on code changes.

## Project structure

| Path | Content |
|---|---|
| `app` | Activity, navigation and wiring |
| `core/model`, `core/protocol` | State and message formats. Plain Kotlin, without Android |
| `core/bluetooth` | Session, scanning, notification and safe report |
| `core/media`, `core/tools`, `core/design` | Playback, earbud finder and alerts, theme |
| `feature/*` | One module per screen or system surface |

The detailed documents are in Spanish: [architecture](docs/architecture.md) and [protocol](docs/protocol-spec.md).

## Report a problem

1. Open **Settings → Advanced → Diagnostics → Export safe diagnostics** right after the problem.
2. Read the text. It hides Bluetooth addresses, known device names and the content of unknown messages.
3. Open a [bug report](https://github.com/reneguzman7/fazepod/issues/new?template=bug_report.yml) and paste it there.

Never post **Copy full log**. It contains private data.

## Contributing

See [CONTRIBUTING.md](.github/CONTRIBUTING.md). Pull requests with translations into new languages are welcome.

## Credits

FazePod exists thanks to the public work of [LibrePods](https://github.com/librepods-org/librepods), [CAPod](https://github.com/d4rken-org/capod) and [pods-battery](https://github.com/paulheyes-wq/pods-battery) on how AirPods communicate. Some parts of FazePod follow their code. [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) says which ones, along with the libraries in use. None of those projects endorses FazePod.

## Support the project

If you use FazePod on an untested phone or pair of earbuds, a [compatibility report](https://github.com/reneguzman7/fazepod/issues/new?template=device_compatibility.yml) helps other users know what to expect.

If you find FazePod useful, you can also support its development on [Ko-fi](https://ko-fi.com/reneguzman7).

## License

Copyright (C) 2026 The FazePod authors

FazePod is free software. You can redistribute it and modify it under the terms of version 3 of the GNU General Public License, as published by the Free Software Foundation (`GPL-3.0-only`). It comes without any warranty. The full text is in [LICENSE](LICENSE).

## Trademarks

FazePod is an independent project. It is not affiliated with, sponsored by or endorsed by Apple Inc. or Google LLC. AirPods is a trademark of Apple Inc., registered in the U.S. and other countries and regions.
