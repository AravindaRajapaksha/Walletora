package com.example.myapplication.walletora.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.myapplication.walletora.data.local.entity.LedgerPostingEntity
import com.example.myapplication.walletora.data.local.entity.TransactionHeaderEntity
import com.example.myapplication.walletora.domain.model.TransactionStatus
import kotlinx.coroutines.flow.Flow

data class AccountBalanceRow(
    val accountId: String,
    val balanceMinor: Long,
)

data class TransactionWithPostings(
    @Embedded val header: TransactionHeaderEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "transactionId",
    )
    val postings: List<LedgerPostingEntity>,
)

@Dao
interface LedgerDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHeader(header: TransactionHeaderEntity)

    @Upsert
    suspend fun upsertHeaders(headers: List<TransactionHeaderEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPostings(postings: List<LedgerPostingEntity>)

    @Upsert
    suspend fun upsertPostings(postings: List<LedgerPostingEntity>)

    @Query("SELECT * FROM transaction_headers WHERE id = :id")
    suspend fun getHeaderById(id: String): TransactionHeaderEntity?

    @Query("SELECT * FROM transaction_headers WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getHeaderByIdempotencyKey(key: String): TransactionHeaderEntity?

    @Query("SELECT * FROM ledger_postings WHERE transactionId = :txId")
    suspend fun getPostingsForTransaction(txId: String): List<LedgerPostingEntity>

    @Transaction
    @Query("SELECT * FROM transaction_headers WHERE id = :id")
    fun observeTransactionWithPostings(id: String): Flow<TransactionWithPostings?>

    @Transaction
    @Query("SELECT * FROM transaction_headers WHERE id = :id")
    suspend fun getTransactionWithPostings(id: String): TransactionWithPostings?

    @Transaction
    @Query(
        """
        SELECT * FROM transaction_headers
        WHERE status != 'REVERSAL_ENTRY'
        ORDER BY occurredAtMillis DESC, createdAtMillis DESC, id DESC
        """
    )
    fun observeAllVisibleTransactions(): Flow<List<TransactionWithPostings>>

    @Transaction
    @Query(
        """
        SELECT * FROM transaction_headers
        WHERE status = 'POSTED'
        ORDER BY occurredAtMillis DESC, createdAtMillis DESC, id DESC
        """
    )
    fun observePostedTransactions(): Flow<List<TransactionWithPostings>>

    @Transaction
    @Query(
        """
        SELECT * FROM transaction_headers
        WHERE status = 'POSTED'
          AND occurredAtMillis >= :startMillis
          AND occurredAtMillis < :endExclusiveMillis
        ORDER BY occurredAtMillis DESC, createdAtMillis DESC, id DESC
        """
    )
    fun observePostedTransactionsInRange(
        startMillis: Long,
        endExclusiveMillis: Long,
    ): Flow<List<TransactionWithPostings>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT th.* FROM transaction_headers th
        INNER JOIN ledger_postings lp ON th.id = lp.transactionId
        WHERE lp.accountId = :accountId
          AND th.status != 'REVERSAL_ENTRY'
        ORDER BY th.occurredAtMillis DESC, th.createdAtMillis DESC, th.id DESC
        """
    )
    fun observeTransactionsForAccount(accountId: String): Flow<List<TransactionWithPostings>>

    @Query("SELECT * FROM transaction_headers WHERE batchId = :batchId AND status = 'POSTED' ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getPostedHeadersByBatchId(batchId: String): List<TransactionHeaderEntity>

    @Query(
        """
        SELECT * FROM transaction_headers
        WHERE relatedEntityType = 'ACCOUNT'
          AND relatedEntityId = :accountId
          AND transactionType = 'OPENING_BALANCE'
          AND status = 'POSTED'
        ORDER BY occurredAtMillis ASC, createdAtMillis ASC
        LIMIT 1
        """
    )
    suspend fun getPostedOpeningBalanceHeaderForAccount(accountId: String): TransactionHeaderEntity?

    @Query(
        """
        SELECT MIN(th.occurredAtMillis) FROM transaction_headers th
        INNER JOIN ledger_postings lp ON th.id = lp.transactionId
        WHERE lp.accountId = :accountId
          AND th.status = 'POSTED'
          AND th.transactionType != 'OPENING_BALANCE'
        """
    )
    suspend fun getEarliestNonOpeningTxMillisForAccount(accountId: String): Long?

    @Transaction
    @Query(
        """
        SELECT DISTINCT th.* FROM transaction_headers th
        INNER JOIN ledger_postings lp ON th.id = lp.transactionId
        WHERE lp.accountId = :accountId
          AND th.status = 'POSTED'
        ORDER BY th.occurredAtMillis ASC, th.createdAtMillis ASC, th.id ASC
        """
    )
    suspend fun getPostedTransactionsForAccountChronological(accountId: String): List<TransactionWithPostings>

    @Query(
        """
        SELECT accountId, COALESCE(SUM(amountMinor), 0) AS balanceMinor
        FROM ledger_postings
        GROUP BY accountId
        """
    )
    fun observeAllAccountBalances(): Flow<List<AccountBalanceRow>>

    @Query(
        """
        SELECT COALESCE(SUM(amountMinor), 0)
        FROM ledger_postings
        WHERE accountId = :accountId
        """
    )
    suspend fun getAccountBalanceMinor(accountId: String): Long

    @Query(
        """
        SELECT COALESCE(SUM(lp.amountMinor), 0)
        FROM ledger_postings lp
        INNER JOIN transaction_headers th ON lp.transactionId = th.id
        WHERE lp.accountId = :accountId
          AND th.status = 'POSTED'
          AND th.occurredAtMillis < :beforeMillis
        """
    )
    suspend fun getAccountBalanceBefore(accountId: String, beforeMillis: Long): Long

    @Query("SELECT COUNT(*) FROM ledger_postings WHERE accountId = :accountId")
    suspend fun getPostingCountForAccount(accountId: String): Int

    @Transaction
    @Query(
        """
        SELECT DISTINCT th.* FROM transaction_headers th
        INNER JOIN ledger_postings lp ON th.id = lp.transactionId
        WHERE lp.accountId = :accountId
        ORDER BY th.occurredAtMillis ASC, th.createdAtMillis ASC, th.id ASC
        """
    )
    suspend fun getAllTransactionsForAccountRaw(accountId: String): List<TransactionWithPostings>

    @Query("SELECT * FROM transaction_headers WHERE reversesTransactionId IN (:txIds)")
    suspend fun getReversalHeadersForTransactions(txIds: List<String>): List<TransactionHeaderEntity>

    @Query("DELETE FROM ledger_postings WHERE transactionId IN (:txIds)")
    suspend fun deletePostingsForTransactions(txIds: List<String>)

    @Query("DELETE FROM transaction_headers WHERE id IN (:txIds)")
    suspend fun deleteHeadersByIds(txIds: List<String>)

    @Query("DELETE FROM ledger_postings")
    suspend fun deleteAllPostings()

    @Query("DELETE FROM transaction_headers")
    suspend fun deleteAllHeaders()

    @Query("UPDATE transaction_headers SET status = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateHeaderStatus(id: String, status: TransactionStatus, updatedAt: Long)

    @Query("SELECT * FROM transaction_headers ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getAllHeadersRaw(): List<TransactionHeaderEntity>

    @Query("SELECT * FROM ledger_postings ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getAllPostingsRaw(): List<LedgerPostingEntity>

    @Transaction
    @Query("SELECT * FROM transaction_headers WHERE status = 'POSTED' ORDER BY occurredAtMillis ASC, createdAtMillis ASC, id ASC")
    suspend fun getAllPostedTransactionsWithPostings(): List<TransactionWithPostings>
}
