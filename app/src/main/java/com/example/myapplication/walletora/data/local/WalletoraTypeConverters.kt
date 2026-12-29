package com.example.myapplication.walletora.data.local

import androidx.room.TypeConverter
import com.example.myapplication.walletora.domain.model.*

class WalletoraTypeConverters {
    @TypeConverter fun fromAccountGroup(value: AccountGroup): String = value.name
    @TypeConverter fun toAccountGroup(value: String): AccountGroup = AccountGroup.valueOf(value)

    @TypeConverter fun fromAccountType(value: AccountType): String = value.name
    @TypeConverter fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter fun fromCardType(value: CardType): String = value.name
    @TypeConverter fun toCardType(value: String): CardType = CardType.valueOf(value)

    @TypeConverter fun fromCategoryType(value: CategoryType): String = value.name
    @TypeConverter fun toCategoryType(value: String): CategoryType = CategoryType.valueOf(value)

    @TypeConverter fun fromPaymentMethod(value: PaymentMethod): String = value.name
    @TypeConverter fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter fun fromTransactionType(value: TransactionType): String = value.name
    @TypeConverter fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter fun fromTransactionPurpose(value: TransactionPurpose): String = value.name
    @TypeConverter fun toTransactionPurpose(value: String): TransactionPurpose = TransactionPurpose.valueOf(value)

    @TypeConverter fun fromTransactionStatus(value: TransactionStatus): String = value.name
    @TypeConverter fun toTransactionStatus(value: String): TransactionStatus = TransactionStatus.valueOf(value)

    @TypeConverter fun fromPostingRole(value: PostingRole): String = value.name
    @TypeConverter fun toPostingRole(value: String): PostingRole = PostingRole.valueOf(value)

    @TypeConverter fun fromLoanDirection(value: LoanDirection): String = value.name
    @TypeConverter fun toLoanDirection(value: String): LoanDirection = LoanDirection.valueOf(value)

    @TypeConverter fun fromLoanStatus(value: LoanStatus): String = value.name
    @TypeConverter fun toLoanStatus(value: String): LoanStatus = LoanStatus.valueOf(value)

    @TypeConverter fun fromInstallmentPlanStatus(value: InstallmentPlanStatus): String = value.name
    @TypeConverter fun toInstallmentPlanStatus(value: String): InstallmentPlanStatus = InstallmentPlanStatus.valueOf(value)

    @TypeConverter fun fromInstallmentScheduleStatus(value: InstallmentScheduleStatus): String = value.name
    @TypeConverter fun toInstallmentScheduleStatus(value: String): InstallmentScheduleStatus = InstallmentScheduleStatus.valueOf(value)

    @TypeConverter fun fromRecurrenceFrequency(value: RecurrenceFrequency): String = value.name
    @TypeConverter fun toRecurrenceFrequency(value: String): RecurrenceFrequency = RecurrenceFrequency.valueOf(value)

    @TypeConverter fun fromBillOccurrenceStatus(value: BillOccurrenceStatus): String = value.name
    @TypeConverter fun toBillOccurrenceStatus(value: String): BillOccurrenceStatus = BillOccurrenceStatus.valueOf(value)

    @TypeConverter fun fromBudgetPeriod(value: BudgetPeriod): String = value.name
    @TypeConverter fun toBudgetPeriod(value: String): BudgetPeriod = BudgetPeriod.valueOf(value)

    @TypeConverter fun fromSavingsGoalStatus(value: SavingsGoalStatus): String = value.name
    @TypeConverter fun toSavingsGoalStatus(value: String): SavingsGoalStatus = SavingsGoalStatus.valueOf(value)

    @TypeConverter fun fromSavingsAllocationType(value: SavingsAllocationType): String = value.name
    @TypeConverter fun toSavingsAllocationType(value: String): SavingsAllocationType = SavingsAllocationType.valueOf(value)

    @TypeConverter fun fromReminderModuleType(value: ReminderModuleType): String = value.name
    @TypeConverter fun toReminderModuleType(value: String): ReminderModuleType = ReminderModuleType.valueOf(value)

    @TypeConverter fun fromThemeMode(value: ThemeMode): String = value.name
    @TypeConverter fun toThemeMode(value: String): ThemeMode = ThemeMode.valueOf(value)

    @TypeConverter fun fromDateFormatOption(value: DateFormatOption): String = value.name
    @TypeConverter fun toDateFormatOption(value: String): DateFormatOption = DateFormatOption.valueOf(value)

    @TypeConverter fun fromAutoLockDuration(value: AutoLockDuration): String = value.name
    @TypeConverter fun toAutoLockDuration(value: String): AutoLockDuration = AutoLockDuration.valueOf(value)
}
