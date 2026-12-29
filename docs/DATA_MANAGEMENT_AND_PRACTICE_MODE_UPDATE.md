# Walletora — Secure Account Management, Balance Correction, Data Reset & Practice Mode Update

**Date:** 2026-12-29  
**Application ID:** `com.example.myapplication` (preserved in-place; zero uninstall or production DB reset)  
**Brand Identity:** Electric Indigo (`#3730A3` primary, `#A5B4FC` accent, `#F4F5FC` light background, `#131427` dark background)

---

## 1. Account Management Menu & Metadata Editing
- **Account Management Menu (`AccountDetailScreen`):** Added an overflow management menu (`MoreVert`) plus organized quick actions on every applicable account details screen providing:
  - `Edit Account`
  - `Edit Opening Balance`
  - `Adjust Current Balance`
  - `Transaction History` (smooth scroll to account history)
  - `Archive Account` / `Restore Account`
  - `Delete Account` (styled in semantic red)
- **Compatible Account Type Editing (`EditAccountScreen` + `FinancialLedgerEngine.updateAccountDetails`):**
  - Users can edit account nickname, bank/institution name, financially compatible account type, card/account color, masked ending, linked card metadata (`EditCardFullScreenDialog`), credit card limits/minimum payment, and notes without altering financial balances or transaction history.
  - Liquid bank/digital asset types (`SAVINGS`, `CURRENT`, `DIGITAL_WALLET`, `OTHER_ASSET`) share identical debit/credit semantics and can switch cleanly even with transaction history; transitions that would invalidate ledger polarity (`Asset <-> Credit Card`, `Cash Wallet <-> Bank` with history, or changing the Default Cash Wallet type) are disabled in UI and rejected by the ledger engine.

---

## 2. Secure Account Deletion & Dependency Handling
- **Dependency Inspection (`FinancialLedgerEngine.inspectAccountDeletionImpact`):** Inspects every attached dependency inside a consistent Room transaction before displaying `DeleteAccountConfirmationDialog`:
  - Account name, bank, current recorded balance
  - Associated transaction count (distinguishing opening-only vs non-opening transactions)
  - Linked debit/credit cards, linked cross-account transfers, linked KOKO / installment plans & payments, linked loans & repayments, linked recurring bills & paid occurrences, linked savings goals & allocations, and encrypted receipt attachments.
- **Strict Ledger Safety Rules (`FinancialLedgerEngine.deleteAccountSafely`):**
  - **Blocked Permanently (Archive Offered Instead):**
    - System accounts and the Default Cash Wallet.
    - Accounts with ANY linked cross-account transfer (touching another non-system user account) — prevents orphaned entries or corrupting other accounts' balances.
    - Accounts referenced by KOKO/installment plans or payments, personal loans or repayments, recurring bill schedules or paid occurrences, linked savings goals, or credit cards carrying unpaid debt with transaction history.
  - **Permitted Safely (Atomic Transaction):**
    - Unused accounts or opening-balance-only accounts.
    - Accounts with standalone own-account transactions ONLY (zero cross-account transfers or obligations) when explicitly confirmed with cascade preview: atomically deletes **both sides** of every affected balanced journal entry (`ledger_postings` + `transaction_headers`), linked `cards`, attachment rows (followed by encrypted file cleanup via `EncryptedAttachmentStore.deleteFiles`), clears template account references, and logs an `ACCOUNT_DELETED` audit event.
  - **Archive Account vs Delete Account:** Both `DeleteAccountConfirmationDialog` and the Archive prompt clearly explain the difference; archiving non-zero accounts guides the user to transfer or adjust the balance to zero before removing it from active totals.
- **Destructive Confirmation Workflow (`DeleteAccountConfirmationDialog`):**
  - Title `Delete account?`, dependency summary, exact uppercase `DELETE` text entry required to enable `Delete Account Permanently`, followed by fresh fingerprint verification when active, and clean auto-close back to Accounts.

---

## 3. Opening Balance Correction & Balance Adjustment
- **Dedicated Edit Opening Balance (`EditOpeningBalanceDialog` + `FinancialLedgerEngine.previewOpeningBalanceImpact` / `updateAccountOpeningBalance`):**
  - Corrects original opening balance, opening balance date, and optional correction reason through the centralized double-entry ledger (reversing prior opening entry and posting updated equity opening entry — never counted as earned income or ordinary expense).
  - Previews exact current opening balance, current balance, balance delta, projected new balance, count of subsequent transactions affected, and chronological warnings (transactions predating the new opening date or negative historical balances).
  - Requires explicit confirmation and logs `OPENING_BALANCE_UPDATED` in `audit_events`.
- **Upgraded Adjust Current Balance (`AdjustCurrentBalanceDialog` + `FinancialLedgerEngine.reconcileAccountBalance`):**
  - Displays read-only Walletora recorded balance, real-world balance entry, live exact integer minor-unit difference & projected new balance preview, effective date picker, suggested reason chips (`Balance correction`, `Incorrect opening balance`, `Missing transactions`, `Testing data correction`, `Other`), optional note, and direct shortcuts (`Add Expense` / `Add Income`) if the user already knows the missing transaction.
  - Records an explicit `BALANCE_ADJUSTMENT` (`OPENING_OR_RECONCILIATION`) journal entry — zero fabricated income or ordinary expense — with idempotency key deduplication, explicit confirmation, fresh fingerprint auth when protection is active, and automatic clean return to `AccountDetailScreen`.

---

## 4. Fresh Fingerprint Confirmation Behavior
- Implemented `AppLockManager.authenticateSensitiveAction(...)` backed by official Android `BiometricPrompt` configured strictly with `BIOMETRIC_STRONG` (no Device Credential PIN/pattern/password fallback, no `BIOMETRIC_WEAK` face fallback).
- Applied to permanent account deletion, balance adjustments, Reset Financial Data, and Factory Reset:
  - When fingerprint protection is active and ready (`AVAILABLE`): requires fresh verified fingerprint; cancellation, failure, or lockout aborts the operation with zero database changes. Repeated rapid taps are debounced via `sensitivePromptInFlight`.
  - When fingerprint protection is active and sensor is temporarily unavailable or enrollment was removed: **never bypasses** active protection; blocks the action with an actionable explanation.
  - On unsupported devices (no fingerprint hardware) or unenrolled non-activated devices: follows Walletora's conditional policy and relies on explicit typed confirmation without inventing custom PIN/pattern/password/face fallbacks.
- **Platform Modality Limitation (Honest Note):** On rare devices with BOTH fingerprint hardware and a Class 3 (`BIOMETRIC_STRONG`) 3D face sensor, Android's `BiometricPrompt` API does not universally expose a fingerprint-only filter. On standard devices like Samsung SM-G990B2 (fingerprint `strength=15`, 2D face `strength=255`), `BIOMETRIC_STRONG` strictly enforces fingerprint-only prompts.

---

## 5. Data Management Settings, Financial Reset & Factory Reset
- Organized a unified **Data Management** section in `SettingsScreen` (`MoreAndSettingsScreens.kt`) containing:
  1. `Create Encrypted Backup` (strictly Personal Workspace only)
  2. `Restore Backup` (strictly rejects Practice Mode backups from restoring into Personal Workspace)
  3. `Export Financial Data` (PDF / CSV / Excel `.xlsx`)
  4. `Practice Mode` (`PracticeModeManagementDialog`: Enable/Exit, Load Sample Data, Clear Practice Data)
  5. `Reset Financial Data` (`ResetFinancialDataDialog`)
  6. `Factory Reset` (`FactoryResetDialog`)
- **Reset Financial Data (`BackupRestoreManager.resetFinancialDataOnly`):**
  - Displays exact counts of accounts, posted transactions, cards, loans, KOKO plans, recurring bills, budgets, savings goals, recipients, and receipt attachments.
  - Offers optional pre-reset encrypted backup (if backup is requested and fails, blocks reset until resolved).
  - Requires exact uppercase `RESET` confirmation + confirmation dialog + fresh fingerprint auth when active.
  - Atomically wipes all Personal financial tables, deletes private Personal receipt files, cancels local financial reminders, reinitializes the default Cash Wallet at `0.00`, and **preserves** theme, user profile, currency/display preferences, fingerprint security policy, custom categories, and independent expense templates (clearing stale deleted-account references). External backup files are untouched. Navigates cleanly to Home Dashboard.
- **Factory Reset (`BackupRestoreManager.factoryResetAllData` + `AppLockManager.reevaluateAfterFactoryReset`):**
  - Offers explicit backup opportunity, requires exact uppercase `RESET WALLETORA` + final confirmation dialog + fresh fingerprint auth when active.
  - Clears Personal DB, Practice DB, both private attachment directories, local preview/export caches, custom categories/presets, user profile, preferences, and onboarding state; re-seeds fresh defaults and re-evaluates fingerprint capability while keeping the app installation, SQLCipher Keystore database key usability, and external backups intact. Navigates cleanly to Onboarding.

---

## 6. Practice Mode — Physically Isolated Test Environment
- **Physical Storage Separation (`WalletoraAppContainer.WorkspaceEnvironment`):**
  - **Personal Workspace:** SQLCipher Room database `walletora_ledger.db` + encrypted attachment directory `filesDir/attachments/`.
  - **Practice Workspace:** Physically separate SQLCipher Room database `walletora_practice_ledger.db` + isolated encrypted attachment directory `filesDir/attachments_practice/`.
  - Workspace selection (`WorkspaceMode.PERSONAL` / `WorkspaceMode.PRACTICE`) is persisted in DataStore (`active_workspace_mode`) so app restarts stay consistent.
- **Async Write Isolation & Reactive Switching (`WalletoraViewModel`):**
  - Reactive UI flows switch cleanly via `activeWorkspaceModeFlow.flatMapLatest`.
  - Every mutation (`runWorkspaceWrite`) synchronously captures the active `WorkspaceEnvironment` on the Main thread before dispatching to `Dispatchers.IO`, making it impossible for an in-flight Practice operation to write into the Personal Workspace after switching.
  - Background `WalletoraReminderWorker` queries **exclusively** `container.personalWorkspace` so Practice Mode never schedules or fires real payment reminders.
- **Sample Data & Clearing (`PracticeSampleDataSeeder` + `BackupRestoreManager.clearPracticeWorkspaceData`):**
  - `PracticeSampleDataSeeder.loadSampleDataset` enforces `check(practiceWorkspace.mode == WorkspaceMode.PRACTICE)` — throwing `IllegalStateException` if ever called on Personal Workspace.
  - `Clear Practice Data` removes ONLY Practice DB records and Practice attachments, leaving Personal records completely untouched.
- **Visual Clarity & Export/Backup Isolation:**
  - Persistent accessible amber `PracticeModeBanner` (`PRACTICE MODE` / `Your real financial records are not affected.` + `Exit` button with open-form exit protection) renders across all screens when active.
  - Reports screen, PDF, CSV, and Excel exports clearly label `[PRACTICE MODE]` and use `walletora_practice_...` filenames.
  - Personal backups strictly snapshot `WorkspaceMode.PERSONAL` (`isPracticeWorkspace = false`); Practice backups carry `isPracticeWorkspace = true` in `WalletoraBackupManifest` and are strictly blocked from restoring into Personal Workspace.

---

## 7. Data Preservation Guarantees & Limitations
- **Preservation Guarantees:**
  - Existing production database (`walletora_ledger.db`), Android Keystore SQLCipher passphrase, application ID (`com.example.myapplication`), and Room v2 schema remain intact with zero destructive migrations and zero automatic resets.
  - External `.walletora` backup files chosen via Android SAF are never deleted by Reset Financial Data or Factory Reset.
- **Honest Limitations:**
  - Standard application reset / file deletion clears Walletora's SQLite databases and private files at the OS filesystem level, but cannot guarantee physical flash-storage block erasure of historical storage copies.
  - Automated ADB tooling cannot simulate a physical finger press on Samsung SM-G990B2's optical fingerprint sensor; live physical biometric confirmation prompts should be spot-checked by hand on-device.

---

## 8. Actual Test Results & Updated APK Output
- **Unit, Ledger, Security, Isolation & Compose UI Tests (`:app:testDebugUnitTest`):** **61 / 61 PASSED** (0 failed, 0 skipped), including all 14 new tests in `DataManagementAndPracticeModeTest` verifying Required Test Cases A–L and all requested edge cases.
- **Android Lint (`:app:lintDebug`):** **PASSED — 0 errors** (16 non-blocking informational/dependency warnings).
- **Debug APK Build (`:app:assembleDebug`):** **PASSED**.
  - **APK Output Path:** `D:\A +\Shehan\Coding\Shehan_Tools\Walletora\app\build\outputs\apk\debug\app-debug.apk`
  - **APK Size:** `88,489,216 bytes` (`84.39 MB`, built `2026-12-29 18:05:26`)
- **Live In-Place Deployment on Samsung SM-G990B2 (`RZCW91WH9BX`, Android 16 / API 36):**
  - Deployed in-place via Android Studio (`com.example.myapplication`, zero uninstall, zero DB reset).
  - Verified clean SQLCipher database keying (`SQLiteConnection: Database keying operation returned:0`), zero runtime crashes, and native fingerprint-only `BiometricPrompt` (`"Unlock Walletora"` / `"Scan your fingerprint."` / `"Cancel"` only) preserving existing encrypted personal data intact.
  - `:app:connectedDebugAndroidTest` was intentionally NOT run against the connected phone because `WalletoraInstrumentedTest` invokes `resetAllFinancialData()`.
