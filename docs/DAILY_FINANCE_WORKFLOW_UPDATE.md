# Walletora — Critical Bug Fixes & Daily Finance Workflow Update

Last Updated: 2026-12-29

## 1. Root Cause & Fix — Form Cannot Close After Successful Save

### Actual Root Cause Diagnosed
1. **Primary Root Cause (`WalletoraViewModel.runLedgerWrite`)**: Every ledger mutation (`createAccount`, `recordExpense`, `recordOnlineBankTransaction`, `recordIncome`, `recordInternalTransfer`, `recordRefund`, `createLoan`, `recordLoanRepayment`, `recordCreditCardRepayment`, `createInstallmentPlan`, `payInstallment`, `confirmBillOccurrence`, `reconcileAccount`, `allocateSavings`, `editTransaction`, etc.) executed its entire `block()` — **including UI navigation callbacks like `onSuccess = { navController.popBackStack() }` and dialog dismissal mutations** — inside `withContext(Dispatchers.IO)`.
   - After the Room transaction committed on `Dispatchers.IO`, `showMessage(...)` updated `_snackbar` (which is thread-safe, so the user saw the success message), and then `onSuccess()` called `navController.popBackStack()` off the main thread.
   - AndroidX Navigation threw an `IllegalStateException` (main-thread assertion), which `runLedgerWrite`'s `catch (e: Exception)` caught and swallowed — leaving the user stranded on the form screen even though the save had already succeeded.
2. **Secondary Root Cause (Dirty-State & BackHandler Interaction in `WalletoraFormScaffold.kt`)**:
   - Because the form stayed open with entered input values still populated, `hasUnsavedChanges` stayed `true`.
   - Pressing Back or Cancel triggered `DiscardChangesDialog` (`"Discard changes?"`), and the scaffold's unconditional `BackHandler(enabled = true)` competed with the confirmation dialog.
   - Several secondary forms (`EditAccountScreen`, `AddCardFullScreenDialog`, Budget/Goal/Category/Recipient/Template dialogs) also dispatched saves on `Dispatchers.IO` without awaiting main-thread confirmation.

### Permanent Architectural Fix Implemented
- **`WalletoraViewModel.kt`**: Refactored `runLedgerWrite<T>(work: suspend () -> T, onMainResult: (T) -> Unit, onMainError: (String) -> Unit)` so database/ledger commits run strictly on `Dispatchers.IO`, `_isSaving` resets cleanly in `finally`, and `onMainResult` / `onMainError` ALWAYS execute on `Dispatchers.Main` AFTER commit succeeds. All non-ledger DAO saves (`updateAccountMetadata`, `saveCard`, `saveBudget`, `saveSavingsGoal`, `saveCategory`, `saveRecipient`, `saveTemplate`) now follow the exact same IO-to-Main post-commit contract.
- **`WalletoraFormScaffold.kt`**:
  - Added `formSaved: Boolean = false` parameter and `rememberOneShotClose(onClose)` (`AtomicBoolean` one-shot guard) so `Editing -> Saving -> DB Commit -> Mark Clean (formSaved = true) -> Close Exactly Once -> Destination Snackbar` executes deterministically without double-popping or stale replay.
  - Once `formSaved == true`, `effectiveUnsavedChanges` becomes `false`, `DiscardChangesDialog` is suppressed, and Save stays disabled against duplicate submissions.
  - Updated `BackHandler(enabled = !showDiscardDialog)` so pressing Back while `"Discard changes?"` is open safely dismisses ONLY the confirmation dialog (`Keep Editing`), never deadlocking.
  - Standardized `DiscardChangesDialog` wording: `"Discard changes?"` / `"You have unsaved changes. If you leave now, your changes will be lost."` with `"Keep Editing"` (safe default) and `"Discard Changes"`.
- **Applied Globally**: Wired `formSaved` + `rememberOneShotClose` + Main-thread `onSuccess` across `AddAccountScreen`, `EditAccountScreen`, `AddExpenseScreen` (Single & Multiple), `AddIncomeScreen`, `OnlineBankTransferScreen`, `CardPaymentScreen`, `TransferAndAtmScreen`, `AddRefundScreen`, `KokoPaymentQuickScreen`, and all `WalletoraFullScreenFormDialog` flows (`AccountsScreens`, `ObligationsScreens`, `ReportsAndPlanningScreens`, `MoreAndSettingsScreens`, `TransactionHistoryScreens`).
- **Duplicate Account Idempotency Hardening**: `createAccountWithOpeningBalance` now derives account identity from `request.idempotencyKey` and checks existing rows before insertion, preventing duplicate accounts even when opening balance is `LKR 0`.

---

## 2. Opening Balance Date & Historical Backdated Transactions

- **Opening Balance Date (`AddAccountFormScreen`, `EditAccountScreen`, `FinancialLedgerEngine`)**:
  - Added selectable `Opening Balance Date` defaulting to the current device date, supporting any historical date across Bank accounts, Cash wallets, Digital wallets, Other asset accounts, and Credit Cards.
  - Displays clear guidance: *"Enter the balance your account had at the beginning of the selected date, before transactions recorded for that day."*
  - Normalized opening balance timestamps to local start-of-day (`00:00:00.000`) via `RecurrenceDateCalculator.localDateToStartOfDayMillis(...)` so transactions occurring later that same day follow cleanly after opening balance, and updated `ReportingCalculator.computeSummary` so start-of-day `OPENING_BALANCE` postings count in period opening liquid balance rather than earned income.
  - Added `updateAccountOpeningBalance(...)` in `FinancialLedgerEngine` + confirmation dialog in `EditAccountScreen` requiring explicit user confirmation whenever historical transactions already exist on the account.
- **Backdated Transactions Across Every Module**:
  - Every transaction entry workflow — Single Expense, Multiple Expenses (shared date + optional per-row override), Income, Bank Transfer, Card Payment, ATM Withdrawal, Cash Deposit, Between My Accounts, KOKO Payment, Loan Creation & Loan Repayment, Credit Card Repayment, Recurring Bill Confirmation, Refunds, and Balance Reconciliation — now provides selectable historical effective dates (`occurredAtMillis`) stored separately from `createdAtMillis` and `updatedAtMillis`.
  - Fixed Material 3 `DatePicker` UTC-midnight initialization in `DateAndTimePickerRow` (`WalletoraComponents.kt`) so `Asia/Colombo` (`UTC+05:30`) and all timezones always pre-select the exact local calendar date.
  - Added chronological running-balance and opening-balance-date validation (`validateBackdatedAccountMovement`, `checkPredatingOpeningBalance`, `checkChronologicalLiquidBalance`) in `FinancialLedgerEngine` so backdated entries cannot silently predate an account's opening balance or cause an invalid negative historical balance.
  - Enforced deterministic sorting (`ORDER BY occurredAtMillis DESC, createdAtMillis DESC, id DESC`) in `LedgerDao`.

---

## 3. Redesigned Payments & Transfers Menu & Core Payment Workflows

- **Improved Main Add Transaction Sheet (`QuickAddActionSheet`)**:
  - Streamlined primary choices: **Add Expense** (Single / Multiple), **Add Income**, **Payments & Transfers**, plus compact shortcuts (`Multi Expense`, `Refund`, `KOKO Plans`, `Loans`, `Bills`).
- **Redesigned `PaymentsAndTransfersScreen` (Route: `payments_and_transfers`)**:
  - **Primary Payments**:
    1. **Bank Transfer** — *Record money sent to another person or business.*
    2. **Card Payment** — *Record a debit or credit card purchase.*
    3. **ATM Withdrawal** — *Move money from your bank account to your Cash Wallet.*
    4. **KOKO Payment** — *Record a payment toward an existing installment plan.*
  - **Other Money Movements**:
    - **Between My Accounts** — *Move money between accounts you own.*
    - **Cash Deposit** — *Move physical cash into your bank account.*
    - **Between Cash Wallets** — *Move money between your own physical cash wallets.* (Conditionally displayed ONLY when `state.activeCashWallets.size > 1`; historical wallet transfers remain preserved in history & reports.)
- **Upgraded Bank Transfer (`OnlineBankTransferScreen`)**:
  - Sender bank account + auto-populated sender name + live projected balance after transfer and fee.
  - Prominent Receiver Name + saved recipients chips + full Sri Lankan bank preset dropdown (BOC, Sampath, People's, Commercial, HNB, NSB, Seylan, NDB, DFCC, NTB, Pan Asia, Other/Custom) + optional last 4 digits + Save recipient switch.
  - 7 clear purpose classifications (`Personal payment`, `Shopping`, `Family support`, `Bills`, `Loan given`, `Debt repayment`, `Other`) mapped to accurate ledger treatments (`EXTERNAL_EXPENSE`, `LOAN_GIVEN` receivable, or `DEBT_REPAYMENT` linked directly to an active `I_OWE` loan) with transfer fees recorded separately as expenses.
- **Dedicated Card Payment (`CardPaymentScreen`, Route: `card_payment`)**:
  - Dynamically lists actual saved Debit and Credit cards (plus active Credit Card accounts) showing nickname, bank, Debit/Credit badge, masked last 4 digits, user-selected card color, and live linked balance or available credit.
  - Debit cards deduct from their linked bank account (no duplicate card balance); Credit cards recognize expense and increase card liability without deducting unrelated bank cash. Reuses the unified `recordExpense` ledger engine.
- **Refined ATM Withdrawal, Cash Deposit & Between My Accounts (`TransferAndAtmScreen`)**:
  - Auto-selects the default Cash Wallet when only 1 wallet exists (eliminating unnecessary wallet selection on ATM Withdrawal & Cash Deposit), prevents same-account transfers, records optional fees separately, and shows live projected balances with zero ordinary expense on principal movement.
- **KOKO Payment Quick Access (`KokoPaymentQuickScreen`, Route: `koko_payment`)**:
  - Connected directly to existing installment plans and `payInstallment(...)` (no separate database), showing provider, merchant, product, total, paid, outstanding, next due installment, progress bar, empty-state creation CTA, partial/early repayment, payment method, historical date, reference, and receipt attachment.

---

## 4. Multiple Expense Entry (Core New Feature)

- **Unified "Add Expenses" Screen (`AddExpenseScreen` + `MultipleExpensesSection.kt`)**:
  - Clean segmented control switching between **Single Expense** and **Multiple Expenses**.
  - Shared default historical date/time, default payment method (`Cash`, `Debit Card`, `Credit Card`, `Online Bank Payment`, `Other`), and dynamic default source account/card (zero hardcoded bank names).
  - **19 Default Quick Expense Presets** (`Transport`, `Bus Fare`, `Train Fare`, `Food`, `Breakfast`, `Lunch`, `Dinner`, `Tea & Snacks`, `Mobile Card`, `Data Package`, `Groceries`, `Shopping`, `Bills`, `Medicine`, `Education`, `Entertainment`, `Personal Care`, `Gifts`, `Other`) mapped to existing default categories + user's favourite templates. Tapping any preset appends an editable row with an **empty amount** (never fabricated amounts, never auto-saved) and allows repeated categories (e.g., two separate `Food` rows remain two independent transactions).
  - Compact keyboard-aware rows with expandable details (`Per-row payment method/source override`, `Merchant/Recipient`, `Note`, `Individual date/time override`, `Receipt attachment`, `Save Preset`).
  - Live review summary showing total expenses, entry count, method breakdown (Cash / Debit / Credit / Online), and per-account projected remaining balances / credit card debt increases, plus sticky live total header above `Save All (N)`.
  - **Atomic Ledger Commit (`recordExpenseBatch`) & Atomic Undo All (`voidExpenseBatch`)**: Commits all valid rows inside a single Room `withTransaction`, validates aggregate outflows per liquid account (blocking e.g. `600 + 600` on a `1,000` wallet with zero partial writes), links entries via indexed `batchId`, closes cleanly back to previous screen, and offers `"Undo All"` on the destination Snackbar (`"N expenses saved successfully"`).

---

## 5. Data Preservation & Room v1 -> v2 Migration

- Added nullable `batchId: String? = null` + `@Index(value = ["batchId"])` on `TransactionHeaderEntity`.
- Implemented non-destructive `WalletoraDatabase.MIGRATION_1_2` (`ALTER TABLE transaction_headers ADD COLUMN batchId TEXT DEFAULT NULL` + `CREATE INDEX IF NOT EXISTS index_transaction_headers_batchId ON transaction_headers(batchId)`).
- Exported `app/schemas/com.example.myapplication.walletora.data.local.WalletoraDatabase/2.json` alongside `1.json`.
- Verified via automated SQLite v1 -> v2 migration test AND **live in-place upgrade on the user's connected Samsung SM-G990B2** (preserving existing encrypted SQLCipher database, Cash Wallet `LKR 10,000.00`, BOC `Main Account` `LKR 60,000.00`, `Month Expenses LKR 5,000`, and user-selected card colors with zero crashes).

---

## 6. Files Modified & Added

### New Files
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/PaymentsAndTransfersScreens.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/MultipleExpensesSection.kt`
- `app/src/test/java/com/example/myapplication/walletora/DailyFinanceWorkflowAndNavigationTest.kt`
- `app/schemas/com.example.myapplication.walletora.data.local.WalletoraDatabase/2.json`
- `docs/DAILY_FINANCE_WORKFLOW_UPDATE.md`

### Modified Files
- `app/src/main/java/com/example/myapplication/walletora/data/local/entity/LedgerEntities.kt`
- `app/src/main/java/com/example/myapplication/walletora/data/local/WalletoraDatabase.kt`
- `app/src/main/java/com/example/myapplication/walletora/data/local/dao/LedgerDao.kt`
- `app/src/main/java/com/example/myapplication/walletora/domain/model/SriLankanBankPresets.kt`
- `app/src/main/java/com/example/myapplication/walletora/domain/calculator/FinancialCalculators.kt`
- `app/src/main/java/com/example/myapplication/walletora/domain/ledger/FinancialLedgerEngine.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/WalletoraViewModel.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/components/WalletoraFormScaffold.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/components/WalletoraComponents.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/navigation/WalletoraRoutes.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/navigation/WalletoraAppRoot.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/HomeScreen.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/AccountsScreens.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/TransactionEntryScreens.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/ObligationsScreens.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/ReportsAndPlanningScreens.kt`
- `app/src/main/java/com/example/myapplication/walletora/ui/screens/MoreAndSettingsScreens.kt`
- `app/src/test/java/com/example/myapplication/WalletoraFormBehaviorTest.kt`
- `docs/IMPLEMENTATION_STATUS.md`, `docs/ARCHITECTURE.md`, `docs/DATABASE_SCHEMA.md`, `docs/TEST_REPORT.md`

---

## 7. Verification Results & Remaining Limitations

- **Automated Tests (`:app:testDebugUnitTest`)**: **47/47 PASSED** (0 failures, 0 errors, 0 skipped), covering all 10 required financial scenarios (TEST A through TEST J), Room v1 -> v2 migration, end-to-end post-save auto-close navigation across 7 forms (`AddAccount`, `Single Expense`, `Multiple Expenses`, `Add Income`, `Bank Transfer`, `Card Payment`, `KOKO Payment`), `Payments & Transfers` conditional wallet visibility, Phase 9 form/keyboard behavior, Phase 10 conditional fingerprint authentication, and Phase 11 Electric Indigo tokens/exports/32-screen screenshots.
- **Static Analysis & Build**: `:app:compileDebugKotlin` (0 errors, 0 warnings), `:app:lintDebug` (0 errors), `:app:assembleDebug` (**PASSED**).
- **Live Device Verification (Samsung SM-G990B2, Android 16 / API 36, serial `RZCW91WH9BX`)**:
  - Deployed updated APK in-place without uninstalling or touching user data.
  - Verified live SQLCipher Room `MIGRATION_1_2` preserved real user accounts (`LKR 70,000.00` total across Cash Wallet & BOC Main Account) with zero crashes after physical fingerprint unlock (`onAuthenticationSucceeded: 2`).
  - Visually verified redesigned `Record Transaction` sheet and `Payments & Transfers` hub live on device (confirming `"Between Cash Wallets"` is hidden with 1 Cash Wallet and Electric Indigo Dark Mode renders crisply).
- **Remaining Limitations (Honest Reporting)**:
  - Live write-save taps were intentionally NOT executed against the user's real production database on their connected Samsung phone so zero test entries would pollute real personal balances; all 7 post-save auto-close flows were verified end-to-end via real `NavHost` + `WalletoraViewModel` + isolated in-memory Room DB in `DailyFinanceWorkflowAndNavigationTest`.
  - `:app:connectedDebugAndroidTest` was intentionally not executed on the user's connected phone because `WalletoraInstrumentedTest` invokes `resetAllFinancialData()`.
  - Release keystore signing and R8 release verification (`assembleRelease`) remain for pre-Play-Store release packaging.

---

## 8. Updated Debug APK Output

- **Exact Path:** `D:\A +\Shehan\Coding\Shehan_Tools\Walletora\app\build\outputs\apk\debug\app-debug.apk`
- **File Size:** `87,542,789` bytes (~83.49 MB)
- **Built:** `2026-12-29 17:18:33`
