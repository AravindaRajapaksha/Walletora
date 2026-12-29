# Walletora — Database Schema (Room v2, SQLCipher AES-256)

## 1. Double-Entry Ledger Model
Every financial event writes one `transaction_headers` row and two or more `ledger_postings` rows inside a single atomic Room database transaction.

### Sign Convention
- **Debit**: `amountMinor > 0`
- **Credit**: `amountMinor < 0`
- **Strict Invariant**: For every `TransactionHeader`, `SUM(ledger_postings.amountMinor) == 0L`.

### System Control Accounts (seeded in `accounts` with `isSystem = true`)
| Account ID | Group | Normal Balance | Purpose |
|---|---|---|---|
| `SYS_OPENING_EQUITY` | `EQUITY` | Credit (-) | Offsets opening balances, pre-Walletora debts/installments, and balance reconciliations |
| `SYS_INCOME` | `INCOME` | Credit (-) | Earned income recognition (`Earned Income = -SUM(postings)`) |
| `SYS_EXPENSE` | `EXPENSE` | Debit (+) | Ordinary expense, installment purchase expense, credit card expense, interest & fees |
| `SYS_REFUND` | `EXPENSE` | Credit (-) | Contra-expense for refunds (reduces net expense without inflating earned income) |
| `SYS_LOANS_RECEIVABLE` | `RECEIVABLE` | Debit (+) | Money owed to the user (excluded from liquid cash) |
| `SYS_LOANS_PAYABLE` | `LIABILITY` | Credit (-) | Money the user owes on personal loans |
| `SYS_INSTALLMENTS_PAYABLE` | `LIABILITY` | Credit (-) | Remaining KOKO and custom installment obligations |

### User Accounts (`isSystem = false`)
- **Liquid Assets** (`SAVINGS`, `CURRENT`, `DIGITAL_WALLET`, `CASH_WALLET`, `OTHER_ASSET`): Balance = `SUM(amountMinor)`. Included in Total Available Money (when active/unarchived).
- **Credit Card Liabilities** (`CREDIT_CARD`): Debt = `-SUM(amountMinor)`, Available Credit = `creditLimitMinor - debt`. Never included in Total Available Money.

## 2. Entity Inventory (22 Tables)
1. `user_profile` — Single-row profile (display name, default currency, week start day, onboarding completed flag, timestamps).
2. `app_settings` — Persisted settings mirror (theme mode, date format, hide balances default, safe-to-spend horizon days, app lock config, auto-lock seconds, screenshot protection, last backup metadata).
3. `accounts` — Bank, cash, digital wallet, credit card, and system ledger accounts (bank preset/name, nickname, type, group, currency, masked ending, color hex, credit limit, statement/due days, manual statement/min payment, archived flag, system flag).
4. `cards` — Debit & credit cards linked to an `accountId` (card nickname, card type, optional network, optional last 4 digits, color hex, archived flag). Never stores full PAN, CVV, PIN, or credentials.
5. `categories` — Expense and income categories (name, type, icon key, color hex, default flag, archived flag, sort order).
6. `transaction_headers` — Central ledger journal headers (UUID `id`, unique `idempotencyKey`, `type`, `purpose`, `paymentMethod`, `status` [`POSTED`, `VOIDED`, `REVERSAL_ENTRY`], `occurredAtMillis`, `merchantOrRecipient`, `senderName`, `receiverBankName`, `receiverAccountEnding`, `referenceNumber`, `notes`, `categoryId`, `linkedCardId`, `recipientId`, `relatedEntityType`, `relatedEntityId`, `reversesTransactionId`, `supersedesTransactionId`, indexed nullable `batchId` [added in v2], `createdAtMillis`, `updatedAtMillis`).
7. `ledger_postings` — Double-entry posting lines (UUID `id`, FK `transactionId`, FK `accountId`, signed `amountMinor`, `postingRole`, optional `categoryId`, `relatedEntityType`, `relatedEntityId`).
8. `recipients` — Saved online bank transfer recipients (name, bank name, masked account ending, default category, notes, archived flag).
9. `transaction_templates` — Reusable favourite quick-entry templates (name, type, amount, category, payment method, account, merchant, notes, favourite flag, usage count).
10. `attachments` — Encrypted local receipts/PDFs (linked `transactionId` / `entityType` / `entityId`, display file name, relative encrypted path, MIME type, size bytes, SHA-256 checksum).
11. `loans` — Personal debts (`I_OWE`, `OWED_TO_ME`), counterparty, loan type, principal, existing pre-install flag, loan/due dates, preferred account, status (`ACTIVE`, `PARTIALLY_PAID`, `OVERDUE`, `SETTLED`), initial transaction ID.
12. `loan_repayments` — Individual repayment entries linked to `loanId` and `transactionId` (principal, interest, fee, account, date, reversed flag).
13. `installment_plans` — KOKO & custom installment plans (provider, merchant, product, total, down payment, financed amount, existing flag, preferred account, category, status, initial transaction ID).
14. `installment_schedules` — Individual due installments per plan (installment number, due date, expected amount, fee amount, paid amount, status).
15. `installment_payments` — Actual installment payment records linked to `planId`, `scheduleId`, and `transactionId`.
16. `recurring_bills` — Recurring bills, subscriptions, and expected recurring income schedules (name, category, expected amount, variable flag, frequency, custom interval days, month-day anchor, next due date, preferred account, reminder lead days, `isExpectedIncome` flag, archived flag).
17. `bill_occurrences` — Generated per-due-date occurrences with `UNIQUE(billId, dueDateMillis)` preventing duplicate schedules, tracking `expectedAmountMinor`, `actualPaidAmountMinor`, `status`, and `linkedTransactionId`.
18. `budgets` — Overall or category budgets (name, nullable `categoryId`, period `DAILY`/`WEEKLY`/`MONTHLY`, limit, thresholds CSV, last notified threshold & period key for deduplication, archived flag).
19. `savings_goals` — Savings goals (name, target amount, target date, icon, color, optional `linkedAccountId`, `isVirtualReservation`, status).
20. `savings_allocations` — Contributions (+) and withdrawals (-) against a `goalId`, referencing optional `linkedTransactionId` when backed by a real account transfer.
21. `reminder_preferences` — Per-module notification preferences (enabled, lead days CSV, preferred time, `showAmountsOnLockScreen = false`).
22. `audit_events` — Append-only audit log of reconciliations, edits, voids, restores, and resets.

## 3. Versioning & Migrations
- Schema JSON is exported to `app/schemas/com.example.myapplication.walletora.data.local.WalletoraDatabase/` via KSP (`1.json`, `2.json`).
- `fallbackToDestructiveMigration()` is strictly forbidden.
- **v1 -> v2 (`WalletoraDatabase.MIGRATION_1_2`)**:
  - `ALTER TABLE transaction_headers ADD COLUMN batchId TEXT DEFAULT NULL`
  - `CREATE INDEX IF NOT EXISTS index_transaction_headers_batchId ON transaction_headers(batchId)`
  - Non-destructive: preserves 100% of existing accounts, transactions, postings, loans, KOKO plans, bills, budgets, goals, and attachments with `batchId = NULL` for legacy rows. Verified via automated migration test (`DailyFinanceWorkflowAndNavigationTest.roomMigration_v1ToV2_preservesExistingAccountsTransactionsAndBalancesIntact`) and live SQLCipher upgrade on Samsung SM-G990B2.

## 4. Physical Workspace Database Isolation (Phase 13)
Walletora maintains two physically separate SQLCipher AES-256 Room v2 databases sharing identical schema & ledger invariants without mixing rows:
- **Personal Workspace Database:** `walletora_ledger.db` (paired with `filesDir/attachments/`) — authoritative user financial records, encrypted backups, and local reminders.
- **Practice Workspace Database:** `walletora_practice_ledger.db` (paired with `filesDir/attachments_practice/`) — isolated Practice Mode sandbox populated only when the user explicitly interacts with Practice Mode or clicks `Load Sample Data`. Clearing Practice Mode data wipes `walletora_practice_ledger.db` and `attachments_practice/` only and never touches `walletora_ledger.db`.

