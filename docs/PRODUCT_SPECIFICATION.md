# Walletora — Product Specification

## 1. Overview
- **Product Name**: Walletora
- **Tagline**: *Your money. Your control.*
- **Platform**: Native Android (Kotlin, Jetpack Compose, Material 3)
- **Application ID**: `com.example.myapplication` (preserved from existing Android Studio project)
- **Language**: English
- **Default Currency**: LKR (Sri Lankan Rupees), integer minor units (`1 LKR = 100 cents`)
- **Default Time Zone**: Device local time zone (designed for `Asia/Colombo` and portable across zones)
- **Operating Mode**: 100% offline-first, single-user, zero internet permission, zero remote servers, zero analytics/ads.

## 2. Core Financial Principles
1. **Manual Recording Clarity**: All balances represent user-recorded amounts and are explicitly distinguished from live bank balances.
2. **Single Authoritative Ledger**: Every balance, report, chart, budget progress, credit utilization, loan outstanding, and installment schedule derives from one balanced double-entry ledger.
3. **Exact Integer Arithmetic**: All monetary calculations use 64-bit integer minor units (`Long`). No floating-point (`Float`/`Double`) arithmetic is used for authoritative money values.
4. **No Double Counting**:
   - Internal transfers and ATM withdrawals never count as expenses.
   - Borrowing or lending principal never counts as earned income or ordinary expense.
   - Installment and credit card principal repayments never double-count the purchase expense.
   - Credit limits and loan receivables are never counted as available liquid cash.
   - Virtual savings reservations never fabricate new money or exceed eligible liquid funds silently.
5. **Non-Destructive Auditability**: Editing or voiding transactions creates balanced reversal/superseding journal entries and records audit events while updating all linked debts, installments, and bill occurrences atomically.

## 3. Functional Modules
- **Onboarding & Initial Setup**: 3-step welcome/privacy flow, optional display name, currency, theme, initial cash wallet balance (defaults to `0.00` — never pre-populated with fake money), optional first bank account, optional biometric/device-credential app lock.
- **Home Dashboard**: Contextual greeting, balance visibility toggle, total available liquid money, bank vs cash split, monthly income/expense/net cash flow, estimated safe-to-spend, quick actions, interactive account cards, today's financial activity, upcoming/overdue payments, and data-backed local insights.
- **Accounts & Cards**: Unlimited bank/cash/digital wallet accounts with Sri Lankan bank presets (BOC, People's Bank, Sampath, Commercial, HNB, NSB, Seylan, NDB, DFCC, NTB, Pan Asia, Custom), multiple debit cards linked to one account without duplicating balance, separate credit card liability accounts, balance reconciliation, statements, archive/restore with non-zero balance guard.
- **Cash Wallet**: Physical cash wallet(s), ATM withdrawals (with optional separate ATM fee expense), cash deposits, cash expenses/income, wallet-to-wallet transfers, balance adjustments.
- **Transaction Engine & Entry Flows**:
  - Quick & Full Expense Entry with templates, recent categories, inline validation, duplicate-save guard, and post-save undo reversal.
  - Dedicated Online Bank Transfer screen with saved recipients, receiver bank/account ending, separate fee posting, and explicit purpose selection (External Expense, Internal Transfer, Loan Given).
  - Income Management with categories and recurring expected income schedules (manual confirmation required).
  - Refunds (contra-expense without inflating earned income).
- **Personal Loans & Debts**: Money I Owe and Money Owed To Me, new vs pre-existing debts (without altering current cash), partial repayments, full settlement, separate interest/fees, overdue state, repayment history.
- **KOKO & Installments**: KOKO preset + custom providers, new purchase vs existing plan, automatic & editable unequal schedules, down payments, partial/early repayments, fees, reminder preferences (7/3/1/0 days before).
- **Credit Card Management**: Separate liability tracking, credit limit, current debt, available credit, statement/due dates, manual statement/minimum payment entry, repayments without double expense.
- **Recurring Bills & Subscriptions**: Weekly/Monthly/Quarterly/Yearly/Custom intervals, variable amounts, month-end & leap-year date math, generated occurrences with Pending/Partially Paid/Paid/Overdue/Skipped states, manual confirmation only.
- **Financial Calendar**: Month view with subtle visual event indicators, day activity drill-down, upcoming payments queue, quick payment confirmation.
- **Reports, Charts & Exports**: Date range presets + custom range (Monday default week start), Financial Summary, Expense/Income/Merchant/Account/Payment Method/Loan/Installment breakdowns, native Canvas Donut/Bar/Line/Balance charts, and real PDF (`PdfDocument`), CSV, and Excel-compatible XLSX (OOXML) exports via SAF/FileProvider.
- **Budgets & Savings Goals**: Overall and category budgets (Daily/Weekly/Monthly) with 50%/80%/100% deduplicated threshold alerts; Savings Goals distinguishing virtual reservations from linked account transfers with eligible-funds guards.
- **Safe-to-Spend Estimate**: `Available Liquid Balance - Unpaid Commitments (configurable horizon, default 30 days) - Active Virtual Savings Reservations`, clearly labeled as an estimate and allowing negative projected shortages.
- **History, Search & Receipts**: Date-grouped lazy transaction list, multi-facet filtering/sorting, transaction detail (edit, duplicate draft, void/reverse, share summary), encrypted app-private receipt image/PDF attachments via system photo/document picker.
- **Security, Reminders & Encrypted Backup**: SQLCipher at-rest DB encryption backed by Android Keystore, AES-256-GCM encrypted attachments, Biometric/Device Credential + salted PBKDF2 PIN app lock, configurable auto-lock, `FLAG_SECURE` screenshot protection, WorkManager local reminders (reboot/timezone resilient, lock-screen private), and password-protected AES-256-GCM `.walletora` portable backup & atomic restore.
