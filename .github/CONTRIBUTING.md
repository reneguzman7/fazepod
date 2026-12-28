# Contributing to FazePod

Thank you for helping. Issues and pull requests are welcome in English or Spanish.

## Before you write code

- Open an issue first for a new feature or a change in the protocol.
- Read [docs/architecture.md](../docs/architecture.md), in Spanish.
- You can work on the interface without earbuds. The debug build has a simulator in **Settings → Advanced → Diagnostics**.

## Pull requests

- Keep each one small, with tests for the logic that changes.
- GitHub Actions builds, tests and runs lint. A pull request needs a green run.
- Every visible text goes in `values` and `values-es`.
- Say what you tested on a real phone and what you did not. The simulator does not count as a test with earbuds.
- FazePod does not ask for the internet permission and does not include ads, analytics or closed libraries.
- If you change `THIRD_PARTY_NOTICES.md`, copy it to `feature/settings/src/main/res/raw/third_party_notices.txt`.

## Protocol data

Give the source of each new identifier or message, or a capture of your own without addresses, names or serial numbers. Never commit raw Bluetooth logs. If you take code from another project, say so and keep its copyright notice. It must be compatible with GPL-3.0-only. CAPod's icons, texts, translations and documentation are outside its GPL license, so do not copy them.

## License

By contributing you agree that your work is distributed under GPL-3.0-only. You keep your copyright. New Kotlin files start with

```kotlin
// SPDX-FileCopyrightText: 2026 The FazePod authors
// SPDX-License-Identifier: GPL-3.0-only
```

## Security problems

Do not open a public issue. Use **Security → Report a vulnerability** in this repository. If the option is missing, open an issue that only asks for a private contact, without details.
