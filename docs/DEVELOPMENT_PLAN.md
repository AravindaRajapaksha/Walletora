# Walletora — Development Plan

## Execution Phases

### Phase 1: Foundation, Design System & Project Documentation
- Preserve existing Android Studio project identity (`com.example.myapplication`, AGP 9.5.3, Gradle 9.6.0, SDK 29–37).
- Configure Kotlin Compose, Material 3, Navigation Compose, Room 2.8 + KSP, SQLCipher 4.22, DataStore, WorkManager, Biometric, SplashScreen, and test libraries.
- Configure offline-first manifest (no `INTERNET` permission, `allowBackup="false"`, restrictive backup/data extraction rules, `FileProvider`, boot receiver).
- Create Walletora vector launcher icon, splash screen, design tokens, and light/dark `WalletoraTheme`.
- Create full project documentation suite under `docs/`.

### Phase 2: Database & Double-Entry Financial Ledger Engine
- Implement all 22 Room entities, indexes, foreign keys, DAOs, and `WalletoraDatabase` with SQLCipher Keystore-wrapped passphrase support.
- Implement `Money` exact minor-unit parser/formatter, `FinancialLedgerEngine`, `RecurrenceDateCalculator`, `InstallmentScheduleCalculator`, `SafeToSpendCalculator`, and `ReportingCalculator`.
- Implement and execute automated tests covering Financial Accuracy Scenarios A–I plus edit, void, reversal, duplicate save, insufficient funds, same-account transfer, decimal rounding, refunds, fees, month-end/leap-year schedules, and database persistence.

### Phase 3: Onboarding, Accounts, Cards, Cash Wallet & Core Transactions
- Build polished 3-screen onboarding + initial setup (zero default cash wallet, optional bank account, optional app lock, skip support).
- Build Accounts & Cards screens (Sri Lankan bank presets, multiple debit cards per bank, credit card liability management, account detail, balance reconciliation, archive/restore with non-zero balance guard).
- Build Add Expense (quick + full), Online Bank Transaction (saved recipients, fee, purpose), Add Income, Internal Transfer / ATM Withdrawal / Cash Deposit, and Refund screens with validation, duplicate guard, and post-save Undo reversal.

### Phase 4: Home Dashboard, Transaction History, Search & Master Data
- Build Home Dashboard (contextual greeting, hide-balance toggle, hero balance card, bank/cash split, monthly cash flow, safe-to-spend pill, quick actions, account cards, today's activity, upcoming payments, local data-backed insights).
- Build Transaction History & Search (date-grouped lazy list, search, multi-filter, sort) and Transaction Detail (edit, duplicate draft, void/reverse, related links, summary share).
- Build Categories, Saved Recipients, and Transaction Templates management screens.

### Phase 5: Loans, Credit Cards, KOKO Installments, Recurring Bills & Calendar
- Build Personal Loans & Debts module (Money I Owe / Money Owed To Me, existing pre-install debts, partial/full repayments, interest/fees).
- Build KOKO & Installments module (KOKO preset + custom providers, new vs existing plans, auto/manual unequal schedule editor, partial/early payment, fees, reminder options).
- Build Recurring Bills & Expected Income module (occurrence generation, confirm/partial/skip, variable amounts, never auto-deducts).
- Build Financial Calendar (month grid with subtle indicators, day drill-down, upcoming queue).

### Phase 6: Reports, Charts, Budgets, Savings Goals, Safe-to-Spend & Exports
- Build Reports & Analytics screen (date presets + custom range, full accounting summary, custom Compose Canvas Donut/Bar/Line/Balance charts, multi-facet filters, Account/Cash/Loan/Installment statements).
- Implement real PDF (`PdfDocument`), CSV, and Excel-compatible XLSX (OOXML) exporters with SAF/FileProvider sharing.
- Build Budgets (Overall & Category, Daily/Weekly/Monthly, 50/80/100% indicators) and Savings Goals (virtual reservations vs linked account transfers with available-funds validation).

### Phase 7: Attachments, Reminders, Security & Encrypted Backup/Restore
- Build encrypted app-private receipt image & PDF attachment store + Receipt Gallery.
- Build WorkManager local reminder scheduler + boot/time-change receiver + lock-screen private notifications.
- Build Biometric / Device Credential + salted PBKDF2 PIN app lock, auto-lock timeout, `FLAG_SECURE` toggle, Settings screen, and Protected Reset-All-Data flow.
- Build `.walletora` AES-256-GCM password-protected backup & atomic restore with integrity validation, recovery snapshot, and backup/restore automated tests.

### Phase 8: Refinement, Verification, Testing & Final Build
- Run full unit test suite (`testDebugUnitTest`), Android Lint (`lintDebug`), and build (`assembleDebug`).
- Deploy and test on connected Android device (Samsung SM-G990B2, API 36), inspect live UI, capture verification screenshots, run end-to-end checks, fix any issues, and update `IMPLEMENTATION_STATUS.md` and `TEST_REPORT.md`.
