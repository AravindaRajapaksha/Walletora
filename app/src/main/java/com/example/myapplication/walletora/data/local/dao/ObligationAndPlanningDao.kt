package com.example.myapplication.walletora.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.example.myapplication.walletora.data.local.entity.BillOccurrenceEntity
import com.example.myapplication.walletora.data.local.entity.BudgetEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentPaymentEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentPlanEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentScheduleEntity
import com.example.myapplication.walletora.data.local.entity.LoanEntity
import com.example.myapplication.walletora.data.local.entity.LoanRepaymentEntity
import com.example.myapplication.walletora.data.local.entity.RecurringBillEntity
import com.example.myapplication.walletora.data.local.entity.SavingsAllocationEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ObligationAndPlanningDao {
    // Loans
    @Query("SELECT * FROM loans ORDER BY status ASC, dueDateMillis ASC, createdAtMillis DESC")
    fun observeAllLoans(): Flow<List<LoanEntity>>

    @Query("SELECT * FROM loans WHERE id = :id")
    suspend fun getLoanById(id: String): LoanEntity?

    @Query("SELECT * FROM loans ORDER BY createdAtMillis ASC")
    suspend fun getAllLoans(): List<LoanEntity>

    @Upsert
    suspend fun upsertLoan(loan: LoanEntity)

    @Upsert
    suspend fun upsertLoans(loans: List<LoanEntity>)

    @Query("DELETE FROM loans WHERE id = :loanId")
    suspend fun deleteLoanById(loanId: String)

    @Query("UPDATE loans SET preferredAccountId = NULL, updatedAtMillis = :now WHERE preferredAccountId = :accountId")
    suspend fun clearLoanPreferredAccount(accountId: String, now: Long)

    @Query("UPDATE loans SET initialTransactionId = NULL, updatedAtMillis = :now WHERE initialTransactionId IN (:txIds)")
    suspend fun clearLoanInitialTransactionIds(txIds: List<String>, now: Long)

    // Loan Repayments
    @Query("SELECT * FROM loan_repayments WHERE isReversed = 0 ORDER BY paidAtMillis DESC")
    fun observeActiveLoanRepayments(): Flow<List<LoanRepaymentEntity>>

    @Query("SELECT * FROM loan_repayments WHERE loanId = :loanId AND isReversed = 0 ORDER BY paidAtMillis DESC")
    fun observeRepaymentsForLoan(loanId: String): Flow<List<LoanRepaymentEntity>>

    @Query("SELECT * FROM loan_repayments WHERE loanId = :loanId AND isReversed = 0")
    suspend fun getActiveRepaymentsForLoan(loanId: String): List<LoanRepaymentEntity>

    @Query("SELECT * FROM loan_repayments WHERE transactionId = :txId LIMIT 1")
    suspend fun getLoanRepaymentByTransactionId(txId: String): LoanRepaymentEntity?

    @Query("SELECT * FROM loan_repayments ORDER BY createdAtMillis ASC")
    suspend fun getAllLoanRepayments(): List<LoanRepaymentEntity>

    @Upsert
    suspend fun upsertLoanRepayment(repayment: LoanRepaymentEntity)

    @Upsert
    suspend fun upsertLoanRepayments(repayments: List<LoanRepaymentEntity>)

    @Query("DELETE FROM loan_repayments WHERE transactionId IN (:txIds)")
    suspend fun deleteLoanRepaymentsByTransactionIds(txIds: List<String>)

    @Query("DELETE FROM loan_repayments WHERE loanId = :loanId")
    suspend fun deleteLoanRepaymentsForLoan(loanId: String)

    @Query("DELETE FROM loan_repayments")
    suspend fun deleteAllLoanRepayments()

    // Installment Plans
    @Query("SELECT * FROM installment_plans ORDER BY status ASC, purchaseDateMillis DESC")
    fun observeAllInstallmentPlans(): Flow<List<InstallmentPlanEntity>>

    @Query("SELECT * FROM installment_plans WHERE id = :id")
    suspend fun getInstallmentPlanById(id: String): InstallmentPlanEntity?

    @Query("SELECT * FROM installment_plans ORDER BY createdAtMillis ASC")
    suspend fun getAllInstallmentPlans(): List<InstallmentPlanEntity>

    @Upsert
    suspend fun upsertInstallmentPlan(plan: InstallmentPlanEntity)

    @Upsert
    suspend fun upsertInstallmentPlans(plans: List<InstallmentPlanEntity>)

    @Query("UPDATE installment_plans SET preferredAccountId = NULL, updatedAtMillis = :now WHERE preferredAccountId = :accountId")
    suspend fun clearInstallmentPreferredAccount(accountId: String, now: Long)

    @Query("UPDATE installment_plans SET initialTransactionId = NULL, updatedAtMillis = :now WHERE initialTransactionId IN (:txIds)")
    suspend fun clearInstallmentInitialTransactionIds(txIds: List<String>, now: Long)

    // Installment Schedules
    @Query("SELECT * FROM installment_schedules ORDER BY dueDateMillis ASC, installmentNumber ASC")
    fun observeAllInstallmentSchedules(): Flow<List<InstallmentScheduleEntity>>

    @Query("SELECT * FROM installment_schedules WHERE planId = :planId ORDER BY installmentNumber ASC")
    fun observeSchedulesForPlan(planId: String): Flow<List<InstallmentScheduleEntity>>

    @Query("SELECT * FROM installment_schedules WHERE planId = :planId ORDER BY installmentNumber ASC")
    suspend fun getSchedulesForPlan(planId: String): List<InstallmentScheduleEntity>

    @Query("SELECT * FROM installment_schedules WHERE id = :id")
    suspend fun getInstallmentScheduleById(id: String): InstallmentScheduleEntity?

    @Query("SELECT * FROM installment_schedules ORDER BY planId ASC, installmentNumber ASC")
    suspend fun getAllInstallmentSchedules(): List<InstallmentScheduleEntity>

    @Upsert
    suspend fun upsertInstallmentSchedule(schedule: InstallmentScheduleEntity)

    @Upsert
    suspend fun upsertInstallmentSchedules(schedules: List<InstallmentScheduleEntity>)

    @Query("DELETE FROM installment_schedules WHERE planId = :planId")
    suspend fun deleteSchedulesForPlan(planId: String)

    // Installment Payments
    @Query("SELECT * FROM installment_payments WHERE isReversed = 0 ORDER BY paidAtMillis DESC")
    fun observeActiveInstallmentPayments(): Flow<List<InstallmentPaymentEntity>>

    @Query("SELECT * FROM installment_payments WHERE planId = :planId AND isReversed = 0 ORDER BY paidAtMillis DESC")
    fun observePaymentsForPlan(planId: String): Flow<List<InstallmentPaymentEntity>>

    @Query("SELECT * FROM installment_payments WHERE transactionId = :txId")
    suspend fun getInstallmentPaymentsByTransactionId(txId: String): List<InstallmentPaymentEntity>

    @Query("SELECT * FROM installment_payments WHERE scheduleId = :scheduleId AND isReversed = 0")
    suspend fun getActivePaymentsForSchedule(scheduleId: String): List<InstallmentPaymentEntity>

    @Query("SELECT * FROM installment_payments ORDER BY createdAtMillis ASC")
    suspend fun getAllInstallmentPayments(): List<InstallmentPaymentEntity>

    @Upsert
    suspend fun upsertInstallmentPayment(payment: InstallmentPaymentEntity)

    @Upsert
    suspend fun upsertInstallmentPayments(payments: List<InstallmentPaymentEntity>)

    @Query("DELETE FROM installment_payments WHERE transactionId IN (:txIds)")
    suspend fun deleteInstallmentPaymentsByTransactionIds(txIds: List<String>)

    @Query("DELETE FROM installment_payments")
    suspend fun deleteAllInstallmentPayments()

    // Recurring Bills
    @Query("SELECT * FROM recurring_bills ORDER BY isArchived ASC, nextDueDateMillis ASC")
    fun observeAllRecurringBills(): Flow<List<RecurringBillEntity>>

    @Query("SELECT * FROM recurring_bills WHERE id = :id")
    suspend fun getRecurringBillById(id: String): RecurringBillEntity?

    @Query("SELECT * FROM recurring_bills ORDER BY createdAtMillis ASC")
    suspend fun getAllRecurringBills(): List<RecurringBillEntity>

    @Upsert
    suspend fun upsertRecurringBill(bill: RecurringBillEntity)

    @Upsert
    suspend fun upsertRecurringBills(bills: List<RecurringBillEntity>)

    @Query("UPDATE recurring_bills SET preferredAccountId = NULL, updatedAtMillis = :now WHERE preferredAccountId = :accountId")
    suspend fun clearBillPreferredAccount(accountId: String, now: Long)

    // Bill Occurrences
    @Query("SELECT * FROM bill_occurrences ORDER BY dueDateMillis ASC")
    fun observeAllBillOccurrences(): Flow<List<BillOccurrenceEntity>>

    @Query("SELECT * FROM bill_occurrences WHERE billId = :billId ORDER BY dueDateMillis DESC")
    fun observeOccurrencesForBill(billId: String): Flow<List<BillOccurrenceEntity>>

    @Query("SELECT * FROM bill_occurrences WHERE id = :id")
    suspend fun getBillOccurrenceById(id: String): BillOccurrenceEntity?

    @Query("SELECT * FROM bill_occurrences WHERE linkedTransactionId = :txId LIMIT 1")
    suspend fun getBillOccurrenceByTransactionId(txId: String): BillOccurrenceEntity?

    @Query("SELECT * FROM bill_occurrences WHERE billId = :billId AND dueDateMillis = :dueDateMillis LIMIT 1")
    suspend fun getBillOccurrenceByBillAndDate(billId: String, dueDateMillis: Long): BillOccurrenceEntity?

    @Query("SELECT * FROM bill_occurrences ORDER BY dueDateMillis ASC")
    suspend fun getAllBillOccurrences(): List<BillOccurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBillOccurrenceIgnore(occurrence: BillOccurrenceEntity): Long

    @Upsert
    suspend fun upsertBillOccurrence(occurrence: BillOccurrenceEntity)

    @Upsert
    suspend fun upsertBillOccurrences(occurrences: List<BillOccurrenceEntity>)

    // Budgets
    @Query("SELECT * FROM budgets ORDER BY isArchived ASC, period ASC, name ASC")
    fun observeAllBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY createdAtMillis ASC")
    suspend fun getAllBudgets(): List<BudgetEntity>

    @Upsert
    suspend fun upsertBudget(budget: BudgetEntity)

    @Upsert
    suspend fun upsertBudgets(budgets: List<BudgetEntity>)

    @Update
    suspend fun updateBudget(budget: BudgetEntity)

    // Savings Goals
    @Query("SELECT * FROM savings_goals ORDER BY status ASC, createdAtMillis DESC")
    fun observeAllSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getSavingsGoalById(id: String): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals ORDER BY createdAtMillis ASC")
    suspend fun getAllSavingsGoals(): List<SavingsGoalEntity>

    @Upsert
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity)

    @Upsert
    suspend fun upsertSavingsGoals(goals: List<SavingsGoalEntity>)

    @Query("UPDATE savings_goals SET linkedAccountId = NULL, updatedAtMillis = :now WHERE linkedAccountId = :accountId")
    suspend fun clearSavingsGoalLinkedAccount(accountId: String, now: Long)

    // Savings Allocations
    @Query("SELECT * FROM savings_allocations ORDER BY occurredAtMillis DESC")
    fun observeAllSavingsAllocations(): Flow<List<SavingsAllocationEntity>>

    @Query("SELECT * FROM savings_allocations WHERE goalId = :goalId ORDER BY occurredAtMillis DESC")
    fun observeAllocationsForGoal(goalId: String): Flow<List<SavingsAllocationEntity>>

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM savings_allocations WHERE goalId = :goalId")
    suspend fun getReservedAmountForGoal(goalId: String): Long

    @Query("SELECT * FROM savings_allocations WHERE linkedTransactionId = :txId LIMIT 1")
    suspend fun getSavingsAllocationByTransactionId(txId: String): SavingsAllocationEntity?

    @Query("DELETE FROM savings_allocations WHERE linkedTransactionId = :txId")
    suspend fun deleteSavingsAllocationByTransactionId(txId: String)

    @Query("DELETE FROM savings_allocations WHERE linkedTransactionId IN (:txIds)")
    suspend fun deleteSavingsAllocationsByTransactionIds(txIds: List<String>)

    @Query("DELETE FROM savings_allocations")
    suspend fun deleteAllSavingsAllocations()

    @Query("SELECT * FROM savings_allocations ORDER BY createdAtMillis ASC")
    suspend fun getAllSavingsAllocations(): List<SavingsAllocationEntity>

    @Upsert
    suspend fun upsertSavingsAllocation(allocation: SavingsAllocationEntity)

    @Upsert
    suspend fun upsertSavingsAllocations(allocations: List<SavingsAllocationEntity>)
}
