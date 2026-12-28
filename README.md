# FazePod

Battery, noise modes and automatic pause for AirPods on Android. Free software, without ads, purchases or accounts.

[Español](README.es.md)

<!-- Screenshots, once they exist: home, popup, notification and widgets. -->

## What it does

- Battery of each earbud and the case, in the app, a notification and two widgets.
- Noise cancellation, transparency, adaptive and off, depending on the model. Also from a Quick Settings tile.
- Conversation awareness.
- Pause when you take an earbud out and, if you want, resume when you put it back.
- A battery popup when you open the case or connect.
- Low battery alerts, and a tone to find an earbud nearby.
- English and Spanish. Light, dark and pure black themes.

Every feature is available to everyone.

## Compatibility

FazePod has been tested on one combination, a **Google Pixel 11 Pro with AirPods Pro 2**. Version 0.6 connected there and changed the four noise modes and conversation awareness. After about 20 minutes the session froze. Version 0.7 includes a fix that has not been confirmed on the phone yet.

Everything else is expected from documentation and the work of other projects. If you try another combination, please [tell us](#report-a-problem).

| AirPods | Battery | Noise modes | Conversation awareness | Status |
|---|---|---|---|---|
| Pro 2 | Yes | Off, cancellation, transparency, adaptive | Yes | Tested |
| Pro 3, AirPods 4 with ANC, AirPods 5, Max 2 | Yes | Off, cancellation, transparency, adaptive | Yes | Expected |
| Pro 1, Max | Yes | Off, cancellation, transparency | No | Expected |
| AirPods 1, 2, 3 and 4 | Yes | None | No | Expected |
| Beats | No | No | No | Not supported |

FazePod installs on Android 12 or later. What you get there depends on the phone:

- **Full control.** Exact battery, noise modes, automatic pause, alerts and the notification. It needs a classic Bluetooth channel that Android does not offer to apps, so FazePod opens it through a non-public interface. An Android update can break it. The LibrePods and pods-battery documentation describes problems with this channel before Android 17, so earlier versions may end up with battery only.
- **Battery only.** When the phone does not allow the channel, FazePod estimates the battery from the signals that the case and earbuds broadcast. Estimates carry a ≈ and can come from another pair nearby.

FazePod does not need root.

## Privacy

FazePod does not ask for the internet permission, so Android does not let it open network connections. What it reads from your earbuds is processed on the phone. There are no accounts, ads or analytics.

Two things leave the app only when you ask: the diagnostics that you export, and links that open in your browser. The stores and websites where you download FazePod have their own policies. More in the [privacy policy](docs/PRIVACY_POLICY.md).

## Install

There is no public release yet.

- **GitHub:** signed APK files will be in [Releases](../../releases).
- **Google Play:** planned. <!-- Add the link when the listing exists. -->

The two may be signed with different keys. In that case, uninstall one before you install the other.

Pair your AirPods in Android's Bluetooth settings first, then open FazePod.

## Build

You need JDK 21 and the Android SDK with platform 36 and build tools 35.0.0.

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :core:model:test :core:protocol:test
./gradlew lintDebug
```

The debug build has a simulator in **Settings → Advanced → Diagnostics**, so you can work on the interface without earbuds. GitHub Actions runs the same steps on every change.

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
3. Open an issue and paste it, with your phone, Android version and AirPods model.

Never post **Copy full log**. It contains private data.

## Contributing

See [CONTRIBUTING.md](.github/CONTRIBUTING.md). Reports from phones and models that nobody has tested are the most useful help right now.

## Credits

FazePod exists thanks to the public work of [LibrePods](https://github.com/librepods-org/librepods), [CAPod](https://github.com/d4rken-org/capod) and [pods-battery](https://github.com/paulheyes-wq/pods-battery) on how AirPods communicate. Some parts of FazePod follow their code. [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) says which ones, along with the libraries in use. None of those projects endorses FazePod.

## Support the project

FazePod is free and has no paid features. A report from an untested phone or model helps as much as anything else.

<!-- Uncomment when the accounts exist, and fill in .github/FUNDING.yml too.
You can also support its development on [Buy Me a Coffee](https://buymeacoffee.com/USER) or [Ko-fi](https://ko-fi.com/USER).
-->

## License

Copyright (C) 2026 The FazePod authors

FazePod is free software. You can redistribute it and modify it under the terms of version 3 of the GNU General Public License, as published by the Free Software Foundation (`GPL-3.0-only`). It comes without any warranty. The full text is in [LICENSE](LICENSE).

## Trademarks

FazePod is an independent project. It is not affiliated with, sponsored by or endorsed by Apple Inc. or Google LLC. AirPods is a trademark of Apple Inc., registered in the U.S. and other countries and regions.
