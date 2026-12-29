package com.example.myapplication.walletora.ui.navigation

object WalletoraRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val ACCOUNTS = "accounts"
    const val REPORTS = "reports"
    const val MORE = "more"

    // Detail & Entry Screens
    const val ACCOUNT_DETAIL = "account_detail/{accountId}"
    fun accountDetail(accountId: String) = "account_detail/$accountId"

    const val ADD_ACCOUNT = "add_account?initialType={initialType}"
    fun addAccount(initialType: String = "SAVINGS") = "add_account?initialType=$initialType"

    const val EDIT_ACCOUNT = "edit_account/{accountId}"
    fun editAccount(accountId: String) = "edit_account/$accountId"

    const val ADD_EXPENSE = "add_expense?templateId={templateId}&duplicateTxId={duplicateTxId}&multiple={multiple}"
    fun addExpense(
        templateId: String? = null,
        duplicateTxId: String? = null,
        multiple: Boolean = false,
    ): String {
        val params = buildList {
            if (!templateId.isNullOrBlank()) add("templateId=$templateId")
            if (!duplicateTxId.isNullOrBlank()) add("duplicateTxId=$duplicateTxId")
            if (multiple) add("multiple=true")
        }
        return if (params.isEmpty()) "add_expense" else "add_expense?${params.joinToString("&")}"
    }

    const val PAYMENTS_AND_TRANSFERS = "payments_and_transfers"
    const val CARD_PAYMENT = "card_payment"
    const val KOKO_PAYMENT = "koko_payment"
    const val ONLINE_TRANSFER = "online_transfer"
    const val ADD_INCOME = "add_income"
    const val TRANSFER_MONEY = "transfer_money?mode={mode}"
    fun transferMoney(mode: String = "INTERNAL_TRANSFER") = "transfer_money?mode=$mode"

    const val ADD_REFUND = "add_refund"
    const val TRANSACTION_HISTORY = "transaction_history"
    const val TRANSACTION_DETAIL = "transaction_detail/{txId}"
    fun transactionDetail(txId: String) = "transaction_detail/$txId"

    const val LOANS = "loans"
    const val KOKO_INSTALLMENTS = "koko_installments"
    const val RECURRING_BILLS = "recurring_bills"
    const val CALENDAR = "calendar"
    const val BUDGETS = "budgets"
    const val SAVINGS_GOALS = "savings_goals"
    const val CATEGORIES = "categories"
    const val RECIPIENTS = "recipients"
    const val TEMPLATES = "templates"
    const val RECEIPT_GALLERY = "receipt_gallery"
    const val SETTINGS = "settings"
    const val APPEARANCE = "appearance"
}
