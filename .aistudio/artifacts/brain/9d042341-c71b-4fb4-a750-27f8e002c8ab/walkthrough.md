# Security Summary

- **Reviewed scope**: Android manifest & backup rules, Firestore security rules, authentication & App Check setup, local storage & repository layers, CSV export, PDF statement importer, AI helpers, and primary UI screens (29 project source/config files reviewed).
- **Status**: Resolved 4 security findings and 1 bottom-bar `+` button UI/touch-target bug. Compilation verified via `compile_applet`.

## Issues Resolved

| Severity | Area | Issue | Fix Applied |
| --- | --- | --- | --- |
| Medium | Android Backup & Extraction | `allowBackup="true"` with empty backup/extraction rules allowed local guest financial data and preference files to be included in unencrypted cloud backups and device transfers. | Set `android:allowBackup="false"` in `AndroidManifest.xml` and excluded `root`, `file`, `database`, `sharedpref`, and `external` domains in both `backup_rules.xml` and `data_extraction_rules.xml`. |
| Medium | Error Logging | Firestore error handler logged user `email`, `uid`, `tenantId`, and provider emails via `Log.e(...)`, risking account detail exposure in device logs and bug reports. | Removed all user email/auth metadata from `FirestoreErrorHandler.kt`, redacted user IDs in paths (`users/[redacted]`), and restricted detailed JSON error output strictly to debug builds (`BuildConfig.DEBUG`). |
| Medium | CSV Export | `csvEscape` stripped newlines and escaped quotes but did not neutralize values starting with spreadsheet formula characters (`=`, `+`, `-`, `@`, `\t`, `\r`). | Updated `csvEscape` in `FormatUtils.kt` to prefix any cell value beginning with those characters with a single quote (`'`), protecting exported notes, categories, accounts, and tags when opened in spreadsheet apps. |
| Low–Medium | Attachment URI Handling | Receipt `attachmentUri` values were accepted and passed to Coil `AsyncImage` without validating the URI scheme, allowing unexpected remote URL fetches or internal file paths from synced records. | Added `isSafeLocalAttachmentUri` in `FormatUtils.kt` allowing only `content://` and `android.resource://` URIs (max 500 chars) and enforced it in `LocalStore.kt`, `FinLedgerRepository.kt`, `AddTransactionScreen.kt`, and `TransactionDetailSheet.kt`. |

## Safeguards Verified

| Area | Safeguard Verified |
| --- | --- |
| Secrets & Credentials | No hardcoded API keys or secrets found in Kotlin source, XML resources, or Gradle config; Gemini access runs through Firebase AI Logic with App Check. |
| Authentication | `AuthHelper.kt` uses Jetpack `CredentialManager` with proper cancellation handling and clears credential state on sign-out; anonymous auth is not used. |
| Cloud Data Access | `firestore.rules` defaults to deny-all and restricts reads/writes strictly to `request.auth.uid == userId` with field allowlists, numeric/length bounds, timestamp validation, and account reference checks. |
| Permissions & Media | Only `INTERNET` and runtime-requested `RECORD_AUDIO` are declared; media and PDF selection use zero-permission system pickers (`PickVisualMedia` and `OpenDocument`) with no broad storage permissions. |
| PDF & AI Inputs | `PaytmPdfParser.kt` enforces a 19 MB file cap, validates finite positive bounded amounts, truncates strings, strictly validates dates (`isLenient = false`), and uses structured JSON parsing. |
| Network & Code Safety | No `WebView`, no cleartext HTTP traffic, no raw SQL, and no dynamic code execution or shell invocations anywhere in the app. |
| Central `+` Button UI | Removed the negative `offset(y = (-22).dp)` from `FinBottomNavBar` and reserved the `22.dp` protrusion inside the outer `Box` so the entire `60.dp` button sits inside parent bounds for reliable taps, unclipped shadow, and a crisp top divider line. |

## PoC Verification

1. **CSV Formula Neutralization (`FormatUtils.kt`)**: An imported merchant/note value such as `=HYPERLINK("https://example.com","Click")` now passes through `csvEscape` and is prefixed with `'`, producing `'=HYPERLINK(...)` inside quoted CSV fields so Excel and Google Sheets treat it strictly as plain text.
2. **Backup Exclusion (`AndroidManifest.xml`, `backup_rules.xml`, `data_extraction_rules.xml`)**: With `android:allowBackup="false"` and explicit `<exclude>` rules for both `<cloud-backup>` and `<device-transfer>`, Android excludes local DataStore financial records and preference files from automated backups.
3. **Log PII Redaction (`FirestoreErrorHandler.kt`)**: On a Firestore error on path `users/<uid>/transactions/<txId>`, release builds log only `Firestore <op> failed (<errorCode>)` and debug builds replace `<uid>` with `[redacted]` while omitting user emails and provider info entirely.
4. **Attachment URI Validation (`FormatUtils.kt`, `LocalStore.kt`, `FinLedgerRepository.kt`, UI screens)**: Any URI with scheme `http`, `https`, `file`, `javascript`, or `data` (or length > 500) returns `false` from `isSafeLocalAttachmentUri`, so it is stripped on read/write and never handed to Coil `AsyncImage`. Only `content://` and `android.resource://` URIs are accepted.
5. **Central `+` Button Bounds (`Components.kt`)**: The `60.dp` white `+` `Surface` sits at `Alignment.TopCenter` inside the outer `Box`, while the nav bar `Column` uses `padding(top = 22.dp)`. Every pixel of the `60.dp` circle lies within the `Box`'s layout bounds (zero negative offset), preserving full tap coverage and clean scroll padding via `Scaffold` `innerPadding`.
