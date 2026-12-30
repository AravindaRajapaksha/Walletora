package com.example.myapplication.walletora.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AccountGroup {
    ASSET,
    LIABILITY,
    RECEIVABLE,
    INCOME,
    EXPENSE,
    EQUITY,
}

@Serializable
enum class AccountType(val displayName: String, val group: AccountGroup, val isLiquidAsset: Boolean) {
    CASH_WALLET("Cash Wallet", AccountGroup.ASSET, true),
    SAVINGS("Savings Account", AccountGroup.ASSET, true),
    CURRENT("Current Account", AccountGroup.ASSET, true),
    DIGITAL_WALLET("Digital Wallet", AccountGroup.ASSET, true),
    OTHER_ASSET("Other Asset", AccountGroup.ASSET, true),
    CREDIT_CARD("Credit Card", AccountGroup.LIABILITY, false),
    SYSTEM_CONTROL("System Ledger", AccountGroup.EQUITY, false),
}

@Serializable
enum class CardType(val displayName: String) {
    DEBIT("Debit Card"),
    CREDIT("Credit Card"),
}

@Serializable
enum class CategoryType(val displayName: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
}

@Serializable
enum class PaymentMethod(val displayName: String) {
    CASH("Cash"),
    DEBIT_CARD("Debit Card"),
    CREDIT_CARD("Credit Card"),
    ONLINE_BANK_TRANSFER("Online Bank Transfer"),
    FRIEND_PAID("Paid by Friend"),
    OTHER("Other"),
}

@Serializable
enum class TransactionType(val displayName: String) {
    OPENING_BALANCE("Opening Balance"),
    EXPENSE("Expense"),
    ONLINE_PAYMENT("Online Bank Payment"),
    INCOME("Income"),
    INTERNAL_TRANSFER("Internal Transfer"),
    ATM_WITHDRAWAL("ATM Withdrawal"),
    CASH_DEPOSIT("Cash Deposit"),
    WALLET_TRANSFER("Wallet Transfer"),
    SAVINGS_DEPOSIT("Saved to Savings"),
    SAVINGS_WITHDRAWAL("Withdrawn from Savings"),
    SAVINGS_EXPENSE("Spent from Savings"),
    REFUND("Refund"),
    LOAN_GIVEN("Loan Given"),
    LOAN_RECEIVED("Loan Received"),
    LOAN_REPAYMENT_PAID("Loan Repayment Paid"),
    LOAN_REPAYMENT_RECEIVED("Loan Repayment Received"),
    EXISTING_DEBT_SETUP("Existing Debt Record"),
    CREDIT_CARD_REPAYMENT("Credit Card Repayment"),
    INSTALLMENT_PURCHASE("Installment Purchase"),
    EXISTING_INSTALLMENT_SETUP("Existing Installment Record"),
    INSTALLMENT_PAYMENT("Installment Payment"),
    RECURRING_BILL_PAYMENT("Recurring Bill Payment"),
    BALANCE_ADJUSTMENT("Balance Reconciliation"),
    REVERSAL("Reversal Entry"),
}

@Serializable
enum class TransactionPurpose(val displayName: String) {
    ORDINARY_EXPENSE("Ordinary Expense"),
    EARNED_INCOME("Earned Income"),
    INTERNAL_MOVEMENT("Internal Transfer"),
    DEBT_ORIGINATION("Debt / Loan"),
    DEBT_REPAYMENT("Debt Repayment"),
    INSTALLMENT_OBLIGATION("Installment"),
    BILL_SETTLEMENT("Bill Payment"),
    EXPENSE_REFUND("Expense Refund"),
    OPENING_OR_RECONCILIATION("Opening / Reconciliation"),
    CORRECTION_REVERSAL("Correction / Reversal"),
}

@Serializable
enum class TransactionStatus {
    POSTED,
    VOIDED,
    REVERSAL_ENTRY,
}

@Serializable
enum class PostingRole {
    PRINCIPAL,
    FEE,
    INTEREST,
    DOWN_PAYMENT,
    LIABILITY,
    RECEIVABLE,
    EQUITY,
    REFUND,
}

@Serializable
enum class LoanDirection(val displayName: String) {
    I_OWE("Money I Owe"),
    OWED_TO_ME("Money Owed To Me"),
}

@Serializable
enum class LoanStatus(val displayName: String) {
    ACTIVE("Active"),
    PARTIALLY_PAID("Partially Paid"),
    OVERDUE("Overdue"),
    SETTLED("Settled"),
}

@Serializable
enum class InstallmentPlanStatus(val displayName: String) {
    ACTIVE("Active"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
}

@Serializable
enum class InstallmentScheduleStatus(val displayName: String) {
    UPCOMING("Upcoming"),
    PARTIALLY_PAID("Partially Paid"),
    PAID("Paid"),
    OVERDUE("Overdue"),
}

@Serializable
enum class RecurrenceFrequency(val displayName: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    YEARLY("Yearly"),
    CUSTOM_DAYS("Custom Interval"),
}

@Serializable
enum class BillOccurrenceStatus(val displayName: String) {
    PENDING("Pending"),
    PARTIALLY_PAID("Partially Paid"),
    PAID("Paid"),
    OVERDUE("Overdue"),
    SKIPPED("Skipped"),
}

@Serializable
enum class BudgetPeriod(val displayName: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
}

@Serializable
enum class SavingsGoalStatus(val displayName: String) {
    ACTIVE("Active"),
    COMPLETED("Completed"),
    ARCHIVED("Archived"),
}

@Serializable
enum class SavingsAllocationType(val displayName: String) {
    VIRTUAL_RESERVATION("Virtual Reservation"),
    ACCOUNT_TRANSFER("Account Transfer"),
    SEPARATE_RESERVE("Separate Savings Reserve"),
}

@Serializable
enum class SavingsGoalMode(val displayName: String, val description: String) {
    SEPARATE_RESERVE(
        "Separate Savings (Piggy Bank / Jar)",
        "Kept completely separate from your Bank & Cash account balances",
    ),
    VIRTUAL_RESERVATION(
        "Virtual Reservation",
        "Earmarked inside your existing liquid account balances",
    ),
    LINKED_ACCOUNT_TRANSFER(
        "Linked Savings Account",
        "Transfers money into an existing account from your Accounts list",
    ),
}

@Serializable
enum class ReminderModuleType(val displayName: String, val description: String) {
    KOKO_INSTALLMENTS("KOKO & Installments", "Reminders before installment due dates"),
    LOANS("Personal Loans", "Reminders for upcoming loan repayments"),
    RECURRING_BILLS("Recurring Bills", "Reminders before recurring bills are due"),
    BUDGET_THRESHOLDS("Budget Thresholds", "Alerts at 50%, 80%, and 100% budget usage"),
    DAILY_EXPENSE("Daily Recording", "Optional evening reminder to log daily expenses"),
    BACKUP_REMINDER("Local Backup", "Periodic reminder to save an encrypted backup"),
}

@Serializable
enum class WorkspaceMode(val displayName: String) {
    PERSONAL("Personal Workspace"),
    PRACTICE("Practice Mode"),
}

@Serializable
enum class ThemeMode(val displayName: String, val description: String) {
    LIGHT("Light Mode", "Always use Electric Indigo light appearance"),
    DARK("Dark Mode", "Always use Electric Indigo dark appearance"),
    SYSTEM("System Default", "Match Device Theme"),
}

@Serializable
enum class DateFormatOption(val pattern: String, val displayName: String) {
    DD_MMM_YYYY("dd MMM yyyy", "29 Dec 2026"),
    YYYY_MM_DD("yyyy-MM-dd", "2026-12-29"),
    DD_MM_YYYY("dd/MM/yyyy", "29/12/2026"),
}

@Serializable
enum class AutoLockDuration(val seconds: Long, val displayName: String) {
    IMMEDIATE(0L, "Immediately"),
    THIRTY_SECONDS(30L, "After 30 seconds"),
    ONE_MINUTE(60L, "After 1 minute"),
    FIVE_MINUTES(300L, "After 5 minutes"),
    FIFTEEN_MINUTES(900L, "After 15 minutes"),
    ;

    companion object {
        val supportedOptions: List<AutoLockDuration> = listOf(
            IMMEDIATE,
            THIRTY_SECONDS,
            ONE_MINUTE,
            FIVE_MINUTES,
        )
    }
}

@Serializable
enum class ReportDateRangePreset(val displayName: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This Week"),
    LAST_WEEK("Last Week"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    THIS_YEAR("This Year"),
    CUSTOM("Custom"),
}

object SystemAccountIds {
    const val OPENING_EQUITY = "SYS_OPENING_EQUITY"
    const val INCOME = "SYS_INCOME"
    const val EXPENSE = "SYS_EXPENSE"
    const val REFUND = "SYS_REFUND"
    const val LOANS_RECEIVABLE = "SYS_LOANS_RECEIVABLE"
    const val LOANS_PAYABLE = "SYS_LOANS_PAYABLE"
    const val INSTALLMENTS_PAYABLE = "SYS_INSTALLMENTS_PAYABLE"
    const val SAVINGS_RESERVE = "SYS_SAVINGS_RESERVE"
    const val DEFAULT_CASH_WALLET = "CASH_WALLET_DEFAULT"
}
