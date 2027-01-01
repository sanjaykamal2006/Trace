# Trace — 1.0.0-rc13

One honest view of where your money went this month — across GPay,
PhonePe, Paytm, cards and bank accounts — with nothing leaving your
phone.

Trace is an offline Android expense tracker for India. It reads bank
and UPI payment SMS on-device, merges duplicate alerts for the same
payment, categorises spending, and shows one monthly total with
budget left. **No INTERNET permission** — it physically cannot send
data anywhere. No account, no cloud, no ads, no analytics.

## Features

- Automatic SMS tracking (90-day history import, live receiver,
  dedupe by UPI ref / amount+merchant, review queue for unread SMS)
- Optional payment-app notification tracking (GPay, PhonePe, Paytm,
  BHIM, bank apps…), deduped against SMS
- Manual cash entry, edit/delete with undo, self-transfers, refunds
- Monthly budget + per-category budgets, 80%/100% alerts (in-app
  banner + local notification, toggleable)
- Bill splitting: equal (calculator) or custom amounts, who-owes-whom
  balances with settle-up
- Insights: top merchants, month-vs-last-month, recurring detection
- Search + filters: merchant, category, date range, amount range,
  payment app; merchant-correction memory
- Encrypted database (SQLCipher, key wrapped in Android Keystore,
  plain databases migrate in place)
- Password-encrypted backup/restore (AES-256-GCM, PBKDF2)
- App lock: fingerprint / screen lock, 30s background grace
- Home-screen widget, CSV export + bank-statement CSV import
- Dark mode following system, Android 8+ (API 26), target Android 16

## Build

Kotlin + Jetpack Compose, Room, minSdk 26, compile/targetSdk 36.
SQLCipher 4.5.4 is vendored in `app/libs/` (BSD-style licence,
Zetetic), SHA-256
`b7e2c945b9a34c366826330c2af51800ef399c13dbf7ea02229c6aedb176978b`.
Gradle wrapper jar SHA-256
`498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17`.
Unit tests: `./gradlew testDebugUnitTest` (160 tests).
Release: `./gradlew bundleRelease` (unsigned until a signing key is
configured — see Play Store pack).

