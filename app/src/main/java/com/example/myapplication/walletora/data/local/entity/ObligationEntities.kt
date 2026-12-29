package com.example.myapplication.walletora.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.myapplication.walletora.domain.model.BillOccurrenceStatus
import com.example.myapplication.walletora.domain.model.InstallmentPlanStatus
import com.example.myapplication.walletora.domain.model.InstallmentScheduleStatus
import com.example.myapplication.walletora.domain.model.LoanDirection
import com.example.myapplication.walletora.domain.model.LoanStatus
import com.example.myapplication.walletora.domain.model.RecurrenceFrequency
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "loans",
    indices = [
        Index(value = ["direction", "status"]),
        Index(value = ["dueDateMillis"]),
    ],
)
data class LoanEntity(
    @PrimaryKey val id: String,
    val direction: LoanDirection,
    val counterpartyName: String,
    val loanType: String = "Personal",
    val principalMinor: Long,
    val isExistingPreInstall: Boolean = false,
    val loanDateMillis: Long,
    val dueDateMillis: Long? = null,
    val preferredAccountId: String? = null,
    val reminderEnabled: Boolean = true,
    val notes: String? = null,
    val status: LoanStatus = LoanStatus.ACTIVE,
    val initialTransactionId: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "loan_repayments",
    foreignKeys = [
        ForeignKey(
            entity = LoanEntity::class,
            parentColumns = ["id"],
            childColumns = ["loanId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["loanId"]),
        Index(value = ["transactionId"]),
    ],
)
data class LoanRepaymentEntity(
    @PrimaryKey val id: String,
    val loanId: String,
    val principalPaidMinor: Long,
    val interestMinor: Long = 0L,
    val feeMinor: Long = 0L,
    val accountId: String,
    val transactionId: String,
    val paidAtMillis: Long,
    val notes: String? = null,
    val isReversed: Boolean = false,
    val createdAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "installment_plans",
    indices = [
        Index(value = ["status"]),
        Index(value = ["providerName"]),
    ],
)
data class InstallmentPlanEntity(
    @PrimaryKey val id: String,
    val providerName: String, // e.g., KOKO or custom
    val merchantName: String,
    val productName: String,
    val totalPurchaseAmountMinor: Long,
    val downPaymentMinor: Long = 0L,
    val financedPrincipalMinor: Long,
    val purchaseDateMillis: Long,
    val isExistingPreInstall: Boolean = false,
    val preferredAccountId: String? = null,
    val categoryId: String? = null,
    val reminderLeadDaysCsv: String = "7,3,1,0",
    val notes: String? = null,
    val status: InstallmentPlanStatus = InstallmentPlanStatus.ACTIVE,
    val initialTransactionId: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "installment_schedules",
    foreignKeys = [
        ForeignKey(
            entity = InstallmentPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["planId", "installmentNumber"], unique = true),
        Index(value = ["dueDateMillis", "status"]),
    ],
)
data class InstallmentScheduleEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val installmentNumber: Int,
    val dueDateMillis: Long,
    val expectedAmountMinor: Long,
    val feeAmountMinor: Long = 0L,
    val paidAmountMinor: Long = 0L,
    val status: InstallmentScheduleStatus = InstallmentScheduleStatus.UPCOMING,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "installment_payments",
    foreignKeys = [
        ForeignKey(
            entity = InstallmentPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = InstallmentScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["planId"]),
        Index(value = ["scheduleId"]),
        Index(value = ["transactionId"]),
    ],
)
data class InstallmentPaymentEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val scheduleId: String,
    val principalPaidMinor: Long,
    val feePaidMinor: Long = 0L,
    val accountId: String,
    val transactionId: String,
    val paidAtMillis: Long,
    val notes: String? = null,
    val isReversed: Boolean = false,
    val createdAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "recurring_bills",
    indices = [
        Index(value = ["isArchived", "isExpectedIncome"]),
        Index(value = ["nextDueDateMillis"]),
    ],
)
data class RecurringBillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String? = null,
    val expectedAmountMinor: Long,
    val isVariableAmount: Boolean = false,
    val frequency: RecurrenceFrequency,
    val customIntervalDays: Int? = null,
    val dayOfMonthAnchor: Int? = null, // Preserves e.g. 31st across short months / leap years
    val nextDueDateMillis: Long,
    val preferredAccountId: String? = null,
    val reminderLeadDaysCsv: String = "3,1,0",
    val isExpectedIncome: Boolean = false,
    val notes: String? = null,
    val isArchived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "bill_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = RecurringBillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["billId", "dueDateMillis"], unique = true),
        Index(value = ["dueDateMillis", "status"]),
        Index(value = ["linkedTransactionId"]),
    ],
)
data class BillOccurrenceEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val dueDateMillis: Long,
    val expectedAmountMinor: Long,
    val actualPaidAmountMinor: Long = 0L,
    val status: BillOccurrenceStatus = BillOccurrenceStatus.PENDING,
    val linkedTransactionId: String? = null,
    val notes: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)
