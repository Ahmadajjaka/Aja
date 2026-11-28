# MAMO Accounting — Encrypted Google Drive Cloud Backup & Accounting Upgrades

This plan integrates an end-to-end **Google Drive Encrypted Cloud Backup & Atomic Restore** system directly into the existing native Kotlin & Jetpack Compose application (`متجر خردوات المامو`), alongside enhanced **Personal Owner Withdrawals**, **POS Pre-Confirmation PDF/Print**, and **Weekly + Per-Item Profit Analytics** — while preserving Firebase Authentication, live multi-user Firestore sync, and all Room accounting data.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> **Confirmed Choices from Clarification & Environment Alignment**
> - **Architecture Alignment**: Built **natively in Kotlin, Jetpack Compose, WorkManager, and OkHttp** inside the existing Android project (no Capacitor/npm layer exists or is needed), keeping Firebase Auth, live Firestore sync, and existing data 100% intact.
> - **Encryption Recovery Method**: **Admin recovery passphrase only** (`PBKDF2-HMAC-SHA256` key derivation). On the active phone, the derived backup key is wrapped using the **Android Keystore (`AES/GCM/NoPadding`)** so scheduled background backups run silently without storing plaintext secrets; on a new Android phone, the Admin enters the same passphrase to decrypt and restore.
> - **Additional Accounting & POS Upgrades**: Includes **Owner Personal Withdrawals (`سحب شخصي`)**, **POS direct PDF/Print option inside checkout**, and **Per-Item Profit badges + Weekly Profit filter**.
> - **Default Backup Schedule**: **Daily overnight WorkManager schedule on Wi-Fi / unmetered network** (user-configurable hour & network preference), plus debounced backup triggering after significant accounting batches.

> [!NOTE]
> **Google Cloud Console Prerequisite for Live Drive Sync on Physical Devices**
> Because Google Drive backup accesses a secondary Google account via `drive.file` OAuth 2.0 (`Identity.getAuthorizationClient`) without embedding any Client Secret or Refresh Token in the APK, the Firebase/Google Cloud project must have the **Google Drive API** enabled, an **OAuth Consent Screen** configured with the `https://www.googleapis.com/auth/drive.file` scope, and an **Android OAuth 2.0 Client ID** matching the app's package ID and signing SHA-1/SHA-256 fingerprints. Within the build environment, live network upload to an interactive Google Drive consent screen cannot be run without a real device/user sign-in; end-to-end encryption, ZIP packaging, SHA-256 integrity verification, WorkManager scheduling/retry behavior, atomic restore, and Firestore Admin-only security rules will be thoroughly verified via automated local unit, Robolectric, and Firestore Emulator tests.

---

## 1. Overview & Core Concept

- **What It Does**: Adds an Admin-exclusive **Google Drive Backup** vault that connects to an **independent secondary Google account** (separate from the Firebase login account), exports all Store accounting tables into a compressed, integrity-checked, AES-256-GCM encrypted archive inside a `MAMO_BACKUPS` Drive folder, runs automatically via WorkManager, and restores atomically onto either the current phone or a brand-new device. Simultaneously enhances daily store operations with owner personal withdrawal tracking, instant POS invoice PDF/Print preview in checkout, and clear per-item and weekly profit metrics.
- **Target Audience**: Store Owner / sole Admin (**أحمد نوار المامو**) for disaster recovery, accounting withdrawals, and profit visibility; Store Workers for fast POS billing without seeing sensitive Admin backup controls, backup account identity, costs, or profits.
- **Key Value**: Zero single-point-of-failure protection — even if Firebase accounts change or a phone is lost/replaced, 30 rolling encrypted snapshots remain recoverable under the Admin's private passphrase on a dedicated Drive account.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Secondary Google Account Connection (Admin Only)**
   - Admin opens `المزيد والإدارة` -> `النسخ الاحتياطي السحابي (Google Drive Backup)` (hidden completely from worker accounts).
   - Sees connection card showing current status (`متصل` / `غير متصل`), connected backup email, and primary Firebase login email clearly separated with a badge confirming no account mixing.
   - Taps **Connect Backup Google Account** (`ربط حساب النسخ الاحتياطي`) or **Change Account** (`تغيير الحساب`): system Google Account picker selects the secondary backup email -> Android AuthorizationClient prompts consent solely for `drive.file` -> verifies/auto-creates the `MAMO_BACKUPS` folder on Drive -> prompts Admin to set their **Recovery Passphrase** (`عبارة استرداد التشفير`) with strength check.
2. **Manual, Debounced & Scheduled Automatic Backup**
   - Taps **Backup Now** (`نسخ احتياطي الآن`) or enables **Daily Auto Backup** (`النسخ التلقائي اليومي`) with hour picker (default `02:00 AM`) and Wi-Fi toggle.
   - Important accounting mutations (invoices, debt payments, purchases, expenses/withdrawals) schedule a **debounced one-time WorkManager sync** (e.g., 15-minute backoff batching) to avoid redundant uploads after tiny edits.
   - Live status banner displays `جاري الضغط والتشفير...` -> `جاري الرفع والتحقق...` -> `تمت بنجاح` along with last backup date, file size, Drive snapshot count (max 30 retained; old files deleted only *after* verified new upload), and a detailed **Backup & Restore Log**. Failures trigger a local notification and automatic WorkManager retry.
3. **Safe Atomic Restore (Same or New Phone)**
   - Admin opens **Restore Backup** (`استعادة نسخة احتياطية`) -> loads encrypted archives from `MAMO_BACKUPS` showing date, size, record summary, and archive format version.
   - Selects a snapshot -> enters **Admin Recovery Passphrase** -> app downloads to staging, validates SHA-256 checksum, decrypts AES-256-GCM, unzips, validates JSON schema compatibility, and presents a **Pre-Restore Preview Sheet** (showing exact counts of products, invoices, customers, suppliers, debts, expenses, and withdrawals inside the archive).
   - Admin confirms overwrite explicitly (`تأكيد الاستعادة الذرية`) -> app automatically creates a **local pre-restore safety snapshot**, executes an atomic Room database transaction replacing accounting records cleanly (never leaving half-restored state if malformed), and logs the restore operation.
4. **POS Pre-Confirm Print/PDF, Withdrawals & Weekly Profit**
   - **POS Checkout**: Worker/Admin adds items from inventory (price auto-populated from catalog, instant stock deduction on save), chooses walk-in (`زبون نقدي`) or named customer, and directly inside the Checkout dialog has one-tap actions for **Save & Print** (`حفظ وطباعة`), **Save & Share/Export PDF** (`حفظ ومشاركة PDF`), and **Save Only** (`حفظ فقط`).
   - **Personal Withdrawals (`سحب شخصي`)**: Expenses & Cash Close screen includes a dedicated type toggle (`مصروف متجر` vs `سحب شخصي للمالك`) and category presets (`سحب شخصي يومي`, `عائلة/شخصي`, `إيجار`, `كهرباء`, `رواتب`, `نقل`), tracking daily & monthly total owner withdrawals separately in summaries and cash drawer reconciliation.
   - **Weekly & Item Profit**: Reports & Analytics screen adds a prominent **أسبوعي (7 أيام)** filter alongside **يومي** and **شهري**, and shows per-item profit badges (`صافي الربح: +$X`) on every inventory/report item row (respecting `canViewProfit` permissions).

### Visual Identity & Theme Integration

- **Design Language**: Strict continuation of the existing **Daylight Slate (`DAYLIGHT_SLATE`)** default Material 3 theme via `AlMamoTheme` and `AlMamoColors.current` tokens (`headerContainer`, `heroCardStart`/`heroCardEnd`, `profit`, `loss`, `warning`, `cardBorder`) — clean RTL Arabic layout with generous `16.dp` spacing, `18.dp` rounded elevated cards, `48.dp+` minimum touch targets, and clear semantic status badges.
- **Backup Vault Visual Hierarchy**:
  - Top status hero card mirrors the main Dashboard aesthetic with a live connection badge, Drive folder pill (`MAMO_BACKUPS`), and 3-column metrics strip (`آخر نسخة` / `حجم النسخة` / `عدد النسخ`).
  - Clear visual separation between **Account Status**, **Primary Actions (Backup Now / Restore Backup)**, **Schedule & Security Settings**, and **Operations History**.
  - Destructive/overwrite actions (Restore overwrite, Change backup account, Reset passphrase) require clear warning banners (`WarningAmberContainer` / `LossCrimsonContainer`) and explicit confirmation dialogs.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Secondary Google Account OAuth via `AccountManager` + `Identity.getAuthorizationClient` (`drive.file`)**
  - *Chosen Approach*: Let the Admin pick a dedicated Google Account via the system chooser and request scoped OAuth access tokens dynamically through Google Identity `AuthorizationClient` bound to that specific `Account`, caching short-lived encrypted access metadata inside Android Keystore.
  - *Why*: Completely decouples the backup Google account from Firebase Auth (`CredentialManager` / primary login), adheres to least-privilege (`drive.file` only accesses files created by this app inside `MAMO_BACKUPS`), and avoids embedding any OAuth client secrets or long-lived refresh tokens inside the APK or source repository.
  - *Alternatives Considered*: Switching Firebase Auth accounts (rejected because it breaks Admin session & Firestore rules) or embedding a desktop OAuth client secret / storing raw tokens in DataStore/SharedPreferences (rejected due to security & Play policy violations).

- **Decision 2: Hybrid Keystore + PBKDF2-Wrapped AES-256-GCM Envelope Encryption**
  - *Chosen Approach*: Admin defines a private recovery passphrase. A per-backup 16-byte random salt + PBKDF2-HMAC-SHA256 (`120,000` iterations) derives a 256-bit key-encryption key (KEK) which wraps a random 256-bit Data Encryption Key (DEK); each backup uses AES-256-GCM with a unique 12-byte random IV and records envelope metadata (`version`, `salt`, `iv`, `wrappedDek`, `plaintextSha256`, `cipherSha256`). On the current device, the Admin's passphrase-derived verifier/key material is sealed with an `AndroidKeyStore` AES-GCM master key so WorkManager can execute scheduled unattended backups without keeping any unencrypted key on disk. On a new phone, entering only the passphrase unwraps the DEK from the archive header.
  - *Why*: Enables both **unattended scheduled daily backups** on the current phone AND **zero-cloud-key-escrow recovery on a brand new phone** using only the Admin's recovery passphrase, while preventing APK decompilation from exposing any static key.
  - *Alternatives Considered*: Pure Keystore-only key (cannot restore on a new phone after device loss) or storing passphrase in plaintext/Firestore (insecure).

- **Decision 3: Canonical Accounting Snapshot Schema + Atomic Room Transaction Restore**
  - *Chosen Approach*: Package a versioned ZIP archive containing `manifest.json` (format version, store identity, record counts, timestamp, SHA-256 checksum) and `accounting_data.json` covering all 15 non-secret accounting tables (`settings` sanitized of secrets, `members` non-secret roles, `categories`, `products`, `exchange_rates`, `customers`, `suppliers`, `invoices`, `invoice_items`, `stock_movements`, `payments`, `debts`, `expenses_and_withdrawals`, `daily_summaries`, `monthly_summaries`, `audit_logs`), plus restore staging validation before running `database.withTransaction { ... }` after taking a pre-restore local fallback snapshot.
  - *Why*: Ensures 100% deterministic parity across app versions and prevents partial/corrupt database state if a file is truncated, tampered with, or has a wrong passphrase.

- **Decision 4: Server-Side Admin Isolation in Firestore Security Rules**
  - *Chosen Approach*: Store only non-secret backup metadata (`backupAccountEmail`, `backupFolderId`, `autoBackupEnabled`, `backupScheduleHour`, `lastBackupTimestamp`) inside an Admin-only Firestore configuration subdocument (`stores/{storeId}/admin_config/backup`) and log entries in `stores/{storeId}/backup_logs/{logId}` strictly gated by `isAdmin(storeId)` in `firestore.rules`.
  - *Why*: Ensures workers cannot read, query, or alter backup account details or logs at either the UI or Firestore database layer.

---

## 4. Technical Architecture & Data Strategy

### Architecture & Component Diagram

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                     Admin UI Layer (Jetpack Compose)                    │
│  ┌───────────────────────────────┐  ┌────────────────────────────────┐  │
│  │ GoogleDriveBackupScreen       │  │ PosScreen / Expenses / Reports │  │
│  │ • Account Picker & Consent    │  │ • Checkout PDF/Print Actions   │  │
│  │ • Passphrase Setup & Restore  │  │ • Owner Personal Withdrawals   │  │
│  │ • Schedule, Retention & Logs  │  │ • Weekly & Per-Item Profit     │  │
│  └──────────────┬────────────────┘  └───────────────┬────────────────┘  │
└─────────────────┼───────────────────────────────────┼───────────────────┘
                  │ StateFlow / Events                │
┌─────────────────▼───────────────────────────────────▼───────────────────┐
│                     ViewModel & Scheduling Layer                        │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │ MainViewModel + WorkManager Scheduler                             │  │
│  │ • Periodic Daily Work (02:00 AM configurable, Unique KEEP/UPDATE) │  │
│  │ • Debounced Post-Transaction Work (15m window, Backoff Retry)     │  │
│  └──────────────┬───────────────────────────────────┬────────────────┘  │
└─────────────────┼───────────────────────────────────┼───────────────────┘
                  │                                   │
┌─────────────────▼─────────────────┐ ┌───────────────▼───────────────────┐
│   Security & Crypto Boundary      │ │   Accounting & Cloud Sync Layer   │
│  ┌─────────────────────────────┐  │ │  ┌─────────────────────────────┐  │
│  │ KeystoreVault & CryptoEngine│  │ │  │ StoreRepository & Room DB   │  │
│  │ • AndroidKeyStore MasterKey │  │ │  │ • All 17 Accounting Tables  │  │
│  │ • PBKDF2 + AES-256-GCM + IV │  │ │  │ • Withdrawal & Profit Data  │  │
│  │ • ZIP + SHA-256 Integrity   │  │ │  │ • Atomic Restore Tx + Safety│  │
│  └──────────────┬──────────────┘  │ │  └──────────────┬──────────────┘  │
│                 │                 │ │                 │                 │
│  ┌──────────────▼──────────────┐  │ │  ┌──────────────▼──────────────┐  │
│  │ DriveOAuth & Drive v3 Client│  │ │  │ Firestore (Admin-Only Rules)│  │
│  │ • Independent Account       │  │ │  │ • admin_config/backup       │  │
│  │ • drive.file Scope Only     │  │ │  │ • backup_logs               │  │
│  │ • MAMO_BACKUPS + Prune (30) │  │ │  │ • Existing Multi-User Sync  │  │
│  └─────────────────────────────┘  │ │  └─────────────────────────────┘  │
└───────────────────────────────────┘ └───────────────────────────────────┘
```

### Data Model & State

- **Room Schema Extensions (Non-Destructive Migration v1 -> v2)**:
  - `ExpenseEntity`: add `entryType` (`EXPENSE` | `OWNER_WITHDRAWAL`, default `"EXPENSE"`) so store operating expenses and personal owner withdrawals (`سحب شخصي`) are cleanly separated in reporting and cash drawer totals while preserving existing records.
  - `DailySummaryEntity` & `MonthlySummaryEntity`: add `withdrawalsUsd` (`Double`, default `0.0`) so net store profit excludes personal draws while daily/monthly cash box reconciliation accurately subtracts both expenses and owner withdrawals.
  - `BackupOperationLogEntity`: tracks timestamp, operation type (`BACKUP` | `RESTORE`), trigger (`MANUAL` | `SCHEDULED` | `AUTO_CHANGE`), status (`SUCCESS` | `FAILED`), Drive file ID/name, size bytes, SHA-256 digest, and human-readable error message.
  - `StoreSettingsEntity`: add `primaryUnitDefaults` / clean non-secret metadata fields; secrets/passphrases/OAuth tokens remain strictly outside Room accounting exports.
- **Android Keystore Vault (`AndroidKeyStore`)**:
  - Wraps the local backup passphrase secret (for unattended scheduled backups) and cached OAuth token state using hardware-backed/Keystore `AES/GCM/NoPadding` keys inside a private encrypted preferences file — zero plaintext keys or tokens in `DataStore`, `LocalStorage`, or APK assets.
- **Firestore Admin Security Isolation**:
  - `stores/{storeId}/admin_config/backup` and `stores/{storeId}/backup_logs/{logId}` enforce `allow read, write: if isAdmin(storeId)` so no worker can inspect the backup email, trigger tampering, or read logs.

### Interactive Component & State Mapping

- **Drive Connection & Passphrase Setup**:
  - State: `BackupUiState` (`connectedEmail`, `folderId`, `hasRecoveryPassphrase`, `autoBackupEnabled`, `scheduleHour`, `wifiOnly`, `retentionCount`, `status` (`IDLE` / `PACKAGING` / `UPLOADING` / `VERIFYING` / `RESTORING` / `ERROR`), `lastBackupAt`, `lastBackupSizeBytes`, `availableBackupsCount`, `remoteBackups`, `logs`).
  - Actions: Account picker launcher -> `AuthorizationClient` `PendingIntent` launcher -> token capture & folder verification (`MAMO_BACKUPS`) -> passphrase creation dialog -> Keystore seal + Firestore `admin_config/backup` update.
- **Backup Execution Pipeline (`GoogleDriveBackupManager` + `DriveBackupWorker`)**:
  - Checks Admin role server-side/session -> queries Room in a consistent snapshot -> builds sanitized `FullAccountingArchive` JSON (excluding auth tokens, PIN hashes, Firebase/API secrets) -> computes plaintext SHA-256 -> zips to temporary staging file -> derives/unwraps AES-256-GCM key with fresh 12-byte IV -> encrypts with `.almamo.enc` header + cipher SHA-256 -> verifies integrity before upload -> uploads to `MAMO_BACKUPS` -> verifies remote file metadata -> updates `BackupOperationLogEntity`, `lastBackupAt`, and Firestore log -> prunes oldest backups past retention count (default `30`) **only after verified success**.
- **Restore Preview & Atomic Execution**:
  - Lists files from `MAMO_BACKUPS` -> Admin chooses snapshot & enters recovery passphrase -> downloads to staging -> verifies cipher SHA-256 -> decrypts & verifies plaintext SHA-256 -> unzips & parses archive into `RestorePreviewSummary` (version, date, counts of products, invoices, customers, suppliers, debts, expenses, withdrawals) -> displays confirmation dialog -> creates automatic local pre-restore safety backup -> executes `AlMamoDatabase.withTransaction` atomic replacement -> logs restore event & refreshes UI state.
- **POS Checkout, Withdrawals & Profit Reporting**:
  - `PosScreen`: Checkout dialog exposes direct `حفظ ومشاركة PDF` alongside `حفظ وطباعة` and `حفظ فقط`, keeping walk-in (`زبون نقدي`) or named customer selection, auto-populated inventory retail/wholesale prices, and automatic stock & movement updates.
  - `ExpensesAndCashCloseScreen`: Segmented toggle inside "تسجيل حركة مالية" between `مصروف متجر` and `سحب شخصي للمالك`, displaying separate monthly/daily cards for Store Expenses vs Owner Personal Withdrawals (`المسحوبات الشخصية`) and reflecting both in Cash Close expected cash calculation.
  - `ReportsAndExchangeScreen` & `InventoryScreen`: Adds an explicit `أسبوعي (7 أيام)` preset chip, computes weekly net profit, and shows clear per-item profit (`الربح/قطعة` and total item profit) on both product rows and performance reports (hidden automatically if worker lacks `canViewProfit`).
