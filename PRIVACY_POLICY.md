# Privacy Policy for Trace

**Effective Date:** January 1, 2027  
**App Name:** Trace (`com.jason.trace`)  
**Version:** 1.0.0

Trace is a local-first Android expense tracker built for India. Your financial records are **stored exclusively on your device** inside an encrypted SQLCipher database. Trace has **no user accounts, no developer backend servers, no analytics, no telemetry, and no advertising SDKs**.

---

## 1. Data Stored on Your Device

When you use Trace, the following data is stored locally inside your app's private sandbox:
- **Expense Ledger:** Transaction amounts, merchant names, timestamps, payment categories, optional notes, and custom category rules.
- **Splits & Budgets:** Monthly budgets, per-category caps, and shared bill split balances.
- **Local Attachments & Profile:** Optional receipt photos copied to app-private storage, plus your display name, bio, and avatar image.
- **Encryption:** Your SQLite database is encrypted using **SQLCipher** with keys protected by the Android Keystore (`android.security.keystore`). Android cloud backup (`android:allowBackup="false"`) is explicitly disabled so your ledger is never synced to Google Drive automatically.

---

## 2. Permissions & How Trace Uses Them

Trace requests only permissions directly needed for features you choose to enable:

### A. SMS Permissions (`READ_SMS`, `RECEIVE_SMS`) — *Optional*
- **Purpose:** Automatically detect bank and UPI payment alerts (debit, credit, refund) in real time and optionally import the last 90 days of payment SMS on your device.
- **Filtering:** OTPs, promotional messages, and personal texts are ignored immediately and are **never saved**. Raw SMS strings from parsed alerts stay strictly on your device to help you inspect or fix entries.

### B. Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`) — *Optional*
- **Purpose:** Catch UPI/bank alerts from Google Pay, PhonePe, Paytm, BHIM, and bank apps (for example, sub-₹500 payments or when SMS alerts are off).
- **Email App Alerts:** Only if you explicitly toggle on **Mail app notifications (Gmail / Outlook)**, Trace inspects payment notification text from supported mail apps on-device. All other notifications are ignored.

### C. Internet Permission (`INTERNET`) & Direct IMAP Email Sync — *Optional*
- **Purpose:** Trace uses the Internet permission **solely** if you manually configure a direct IMAP email inbox (for example, Gmail App Password or Outlook IMAP) to read sub-₹500 bank/card payment alert emails directly from your email provider over encrypted TLS (port 993).
- **Zero Background Network Activity:** If you do not configure an IMAP account, Trace makes **zero** network connections.
- **Credential Protection:** Your IMAP host, username, and App Password are encrypted on-device with Android Keystore AES-GCM before storage and are transmitted **only** to the IMAP server you specify.

### D. Biometric & App Lock (`USE_BIOMETRIC`) — *Optional*
- **Purpose:** Lock Trace behind your phone's fingerprint/PIN screen lock and enable Android `FLAG_SECURE` to blur or hide app contents in the Recents switcher.

### E. Budget Alert Notifications (`POST_NOTIFICATIONS`) — *Optional*
- **Purpose:** Show local notifications when your monthly spend reaches 80% or 100% of your configured monthly budget.

### F. Battery Optimization Exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) — *Optional*
- **Purpose:** Prevent Android OEM battery managers from killing live SMS/notification capture listeners in the background.

---

## 3. Imports, Exports & Backups

- **Bank Statement Import:** CSV, Excel (`.xlsx` / `.xls`), and password-protected PDF bank statements selected via Android's document picker are parsed locally on-device. Trace never stores your PDF passwords.
- **CSV Export:** Spreadsheets exported via the system document picker go only where you save them.
- **Encrypted Backups (`.tracebackup`):** Full backups exported manually or saved as local auto-snapshots are encrypted with a password you choose using **PBKDF2** key derivation and **AES-256-GCM**. Neither Trace nor anyone without your password can decrypt them.

---

## 4. Data Sharing & Third Parties

Trace **does not sell, rent, upload, or share** your personal or financial data with any third party, advertiser, broker, AI service, or developer server.

---

## 5. Your Control & Data Deletion

You remain in full control of your data at all times:
- **Edit or Delete Transactions:** Swipe/tap any transaction to edit or delete it (including unmerging merged duplicate alerts).
- **Delete All Data:** Go to **Profile → Statements, backups & data → Delete all transactions** to erase all ledger entries and receipt files from the encrypted database.
- **Revoke Permissions or Uninstall:** Revoke SMS, Notification Access, or IMAP credentials at any time inside **Profile → Capture & auto-tracking** or Android System Settings, or uninstall Trace to remove its local encrypted sandbox completely.

---

## 6. Contact

For questions, bug reports, or privacy inquiries about Trace, open an issue on the project repository:
https://github.com/sanjaykamal2006/Trace
