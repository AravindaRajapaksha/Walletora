# Walletora — System Architecture

## 1. Architectural Pattern
Walletora follows Clean Layered MVVM + Repository architecture with unidirectional data flow:

```
UI Layer (Jetpack Compose + Material 3 + Navigation Compose)
   ↓ user intents              ↑ StateFlow<UiState>
ViewModel Layer (Screen ViewModels via WalletoraAppContainer factory)
   ↓ domain commands           ↑ Flow<DomainModel>
Domain Layer (LedgerEngine, ReportingEngine, SafeToSpendCalculator,
              RecurrenceCalculator, MoneyParser, ExportGenerators,
              BackupManager, ReminderScheduler)
   ↓ atomic transactions       ↑ reactive DAO Flows
Data Layer (Room 2.8 + SQLCipher 4.22 + DataStore + EncryptedAttachmentStore)
```

## 2. Package Organization (`com.example.myapplication.walletora`)
- `WalletoraApplication` & `di/WalletoraAppContainer`: Manual constructor-injected dependency graph owning two physically isolated `WorkspaceEnvironment` instances:
  - `personalWorkspace` (`walletora_ledger.db`, `filesDir/attachments/`) — authoritative user ledger, backups, and reminders.
  - `practiceWorkspace` (`walletora_practice_ledger.db`, `filesDir/attachments_practice/`) — completely isolated Practice Mode sandbox.
  - `WalletoraViewModel` switches reactive flows via `flatMapLatest` keyed on persisted `WorkspaceMode` (`AppPreferencesStore.activeWorkspaceMode`) and synchronously captures the target `WorkspaceEnvironment` before dispatching every write (`runWorkspaceWrite`), making cross-workspace async contamination impossible.
- `domain/model/`: Pure Kotlin value models (`Money`, `WorkspaceMode`, enums, Sri Lankan bank presets, domain snapshots, report models, safe-to-spend breakdown).
- `domain/ledger/`: Centralized `FinancialLedgerEngine` enforcing balanced double-entry journal postings (`SUM(amountMinor) == 0`), idempotency keys (including zero-balance account creation), atomic single and batch (`recordExpenseBatch` / `voidExpenseBatch`) commits, opening balance date normalization & chronological impact previews (`previewOpeningBalanceImpact` / `updateAccountOpeningBalance`), ledger-safe account type validation (`isAccountTypeChangeCompatible` / `updateAccountDetails`), dependency-checked atomic account deletion (`inspectAccountDeletionImpact` / `deleteAccountSafely`), upgraded balance adjustment (`reconcileAccountBalance`), chronological backdated balance validation, linked liabilities/receivables/bills (including Bank Transfer `DEBT_REPAYMENT`), edit/void reversal workflows, and audit trail logging.
- `domain/calculator/`: Pure, JVM-testable domain calculators:
  - `RecurrenceDateCalculator` (month-end clamping, Feb 28/29 leap years, custom intervals)
  - `InstallmentScheduleCalculator` (exact minor-unit remainder distribution, unequal edits)
  - `SafeToSpendCalculator` (deduplicated upcoming obligations + virtual savings reservations)
  - `ReportingCalculator` (opening/closing balances including start-of-day opening entries, earned income, recognized expenses, external inflows/outflows, breakdowns, insights)
- `data/local/`:
  - `WalletoraDatabase` (Room v2, 22 entities, exported JSON schemas `1.json` & `2.json`, explicit non-destructive `MIGRATION_1_2`, NO destructive migration fallback)
  - `entity/`: All 22 Room entities with foreign keys, composite indexes, and timestamps
  - `dao/`: Reactive Flow DAOs + atomic transaction helpers
  - `preferences/AppPreferencesStore`: DataStore Preferences for theme, onboarding state, lock config, display prefs, last backup metadata
- `data/repository/`: Cohesive repositories (`LedgerRepository`, `AccountsRepository`, `ObligationsRepository`, `PlanningRepository`, `SettingsRepository`).
- `security/`:
  - `KeystoreCryptoManager`: Android Keystore AES-256-GCM master key wrapping the random 256-bit SQLCipher database passphrase and encrypting local receipt attachments.
  - `AppLockManager` & `AndroidFingerprintCapabilityProvider`: Conditional fingerprint-only authentication state machine.
    - **Capability Detection**: Combines `PackageManager.FEATURE_FINGERPRINT` (rejects face-only/no-fingerprint devices cleanly) with `BiometricManager.canAuthenticate(BIOMETRIC_STRONG)` ONLY — strictly excluding `DEVICE_CREDENTIAL` (no pattern/PIN/password) and `BIOMETRIC_WEAK` (excludes Class 2 2D camera face unlock). Distinguishes `HARDWARE_UNAVAILABLE`, `HARDWARE_TEMPORARILY_UNAVAILABLE`, `NOT_ENROLLED`, and `AVAILABLE`.
    - **Conditional Activation & Edge Cases**: Unsupported devices open normally with zero lock prompts and hidden fingerprint settings. Supported devices with no enrolled fingerprint open normally until protection is activated. Once fingerprint protection activates (`fingerprintProtectionActivated = true`), Walletora launches locked, locks immediately on `ACTION_SCREEN_OFF` (device screen lock), locks after configurable background timeout (`Immediately` default, `After 30 seconds`, `After 1 minute`, `After 5 minutes`), and NEVER allows failure, cancellation, temporary sensor error, lockout, or removed fingerprint enrollment to bypass protection (removed enrollment displays a non-destructive security recovery screen guiding fingerprint re-enrollment without deleting financial records or adding custom PIN/pattern bypasses).
    - **Non-Destructive Lock Overlay & Picker Loop Prevention**: On cold start while locked, financial UI is never composed before verified authentication. After initial unlock, active forms (`NavHost` and `WalletoraFullScreenFormDialog` windows via `LocalWalletoraIsAppLocked`) stay mounted invisibly behind the opaque `FingerprintLockScreen` overlay so unsaved form drafts and navigation destination restore intact after unlock. Launching external Android system pickers/share/export flows calls `prepareForExternalSystemFlow()` (cleared immediately on `ACTION_SCREEN_OFF`) to prevent immediate-lock loops.
    - **Android Platform Modality Limitation**: Android's `BiometricPrompt` API does not expose a guaranteed fingerprint-only filter on rare devices possessing BOTH fingerprint hardware (`FEATURE_FINGERPRINT`) AND a Class 3 (`BIOMETRIC_STRONG`) 3D face sensor (e.g., certain Pixel Pro models). On devices like Samsung Galaxy S21 FE where fingerprint is Class 3 (`strength=15`) and 2D face is Class 2 (`strength=255`), `BIOMETRIC_STRONG` cleanly enforces fingerprint-only authentication. Walletora relies exclusively on official Android `BiometricPrompt` callbacks and never stores raw biometric data.
    - **Sensitive Action Fresh Biometric Gate**: `AppLockManager.authenticateSensitiveAction(...)` enforces fresh `BIOMETRIC_STRONG` verification before permanent account deletion, balance adjustments, financial data reset, and factory reset whenever protection is active (blocking cancel/failure/lockout/temporary errors/removed enrollment without bypass, and approving via conditional typed confirmation on unsupported devices). `reevaluateAfterFactoryReset()` cleanly re-evaluates capability after a Factory Reset.
    - **Recent Apps Privacy**: `MainActivity` enables `setRecentsScreenshotEnabled(false)` (Android 13+) whenever fingerprint protection or Screenshot Protection is active, and applies `FLAG_SECURE` when Screenshot Protection is toggled on.
  - `EncryptedAttachmentStore`: MIME/size validation and AES-256-GCM storage isolated per workspace (`filesDir/attachments/` for Personal, `filesDir/attachments_practice/` for Practice).
- `backup/`:
  - `BackupStorageProvider` interface (transport-agnostic abstraction for future Google Account cloud backup).
  - `LocalSafBackupProvider`: Working local SAF implementation.
  - `PortableBackupCodec`: Versioned `.walletora` format (`WLTRBK01` header + PBKDF2-HMAC-SHA256 210k iterations + AES-256-GCM with AAD + ZIP containing `manifest.json` [tagged with `isPracticeWorkspace`], `database_snapshot.json`, and `attachments/`).
  - `BackupRestoreManager`: Strictly exports Personal Workspace backups by default, blocks restoring Practice backups into Personal Workspace, and provides `resetFinancialDataOnly()` (preserving preferences/theme/security/custom categories/repaired templates), `clearPracticeWorkspaceData()`, and `factoryResetAllData()`.
- `export/`:
  - `CsvReportExporter`, `XlsxReportExporter` (standards-compliant OOXML ZIP), and `PdfReportExporter` (PDF 1.4 with Electric Indigo branding, summary, multipage tables, page numbers, and clear `[PRACTICE MODE]` labeling when exported from Practice Workspace).
- `reminders/`:
  - `WalletoraReminderWorker` (WorkManager periodic local notification evaluator strictly scoped to `container.personalWorkspace` so Practice Mode never triggers real payment reminders).
  - `WalletoraReminderBootReceiver` (re-enqueues WorkManager schedules on boot/time/timezone changes).
- `ui/`:
  - `theme/`: Electric Indigo brand tokens (`DesignTokens.kt`, `WalletoraTheme.kt`), light/dark schemes, tabular numeral styles.
  - `components/`: Reusable fintech cards, keyboard-aware & post-save clean-state `WalletoraFormScreenScaffold`/`WalletoraFullScreenFormDialog`, `rememberOneShotClose`, amount inputs, timezone-safe `DateAndTimePickerRow`/`LocalDatePickerButton`, charts (Donut, Bar, Line, Balance Trend), empty states, confirmation dialogs.
  - `navigation/`: 5-tab bottom navigation (`Home`, `Accounts`, `Add` sheet trigger, `Reports`, `More`) + `PaymentsAndTransfersScreen`, `CardPaymentScreen`, `KokoPaymentQuickScreen`, and secondary routes with IO-to-Main post-commit navigation callbacks.
  - `screens/`: Modular screens including Single/Multiple Expense entry (`MultipleExpensesSection.kt`), `PaymentsAndTransfersScreens.kt`, accounts with Opening Balance Date, obligations, reports, and settings.

## 3. Future Google Account Backup & Sync Roadmap (Offline-Only Now)
The current version requests **zero network permissions** and includes **no Firebase, OAuth, or Google Sign-In code**. To enable optional encrypted Google Account backup later without rewriting financial logic:
1. **Transport Abstraction**: Implement `GoogleDriveAppDataBackupProvider : BackupStorageProvider` storing the exact same client-side encrypted `.walletora` archive (or delta bundles) inside Google Drive's hidden `appDataFolder`.
2. **Authentication Separation**: Isolate Google Sign-In / Credential Manager in a dedicated `:cloud-sync` module so `domain/` and `data/local/` remain strictly offline-capable.
3. **End-to-End Encryption**: Encrypt backups before upload using either a user backup passphrase (zero-knowledge) or a passphrase-wrapped key so neither Google nor any remote server can read raw financial data.
4. **Multi-Device Synchronization & Conflict Resolution**:
   - Every entity already uses stable UUID v4 primary keys, `createdAtMillis`, `updatedAtMillis`, and soft-archive/void semantics (append-only ledger reversals instead of hard deletes).
   - Sync can therefore adopt append-only ledger log replication + Last-Write-Wins (LWW) with vector/lamport timestamps on mutable metadata (`AccountEntity`, `CategoryEntity`, `BudgetEntity`).
   - Deletions propagate via explicit `isArchived` / `VOIDED` tombstones rather than row disappearance.
5. **Account Switching & Restoration**: Switching Google accounts will prompt to seal/export local data first, verify schema compatibility, create a local recovery snapshot, and restore atomically through the existing `BackupRestoreManager`.
