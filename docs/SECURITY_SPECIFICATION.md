# Security Specification — Poketa

## 1. Threat Model and Scope

Poketa stores personal financial records, a profile built from AI memory, and optional on-device language models. Assets to protect:

- Financial records, budgets, goals, bills, insights, and memory content (confidentiality + integrity).
- The SQLCipher database passphrase and exported backups.
- Integrity of AI model files and integrity of AI answers against recorded data.
- User privacy: no financial data or prompts leave the device.

Out of scope today: rooted-device resistance beyond Android Keystore/SQLCipher defaults, screenshots/screen-recording protection, app-level biometric lock, remote wipe, and multi-user/account separation.

## 2. Data at Rest

### 2.1 Encrypted Database
- `PoketaDatabase` uses SQLCipher (`net.zetetic:sqlcipher-android:4.22.0`) via `SupportOpenHelperFactory(passphrase, null, false)`; native library `sqlcipher` loaded before opening.
- Passphrase: 32 random bytes from `SecureRandom`, generated on first run by `CryptoManager.getOrCreateDatabasePassphrase()`.
- Storage of passphrase: encrypted with an Android Keystore AES-256-GCM key (`poketa_master_key_v1`; purposes ENCRYPT/DECRYPT, GCM, no padding, 256-bit, randomized encryption required) and stored Base64 (`NO_WRAP`) in app-private SharedPreferences `poketa_secure_store` under `db_passphrase_v1`; write uses synchronous `commit()` and fails closed with `check(committed)`.
- Ciphertext blob format: `[version=1][12-byte IV][ciphertext+128-bit tag]`; decrypt validates size and version.
- Keystore key is non-exportable and bound to the app installation; clearing app data or uninstalling removes the wrapped passphrase and key, making the old DB unreadable.
- Database file `poketa.db` lives in app-private storage; no external storage usage.

### 2.2 Backups
- Export formats: plain JSON (`poketa-backup` v1) or encrypted `.pokb`.
- Encrypted backup (`BackupCrypto`): header `POKB` magic (4 bytes) + version (1 byte = 1) + random 16-byte salt + random 12-byte IV, followed by AES-256-GCM ciphertext with 128-bit tag.
- Key derivation: PBKDF2WithHmacSHA256, 120,000 iterations, 256-bit key. Fresh salt and IV per encryption; no reuse.
- UI requires passphrase >= 8 chars and confirmation; UI copy states Poketa cannot recover a forgotten passphrase.
- Decryption failures return generic Indonesian errors (`BackupCryptoException`), including wrong passphrase vs corrupt file (both mapped to "Frasa sandi salah atau berkas cadangan rusak").
- Plain JSON export is available for interoperability but is explicitly labeled as unencrypted; users are responsible for where they save it.
- Import accepts either format; encrypted files require a passphrase; plain files ignore any entered passphrase.
- Import validation (pure `BackupValidator`, before any deletion/insertion): format/version, non-empty categories, amount ranges (`>0` and `<= 999_999_999_999`), account reference, category/bill/goal/transaction references, duplicate transaction/contribution idempotency keys, duplicate budget periods, duplicate bill occurrences, duplicate insight dedupe keys, duplicate memory ids, evidence/relation references, account presence when transactions exist.
- Import replaces all tables inside a single Room transaction; failures roll back, so a bad backup cannot partially overwrite data.
- Backup files are written/read through the Storage Access Framework using user-selected URIs; no temporary copies are created by the app.

### 2.3 Models
- Downloaded model files stored in app-private `filesDir/models`; `.part` temp files deleted on failure/cancel.
- Downloads verified against pinned SHA-256 digests in `ModelCatalog` before the `.part` file is promoted.
- HTTPS only (`usesCleartextTraffic="false"`); Hugging Face redirects followed.
- `wipeAllData()` intentionally keeps model files; users remove them individually in the Models screen, or by uninstalling the app.

### 2.4 Preferences and Logs
- User settings live in DataStore Preferences in app-private storage (not separately encrypted).
- No analytics, crash reporting, or remote logging SDKs are included; no financial data written to logcat by app code.
- No screenshots or clipboard handling of sensitive data beyond standard text fields.

## 3. Data in Transit

- No app backend; no financial data transmitted.
- Network access is used only by `ModelManager` to download models from `https://huggingface.co/litert-community/...` with a custom User-Agent.
- Manifest sets `android:usesCleartextTraffic="false"`.
- No certificate pinning (not meaningful for public model hosting); relies on Android TLS trust store.

## 4. Platform and OS Hardening

- `android:allowBackup="false"` and `android:fullBackupContent="false"`.
- `res/xml/data_extraction_rules.xml` excludes all domains (`root`, `file`, `database`, `sharedpref`, `external`) from both cloud backup and device-to-device transfer.
- Permissions: `INTERNET`, `POST_NOTIFICATIONS`, `ACCESS_NETWORK_STATE` only.
- Single exported component: `MainActivity` with launcher intent filter (`singleTop`). No exported services, receivers, or providers; WorkManager and internal components use default non-exported settings.
- `uses-native-library` for `libvndksupport.so` and `libOpenCL.so` declared optional for LiteRT-LM compatibility.
- Target SDK 36, min SDK 26.
- Release build: R8 minify + resource shrinking; ProGuard keeps LiteRT-LM, Gson, Room database/entities, and SQLCipher classes to prevent reflection/serialization breakage.

## 5. Application-Level Controls

- Input validation in `FinanceRepository` and `FinanceCore`: positive bounded amounts, date bounds (year 2000..today+10y), category-kind compatibility, trimmed description length limits, idempotency keys for transactions/contributions/bill payments.
- SQL access only through Room DAOs with bound parameters.
- `PoketaViewModel.saveTransaction` uses an in-flight flag to block double-tap duplicate inserts at the UI boundary; a DB-level `findDuplicate` query exists but is not wired into the repository.
- AI guardrails:
  - System prompt forbids inventing numbers, revealing reasoning, modifying data, and recommending specific investment products.
  - `AnswerValidator` rejects answers containing rupiah amounts not derivable from the snapshot (exact values plus pairwise sums/differences of up to 24 positive snapshot values) and falls back to deterministic local answers.
  - Memory proposals require approval by default; rejected or already-approved proposal content (canonical key: case/whitespace/trailing punctuation normalized) is never re-proposed; pending duplicates are reused.
  - `<think>` blocks are stripped before display.
- Assistant cannot mutate financial data; mutation requests are redirected to UI menus.
- Destructive actions (wipe all data, clear memories, delete model/category/goal/bill, dismiss all insights) require confirmation dialogs; wipe-all keeps model files and says so explicitly.
- Notification content uses `VISIBILITY_PRIVATE` with generic public version on the lockscreen.
- Model selection in auto mode refuses models whose `minRamGb` exceeds detected RAM (after the fix), preventing risky loads; explicit selection remains a user override.

## 6. Verification Status

Verified by JVM unit tests:
- Backup crypto round-trip, wrong passphrase rejection, tamper detection, header validation, version/size errors (`BackupCryptoTest`, 6 tests).
- Backup payload validation rules (`BackupValidatorTest`, 12 tests).
- AI output grounding and prompt-injection refusal in local assistant (`AssistantTest`, incl. fake-amount rejection).
- Prompt token budgeting (`PromptBudgetTest`, 7 tests), compact snapshot list limits (`AssistantTest`), and download free-space policy (`ModelDownloadPolicyTest`, 3 tests).
- Memory proposal canonical-key normalization (`MemoryTextNormalizerTest`, 6 tests) and insight reconciliation (`InsightReconcilerTest`, 7 tests).
- Core utility formatting/parsing edge cases (`CoreUtilTest`, 12 tests).
- Model catalog metadata (URLs, byte sizes, LFS SHA-256, apache-2.0 license) verified against Hugging Face API/HEAD on 2026-12-20; downloaded bytes were not hashed and runtime inference was not executed.

Not verified in this environment:
- On-device Keystore/SQLCipher open/read/write, key loss behavior after data clear, SQLCipher file inspection.
- Backup export/import through SAF and restore rollback on device.
- Release R8 build runtime behavior (release assembly succeeds and lint has 0 errors/5 version-only warnings, but the APK is not installed or smoke-tested).
- Notification lockscreen visibility behavior.
- Actual model downloads against live Hugging Face URLs and computed SHA-256 of downloaded bytes.
- No independent security audit or penetration test has been performed.

## 7. Known Gaps and Recommendations

1. No app lock (PIN/biometric) or auto-lock timeout; anyone with an unlocked device can view data.
2. No `FLAG_SECURE`; screenshots and recent-apps thumbnails can capture financial data.
3. Plain JSON backup export is easy to leak; consider gating behind warning/confirmation (currently user-initiated).
4. No database migration/versioning plan yet; schema changes must ship explicit migrations to avoid destructive fallback.
5. `findDuplicate` transaction query unused; duplicates rely on UI guard only.
6. No storage-space precheck beyond the 64 MB-margin check added this increment, no download resume, and no model signature verification beyond the pinned SHA-256.
7. `retentionDays` preference is not enforced; memories persist until deleted.
8. No tamper-evident audit log for backups/restores or export of memory data separately.
9. Dependency versions should be checked for known CVEs before release; no automated dependency scanning configured.
10. If a remote backend is ever added, this document must be revised (transport security, auth, server-side privacy).
