# Trace — 1.0.0

One honest view of where your money went this month — across GPay,
PhonePe, Paytm, Slice, cards, and bank accounts — with everything kept inside a local encrypted vault on your phone.

Trace is a local-first Android expense tracker for India built with Jetpack Compose and Material 3 Expressive components. There are **no accounts, no developer backend, no ads, and no analytics**.

See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) for the complete privacy and permissions breakdown.

## Features

- **Multi-source on-device capture:**
  - Bank & UPI SMS parser (live receiver + 90-day month-by-month import, duplicate merging by UPI ref/RRN + amount/window, review queue for unparsed alerts)
  - Payment & mail app notification listener (GPay, PhonePe, Paytm, BHIM, optional Gmail/Outlook payment alerts)
  - Optional direct IMAP email sync (for sub-₹500 email alerts directly over TLS; `INTERNET` is used **only** if an IMAP inbox is configured)
  - Statement import for CSV, Excel (`.xlsx` / `.xls`), and password-protected PDF bank statements
- **Month-wise Ledger & Home:** Compact unified overview + budget progress bar, month selector sheet (`Jan 2027` / `All imported months`), search, multi-filter (date range, app, category, min/max ₹), manual entry, refunds, and self-transfers.
- **Analytics & Insights:** Wide donut breakdown, adaptive Daily Pace card / bar chart, top merchants, month-over-month comparisons, recurring detection, per-category budgets, and CSV export.
- **Bill Splitting:** Equal or custom splits, persistent owed balances summary card, one-tap settle chips, and optional expense logging.
- **Security & Backups:** SQLCipher database (key wrapped in Android Keystore), biometric + PIN lock with 30s background grace & Recents privacy (`FLAG_SECURE`), plus password-encrypted `.tracebackup` (AES-256-GCM + PBKDF2).
- **Pixel Themes:** Five Material 3 Expressive accent palettes (`Lime`, `Ocean`, `Iris`, `Clay`, `Teal`), Light/Dark/System modes, and Android 12+ Material You wallpaper colors.

## Build & Verification

- Kotlin + Jetpack Compose + Material 3 Expressive, Room, WorkManager, `minSdk 26`, `compileSdk / targetSdk 36`.
- SQLCipher 4.5.4 vendored in `app/libs/` (`android-database-sqlcipher-4.5.4.aar`).
- Unit tests: `./gradlew testDebugUnitTest` (`191` unit tests).
- Release APK: `./gradlew assembleRelease` (`app-release.apk`, R8 minified & resource shrunk, signed via gitignored `keystore.properties`).
