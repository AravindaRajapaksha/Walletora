package com.example.myapplication.walletora.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.myapplication.walletora.domain.model.BudgetPeriod
import com.example.myapplication.walletora.domain.model.ReminderModuleType
import com.example.myapplication.walletora.domain.model.SavingsAllocationType
import com.example.myapplication.walletora.domain.model.SavingsGoalMode
import com.example.myapplication.walletora.domain.model.SavingsGoalStatus
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["isArchived", "period"]),
        Index(value = ["categoryId"]),
    ],
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String? = null, // Null = overall spending budget
    val period: BudgetPeriod,
    val limitMinor: Long,
    val alertThresholdsCsv: String = "50,80,100",
    val lastNotifiedThresholdPercent: Int = 0,
    val lastNotifiedPeriodKey: String? = null,
    val isArchived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "savings_goals",
    indices = [
        Index(value = ["status"]),
        Index(value = ["linkedAccountId"]),
    ],
)
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetAmountMinor: Long,
    val targetDateMillis: Long? = null,
    val iconKey: String = "savings",
    val colorHex: Long = 0xFF3730A3,
    val linkedAccountId: String? = null,
    val isVirtualReservation: Boolean = true,
    val notes: String? = null,
    val status: SavingsGoalStatus = SavingsGoalStatus.ACTIVE,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

val SavingsGoalEntity.savingsMode: SavingsGoalMode
    get() = when {
        isVirtualReservation -> SavingsGoalMode.VIRTUAL_RESERVATION
        linkedAccountId != null -> SavingsGoalMode.LINKED_ACCOUNT_TRANSFER
        else -> SavingsGoalMode.SEPARATE_RESERVE
    }

@Serializable
@Entity(
    tableName = "savings_allocations",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["goalId", "occurredAtMillis"]),
        Index(value = ["linkedTransactionId"]),
    ],
)
data class SavingsAllocationEntity(
    @PrimaryKey val id: String,
    val goalId: String,
    /** Positive = contribution to goal; Negative = withdrawal from goal allocation. */
    val amountMinor: Long,
    val allocationType: SavingsAllocationType = SavingsAllocationType.VIRTUAL_RESERVATION,
    val linkedTransactionId: String? = null,
    val occurredAtMillis: Long,
    val notes: String? = null,
    val createdAtMillis: Long,
)

@Serializable
@Entity(tableName = "reminder_preferences")
data class ReminderPreferenceEntity(
    @PrimaryKey val moduleType: ReminderModuleType,
    val enabled: Boolean = true,
    val leadDaysCsv: String = "7,3,1,0",
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val showAmountsOnLockScreen: Boolean = false, // Privacy-first default
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "audit_events",
    indices = [
        Index(value = ["entityType", "entityId"]),
        Index(value = ["createdAtMillis"]),
    ],
)
data class AuditEventEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val summary: String,
    val detailsJson: String? = null,
    val createdAtMillis: Long,
)
