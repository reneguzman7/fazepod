# Changelog

Changes that people who use FazePod can notice. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [0.7] - 2026-12-30

First version prepared for the public. Validated on a Google Pixel 11 Pro with AirPods Pro 2.

### Added

- Battery of each earbud and the case, in the app, a notification and two widgets.
- Noise cancellation, transparency, adaptive and off, depending on the model, also from a Quick Settings tile.
- Conversation awareness.
- Automatic pause when you take an earbud out, and optional resume.
- Battery popup when you open the case or connect.
- Low battery alerts and a tone to find an earbud nearby.
- **Reconnect** in Settings, and on the home screen when audio plays through the earbuds but FazePod has no control.
- Last known battery of the case after the earbuds stop reporting it.
- Safe diagnostics to share in a report, without Bluetooth addresses, known device names or the content of unknown messages.
- Licenses and privacy policy in **About FazePod**.
- English, Spanish, German, Brazilian Portuguese, Simplified Chinese, French and Italian. Light, dark and pure black themes.

### Changed

- Every feature is free. There are no purchases, and FazePod no longer asks for the internet permission.

### Fixed

- The session could freeze after about 20 minutes, connected but without an answer. FazePod now detects it and connects again.

### Known limits

- Full control uses a non-public Android interface. Where the phone does not allow it, FazePod only estimates the battery and marks it with ≈.
- Other phones and AirPods models are expected to work but have not been tested. [Tell us about yours](https://github.com/reneguzman7/fazepod/issues/new?template=device_compatibility.yml).
- Beats are not supported.
