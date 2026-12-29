package com.example.myapplication.walletora.domain.model

data class BankPreset(
    val name: String,
    val shortCode: String,
    val defaultColorHex: Long,
)

data class InstallmentProviderPreset(
    val name: String,
    val defaultInstallmentCount: Int,
    val defaultIntervalDays: Int,
    val colorHex: Long,
)

data class CategoryPreset(
    val id: String,
    val name: String,
    val type: CategoryType,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Int,
)

object WalletoraPresets {
    val sriLankanBanks: List<BankPreset> = listOf(
        BankPreset("Bank of Ceylon (BOC)", "BOC", 0xFF9A6B00),
        BankPreset("People's Bank", "PB", 0xFF9E2A2B),
        BankPreset("Sampath Bank", "SAMPATH", 0xFFB85A17),
        BankPreset("Commercial Bank", "COMBANK", 0xFF144B8A),
        BankPreset("Hatton National Bank (HNB)", "HNB", 0xFF1B4F72),
        BankPreset("National Savings Bank (NSB)", "NSB", 0xFF8C5319),
        BankPreset("Seylan Bank", "SEYLAN", 0xFF7B1E3A),
        BankPreset("NDB Bank", "NDB", 0xFF2E4057),
        BankPreset("DFCC Bank", "DFCC", 0xFF7A283B),
        BankPreset("Nations Trust Bank", "NTB", 0xFF3E3A63),
        BankPreset("Pan Asia Bank", "PABC", 0xFF1E6B52),
        BankPreset("Other / Custom Bank", "BANK", 0xFF3730A3),
    )

    val installmentProviders: List<InstallmentProviderPreset> = listOf(
        InstallmentProviderPreset("KOKO", 3, 30, 0xFF3730A3),
        InstallmentProviderPreset("Mintpay", 3, 30, 0xFF6366F1),
        InstallmentProviderPreset("Bank 0% Installment", 6, 30, 0xFF2563EB),
        InstallmentProviderPreset("Custom Provider", 3, 30, 0xFF60657D),
    )

    val cardNetworks: List<String> = listOf("Visa", "Mastercard", "LankaPay / JCB", "Amex", "Other")

    val accountColorPalette: List<Long> = listOf(
        0xFF3730A3,
        0xFF6366F1,
        0xFF144B8A,
        0xFF0D9488,
        0xFF15803D,
        0xFF7B1E3A,
        0xFF9E2A2B,
        0xFFB85A17,
        0xFF9A6B00,
        0xFF475569,
    )

    val defaultCategories: List<CategoryPreset> = listOf(
        // 16 Default Expense Categories
        CategoryPreset("cat_exp_food", "Food & Dining", CategoryType.EXPENSE, "restaurant", 0xFFD97706, 1),
        CategoryPreset("cat_exp_transport", "Transport", CategoryType.EXPENSE, "directions_bus", 0xFF2563EB, 2),
        CategoryPreset("cat_exp_groceries", "Groceries", CategoryType.EXPENSE, "shopping_cart", 0xFF059669, 3),
        CategoryPreset("cat_exp_shopping", "Shopping", CategoryType.EXPENSE, "shopping_bag", 0xFF7C3AED, 4),
        CategoryPreset("cat_exp_mobile", "Mobile & Data", CategoryType.EXPENSE, "smartphone", 0xFF0891B2, 5),
        CategoryPreset("cat_exp_utilities", "Utility Bills", CategoryType.EXPENSE, "bolt", 0xFFCA8A04, 6),
        CategoryPreset("cat_exp_education", "Education", CategoryType.EXPENSE, "school", 0xFF4F46E5, 7),
        CategoryPreset("cat_exp_health", "Health", CategoryType.EXPENSE, "medical_services", 0xFFDC2626, 8),
        CategoryPreset("cat_exp_entertainment", "Entertainment", CategoryType.EXPENSE, "movie", 0xFFDB2777, 9),
        CategoryPreset("cat_exp_subscriptions", "Subscriptions", CategoryType.EXPENSE, "subscriptions", 0xFF6366F1, 10),
        CategoryPreset("cat_exp_family", "Family", CategoryType.EXPENSE, "family_restroom", 0xFF0D9488, 11),
        CategoryPreset("cat_exp_gifts", "Gifts", CategoryType.EXPENSE, "card_giftcard", 0xFFE11D48, 12),
        CategoryPreset("cat_exp_work", "Work", CategoryType.EXPENSE, "work", 0xFF475569, 13),
        CategoryPreset("cat_exp_travel", "Travel", CategoryType.EXPENSE, "flight", 0xFF0284C7, 14),
        CategoryPreset("cat_exp_personal", "Personal Care", CategoryType.EXPENSE, "spa", 0xFF9333EA, 15),
        CategoryPreset("cat_exp_other", "Other", CategoryType.EXPENSE, "category", 0xFF64748B, 16),

        // 7 Default Income Categories
        CategoryPreset("cat_inc_salary", "Salary", CategoryType.INCOME, "payments", 0xFF15803D, 101),
        CategoryPreset("cat_inc_freelance", "Freelance Income", CategoryType.INCOME, "laptop", 0xFF0D9488, 102),
        CategoryPreset("cat_inc_business", "Business Income", CategoryType.INCOME, "store", 0xFF1B5FB8, 103),
        CategoryPreset("cat_inc_bonus", "Bonus", CategoryType.INCOME, "stars", 0xFF0D9488, 104),
        CategoryPreset("cat_inc_gifts", "Gifts Received", CategoryType.INCOME, "redeem", 0xFF7C3AED, 105),
        CategoryPreset("cat_inc_interest", "Interest", CategoryType.INCOME, "savings", 0xFF0891B2, 106),
        CategoryPreset("cat_inc_other", "Other Income", CategoryType.INCOME, "attach_money", 0xFF475569, 107),
    )

    /**
     * Quick daily expense presets mapped cleanly to existing default categories.
     * Never contain fabricated transaction amounts — each tapped preset creates an editable
     * row with an empty amount for user entry.
     */
    val defaultExpenseQuickPresets: List<ExpenseQuickPreset> = listOf(
        ExpenseQuickPreset("Transport", "cat_exp_transport", "directions_bus"),
        ExpenseQuickPreset("Bus Fare", "cat_exp_transport", "directions_bus"),
        ExpenseQuickPreset("Train Fare", "cat_exp_transport", "directions_bus"),
        ExpenseQuickPreset("Food", "cat_exp_food", "restaurant"),
        ExpenseQuickPreset("Breakfast", "cat_exp_food", "restaurant"),
        ExpenseQuickPreset("Lunch", "cat_exp_food", "restaurant"),
        ExpenseQuickPreset("Dinner", "cat_exp_food", "restaurant"),
        ExpenseQuickPreset("Tea & Snacks", "cat_exp_food", "coffee"),
        ExpenseQuickPreset("Mobile Card", "cat_exp_mobile", "smartphone"),
        ExpenseQuickPreset("Data Package", "cat_exp_mobile", "smartphone"),
        ExpenseQuickPreset("Groceries", "cat_exp_groceries", "shopping_cart"),
        ExpenseQuickPreset("Shopping", "cat_exp_shopping", "shopping_bag"),
        ExpenseQuickPreset("Bills", "cat_exp_utilities", "bolt"),
        ExpenseQuickPreset("Medicine", "cat_exp_health", "medical_services"),
        ExpenseQuickPreset("Education", "cat_exp_education", "school"),
        ExpenseQuickPreset("Entertainment", "cat_exp_entertainment", "movie"),
        ExpenseQuickPreset("Personal Care", "cat_exp_personal", "spa"),
        ExpenseQuickPreset("Gifts", "cat_exp_gifts", "card_giftcard"),
        ExpenseQuickPreset("Other", "cat_exp_other", "category"),
    )
}

data class ExpenseQuickPreset(
    val label: String,
    val categoryId: String,
    val iconKey: String,
)
