# Walletora — Test Report

Last Executed: 2026-12-31

## 1. Automated Unit, Robolectric Integration, Migration & Compose UI Tests (`:app:testDebugUnitTest`)
**Result: PASSED (83 tests executed, 0 failed, 0 skipped)**

### `DataManagementAndPracticeModeTest` — Phase 18 Additions (6 new tests; 20 total PASSED)
- `testM_clearAccountData_worksForBankAndDefaultCashWallet_andPreservesDoubleEntry` — **PASSED** (Clears Bank account with expense + ATM transfer and Default Cash Wallet; both reset cleanly to `0.00`, accounts remain active, both sides of transfers removed, double-entry zero-sum preserved)
- `testN_deleteTransactionPermanently_cleansJournalAndRestoresLoanKokoAndBalances` — **PASSED** (Permanently deletes expense, friend-paid expense, and KOKO installment payment; zero ghost rows left, friend loan removed, KOKO schedule restored to `UPCOMING`, bank balance restored, double-entry balanced)
- `testO_clearAllTransactionHistory_wipesHistoryWhilePreservingAccountsAndCards` — **PASSED** (Clears all headers & postings while keeping Bank account, linked Debit Card, and Categories intact with balance `0.00`)
- `testP_deleteAccountWithLinkedDependencies_succeedsWhenExplicitlyApprovedAndKeepsLedgerBalanced` — **PASSED** (Blocked without explicit cascade approval; succeeds atomically with `allowCascadeLinkedDependencies = true`, unlinking recurring bill and preserving remaining Bank B balance & double-entry invariant)
- `testUi_clearAccountDataAndClearHistoryDialogs_requireExactConfirmationAndApproval` — **PASSED** (`ClearAccountDataConfirmationDialog` blocks wrong case, requires uppercase `CLEAR`, and shows final `Approve Clear Account Data?` dialog)
- `testUi_clearAllHistoryDialog_requiresExactDELETE_andShowsFinalApproval` — **PASSED** (`ClearAllHistoryConfirmationDialog` blocks wrong case, requires uppercase `DELETE`, and shows final `Approve Clear All History?` dialog)

### `FriendPaidAndSeparateSavingsTest` (7 ledger + Compose UI tests — Phases 16 & 17)
- `friendPaidExpense_singleAndRunningTab_recognizesExpenseWithoutTouchingCashAndRepaysCleanly` — **PASSED** (Kasun pays LKR 1,500 Lunch + LKR 500 Bus merged into Kasun's running open balance -> Cash Wallet untouched at LKR 10,000, Expense Report = LKR 2,000, Loan Payable = LKR 2,000; repaying LKR 2,000 deducts Cash to LKR 8,000, settles loan, zero duplicate expense; voiding repaid expense safely blocked; double-entry zero-sum verified)
- `multipleExpensesBatch_withFriendPaidRows_accumulatesAndRollsBackAtomically` — **PASSED** (Mixed Cash LKR 300 + two `FRIEND_PAID` rows for Nimal LKR 400 + LKR 600 deducts only LKR 300 from Cash and accumulates LKR 1,000 under Nimal; `voidExpenseBatch` atomically restores Cash to LKR 10,000 and resets Nimal's loan cleanly)
- `separateSavingsReserve_staysExcludedFromAccounts_andSupportsWithdrawToCashAndDirectSpend` — **PASSED** (Separate Savings "Piggy Bank" with LKR 5,000 initial saved stays strictly excluded from Cash Wallet & Total Available Liquid Balance and Earned Income; depositing LKR 2,000 from Cash reduces Cash to LKR 8,000 with zero Expense/Income & zero Safe-to-Spend double-subtraction; withdrawing LKR 3,000 back to Cash Wallet increases Cash to LKR 11,000 with zero Earned Income; spending LKR 1,500 directly from savings records Health expense without changing Cash Wallet; voiding direct spend atomically restores Piggy Bank balance & clears Expense)
- `addExpenseScreen_paidByFriendUiFlow_hidesAccountPickerAndClosesOnSave` — **PASSED** (Tapping `Paid by Friend` hides `Source Account / Wallet`, shows `Friend who paid *`, records LKR 1,500 for Kasun without deducting Cash Wallet, and auto-closes cleanly)
- `savingsGoalsAndHomeScreen_separateSavingsExcludedFromAccounts_andWithdrawIncreasesCash` — **PASSED** (`HomeScreen` displays Total Available Liquid as LKR 10,000.00—never LKR 15,000.00—while showing Separate Savings LKR 5,000.00 in its own dedicated banner)
- `savingsGoalsScreen_withdrawToCashWalletUiFlow_increasesCashBalance` — **PASSED** (`SavingsGoalsScreen` `Withdraw / Use` -> `Move to Cash / Bank` withdraws LKR 3,000 into Cash Wallet, increasing Cash Wallet from LKR 10,000 to LKR 13,000 and reducing Separate Savings from LKR 5,000 to LKR 2,000)
- `chronologicalBalanceCheck_ignoresEarlierPreExistingDip_andHandlesSameDayOrdering_whileBlockingRealOverdraft` — **PASSED** (Pre-existing Dec 29 `-250` dip + Dec 30 14:30 income +10,000 does NOT falsely block Dec 30 date-only noon LKR 2,000 savings deposit, while genuine Dec 26 overdraft and Dec 28 dip-worsening debit are strictly blocked)

### `DateSelectionAndThemeTest` (9 tests — Phases 14 & 15, including KOKO 3M/6M/Ongoing UI & ledger tests)
- `section19_requiredHistoricalFinancialScenario_producesExactBalancesReportsAndExports` — **PASSED** (Opening LKR 5,000 Dec 22 + Salary LKR 65,000 Dec 22 − Food LKR 500 Dec 23 − Transport LKR 200 Dec 24 − Card Payment LKR 3,500 Dec 26 − Existing KOKO Repayment LKR 6,000 Dec 28, entered Dec 29 -> Final balance `LKR 59,800`, Earned income `LKR 65,000`, External outflow `LKR 10,200`, Ordinary expenses `LKR 4,200`, Dec 29 daily report `0` income/`0` expense, CSV/PDF/XLSX exports exact effective dates with zero invented times)
- `section20_editExistingOrdinaryAndLinkedTransactionDates_updatesReportsWithoutDuplicateDeduction` — **PASSED** (Editing ordinary expense Dec 24 -> Dec 22 and linked KOKO installment repayment Dec 27 -> Dec 25 refreshes daily reports and `paidAtMillis` without duplicate deductions or changing scheduled due date Dec 28)
- `section20_futureCompletedDatesRejected_andPredatingOpeningBalanceHandledCleanly` — **PASSED** (Future opening balances/expenses/income rejected, future scheduled bills allowed, predating blocked with opening-date explanation and unblocked cleanly after adjusting opening balance date)
- `section20_multipleExpensesBatchWithMixedHistoricalDates_andTimezoneSafetyAcrossYearBoundary` — **PASSED** (5-row mixed historical batch updates Dec 22/23/24/25 daily reports independently; `Asia/Colombo` <-> `UTC` timezone shift across `2025-12-31` keeps exact `LocalDate` and never invents wall-clock time)
- `section20_dateSelectorQuickChips_updateDateWithoutClosingParentFormOrWipingDraft` — **PASSED** (`Today` / `Yesterday` / `Choose Date` quick chips update date without closing parent form, wiping draft note, or inventing time)
- `section21_appearanceScreen_displaysAllThreeOptionsAndPersistsAcrossRestart` — **PASSED** (Dedicated `AppearanceScreenContent` renders `Light Mode`, `Dark Mode`, `System Default` / `Match Device Theme`, updates Electric Indigo Light/Dark tokens immediately, and persists via `AppPreferencesStore`)
- `section21_lockScreenAndFormDraft_preserveStateAcrossLightDarkThemeSwitch` — **PASSED** (`FingerprintLockContent` and `rememberSaveable` form drafts survive dynamic Light <-> Dark theme toggles cleanly)

### `DataManagementAndPracticeModeTest` (14 tests — Phase 13)
- `testA_deleteEmptyAndOpeningOnlyAccount_removesLinkedCardsAndClearsTemplateRefs` — **PASSED** (empty account deleted atomically, linked card deleted, template account reference cleared, `ACCOUNT_DELETED` logged, ledger balanced)
- `testB_deleteAccountWithLinkedTransfersLoansKokoAndBills_blockedAndBalancesIntact` — **PASSED** (linked cross-account transfer, KOKO plan, personal loan, recurring bill, and Default Cash Wallet all blocked with clear reasons & zero balance corruption; standalone own-account expense + encrypted receipt cascade-deleted atomically with file cleanup)
- `testC_balanceAdjustment_exactMinorUnitsAndZeroFabricatedIncomeOrExpense` — **PASSED** (`LKR 45,000` -> `LKR 42,500` records `-LKR 2,500` `BALANCE_ADJUSTMENT` with exact closing balance `LKR 42,500`, zero earned income/expense, and idempotency deduplication)
- `testD_openingBalanceCorrectionAndAccountTypeCompatibility` — **PASSED** (opening balance correction preview & update recalculates historical statements & subsequent balance cleanly with zero earned income; compatible `SAVINGS -> CURRENT` allowed while incompatible `SAVINGS -> CREDIT_CARD` blocked)
- `testE_fingerprintAuthCancellationTempErrorsAndUnsupportedDevicePolicy` — **PASSED** (cancelled biometric blocks action, temporary sensor error & removed enrollment never bypass active protection, rapid taps debounced, unsupported device follows conditional typed-confirmation policy)
- `testF_financialReset_clearsFinancialDataAndPreservesSettingsThemeSecurityAndCustomCategories` — **PASSED** (financial records & receipts cleared, Cash Wallet `0.00`, reports empty; Dark theme, display name, fingerprint protection, custom category, and repaired template preserved)
- `testG_factoryReset_clearsPersonalAndPracticeRestoresDefaultsAndRemainsFunctional` — **PASSED** (Personal + Practice DBs & both attachment folders cleared, onboarding reopened, defaults restored, fingerprint capability re-evaluated, new accounts immediately functional)
- `testH_and_testI_practiceModeIsolation_separateDbAttachmentsExportsAndClearPractice` — **PASSED** (Personal `LKR 50,000` vs Practice `LKR 100,000 - 5,000 = 95,000` completely isolated across DBs & attachment dirs; `PracticeSampleDataSeeder` throws on Personal; CSV/PDF/XLSX labeled `[PRACTICE MODE]`; Clear Practice leaves Personal & receipts untouched)
- `testJ_applicationRestart_preservesWorkspaceSelectionAndAuthPolicy` — **PASSED** (persisted `WorkspaceMode.PRACTICE`, Dark theme, and fingerprint lock state survive restart cleanly)
- `testK_and_testL_personalBackupExcludesPracticeAndRejectsPracticeRestore` — **PASSED** (Personal encrypted backup excludes Practice records; Practice backup carries `isPracticeWorkspace = true` and is rejected from restoring into Personal Workspace with zero partial changes)
- `testUi_deleteAccountWrongTextBlocksButtonAndExactTextEnablesIt` — **PASSED** (wrong text keeps `Delete Account Permanently` disabled; exact `DELETE` enables it)
- `testUi_resetAndFactoryResetConfirmationTextGuardsAndDarkPracticeBanner` — **PASSED** (Dark mode `PracticeModeBanner` displays `PRACTICE MODE`, supporting message, and working `Exit` button)
- `testUi_resetFinancialDataDialog_requiresExactRESET` — **PASSED** (Dark mode `ResetFinancialDataDialog` blocks wrong text and enables on exact `RESET`)
- `testUi_factoryResetDialog_requiresExactRESETWALLETORA` — **PASSED** (Light mode `FactoryResetDialog` blocks `RESET` and enables only on exact `RESET WALLETORA`)

### `DailyFinanceWorkflowAndNavigationTest` (13 tests — Phase 12)
- `testA_multipleCashExpenses_recordsFiveIndependentTransactionsAndExactCategoryTotals` — **PASSED** (5 independent cash expenses totaling LKR 1,400, closing Cash Wallet LKR 3,600, Food LKR 600, Mobile & Data LKR 600, Transport LKR 200)
- `testB_mixedExpenseBatch_updatesCashAndBankIndependentlyWithExactMethodTotals` — **PASSED** (Cash Wallet LKR 4,400, Bank LKR 7,000, Total expenses LKR 3,600, Total available LKR 11,400, 4 independent rows across Cash, Debit Card, Online Bank Payment)
- `testC_backdatedSalary_assignsEffectiveDateAndExcludesOpeningBalanceFromEarnedIncome` — **PASSED** (Opening LKR 15,000 on Dec 22 + Salary LKR 65,000 effective Dec 22 created Dec 29 -> balance LKR 80,000, Dec 22 earned income LKR 65,000, Dec 29 earned income LKR 0, opening balance excluded from income, predating Dec 21 rejected)
- `testD_externalBankTransfer_deductsPrincipalPlusFeeAndRetainsRecipientDetails` — **PASSED** (Bank LKR 7,975, recognized expenses LKR 2,025, recipient name/bank/ending retained)
- `testE_atmWithdrawal_movesMoneyToCashWalletWithZeroOrdinaryExpense` — **PASSED** (Bank LKR 7,000, Cash Wallet LKR 4,000, Total LKR 11,000, ordinary expenses LKR 0)
- `testF_cashDeposit_movesCashIntoBankWithZeroIncomeOrExpense` — **PASSED** (Cash Wallet LKR 2,000, Bank LKR 9,000, Total LKR 11,000, income & expenses LKR 0)
- `testG_debitCardPurchase_deductsLinkedBankWithoutDuplicateCardBalanceOrExpense` — **PASSED** (Bank LKR 6,500, recognized expenses LKR 2,500, zero duplicate card balance/expense)
- `testH_kokoInstallmentPayment_reducesBankAndLiabilityWithoutDuplicatePurchaseExpense` — **PASSED** (Bank LKR 7,000, remaining KOKO LKR 9,000, external outflow LKR 3,000, recognized purchase expense LKR 0)
- `testI_batchSaveFailure_rollsBackCompletelyWithZeroPartialCommits` — **PASSED** (aggregate overdraft `600+600 > 1000` and invalid row both roll back completely with zero balance changes or partial writes)
- `testJ_duplicateSavePreventionAndAtomicUndoAllBatch` — **PASSED** (duplicate zero-balance account and duplicate batch idempotently skipped; `voidExpenseBatch` atomically reverses entire batch)
- `roomMigration_v1ToV2_preservesExistingAccountsTransactionsAndBalancesIntact` — **PASSED** (verified v1 SQLite rows survive `MIGRATION_1_2` intact with `batchId = NULL` and `index_transaction_headers_batchId` created)
- `postSaveNavigation_addAccountExpenseIncomeTransferCardAndMultipleExpenses_autoCloseCleanlyWithoutDiscardDialog` — **PASSED** (verified real `NavHost` + `WalletoraViewModel` auto-close without Discard dialog across all 7 forms: Save Account, Save Expense, Save Multiple Expenses + `undoBatchId`, Save Income, Save Bank Transfer, Save Card Payment, Save KOKO Payment)
- `paymentsAndTransfersMenu_hidesBetweenCashWalletsForSingleWalletAndShowsWhenMultipleExist` — **PASSED** (verified `Between Cash Wallets` hidden with 1 wallet and shown dynamically after adding a 2nd wallet)

### `ElectricIndigoThemeAndExportTest` (3 tests — Phase 11)
- `lightModeTokens_matchApprovedElectricIndigoPaletteAndSemanticColors` — **PASSED**
  - Verified Light Mode brand tokens (`#3730A3`, `#A5B4FC`, `#F4F5FC`, `#FFFFFF`, `#E0E7FF`, `#25206B`, `#6366F1`, `#17182C`, `#60657D`, `#DDE1F0`, `#E5E7F2`), navigation tokens, hero tokens, and financial semantic colors (`#15803D`, `#B91C1C`, `#92400E`, `#2563EB`, `#BE123C`).
- `darkModeTokens_matchApprovedElectricIndigoPaletteAndSemanticColors` — **PASSED**
  - Verified Dark Mode brand tokens (`#131427`, `#1B1D34`, `#222440`, `#292C49`, `#A5B4FC`, `#17182C`, `#3730A3`, `#EEF0FF`, `#818CF8`, `#F4F5FF`, `#B5B9D0`, `#383B58`, `#30334F`), navigation tokens, and dark semantic colors (`#86EFAC`, `#FDA4AF`, `#FCD34D`, `#93C5FD`).
- `reportExports_applyElectricIndigoBrandingToPdfAndXlsxWhilePreservingRawCsv` — **PASSED**
  - Verified PDF embeds Electric Indigo `#3730A3` (`0.216 0.188 0.639`) and accent `#A5B4FC` (`0.647 0.706 0.988`) on white pages with zero old green branding; verified XLSX `xl/styles.xml` uses `FF3730A3` (not `FF103D32`); verified CSV remains raw unstyled data with exact values.

### `ElectricIndigoScreenshotTest` (1 new test — Phase 11)
- `captureAllElectricIndigoLightAndDarkScreenshotsWithIsolatedDemoData` — **PASSED**
  - Rendered and verified all 16 Light Mode + 16 Dark Mode = 32 PNG screenshots (`412dp × 915dp`, `824 × 1830 px`) via Robolectric Native Graphics using an isolated in-memory database (zero production DB impact) saved under `docs/screenshots/electric-indigo/light/` and `docs/screenshots/electric-indigo/dark/`.

### `ConditionalFingerprintAuthTest` (8 tests — Phase 10)
- `unsupportedDevice_opensNormallyWithoutLockOrAutoLock` — **PASSED**
  - Verified `HARDWARE_UNAVAILABLE` opens unlocked (`isLocked == false`, `protectionActive == false`), and neither backgrounding nor `ACTION_SCREEN_OFF` ever activates authentication.
- `supportedDeviceWithNoEnrolledFingerprint_neverActivated_opensNormally` — **PASSED**
  - Verified `NOT_ENROLLED` (when never previously activated) allows normal app access without forcing fingerprint setup.
- `enrolledFingerprint_launchesLocked_andRejectsFailuresCancellationLockoutAndHwErrors` — **PASSED**
  - Verified `AVAILABLE` activates `fingerprintProtectionActivated = true`, launches locked (`LOCKED_FINGERPRINT_REQUIRED`), and stays strictly locked across `onBiometricAuthenticationFailed()`, `ERROR_USER_CANCELED`, `ERROR_NEGATIVE_BUTTON`, `ERROR_LOCKOUT`, `ERROR_LOCKOUT_PERMANENT`, and `ERROR_HW_UNAVAILABLE`; unlocks ONLY upon verified `onBiometricAuthenticationSucceeded()`.
- `removedEnrollmentAfterActivation_neverExposesData_andRecoversOnlyAfterReEnrollmentAndAuth` — **PASSED**
  - Verified removing enrollment after activation transitions to `LOCKED_ENROLLMENT_REMOVED` (even across simulated app/device restart), never exposes data or deletes records, upgrades to `LOCKED_FINGERPRINT_REQUIRED` after re-enrollment (`recheckCapabilityWhenLocked()`), and unlocks only after verified fingerprint auth.
- `autoLockDurations_screenLockOverride_andExternalPickerLoopPrevention` — **PASSED**
  - Verified `AutoLockDuration.IMMEDIATE` default, `FIVE_MINUTES` threshold gating, external system picker grace (`markExternalPickerLaunched()`) preventing immediate-lock loops, `onDeviceScreenLocked()` (`ACTION_SCREEN_OFF`) overriding both timeout and picker grace immediately, and cold process/device restart launching locked.
- `lockScreenUi_lightAndDarkModes_showBrandedCopyWithoutPinPatternPasswordOrFaceFallback` — **PASSED**
  - Verified branded Light Mode lock screen copy (`Walletora`, `Your money. Your control.`, `Welcome back`, `Unlock Walletora with your fingerprint.`, `Unlock Walletora`, `Your financial data stays on your device.`) and verified zero PIN, Pattern, Password, or Face fallback buttons exist.
- `lockScreenUi_darkModeEnrollmentRemoved_showsRecoveryGuidanceWithoutPinFallback` — **PASSED**
  - Verified Dark Mode `LOCKED_ENROLLMENT_REMOVED` recovery UI (`Fingerprint enrollment required`, `Open Android Settings`, `Check Fingerprint Status`) with zero PIN/pattern fallback.
- `lockOverlayDuringActiveForm_preservesUnsavedDataAndSubmitsOnceAfterUnlock` — **PASSED**
  - Verified locking mid-form while entering `AddAccountFormScreen` hides form text from UI & accessibility behind the opaque lock screen, restores `"Sampath Savings"` and `"75000"` intact upon unlock, and submits exactly once with zero duplicates.

### `WalletoraFormBehaviorTest` (6 Compose UI + Robolectric tests — Phase 9)
- `addAccountForm_scrollsToLastFieldAndSubmitsCompleteDataWithoutDuplicates` — **PASSED**
- `addAccountForm_unsavedChangesTriggerDiscardDialogAndKeepEditingPreservesData` — **PASSED**
- `addAccountForm_cleanFormDismissesImmediatelyWithoutDiscardDialog` — **PASSED**
- `addAccountForm_failedSaveRetainsAllEnteredData` — **PASSED**
- `addAccountForm_preservesEnteredDataAcrossConfigurationRecreation` — **PASSED**
- `fullScreenFormDialog_darkModeLargeAccessibilityFontAndSmallScreenRemainsAccessible` — **PASSED**

### `FinancialAccuracyAndLedgerTest` (6 tests)
- `scenarioA_through_G_completeFinancialAccuracy` — **PASSED**
- `scenarioH_personalLoanLendingAndRepayment` — **PASSED**
- `scenarioI_creditCardPurchaseAndRepayment` — **PASSED**
- `editVoidReversalDuplicateInsufficientFundsSameAccountRefundAndArchive` — **PASSED**
- `reversingLinkedInstallmentAndLoanRepaymentsRestoresSchedulesAndBalances` — **PASSED**
- `safeToSpendAndSavingsReservationAndRestartPersistence` — **PASSED**

### `CalculatorsBackupAndExportTest` (5 tests)
- `moneyParsingRoundingAndFormattingAreExact` — **PASSED**
- `monthEndAndLeapYearRecurrenceSchedulesAreAccurate` — **PASSED**
- `installmentScheduleDistributesRemainderMinorUnitsExactly` — **PASSED**
- `encryptedBackupRestoreRejectsWrongPasswordAndCorruptedFileAndRestoresAtomically` — **PASSED**
- `csvXlsxAndPdfReportExportsProduceValidFiles` — **PASSED**

### `SecurityBudgetAndSchemaTest` (4 tests)
- `budgetSpendingExcludesInternalTransfersAndPrincipalRepayments` — **PASSED**
- `recurringBillPartialPaymentAndReversalRestoresOccurrenceCleanly` — **PASSED**
- `saltedPinVerifierAndConstantTimeComparisonWorkSecurely` — **PASSED**
- `exportedRoomSchemaV1ExistsForFutureMigrations` — **PASSED**

### `ExampleUnitTest` (1 baseline test)
- `addition_isCorrect` — **PASSED**

## 2. Live Verification on Connected Physical Device (Phases 10, 11 & 12)
**Target Device:** Samsung SM-G990B2 (Galaxy S21 FE 5G), Android 16 (API 36), serial `RZCW91WH9BX`
**Detected Biometric Hardware (`dumpsys biometric`):**
- Sensor ID(0): Fingerprint (`modality 2`, `strength = 15` -> Class 3 / `BIOMETRIC_STRONG`, enrolled)
- Sensor ID(1): Face (`modality 8`, `strength = 255` -> Class 2 / `BIOMETRIC_WEAK`)
**Deployment:** In-place update (`com.example.myapplication` preserved; zero uninstall, zero DB reset).

| Scenario | Verified How | Result | Evidence |
|---|---|---|---|
| Live Room v1 -> v2 SQLCipher migration & real user data preservation | **Live on Samsung SM-G990B2** | **PASSED** | After physical fingerprint unlock (`onAuthenticationSucceeded: 2`), Home Dashboard displayed preserved real user balances (`LKR 70,000.00` total across Cash Wallet `LKR 10,000.00` & BOC `Main Account` `LKR 60,000.00`, Month Expenses `LKR 5,000`) and card colors with zero crashes |
| Redesigned Add Transaction sheet & `Payments & Transfers` hub live UI | **Live on Samsung SM-G990B2** | **PASSED** | Verified live redesigned `Record Transaction` sheet (`Add Expense`, `Add Income`, `Payments & Transfers`, shortcuts) and `Payments & Transfers` screen (`Bank Transfer`, `Card Payment`, `ATM Withdrawal`, `KOKO Payment`, `Between My Accounts`, `Cash Deposit`, with `Between Cash Wallets` hidden for single wallet) |
| Post-save auto-close navigation across all 7 forms (Save Account, Single/Multiple Expense, Income, Bank Transfer, Card Payment, KOKO Payment) | **Automated End-to-End `NavHost` + `WalletoraViewModel` Test** (`DailyFinanceWorkflowAndNavigationTest`) | **PASSED** | Verified every save commits on `Dispatchers.IO`, returns to `Dispatchers.Main`, marks form clean, closes back to destination cleanly without triggering `"Discard changes?"`, and sets destination Snackbar; real device production DB intentionally not mutated with synthetic test saves |
| Electric Indigo branding & adaptive icon live on physical device | **Live on Samsung SM-G990B2** | **PASSED** | Cold launch displayed `#131427` dark canvas, `#3730A3` Walletora logo badge, `#3730A3` fingerprint circle, `#A5B4FC` `Unlock Walletora` button, and Electric Indigo launcher icon in BiometricPrompt |
| Enrolled fingerprint launches locked with native fingerprint-only prompt & retry | **Live on Samsung SM-G990B2** | **PASSED** | `BiometricPrompt` displayed `"Scan your fingerprint."` + `"Cancel"` ONLY (excluded Face & PIN/Pattern/Password); physical finger unlocked cleanly (`onAuthenticationSucceeded: 2`); cancelled state stayed locked and retried cleanly |
| All 16 Light & 16 Dark screens visual QA | **Robolectric Native Graphics + Visual Inspection** (`ElectricIndigoScreenshotTest`) | **PASSED** | 32 crisp PNGs generated with isolated in-memory demo data and visually inspected |

## 3. Static Analysis & Build Verification
- `:app:compileDebugKotlin`: **PASSED** (0 errors)
- `:app:compileDebugUnitTestKotlin`: **PASSED** (0 errors)
- `:app:lintDebug`: **PASSED** (0 errors, 16 non-blocking warnings)
- `:app:assembleDebug`: **PASSED**
- Updated Debug APK: `D:\A +\Shehan\Coding\Shehan_Tools\Walletora\app\build\outputs\apk\debug\app-debug.apk` (88,451,700 bytes / 84.35 MB, 2026-12-29 19:30:33)
- Live In-Place Device Verification (Phase 14): Deployed in-place to Samsung SM-G990B2 (`RZCW91WH9BX`, Android 16 / API 36) without uninstall or DB reset; verified clean SQLCipher DB keying (`Database keying operation returned:0`), preserved user accounts (`Cash Wallet`, `Bank of Ceylon (BOC) — Main Account`) & `Hide balances` preference, live `Settings & Security -> Appearance` Light Mode instant switch (including dark status bar icons) + System Default restore, and live `Add Income -> Income Date` card (`Today` / `Yesterday` / `Choose Date`) + Electric Indigo Calendar `DatePickerDialog` with future dates disabled.
- Live In-Place Device Verification (Phase 17 — Final A-to-Z App Check): Permanently installed via `adb install -r` (`lastUpdateTime=2026-12-30 13:17:40`, `firstInstallTime=2026-12-29 14:07:43` preserved) on Samsung SM-G990B2 (`RZCW91WH9BX`, Android 16 / API 36). Verified live inside isolated Practice Mode:
  - Fingerprint lock on process restart + clean physical unlock (fingerprint-only prompt, zero PIN/pattern/face fallback).
  - Home Safe-to-Spend breakdown sheet (7d/14d/30d/60d + Back close) & Separate Savings Home card.
  - Add Bank form keyboard-first Back dismissal -> `"Discard changes?"` -> `Keep Editing` preserves draft -> `Discard Changes` closes cleanly.
  - Payments & Transfers hub (all routes & Back return).
  - Personal Loans & Debts: `Friend Paid My Expense` (`Nimal`, LKR 800) auto-close + `Record Payment` auto-close & full settlement.
  - Separate Savings (`Kataya`): Create Plan auto-close, `+ Save Money` (LKR 2,000 from Cash Wallet — confirming chronological balance fix!) auto-close, `Withdraw / Use -> Move to Cash / Bank` (LKR 1,000 increasing Cash Wallet without fake income) auto-close, `Withdraw / Use -> Spend Directly` (LKR 1,500 leaving Bank & Cash untouched) auto-close.
  - Recurring Bills: `+ Add Bill` (`SLTFiber`, LKR 3,500) auto-close + `Confirm Paid` auto-close & next-month roll (`Due 30 Jan 2027`).
  - KOKO & Installments: `Edit Unequal Schedule` save & auto-close.
  - Reports & Budgets: `Create Budget` (`Monthly Overall`, LKR 25,000) auto-close & live progress calculation.
  - Transaction Detail -> `Edit Transaction Date & Notes` (`Yesterday`) -> `Save Changes` auto-close & chronological re-sort with zero duplicate deduction.
  - Settings & Security -> `About Walletora` dialog opens & `Close` dismisses cleanly.
  - Practice Mode `Exit` -> returned cleanly to untouched Personal Workspace (`LKR 39,333.33` = `BOC Main LKR 35,333.33` + `Cash Wallet LKR 4,000.00`).
  - Logcat verified: **0 crashes, 0 uncaught exceptions**.
- Live In-Place Device Verification (Phase 18 — Per-Account Clear, Permanent History Delete & Cascade Account Delete with Fingerprint): Permanently installed via `adb install -r` (`lastUpdateTime=2026-12-31 13:24:39`, `firstInstallTime=2026-12-29 14:07:43` preserved) on Samsung SM-G990B2 (`RZCW91WH9BX`, Android 16 / API 36). Verified live inside isolated Practice Mode:
  - **Delete Transaction Permanently (`SLTFiber`):** Opened Transaction Detail → tapped `Delete Permanently` → verified Confirmation Dialog (`Approve & Delete`) → triggered native Android `BiometricPrompt` (`Confirm Permanent Delete`) → tested `Cancel` and verified transaction remained 100% intact.
  - **Clear Account Data (`Cash Wallet`):** Opened Default Cash Wallet → `⋮` menu (`Clear Account Data`) & `Clear Data` header action → typed `CLEAR` → tapped `Clear Account Data` → `Approve Clear Account Data?` → physical fingerprint touch on `Confirm Clear Account Data` → **auto-closed**, Cash Wallet reset cleanly `LKR 4,950.00 → LKR 0.00`, `Account History (0)`, linked ATM withdrawal removed on both sides (`BOC MainSavings` restored `96,500 → 106,500`), and pending bill restored cleanly.
  - **Clear All Transaction History:** Verified red TopAppBar `Clear all transaction history` icon in `Transaction History` AND `Clear All Transaction History` row in `Settings → Data Management` → typed `DELETE` → `Approve Clear All History?` → native Android `BiometricPrompt` (`Confirm Clear Transaction History`) + `Cancel` guard verified.
  - **Cascade Delete Account with Linked KOKO Plans (`BOC MainSavings`):** Opened `MainSavings` → `⋮` → `Delete Account` → verified 4 transactions, 1 linked card, 2 linked KOKO plans displayed → enabled `"Approve removing linked transfers & unlinking related records"` → typed `DELETE` → `Approve Permanent Account Deletion?` → physical fingerprint touch on `Confirm Permanent Account Deletion` → **deleted permanently & auto-closed to Accounts screen (`No bank accounts yet`, `LKR 0.00`)**; verified both KOKO plans (`LKR 22,000.00`) remained healthy without crashes.
  - **Practice Mode Exit & Real Personal Data Preservation:** Tapped `Exit` → `Exit to Personal` → returned cleanly to 100% untouched Personal Workspace (`LKR 39,333.33` = `BOC Main LKR 35,333.33` + `Cash Wallet LKR 4,000.00`).
  - **Logcat Health:** `adb logcat -d --pid=<Walletora> *:E` returned **0 errors / 0 crashes**.
- Note on `:app:connectedDebugAndroidTest`: Intentionally NOT re-run against the user's connected phone because `WalletoraInstrumentedTest` invokes `resetAllFinancialData()`, which would violate the strict requirement not to reset the user's existing database.

## 4. Recommended Manual Hand Checks on Physical Devices
- Place your enrolled finger on Samsung SM-G990B2's optical sensor when prompted by Walletora to confirm instant unlock to your Dashboard and check `More -> Settings & Security` (`Fingerprint Protection: Active`, `Auto-Lock Duration`, `Lock Now`, `Screenshot Protection`).
- Touch an unenrolled finger to confirm Android's haptic/retry feedback keeps Walletora locked.
- Lock and unlock the phone screen with the power button while Walletora is open (including mid-form in `Add Account` or `Add Expense`) to confirm immediate re-lock and full form draft restoration upon fingerprint unlock.
- Spot-check on an Android device/AVD without fingerprint hardware to confirm Walletora opens directly without lock prompts and hides fingerprint settings.
