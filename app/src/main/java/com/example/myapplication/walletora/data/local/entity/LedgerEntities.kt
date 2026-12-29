package com.example.myapplication.walletora.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.PaymentMethod
import com.example.myapplication.walletora.domain.model.PostingRole
import com.example.myapplication.walletora.domain.model.TransactionPurpose
import com.example.myapplication.walletora.domain.model.TransactionStatus
import com.example.myapplication.walletora.domain.model.TransactionType
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "transaction_headers",
    indices = [
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["occurredAtMillis"]),
        Index(value = ["status", "occurredAtMillis"]),
        Index(value = ["transactionType"]),
        Index(value = ["categoryId"]),
        Index(value = ["relatedEntityType", "relatedEntityId"]),
        Index(value = ["reversesTransactionId"]),
        Index(value = ["batchId"]),
    ],
)
data class TransactionHeaderEntity(
    @PrimaryKey val id: String,
    val idempotencyKey: String,
    val transactionType: TransactionType,
    val purpose: TransactionPurpose,
    val paymentMethod: PaymentMethod,
    val status: TransactionStatus = TransactionStatus.POSTED,
    val currency: String = Money.DEFAULT_CURRENCY,
    val displayAmountMinor: Long, // Positive principal/total amount for quick display
    val occurredAtMillis: Long,
    val merchantOrRecipient: String? = null,
    val senderName: String? = null,
    val receiverBankName: String? = null,
    val receiverAccountEnding: String? = null,
    val referenceNumber: String? = null,
    val notes: String? = null,
    val categoryId: String? = null,
    val linkedCardId: String? = null,
    val recipientId: String? = null,
    val relatedEntityType: String? = null,
    val relatedEntityId: String? = null,
    val reversesTransactionId: String? = null,
    val supersedesTransactionId: String? = null,
    val batchId: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "ledger_postings",
    foreignKeys = [
        ForeignKey(
            entity = TransactionHeaderEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["accountId"]),
        Index(value = ["relatedEntityType", "relatedEntityId"]),
        Index(value = ["categoryId"]),
    ],
)
data class LedgerPostingEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val accountId: String,
    /**
     * Signed minor units using standard double-entry Debit (+)/Credit (-) convention.
     * Invariant: SUM(amountMinor) for a given transactionId MUST equal 0L.
     */
    val amountMinor: Long,
    val postingRole: PostingRole,
    val categoryId: String? = null,
    val relatedEntityType: String? = null,
    val relatedEntityId: String? = null,
    val createdAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "recipients",
    indices = [
        Index(value = ["isArchived", "name"]),
    ],
)
data class RecipientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val bankName: String,
    val maskedAccountEnding: String? = null,
    val defaultCategoryId: String? = null,
    val notes: String? = null,
    val isArchived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "transaction_templates",
    indices = [
        Index(value = ["isFavourite", "usageCount"]),
    ],
)
data class TransactionTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val transactionType: TransactionType,
    val amountMinor: Long? = null,
    val categoryId: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val accountId: String? = null,
    val destinationAccountId: String? = null,
    val merchantOrRecipient: String? = null,
    val notes: String? = null,
    val isFavourite: Boolean = true,
    val usageCount: Int = 0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "attachments",
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["entityType", "entityId"]),
    ],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val transactionId: String? = null,
    val entityType: String = "TRANSACTION",
    val entityId: String,
    val displayFileName: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isEncrypted: Boolean = true,
    val sha256Checksum: String,
    val createdAtMillis: Long,
)
