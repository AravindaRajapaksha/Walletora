package com.example.myapplication.walletora.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.local.entity.BillOccurrenceEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentScheduleEntity
import com.example.myapplication.walletora.data.repository.InstallmentPlanWithDetails
import com.example.myapplication.walletora.data.repository.LoanWithProgress
import com.example.myapplication.walletora.data.repository.RecurringBillWithOccurrences
import com.example.myapplication.walletora.domain.calculator.InstallmentScheduleCalculator
import com.example.myapplication.walletora.domain.calculator.PlannedInstallmentSlot
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID

// =========================================================================
// 1. PERSONAL LOANS & DEBTS (Money I Owe / Money Owed To Me)
// =========================================================================

@Composable
fun LoansScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Money I Owe, 1 = Money Owed To Me
    var showAddLoan by rememberSaveable { mutableStateOf(false) }
    var repayTargetLoanId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedLoanId by rememberSaveable { mutableStateOf<String?>(null) }
    val repayTarget = remember(repayTargetLoanId, state.loans) {
        repayTargetLoanId?.let { id -> state.loans.find { it.loan.id == id } }
    }

    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val targetDirection = if (selectedTab == 0) LoanDirection.I_OWE else LoanDirection.OWED_TO_ME
    val filteredLoans = state.loans.filter { it.loan.direction == targetDirection }
    val totalOwedByMe = state.loans.filter { it.loan.direction == LoanDirection.I_OWE }.sumOf { it.outstandingPrincipalMinor }
    val totalOwedToMe = state.loans.filter { it.loan.direction == LoanDirection.OWED_TO_ME }.sumOf { it.outstandingPrincipalMinor }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Personal Loans & Debts",
                subtitle = "Receivables are excluded from available cash",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddLoan = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add loan")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    WalletoraCard(modifier = Modifier.weight(1f), containerColor = semantic.expenseContainer) {
                        Text("Money I Owe", style = MaterialTheme.typography.labelSmall, color = semantic.expense)
                        BalanceText(totalOwedByMe, currency, hide, style = WalletoraThemeTokens.numeric.balanceMedium, color = semantic.expense)
                    }
                    WalletoraCard(modifier = Modifier.weight(1f), containerColor = semantic.transferContainer) {
                        Text("Owed To Me", style = MaterialTheme.typography.labelSmall, color = semantic.transfer)
                        BalanceText(totalOwedToMe, currency, hide, style = WalletoraThemeTokens.numeric.balanceMedium, color = semantic.transfer)
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("Money I Owe") }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("Owed To Me") }
                }
            }

            if (filteredLoans.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.Handshake,
                        title = if (selectedTab == 0) "No debts owed" else "No receivables recorded",
                        description = "Record new loans or existing pre-Walletora debts without distorting ordinary income or expenses.",
                        actionLabel = "Add Loan Record",
                        onAction = { showAddLoan = true },
                    )
                }
            } else {
                items(filteredLoans, key = { it.loan.id }) { item ->
                    val loan = item.loan
                    val isExpanded = expandedLoanId == loan.id
                    val statusColors = when (loan.status) {
                        LoanStatus.SETTLED -> semantic.incomeContainer to semantic.income
                        LoanStatus.OVERDUE -> semantic.expenseContainer to semantic.expense
                        LoanStatus.PARTIALLY_PAID -> semantic.warningContainer to semantic.warning
                        LoanStatus.ACTIVE -> semantic.transferContainer to semantic.transfer
                    }
                    WalletoraCard(onClick = { expandedLoanId = if (isExpanded) null else loan.id }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loan.counterpartyName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${loan.loanType}${if (loan.isExistingPreInstall) " • Pre-existing" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(loan.status.displayName, statusColors.first, statusColors.second)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BalanceText(item.outstandingPrincipalMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceMedium)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Original Principal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BalanceText(loan.principalMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceSmall)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = loan.dueDateMillis?.let { "Due ${formatDateMillis(it, state.prefs.dateFormat)}" } ?: "No due date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (loan.status != LoanStatus.SETTLED) {
                                FilledTonalButton(
                                    onClick = { repayTargetLoanId = loan.id },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(if (loan.direction == LoanDirection.I_OWE) "Record Payment" else "Record Receipt")
                                }
                            }
                        }

                        val linkedFriendExpenses = remember(state.postedTransactions, loan.id) {
                            state.postedTransactions.filter {
                                it.header.relatedEntityType == "LOAN" &&
                                    it.header.relatedEntityId == loan.id &&
                                    it.header.paymentMethod == PaymentMethod.FRIEND_PAID
                            }
                        }

                        if (linkedFriendExpenses.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${linkedFriendExpenses.size} expense${if (linkedFriendExpenses.size == 1) "" else "s"} paid by ${loan.counterpartyName} • Tap to view breakdown",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        if (isExpanded && linkedFriendExpenses.isNotEmpty()) {
                            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                            Text("Expenses Paid by ${loan.counterpartyName} (${linkedFriendExpenses.size})", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            linkedFriendExpenses.forEach { tx ->
                                val catName = tx.header.categoryId?.let { state.categoriesById[it]?.name } ?: "Expense"
                                val desc = tx.header.merchantOrRecipient?.removeSuffix(" (Paid by ${loan.counterpartyName})")
                                    ?.takeIf { it.isNotBlank() && it != "Paid by ${loan.counterpartyName}" }
                                    ?: catName
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(desc, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            "$catName • ${formatDateMillis(tx.header.occurredAtMillis, state.prefs.dateFormat)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        Money.format(tx.header.displayAmountMinor, currency, hideAmount = hide),
                                        style = WalletoraThemeTokens.numeric.balanceSmall,
                                    )
                                }
                            }
                        }

                        if (isExpanded && item.repayments.isNotEmpty()) {
                            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                            Text("Repayment History (${item.repayments.size})", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            item.repayments.forEach { rep ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(formatDateMillis(rep.paidAtMillis, state.prefs.dateFormat), style = MaterialTheme.typography.bodySmall)
                                    val extra = buildList {
                                        if (rep.interestMinor > 0L) add("+Int ${Money.format(rep.interestMinor, currency, hideAmount = hide)}")
                                        if (rep.feeMinor > 0L) add("+Fee ${Money.format(rep.feeMinor, currency, hideAmount = hide)}")
                                    }.joinToString(" ")
                                    Text(
                                        "${Money.format(rep.principalPaidMinor, currency, hideAmount = hide)} $extra".trim(),
                                        style = WalletoraThemeTokens.numeric.balanceSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLoan) {
        var loanSaved by rememberSaveable("add_loan_saved") { mutableStateOf(false) }
        AddLoanDialog(
            initialDirection = targetDirection,
            state = state,
            formSaved = loanSaved,
            onDismiss = { showAddLoan = false },
            onSubmitLoan = { req ->
                viewModel.createLoan(
                    request = req,
                    onSuccess = {
                        loanSaved = true
                        showAddLoan = false
                    },
                )
            },
            onSubmitFriendExpense = { req ->
                viewModel.recordFriendPaidExpense(
                    request = req,
                    onSuccess = {
                        loanSaved = true
                        showAddLoan = false
                    },
                )
            },
        )
    }

    repayTarget?.let { target ->
        var repaySaved by rememberSaveable(target.loan.id, "repay_saved") { mutableStateOf(false) }
        LoanRepaymentDialog(
            loanItem = target,
            state = state,
            formSaved = repaySaved,
            onDismiss = { repayTargetLoanId = null },
            onSubmit = { req ->
                viewModel.recordLoanRepayment(
                    request = req,
                    onSuccess = {
                        repaySaved = true
                        repayTargetLoanId = null
                    },
                )
            },
        )
    }
}

private enum class IOweEntryMode(val label: String, val helper: String) {
    BORROWED_MONEY("Borrowed Money", "Friend gave you cash or bank transfer"),
    FRIEND_PAID_EXPENSE("Friend Paid My Expense", "Friend paid for your item/bill; counts as expense without deducting Cash/Bank"),
    OLD_DEBT("Old Debt", "Existing debt from before Walletora (no cash/expense change)"),
}

@Composable
private fun AddLoanDialog(
    initialDirection: LoanDirection,
    state: WalletoraUiState,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSubmitLoan: (CreateLoanRequest) -> Unit,
    onSubmitFriendExpense: (RecordFriendPaidExpenseRequest) -> Unit,
) {
    val todayEpochDay = remember { LocalDate.now().toEpochDay() }
    val defaultDueEpochDay = remember { LocalDate.now().plusDays(30).toEpochDay() }
    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }
    var directionName by rememberSaveable { mutableStateOf(initialDirection.name) }
    var iOweModeName by rememberSaveable { mutableStateOf(IOweEntryMode.BORROWED_MONEY.name) }
    var counterparty by rememberSaveable { mutableStateOf("") }
    var loanType by rememberSaveable { mutableStateOf("Personal") }
    var principalInput by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.id) }
    LaunchedEffect(expenseCategories) {
        if (selectedCategoryId == null && expenseCategories.isNotEmpty()) {
            selectedCategoryId = expenseCategories.first().id
        }
    }
    var expenseMerchant by rememberSaveable { mutableStateOf("") }
    var mergeIntoExistingFriendTab by rememberSaveable { mutableStateOf(true) }
    var isExistingOwedToMe by rememberSaveable { mutableStateOf(false) }
    var accountId by rememberSaveable { mutableStateOf(state.activeLiquidAccounts.firstOrNull()?.account?.id) }
    var loanDateEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var hasDueDate by rememberSaveable { mutableStateOf(true) }
    var dueDateEpochDay by rememberSaveable { mutableLongStateOf(defaultDueEpochDay) }
    var notes by rememberSaveable { mutableStateOf("") }
    var allowNegative by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }

    val direction = runCatching { LoanDirection.valueOf(directionName) }.getOrDefault(initialDirection)
    val iOweMode = runCatching { IOweEntryMode.valueOf(iOweModeName) }.getOrDefault(IOweEntryMode.BORROWED_MONEY)
    val isFriendPaidExpense = direction == LoanDirection.I_OWE && iOweMode == IOweEntryMode.FRIEND_PAID_EXPENSE
    val isExistingPreInstall = if (direction == LoanDirection.I_OWE) {
        iOweMode == IOweEntryMode.OLD_DEBT
    } else {
        isExistingOwedToMe
    }
    val matchingOpenFriendLoan = remember(counterparty, state.activeLoansIOwe) {
        val q = counterparty.trim()
        if (q.isBlank()) null
        else state.activeLoansIOwe.firstOrNull { it.loan.counterpartyName.equals(q, ignoreCase = true) }
    }
    val loanDate = LocalDate.ofEpochDay(loanDateEpochDay)
    val dueDate = LocalDate.ofEpochDay(dueDateEpochDay)
    val parsed = Money.parseToMinorUnits(principalInput)
    val hasUnsavedChanges = counterparty.isNotBlank() ||
        principalInput.isNotBlank() ||
        expenseMerchant.isNotBlank() ||
        notes.isNotBlank() ||
        loanType != "Personal" ||
        loanDateEpochDay != todayEpochDay ||
        isExistingPreInstall

    val primaryEnabled = !state.isSaving &&
        counterparty.isNotBlank() &&
        parsed is Money.ParseResult.Success &&
        when {
            isFriendPaidExpense -> selectedCategoryId != null
            isExistingPreInstall -> true
            else -> accountId != null
        }

    WalletoraFullScreenFormDialog(
        title = if (isFriendPaidExpense) "Friend Paid My Expense" else "Add Personal Loan",
        subtitle = if (isFriendPaidExpense) {
            "Records expense in reports & adds to Money I Owe without deducting Cash/Bank"
        } else {
            "Principal is tracked as debt or receivable, not expense/income"
        },
        primaryActionLabel = if (isFriendPaidExpense) "Save Friend Expense" else "Save Loan",
        primaryActionEnabled = primaryEnabled,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val amountMinor = (parsed as Money.ParseResult.Success).minorUnits
            val dueMillis = if (hasDueDate) RecurrenceDateCalculator.localDateToStartOfDayMillis(dueDate) else null
            if (isFriendPaidExpense) {
                onSubmitFriendExpense(
                    RecordFriendPaidExpenseRequest(
                        amountMinor = amountMinor,
                        categoryId = selectedCategoryId,
                        friendName = counterparty.trim(),
                        existingLoanId = if (mergeIntoExistingFriendTab) matchingOpenFriendLoan?.loan?.id else null,
                        merchantOrRecipient = expenseMerchant.trim().ifBlank { null },
                        occurredAtMillis = WalletoraDateHelper.combineDateAndOptionalTime(loanDate, null),
                        dueDateMillis = dueMillis,
                        notes = notes.ifBlank { null },
                        idempotencyKey = idempotencyKey,
                    )
                )
            } else {
                onSubmitLoan(
                    CreateLoanRequest(
                        direction = direction,
                        counterpartyName = counterparty.trim(),
                        loanType = loanType.trim(),
                        principalMinor = amountMinor,
                        isExistingPreInstall = isExistingPreInstall,
                        accountId = if (isExistingPreInstall) null else accountId,
                        loanDateMillis = WalletoraDateHelper.combineDateAndOptionalTime(loanDate, null),
                        dueDateMillis = dueMillis,
                        preferredAccountId = accountId,
                        notes = notes.ifBlank { null },
                        allowNegativeBalance = allowNegative,
                        idempotencyKey = idempotencyKey,
                    )
                )
            }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LoanDirection.entries.forEach { d ->
                FilterChip(selected = direction == d, onClick = { directionName = d.name }, label = { Text(d.displayName) })
            }
        }

        if (direction == LoanDirection.I_OWE) {
            Text("How did this debt happen?", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(IOweEntryMode.entries) { m ->
                    FilterChip(
                        selected = iOweMode == m,
                        onClick = { iOweModeName = m.name },
                        label = { Text(m.label) },
                    )
                }
            }
            WalletoraCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentPadding = PaddingValues(12.dp),
            ) {
                Text(
                    text = iOweMode.helper,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            WalletoraCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentPadding = PaddingValues(12.dp),
            ) {
                Text(
                    text = "Use this when you lent money OR paid for a friend's expense — your account drops and the receivable increases without inflating your personal expenses.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (isFriendPaidExpense && state.activeLoansIOwe.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.activeLoansIOwe.distinctBy { it.loan.counterpartyName.lowercase() }, key = { it.loan.id }) { loanItem ->
                    FilterChip(
                        selected = counterparty.trim().equals(loanItem.loan.counterpartyName, ignoreCase = true),
                        onClick = {
                            counterparty = loanItem.loan.counterpartyName
                            mergeIntoExistingFriendTab = true
                        },
                        label = {
                            Text("${loanItem.loan.counterpartyName} (${Money.formatCompact(loanItem.outstandingPrincipalMinor, state.prefs.currency, hideAmount = state.prefs.hideBalances)})")
                        },
                    )
                }
            }
        }

        WalletoraTextField(
            value = counterparty,
            onValueChange = { counterparty = it },
            label = if (isFriendPaidExpense) "Friend who paid *" else "Person / Organization",
            placeholder = if (isFriendPaidExpense) "e.g., Kasun, Nimal" else null,
            imeAction = ImeAction.Next,
        )

        if (isFriendPaidExpense) {
            matchingOpenFriendLoan?.let { existingLoan ->
                WalletoraCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Add to ${existingLoan.loan.counterpartyName}'s open balance", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                "Current owed: ${Money.format(existingLoan.outstandingPrincipalMinor, state.prefs.currency, hideAmount = state.prefs.hideBalances)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = mergeIntoExistingFriendTab, onCheckedChange = { mergeIntoExistingFriendTab = it })
                    }
                }
            }

            Text("Expense Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(expenseCategories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                        leadingIcon = {
                            Icon(categoryIconForKey(cat.iconKey), contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }

            WalletoraTextField(
                value = expenseMerchant,
                onValueChange = { expenseMerchant = it },
                label = "What was paid for? (optional)",
                placeholder = "e.g., Lunch, Bus ticket, Movie",
                imeAction = ImeAction.Next,
            )
        } else {
            WalletoraTextField(
                value = loanType,
                onValueChange = { loanType = it },
                label = "Loan type (Personal, Friend, Bank, Family...)",
                imeAction = ImeAction.Next,
            )
        }

        AmountInputField(
            value = principalInput,
            onValueChange = { principalInput = it },
            currency = state.prefs.currency,
            label = if (isFriendPaidExpense) "Expense amount" else "Principal amount",
            errorMessage = if (principalInput.isNotBlank()) (parsed as? Money.ParseResult.Error)?.message else null,
            imeAction = ImeAction.Next,
        )

        if (direction == LoanDirection.OWED_TO_ME) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Existing receivable from before Walletora", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text("Tracks balance without changing current cash/bank accounts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = isExistingOwedToMe, onCheckedChange = { isExistingOwedToMe = it })
            }
        }
        if (!isExistingPreInstall && !isFriendPaidExpense) {
            AccountPickerDropdown(
                label = if (direction == LoanDirection.OWED_TO_ME) "Paid from account" else "Received into account",
                accounts = state.activeLiquidAccounts,
                selectedAccountId = accountId,
                onSelect = { accountId = it.account.id },
                currency = state.prefs.currency,
                hideBalances = state.prefs.hideBalances,
            )
        }
        LocalDatePickerButton(
            label = when {
                isFriendPaidExpense -> "Expense Date"
                direction == LoanDirection.OWED_TO_ME -> "Loan Given Date"
                else -> "Loan Received Date"
            },
            selectedDate = loanDate,
            dateFormat = state.prefs.dateFormat,
            allowFutureDates = false,
            showQuickChips = true,
            onDateSelected = { loanDateEpochDay = it.toEpochDay() },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Set due date & reminder", style = MaterialTheme.typography.bodySmall)
            Switch(checked = hasDueDate, onCheckedChange = { hasDueDate = it })
        }
        if (hasDueDate) {
            LocalDatePickerButton(
                label = "Due Date",
                selectedDate = dueDate,
                dateFormat = state.prefs.dateFormat,
                allowFutureDates = true,
                onDateSelected = { dueDateEpochDay = it.toEpochDay() },
            )
        }
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
        if (!isExistingPreInstall && direction == LoanDirection.OWED_TO_ME) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Allow negative source balance", style = MaterialTheme.typography.labelSmall)
                Switch(checked = allowNegative, onCheckedChange = { allowNegative = it })
            }
        }
    }
}

@Composable
private fun LoanRepaymentDialog(
    loanItem: LoanWithProgress,
    state: WalletoraUiState,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (RecordLoanRepaymentRequest) -> Unit,
) {
    val initialPrincipal = remember(loanItem.loan.id) { Money.formatInputValue(loanItem.outstandingPrincipalMinor) }
    var principalInput by rememberSaveable(loanItem.loan.id) { mutableStateOf(initialPrincipal) }
    var interestInput by rememberSaveable(loanItem.loan.id) { mutableStateOf("") }
    var feeInput by rememberSaveable(loanItem.loan.id) { mutableStateOf("") }
    var accountId by rememberSaveable(loanItem.loan.id) {
        mutableStateOf(loanItem.loan.preferredAccountId ?: state.activeLiquidAccounts.firstOrNull()?.account?.id)
    }
    var paidAtMillis by rememberSaveable(loanItem.loan.id) {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var notes by rememberSaveable(loanItem.loan.id) { mutableStateOf("") }
    val idempotencyKey = rememberSaveable(loanItem.loan.id) { UUID.randomUUID().toString() }

    val parsedP = Money.parseToMinorUnits(principalInput, allowZero = true)
    val hasUnsavedChanges = principalInput != initialPrincipal ||
        interestInput.isNotBlank() ||
        feeInput.isNotBlank() ||
        notes.isNotBlank()

    WalletoraFullScreenFormDialog(
        title = if (loanItem.loan.direction == LoanDirection.I_OWE) "Repay ${loanItem.loan.counterpartyName}" else "Receive from ${loanItem.loan.counterpartyName}",
        subtitle = "Remaining principal: ${Money.format(loanItem.outstandingPrincipalMinor, state.prefs.currency)}",
        primaryActionLabel = "Confirm Repayment",
        primaryActionEnabled = !state.isSaving && parsedP is Money.ParseResult.Success && accountId != null,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val p = (parsedP as Money.ParseResult.Success).minorUnits
            val i = (Money.parseToMinorUnits(interestInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits ?: 0L
            val f = (Money.parseToMinorUnits(feeInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits ?: 0L
            onSubmit(
                RecordLoanRepaymentRequest(
                    loanId = loanItem.loan.id,
                    principalPaidMinor = p,
                    interestMinor = i,
                    feeMinor = f,
                    accountId = accountId!!,
                    paidAtMillis = paidAtMillis,
                    notes = notes.ifBlank { null },
                    idempotencyKey = idempotencyKey,
                )
            )
        },
    ) {
        Text(
            "Supports partial repayment or full settlement. Interest & fees are recorded separately from principal.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountInputField(
            value = principalInput,
            onValueChange = { principalInput = it },
            currency = state.prefs.currency,
            label = "Principal amount",
            imeAction = ImeAction.Next,
        )
        AmountInputField(
            value = interestInput,
            onValueChange = { interestInput = it },
            currency = state.prefs.currency,
            label = "Interest (optional)",
            imeAction = ImeAction.Next,
        )
        AmountInputField(
            value = feeInput,
            onValueChange = { feeInput = it },
            currency = state.prefs.currency,
            label = "Fee (optional)",
            imeAction = ImeAction.Next,
        )
        AccountPickerDropdown(
            label = if (loanItem.loan.direction == LoanDirection.I_OWE) "Paying account" else "Receiving account",
            accounts = state.activeLiquidAccounts,
            selectedAccountId = accountId,
            onSelect = { accountId = it.account.id },
            currency = state.prefs.currency,
            hideBalances = state.prefs.hideBalances,
        )
        DateAndTimePickerRow(
            label = "Repayment Date",
            dateMillis = paidAtMillis,
            dateFormat = state.prefs.dateFormat,
            onDateTimeChanged = { paidAtMillis = it },
        )
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
    }
}

// =========================================================================
// 2. KOKO & INSTALLMENT MANAGEMENT
// =========================================================================

@Composable
fun KokoInstallmentsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var statusTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Active, 1 = Completed
    var providerFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddPlan by rememberSaveable { mutableStateOf(false) }
    var payPlanTargetPlanId by rememberSaveable { mutableStateOf<String?>(null) }
    var payPlanTargetScheduleId by rememberSaveable { mutableStateOf<String?>(null) }
    var editScheduleTargetPlanId by rememberSaveable { mutableStateOf<String?>(null) }

    val payPlanTarget = remember(payPlanTargetPlanId, payPlanTargetScheduleId, state.installmentPlans) {
        val plan = payPlanTargetPlanId?.let { id -> state.installmentPlans.find { it.plan.id == id } }
        plan?.let { p ->
            p to payPlanTargetScheduleId?.let { sid -> p.schedules.find { it.id == sid } }
        }
    }
    val editScheduleTarget = remember(editScheduleTargetPlanId, state.installmentPlans) {
        editScheduleTargetPlanId?.let { id -> state.installmentPlans.find { it.plan.id == id } }
    }

    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances

    val providers = remember(state.installmentPlans) {
        (listOf("KOKO") + state.installmentPlans.map { it.plan.providerName }).distinct()
    }
    val filteredPlans = state.installmentPlans.filter { p ->
        val matchesTab = if (statusTab == 0) p.plan.status == InstallmentPlanStatus.ACTIVE else p.plan.status != InstallmentPlanStatus.ACTIVE
        val matchesProvider = providerFilter == null || p.plan.providerName.equals(providerFilter, ignoreCase = true)
        matchesTab && matchesProvider
    }
    val totalRemaining = state.installmentPlans
        .filter { it.plan.status == InstallmentPlanStatus.ACTIVE }
        .sumOf { it.remainingMinor }
    val nextDueItem = state.installmentPlans
        .filter { it.plan.status == InstallmentPlanStatus.ACTIVE }
        .mapNotNull { plan -> plan.nextUnpaidSchedule?.let { plan to it } }
        .minByOrNull { it.second.dueDateMillis }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "KOKO & Installments",
                subtitle = "No duplicate expense on repayments",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddPlan = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add installment plan")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            item {
                WalletoraCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = semantic.heroBackground,
                    borderColor = Color.Transparent,
                ) {
                    Text("Total Remaining Installments", style = MaterialTheme.typography.labelMedium, color = semantic.heroContentSecondary)
                    BalanceText(totalRemaining, currency, hide, style = WalletoraThemeTokens.numeric.balanceHero, color = semantic.heroContentPrimary)
                    if (nextDueItem != null) {
                        Spacer(Modifier.height(8.dp))
                        val (plan, sched) = nextDueItem
                        val dueAmt = (sched.expectedAmountMinor + sched.feeAmountMinor - sched.paidAmountMinor).coerceAtLeast(0L)
                        Text(
                            "Next due: ${plan.plan.providerName} — ${plan.plan.productName} (${Money.format(dueAmt, currency, hideAmount = hide)}) on ${formatDateMillis(sched.dueDateMillis, state.prefs.dateFormat)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.heroAccent,
                        )
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = statusTab == 0, onClick = { statusTab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text("Active Plans")
                    }
                    SegmentedButton(selected = statusTab == 1, onClick = { statusTab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text("Completed")
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = providerFilter == null, onClick = { providerFilter = null }, label = { Text("All Providers") }) }
                    items(providers) { prov ->
                        FilterChip(selected = providerFilter == prov, onClick = { providerFilter = prov }, label = { Text(prov) })
                    }
                }
            }

            if (filteredPlans.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.CreditScore,
                        title = if (statusTab == 0) "No active installment plans" else "No completed plans",
                        description = "Track KOKO or custom installment plans with automatic or custom unequal schedules, partial payments, and reminders.",
                        actionLabel = "Add Installment Plan",
                        onAction = { showAddPlan = true },
                    )
                }
            } else {
                items(filteredPlans, key = { it.plan.id }) { item ->
                    val plan = item.plan
                    WalletoraCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusPill(plan.providerName, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                    if (plan.isExistingPreInstall) {
                                        StatusPill("Existing", semantic.neutralContainer, semantic.neutral)
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(plan.productName, style = MaterialTheme.typography.titleMedium)
                                Text(plan.merchantName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (plan.status == InstallmentPlanStatus.ACTIVE) {
                                IconButton(onClick = { editScheduleTargetPlanId = plan.id }) {
                                    Icon(Icons.Rounded.EditCalendar, contentDescription = "Edit schedule")
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BalanceText(item.remainingMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceMedium, color = semantic.expense)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Paid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BalanceText(item.totalPaidIncludingDownPaymentMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceSmall, color = semantic.income)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BalanceText(plan.totalPurchaseAmountMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceSmall)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${item.totalPaidInstallmentsCount} of ${item.totalInstallmentCount} installments paid",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                        // Summary row for 1st-day or pre-Walletora paid installments
                        if (item.prePaidInstallmentsCount > 0 && plan.downPaymentMinor > 0L) {
                            val preRange = if (item.prePaidInstallmentsCount == 1) {
                                "#1"
                            } else {
                                "#1–#${item.prePaidInstallmentsCount}"
                            }
                            val preLabel = if (plan.isExistingPreInstall) {
                                "$preRange • Paid before Walletora"
                            } else {
                                "$preRange • Paid on ${formatDateMillis(plan.purchaseDateMillis, state.prefs.dateFormat)}"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        preLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        Money.format(plan.downPaymentMinor, currency, hideAmount = hide),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.income,
                                    )
                                }
                                StatusPill("Paid", semantic.incomeContainer, semantic.income)
                            }
                        }
                        // Schedule list
                        item.schedules.forEach { sched ->
                            val schedRem = (sched.expectedAmountMinor - sched.paidAmountMinor).coerceAtLeast(0L)
                            val pillColor = when (sched.status) {
                                InstallmentScheduleStatus.PAID -> semantic.incomeContainer to semantic.income
                                InstallmentScheduleStatus.OVERDUE -> semantic.expenseContainer to semantic.expense
                                InstallmentScheduleStatus.PARTIALLY_PAID -> semantic.warningContainer to semantic.warning
                                InstallmentScheduleStatus.UPCOMING -> semantic.neutralContainer to semantic.neutral
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "#${sched.installmentNumber} • ${formatDateMillis(sched.dueDateMillis, state.prefs.dateFormat)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        "${Money.format(sched.paidAmountMinor, currency, hideAmount = hide)} / ${Money.format(sched.expectedAmountMinor, currency, hideAmount = hide)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(sched.status.displayName, pillColor.first, pillColor.second)
                                    if (sched.status != InstallmentScheduleStatus.PAID && schedRem > 0L) {
                                        TextButton(
                                            onClick = {
                                                payPlanTargetPlanId = plan.id
                                                payPlanTargetScheduleId = sched.id
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) { Text("Pay") }
                                    }
                                }
                            }
                        }
                        if (plan.status == InstallmentPlanStatus.ACTIVE) {
                            Spacer(Modifier.height(6.dp))
                            FilledTonalButton(
                                onClick = {
                                    payPlanTargetPlanId = plan.id
                                    payPlanTargetScheduleId = item.nextUnpaidSchedule?.id
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(WalletoraRadius.input),
                            ) {
                                Text("Pay Installment / Early Repayment")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPlan) {
        var planSaved by rememberSaveable { mutableStateOf(false) }
        var planSubmitError by rememberSaveable { mutableStateOf<String?>(null) }
        AddInstallmentPlanDialog(
            state = state,
            formSaved = planSaved,
            externalError = planSubmitError,
            onDismiss = { showAddPlan = false },
            onLaunchPicker = { viewModel.prepareForExternalSystemFlow() },
            onSubmit = { req, uris ->
                planSubmitError = null
                viewModel.createInstallmentPlan(
                    request = req,
                    attachmentUris = uris,
                    onSuccess = {
                        planSaved = true
                        showAddPlan = false
                    },
                    onError = { err -> planSubmitError = err },
                )
            },
        )
    }

    payPlanTarget?.let { (planItem, sched) ->
        var paymentSaved by rememberSaveable("pay_inst_saved_${planItem.plan.id}") { mutableStateOf(false) }
        PayInstallmentDialog(
            planItem = planItem,
            targetSchedule = sched,
            state = state,
            formSaved = paymentSaved,
            onLaunchPicker = { viewModel.prepareForExternalSystemFlow() },
            onDismiss = {
                payPlanTargetPlanId = null
                payPlanTargetScheduleId = null
            },
            onSubmit = { req, uris ->
                viewModel.payInstallment(
                    request = req,
                    attachmentUris = uris,
                    onSuccess = {
                        paymentSaved = true
                        payPlanTargetPlanId = null
                        payPlanTargetScheduleId = null
                    },
                )
            },
        )
    }

    editScheduleTarget?.let { planItem ->
        var scheduleSaved by rememberSaveable("edit_sched_saved_${planItem.plan.id}") { mutableStateOf(false) }
        EditInstallmentScheduleDialog(
            planItem = planItem,
            currency = currency,
            isSaving = state.isSaving,
            formSaved = scheduleSaved,
            onDismiss = { editScheduleTargetPlanId = null },
            onSave = { updated ->
                viewModel.updateInstallmentSchedules(
                    planId = planItem.plan.id,
                    schedules = updated,
                    onSuccess = {
                        scheduleSaved = true
                        editScheduleTargetPlanId = null
                    },
                )
            },
        )
    }
}

private fun ordinalLabel(n: Int): String {
    val mod100 = n % 100
    val suffix = when {
        mod100 in 11..13 -> "th"
        n % 10 == 1 -> "st"
        n % 10 == 2 -> "nd"
        n % 10 == 3 -> "rd"
        else -> "th"
    }
    return "$n$suffix"
}

@Composable
internal fun AddInstallmentPlanDialog(
    state: WalletoraUiState,
    onDismiss: () -> Unit,
    onLaunchPicker: () -> Unit,
    onSubmit: (CreateInstallmentPlanRequest, List<Uri>) -> Unit,
    formSaved: Boolean = false,
    externalError: String? = null,
) {
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val today = remember { LocalDate.now() }
    val todayEpochDay = remember { today.toEpochDay() }
    val defaultNextMonthEpochDay = remember { today.plusMonths(1).toEpochDay() }

    // Mode: false = New KOKO Purchase (1st payment paid on purchase date, rest as reminders)
    //       true  = Ongoing Plan (started before Walletora — skip already-paid installments)
    var isOngoingPlan by rememberSaveable { mutableStateOf(false) }

    var selectedPresetName by rememberSaveable { mutableStateOf(WalletoraPresets.installmentProviders.first().name) }
    var customProvider by rememberSaveable { mutableStateOf("") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var product by rememberSaveable { mutableStateOf("") }

    // Duration presets: 3 Months, 6 Months, or Custom
    var durationMode by rememberSaveable { mutableStateOf("3M") } // "3M", "6M", "CUSTOM"
    var customMonthsText by rememberSaveable { mutableStateOf("4") }
    val totalMonths = when (durationMode) {
        "3M" -> 3
        "6M" -> 6
        else -> (customMonthsText.toIntOrNull() ?: 3).coerceIn(2, 60)
    }

    // For Ongoing Plan: which installment is due next (2 = 2nd of 3, 3 = 3rd of 3, etc.)
    var nextInstallmentNum by rememberSaveable { mutableIntStateOf(2) }
    val safeNextInstallmentNum = nextInstallmentNum.coerceIn(1, totalMonths)

    // For New Purchase: 1st payment paid on purchase date (standard KOKO behavior)
    var firstPaidOnPurchase by rememberSaveable { mutableStateOf(true) }

    // Amount entry mode: Per Installment (default for KOKO) vs Total Purchase Price
    var amountMode by rememberSaveable { mutableStateOf("PER_INSTALLMENT") } // "PER_INSTALLMENT" or "TOTAL"
    var amountInput by rememberSaveable { mutableStateOf("") }

    var firstPaymentAccId by rememberSaveable {
        mutableStateOf(
            state.activeBankAccounts.firstOrNull()?.account?.id
                ?: state.activeAccounts.firstOrNull()?.account?.id
        )
    }
    var preferredAccId by rememberSaveable {
        mutableStateOf(
            state.activeBankAccounts.firstOrNull()?.account?.id
                ?: state.activeLiquidAccounts.firstOrNull()?.account?.id
        )
    }

    var purchaseEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var nextDueEpochDay by rememberSaveable { mutableLongStateOf(defaultNextMonthEpochDay) }
    var userEditedNextDue by rememberSaveable { mutableStateOf(false) }

    var reminderDaysCsv by rememberSaveable { mutableStateOf("7,3,1,0") }
    var notes by rememberSaveable { mutableStateOf("") }
    var attachedUriStrings by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }

    val selectedPreset = WalletoraPresets.installmentProviders.find { it.name == selectedPresetName }
        ?: WalletoraPresets.installmentProviders.first()
    val purchaseDate = LocalDate.ofEpochDay(purchaseEpochDay)
    val nextDueDate = LocalDate.ofEpochDay(nextDueEpochDay)
    val reminderDays = remember(reminderDaysCsv) {
        reminderDaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
    val attachedUris = remember(attachedUriStrings) { attachedUriStrings.map(Uri::parse) }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachedUriStrings = attachedUriStrings + uri.toString()
    }

    // Derive exact preview schedule & amounts in minor units
    val parsedAmountMinor = (Money.parseToMinorUnits(amountInput) as? Money.ParseResult.Success)?.minorUnits
    val alreadyPaidCount = when {
        isOngoingPlan -> (safeNextInstallmentNum - 1).coerceIn(0, totalMonths - 1)
        firstPaidOnPurchase -> 1
        else -> 0
    }
    val remainingInstallmentsCount = (totalMonths - alreadyPaidCount).coerceAtLeast(1)
    val startingScheduleNumber = alreadyPaidCount + 1

    val calculatedPlan = remember(
        parsedAmountMinor,
        amountMode,
        totalMonths,
        alreadyPaidCount,
        remainingInstallmentsCount,
        startingScheduleNumber,
        nextDueEpochDay,
    ) {
        if (parsedAmountMinor == null || parsedAmountMinor <= 0L) {
            null
        } else {
            val totalMinor = if (amountMode == "PER_INSTALLMENT") {
                runCatching { Math.multiplyExact(parsedAmountMinor, totalMonths.toLong()) }.getOrNull()
                    ?: return@remember null
            } else {
                parsedAmountMinor
            }
            val fullEqual = InstallmentScheduleCalculator.buildEqualSchedule(
                financedPrincipalMinor = totalMinor,
                installmentCount = totalMonths,
                firstDueDate = LocalDate.ofEpochDay(nextDueEpochDay),
                useMonthlyCalendarSteps = true,
                startingInstallmentNumber = 1,
            )
            val prePaidMinor = fullEqual.take(alreadyPaidCount).sumOf { it.expectedAmountMinor }
            val remainingMinor = Money.safeSubtract(totalMinor, prePaidMinor)
            if (remainingMinor <= 0L) {
                null
            } else {
                val upcomingSlots = InstallmentScheduleCalculator.buildEqualSchedule(
                    financedPrincipalMinor = remainingMinor,
                    installmentCount = remainingInstallmentsCount,
                    firstDueDate = LocalDate.ofEpochDay(nextDueEpochDay),
                    useMonthlyCalendarSteps = true,
                    startingInstallmentNumber = startingScheduleNumber,
                )
                Triple(totalMinor, prePaidMinor, upcomingSlots)
            }
        }
    }

    val hasUnsavedChanges = customProvider.isNotBlank() ||
        merchant.isNotBlank() ||
        product.isNotBlank() ||
        amountInput.isNotBlank() ||
        notes.isNotBlank() ||
        purchaseEpochDay != todayEpochDay ||
        attachedUriStrings.isNotEmpty() ||
        isOngoingPlan

    WalletoraFullScreenFormDialog(
        title = "Add KOKO / Installment",
        subtitle = if (isOngoingPlan) "Track remaining installments of an ongoing plan" else "Pay 1st installment & schedule reminders",
        primaryActionLabel = "Save Plan",
        primaryActionEnabled = !state.isSaving && product.isNotBlank() && calculatedPlan != null,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val provider = if (selectedPreset.name == "Custom Provider") customProvider.trim() else selectedPreset.name
            if (provider.isBlank() || product.isBlank()) {
                errorMsg = "Enter provider and product or purchase name."
                return@WalletoraFullScreenFormDialog
            }
            val planCalc = calculatedPlan
            if (planCalc == null) {
                errorMsg = "Enter a valid installment or total amount greater than zero."
                return@WalletoraFullScreenFormDialog
            }
            val (totalMinor, prePaidMinor, upcomingSlots) = planCalc
            if (!isOngoingPlan && prePaidMinor > 0L && firstPaymentAccId == null) {
                errorMsg = "Select the account or card used for the 1st payment."
                return@WalletoraFullScreenFormDialog
            }

            val effectivePurchaseDate = if (isOngoingPlan) {
                val inferred = nextDueDate.minusMonths(alreadyPaidCount.toLong())
                if (inferred.isAfter(today)) today else inferred
            } else {
                purchaseDate
            }

            onSubmit(
                CreateInstallmentPlanRequest(
                    providerName = provider,
                    merchantName = merchant.trim(),
                    productName = product.trim(),
                    totalPurchaseAmountMinor = totalMinor,
                    downPaymentMinor = prePaidMinor,
                    downPaymentAccountId = if (!isOngoingPlan && prePaidMinor > 0L) firstPaymentAccId else null,
                    isExistingPreInstall = isOngoingPlan,
                    purchaseDateMillis = WalletoraDateHelper.combineDateAndOptionalTime(effectivePurchaseDate, null),
                    customScheduleSlots = upcomingSlots,
                    installmentCount = upcomingSlots.size,
                    firstDueDate = nextDueDate,
                    intervalDays = 30,
                    preferredAccountId = preferredAccId ?: firstPaymentAccId,
                    categoryId = "cat_exp_shopping",
                    reminderLeadDaysCsv = reminderDays.sortedDescending().joinToString(","),
                    notes = notes.trim().ifBlank { null },
                    idempotencyKey = idempotencyKey,
                ),
                attachedUris,
            )
        },
    ) {
        // 1. New Purchase vs Ongoing Plan mode selector
        Text("What are you adding?", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(
                Triple(false, "New Purchase", "1st paid now, rest as reminders"),
                Triple(true, "Ongoing Plan", "Skip past payments, track left"),
            ).forEach { (ongoingOption, title, desc) ->
                val selected = isOngoingPlan == ongoingOption
                Surface(
                    onClick = {
                        isOngoingPlan = ongoingOption
                        errorMsg = null
                        if (ongoingOption && !userEditedNextDue) {
                            nextDueEpochDay = today.plusDays(14).toEpochDay()
                        } else if (!ongoingOption && !userEditedNextDue) {
                            nextDueEpochDay = purchaseDate.plusMonths(1).toEpochDay()
                        }
                    },
                    shape = RoundedCornerShape(WalletoraRadius.card),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else semantic.cardBorder,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            desc,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 2. Plan Duration (3 Months / 6 Months / Custom)
        WalletoraCard {
            Text("Installment Duration", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("3M" to "3 Months", "6M" to "6 Months", "CUSTOM" to "Custom").forEach { (key, label) ->
                    FilterChip(
                        selected = durationMode == key,
                        onClick = {
                            durationMode = key
                            errorMsg = null
                        },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (durationMode == "CUSTOM") {
                Spacer(Modifier.height(10.dp))
                WalletoraTextField(
                    value = customMonthsText,
                    onValueChange = { customMonthsText = it.filter(Char::isDigit).take(2); errorMsg = null },
                    label = "Total number of months (2–60)",
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                )
            }

            if (isOngoingPlan) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = semantic.cardBorder)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Which installment is due next?",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Previous installments will be skipped automatically without deducting from your balance.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val choices = remember(totalMonths) {
                    // Put 2nd..Nth first (most common for ongoing plans), then 1st at end
                    (2..totalMonths).toList() + listOf(1)
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(choices) { num ->
                        FilterChip(
                            selected = safeNextInstallmentNum == num,
                            onClick = { nextInstallmentNum = num; errorMsg = null },
                            label = { Text("${ordinalLabel(num)} of $totalMonths") },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                val helperSummary = if (alreadyPaidCount == 0) {
                    "All $totalMonths installments will be scheduled as upcoming reminders."
                } else {
                    val skippedRange = if (alreadyPaidCount == 1) "1st" else "1st–${ordinalLabel(alreadyPaidCount)}"
                    val trackedRange = if (remainingInstallmentsCount == 1) {
                        ordinalLabel(startingScheduleNumber)
                    } else {
                        "${ordinalLabel(startingScheduleNumber)}–${ordinalLabel(totalMonths)}"
                    }
                    "$skippedRange already paid before Walletora (skipped) • Tracking $trackedRange ($remainingInstallmentsCount remaining)."
                }
                Text(
                    helperSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // 3. Amount Entry (Per Installment default vs Total Price)
        WalletoraCard {
            Text("Installment Amount", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = amountMode == "PER_INSTALLMENT",
                    onClick = { amountMode = "PER_INSTALLMENT"; errorMsg = null },
                    label = { Text("Per Installment") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = amountMode == "TOTAL",
                    onClick = { amountMode = "TOTAL"; errorMsg = null },
                    label = { Text("Total Price") },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; errorMsg = null },
                currency = currency,
                label = if (amountMode == "PER_INSTALLMENT") {
                    if (isOngoingPlan) "Each monthly installment amount" else "1st installment amount (same each month)"
                } else {
                    "Total purchase amount (split across $totalMonths months)"
                },
                imeAction = ImeAction.Next,
            )
            if (!isOngoingPlan) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "1st installment paid on purchase date",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Deducts 1st payment now and schedules the other ${totalMonths - 1} as reminders",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = firstPaidOnPurchase, onCheckedChange = { firstPaidOnPurchase = it })
                }
            }
        }

        // 4. Live Schedule & Reminder Preview
        calculatedPlan?.let { (totalMinor, prePaidMinor, upcomingSlots) ->
            WalletoraCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                Text(
                    "Schedule & Reminders Preview ($totalMonths Months)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                if (alreadyPaidCount > 0) {
                    val preLabel = if (isOngoingPlan) {
                        if (alreadyPaidCount == 1) "#1 • Already paid before Walletora (skipped)"
                        else "#1–#$alreadyPaidCount • Already paid before Walletora (skipped)"
                    } else {
                        "#1 • Paid on ${WalletoraDateHelper.formatLocalDate(purchaseDate, state.prefs.dateFormat)}"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(preLabel, style = MaterialTheme.typography.bodySmall, color = semantic.income, modifier = Modifier.weight(1f))
                        Text(
                            Money.format(prePaidMinor, currency),
                            style = WalletoraThemeTokens.numeric.balanceSmall,
                            color = semantic.income,
                        )
                    }
                }
                upcomingSlots.forEach { slot ->
                    val slotDate = WalletoraDateHelper.toLocalDate(slot.dueDateMillis)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "#${slot.installmentNumber} • Reminder on ${WalletoraDateHelper.formatLocalDate(slotDate, state.prefs.dateFormat)}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            Money.format(slot.expectedAmountMinor, currency),
                            style = WalletoraThemeTokens.numeric.balanceSmall,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                val remainingTotal = Money.safeSubtract(totalMinor, prePaidMinor)
                Text(
                    if (isOngoingPlan) {
                        "Total Plan: ${Money.format(totalMinor, currency)} • Remaining: ${Money.format(remainingTotal, currency)} (no balance deducted today)"
                    } else {
                        "Total: ${Money.format(totalMinor, currency)} • Paid Now: ${Money.format(prePaidMinor, currency)} • Remaining Reminders: ${Money.format(remainingTotal, currency)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 5. Product, Merchant & Provider
        WalletoraCard {
            WalletoraTextField(
                value = product,
                onValueChange = { product = it; errorMsg = null },
                label = "Product / Purchase name",
                placeholder = "e.g., Wireless Earbuds, Shoes, Phone",
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            WalletoraTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = "Shop / Merchant (optional)",
                placeholder = "e.g., Daraz, Singer, Odel",
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            Text("Provider", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(WalletoraPresets.installmentProviders) { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { selectedPresetName = preset.name },
                        label = { Text(preset.name) },
                    )
                }
            }
            if (selectedPreset.name == "Custom Provider") {
                Spacer(Modifier.height(8.dp))
                WalletoraTextField(
                    value = customProvider,
                    onValueChange = { customProvider = it; errorMsg = null },
                    label = "Custom provider name",
                    imeAction = ImeAction.Next,
                )
            }
        }

        // 6. Dates & Accounts
        WalletoraCard {
            if (!isOngoingPlan) {
                LocalDatePickerButton(
                    label = if (firstPaidOnPurchase) "Purchase & 1st Payment Date" else "Purchase Date",
                    selectedDate = purchaseDate,
                    dateFormat = state.prefs.dateFormat,
                    allowFutureDates = false,
                    showQuickChips = true,
                    onDateSelected = { picked ->
                        purchaseEpochDay = picked.toEpochDay()
                        if (!userEditedNextDue) {
                            nextDueEpochDay = picked.plusMonths(1).toEpochDay()
                        }
                        errorMsg = null
                    },
                )
                if (firstPaidOnPurchase) {
                    Spacer(Modifier.height(12.dp))
                    AccountPickerDropdown(
                        label = "Account / Card for 1st payment",
                        accounts = state.activeAccounts,
                        selectedAccountId = firstPaymentAccId,
                        onSelect = { firstPaymentAccId = it.account.id; errorMsg = null },
                        currency = currency,
                        hideBalances = state.prefs.hideBalances,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            LocalDatePickerButton(
                label = "${ordinalLabel(startingScheduleNumber)} Installment Due Date",
                selectedDate = nextDueDate,
                dateFormat = state.prefs.dateFormat,
                allowFutureDates = true,
                showQuickChips = false,
                supportingText = if (remainingInstallmentsCount > 1) {
                    "Subsequent installments will be scheduled monthly from this date."
                } else {
                    "Reminder will fire before this final due date."
                },
                onDateSelected = { picked ->
                    nextDueEpochDay = picked.toEpochDay()
                    userEditedNextDue = true
                    errorMsg = null
                },
            )

            Spacer(Modifier.height(12.dp))
            AccountPickerDropdown(
                label = "Preferred account for future installments",
                accounts = state.activeLiquidAccounts,
                selectedAccountId = preferredAccId,
                onSelect = { preferredAccId = it.account.id },
                currency = currency,
                hideBalances = state.prefs.hideBalances,
            )
        }

        // 7. Reminders, Notes & Receipt
        Text("Reminders (days before due)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(7 to "7d", 3 to "3d", 1 to "1d", 0 to "Due").forEach { (d, label) ->
                FilterChip(
                    selected = d in reminderDays,
                    onClick = {
                        val updated = if (d in reminderDays) reminderDays - d else reminderDays + d
                        reminderDaysCsv = updated.sortedDescending().joinToString(",")
                    },
                    label = { Text(label) },
                )
            }
        }

        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
        OutlinedButton(
            onClick = {
                onLaunchPicker()
                docPicker.launch(arrayOf("image/*", "application/pdf"))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (attachedUris.isEmpty()) "Attach Receipt (optional)" else "${attachedUris.size} receipt(s) attached")
        }
        (errorMsg ?: externalError)?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Dedicated KOKO & Installment Payment quick-access flow linked from Payments & Transfers.
 * Connects directly to existing installment plans and the unified ledger engine (never duplicates
 * obligations or purchase expenses).
 */
@Composable
fun KokoPaymentQuickScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onCreateInstallmentPlan: () -> Unit,
) {
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val semantic = WalletoraThemeTokens.semantic
    val activePlans = remember(state.installmentPlans) {
        state.installmentPlans.filter { it.plan.status == InstallmentPlanStatus.ACTIVE && it.remainingMinor > 0L }
    }
    var selectedPlanId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedScheduleId by rememberSaveable { mutableStateOf<String?>(null) }
    val closeOnce = rememberOneShotClose(onBack)

    val selectedPlan = activePlans.find { it.plan.id == selectedPlanId }
    val selectedSchedule = selectedPlan?.schedules?.find { it.id == selectedScheduleId } ?: selectedPlan?.nextUnpaidSchedule

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "KOKO Payment",
                subtitle = "Record an installment payment against an active plan",
                onBack = closeOnce,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            if (activePlans.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "No active KOKO or installment plans",
                        description = "Record an installment plan first so Walletora can track your remaining balance, schedules, and reminders without double-counting expenses.",
                        actionLabel = "Add Installment Plan",
                        onAction = onCreateInstallmentPlan,
                    )
                }
            } else {
                item {
                    val totalRemaining = activePlans.sumOf { it.remainingMinor }
                    WalletoraCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = Color.Transparent,
                    ) {
                        Text(
                            "Total Remaining Installments",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        BalanceText(
                            minorUnits = totalRemaining,
                            currency = currency,
                            hideAmount = hide,
                            style = WalletoraThemeTokens.numeric.balanceLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Select a plan below to pay the next installment, partial amount, or early repayment.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }

                items(activePlans, key = { it.plan.id }) { item ->
                    val next = item.nextUnpaidSchedule
                    WalletoraCard(
                        onClick = {
                            selectedPlanId = item.plan.id
                            selectedScheduleId = next?.id
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusPill(
                                text = item.plan.providerName,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "${item.totalPaidInstallmentsCount}/${item.totalInstallmentCount} paid",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(item.plan.productName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            item.plan.merchantName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    Money.format(item.remainingMinor, currency, hideAmount = hide),
                                    style = WalletoraThemeTokens.numeric.balanceSmall,
                                    color = semantic.expense,
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Paid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    Money.format(item.totalPaidIncludingDownPaymentMinor, currency, hideAmount = hide),
                                    style = WalletoraThemeTokens.numeric.balanceSmall,
                                    color = semantic.income,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    Money.format(item.plan.totalPurchaseAmountMinor, currency, hideAmount = hide),
                                    style = WalletoraThemeTokens.numeric.balanceSmall,
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        if (next != null) {
                            val nextRem = (next.expectedAmountMinor - next.paidAmountMinor).coerceAtLeast(0L)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Next: Installment #${next.installmentNumber} (${Money.format(nextRem, currency, hideAmount = hide)}) • Due ${formatDateMillis(next.dueDateMillis, state.prefs.dateFormat)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (next.status == InstallmentScheduleStatus.OVERDUE) semantic.overdue else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                selectedPlanId = item.plan.id
                                selectedScheduleId = next?.id
                            },
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Pay This Plan")
                        }
                    }
                }
            }
        }
    }

    if (selectedPlan != null) {
        var kokoPaySaved by rememberSaveable("koko_pay_saved_${selectedPlan.plan.id}") { mutableStateOf(false) }
        PayInstallmentDialog(
            planItem = selectedPlan,
            targetSchedule = selectedSchedule,
            state = state,
            formSaved = kokoPaySaved,
            onLaunchPicker = { viewModel.prepareForExternalSystemFlow() },
            onDismiss = {
                selectedPlanId = null
                selectedScheduleId = null
            },
            onSubmit = { req, uris ->
                viewModel.payInstallment(
                    request = req,
                    attachmentUris = uris,
                    onSuccess = {
                        kokoPaySaved = true
                        selectedPlanId = null
                        selectedScheduleId = null
                        closeOnce()
                    },
                )
            },
        )
    }
}

@Composable
internal fun PayInstallmentDialog(
    planItem: InstallmentPlanWithDetails,
    targetSchedule: InstallmentScheduleEntity?,
    state: WalletoraUiState,
    formSaved: Boolean = false,
    onLaunchPicker: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (PayInstallmentRequest, List<Uri>) -> Unit,
) {
    val unpaidSchedules = remember(planItem.schedules) {
        planItem.schedules.filter { it.status != InstallmentScheduleStatus.PAID }
    }
    var chosenScheduleId by rememberSaveable(planItem.plan.id, targetSchedule?.id) {
        mutableStateOf(targetSchedule?.id ?: unpaidSchedules.firstOrNull()?.id)
    }
    val chosenSchedule = unpaidSchedules.find { it.id == chosenScheduleId } ?: targetSchedule
    val defaultAmt = chosenSchedule?.let { (it.expectedAmountMinor - it.paidAmountMinor).coerceAtLeast(0L) } ?: planItem.remainingMinor
    val initialPrincipal = remember(planItem.plan.id, chosenSchedule?.id) { Money.formatInputValue(defaultAmt) }
    var principalInput by rememberSaveable(planItem.plan.id, chosenSchedule?.id) { mutableStateOf(initialPrincipal) }
    var feeInput by rememberSaveable(planItem.plan.id, targetSchedule?.id) { mutableStateOf("") }
    var paymentMethodName by rememberSaveable(planItem.plan.id, targetSchedule?.id) {
        mutableStateOf(PaymentMethod.ONLINE_BANK_TRANSFER.name)
    }
    val paymentMethod = runCatching { PaymentMethod.valueOf(paymentMethodName) }.getOrDefault(PaymentMethod.ONLINE_BANK_TRANSFER)
    var accId by rememberSaveable(planItem.plan.id, targetSchedule?.id) {
        mutableStateOf(planItem.plan.preferredAccountId ?: state.activeLiquidAccounts.firstOrNull()?.account?.id)
    }
    var paidAtMillis by rememberSaveable(planItem.plan.id, targetSchedule?.id) {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var reference by rememberSaveable(planItem.plan.id, targetSchedule?.id) { mutableStateOf("") }
    var notes by rememberSaveable(planItem.plan.id, targetSchedule?.id) { mutableStateOf("") }
    var attachedUriStrings by rememberSaveable(planItem.plan.id, targetSchedule?.id) { mutableStateOf(emptyList<String>()) }
    val idempotencyKey = rememberSaveable(planItem.plan.id, targetSchedule?.id) { UUID.randomUUID().toString() }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachedUriStrings = attachedUriStrings + uri.toString()
    }

    val parsedP = Money.parseToMinorUnits(principalInput)
    val hasUnsavedChanges = principalInput != initialPrincipal ||
        feeInput.isNotBlank() ||
        reference.isNotBlank() ||
        notes.isNotBlank() ||
        attachedUriStrings.isNotEmpty()

    WalletoraFullScreenFormDialog(
        title = "Pay ${planItem.plan.providerName} Installment",
        subtitle = "${planItem.plan.productName} • Max: ${Money.format(planItem.remainingMinor, state.prefs.currency)}",
        primaryActionLabel = "Confirm Payment",
        primaryActionEnabled = !state.isSaving && parsedP is Money.ParseResult.Success && accId != null,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val fee = (Money.parseToMinorUnits(feeInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits ?: 0L
            onSubmit(
                PayInstallmentRequest(
                    planId = planItem.plan.id,
                    scheduleId = chosenSchedule?.id,
                    principalAmountMinor = (parsedP as Money.ParseResult.Success).minorUnits,
                    feeMinor = fee,
                    payingAccountId = accId!!,
                    paymentMethod = paymentMethod,
                    paidAtMillis = paidAtMillis,
                    referenceNumber = reference.ifBlank { null },
                    notes = notes.ifBlank { null },
                    idempotencyKey = idempotencyKey,
                ),
                attachedUriStrings.map(Uri::parse),
            )
        },
    ) {
        Text(
            "Supports partial, exact, or early multi-installment payments. Reduces liability without double-counting purchase expense.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (unpaidSchedules.size > 1) {
            Text("Apply to Installment", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(unpaidSchedules, key = { it.id }) { slot ->
                    val remSlot = (slot.expectedAmountMinor - slot.paidAmountMinor).coerceAtLeast(0L)
                    FilterChip(
                        selected = chosenScheduleId == slot.id,
                        onClick = {
                            chosenScheduleId = slot.id
                            principalInput = Money.formatInputValue(remSlot)
                        },
                        label = { Text("#${slot.installmentNumber} • ${Money.format(remSlot, state.prefs.currency)}") },
                    )
                }
            }
        }
        AmountInputField(
            value = principalInput,
            onValueChange = { principalInput = it },
            currency = state.prefs.currency,
            label = "Principal payment amount",
            errorMessage = (parsedP as? Money.ParseResult.Error)?.message,
            imeAction = ImeAction.Next,
        )
        AmountInputField(
            value = feeInput,
            onValueChange = { feeInput = it },
            currency = state.prefs.currency,
            label = "Late / service fee (optional)",
            imeAction = ImeAction.Next,
        )
        Text("Payment Method", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(PaymentMethod.ONLINE_BANK_TRANSFER, PaymentMethod.DEBIT_CARD, PaymentMethod.CASH, PaymentMethod.OTHER)) { m ->
                FilterChip(
                    selected = paymentMethod == m,
                    onClick = {
                        paymentMethodName = m.name
                        if (m == PaymentMethod.CASH) {
                            accId = state.activeCashWallets.firstOrNull()?.account?.id ?: accId
                        } else if (accId == SystemAccountIds.DEFAULT_CASH_WALLET) {
                            accId = state.activeBankAccounts.firstOrNull()?.account?.id ?: accId
                        }
                    },
                    label = { Text(m.displayName) },
                )
            }
        }
        AccountPickerDropdown(
            label = "Pay from account / wallet",
            accounts = state.activeLiquidAccounts,
            selectedAccountId = accId,
            onSelect = { accId = it.account.id },
            currency = state.prefs.currency,
            hideBalances = state.prefs.hideBalances,
        )
        DateAndTimePickerRow(
            label = "Payment Date",
            dateMillis = paidAtMillis,
            dateFormat = state.prefs.dateFormat,
            onDateTimeChanged = { paidAtMillis = it },
        )
        WalletoraTextField(
            value = reference,
            onValueChange = { reference = it },
            label = "Reference number (optional)",
            imeAction = ImeAction.Next,
        )
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
        OutlinedButton(
            onClick = {
                onLaunchPicker()
                docPicker.launch(arrayOf("image/*", "application/pdf"))
            },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (attachedUriStrings.isEmpty()) "Attach Receipt (optional)" else "${attachedUriStrings.size} receipt(s) attached")
        }
    }
}

@Composable
private fun EditInstallmentScheduleDialog(
    planItem: InstallmentPlanWithDetails,
    currency: String,
    isSaving: Boolean,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (List<InstallmentScheduleEntity>) -> Unit,
) {
    val initialInputs = remember(planItem.plan.id) {
        planItem.schedules.map { Money.formatInputValue(it.expectedAmountMinor) }
    }
    val initialEpochDays = remember(planItem.plan.id) {
        planItem.schedules.map { RecurrenceDateCalculator.millisToLocalDate(it.dueDateMillis).toEpochDay() }
    }
    var editableInputs by rememberSaveable(planItem.plan.id) { mutableStateOf(initialInputs) }
    var editableEpochDays by rememberSaveable(planItem.plan.id) { mutableStateOf(initialEpochDays) }

    val parsedSum = editableInputs.sumOf {
        (Money.parseToMinorUnits(it) as? Money.ParseResult.Success)?.minorUnits ?: 0L
    }
    val matchesTarget = parsedSum == planItem.plan.financedPrincipalMinor
    val hasUnsavedChanges = editableInputs != initialInputs || editableEpochDays != initialEpochDays

    WalletoraFullScreenFormDialog(
        title = "Edit Unequal Schedule",
        subtitle = "Target total: ${Money.format(planItem.plan.financedPrincipalMinor, currency)}",
        primaryActionLabel = "Save Schedule",
        primaryActionEnabled = !isSaving && matchesTarget,
        isSaving = isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val updated = planItem.schedules.mapIndexed { idx, sched ->
                val amt = (Money.parseToMinorUnits(editableInputs[idx]) as Money.ParseResult.Success).minorUnits
                sched.copy(
                    expectedAmountMinor = amt,
                    dueDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.ofEpochDay(editableEpochDays[idx])),
                )
            }
            onSave(updated)
        },
    ) {
        Text(
            "Schedule total must equal ${Money.format(planItem.plan.financedPrincipalMinor, currency)} (current sum: ${Money.format(parsedSum, currency)}).",
            style = MaterialTheme.typography.bodySmall,
            color = if (matchesTarget) WalletoraThemeTokens.semantic.income else MaterialTheme.colorScheme.error,
        )
        planItem.schedules.forEachIndexed { idx, sched ->
            val isLast = idx == planItem.schedules.lastIndex
            AmountInputField(
                value = editableInputs[idx],
                onValueChange = { next ->
                    editableInputs = editableInputs.toMutableList().also { it[idx] = next }
                },
                currency = currency,
                label = "Installment #${sched.installmentNumber} amount",
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
            )
            LocalDatePickerButton(
                label = "#${sched.installmentNumber} Due",
                selectedDate = LocalDate.ofEpochDay(editableEpochDays[idx]),
                onDateSelected = { picked ->
                    editableEpochDays = editableEpochDays.toMutableList().also { it[idx] = picked.toEpochDay() }
                },
            )
        }
    }
}

// =========================================================================
// 3. RECURRING BILLS, SUBSCRIPTIONS & EXPECTED INCOME
// =========================================================================

@Composable
fun RecurringBillsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Bills, 1 = Expected Income
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var confirmBillId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmOccId by rememberSaveable { mutableStateOf<String?>(null) }

    val confirmOccTarget = remember(confirmBillId, confirmOccId, state.recurringBills) {
        val billItem = confirmBillId?.let { id -> state.recurringBills.find { it.bill.id == id } }
        val occ = billItem?.occurrences?.find { it.id == confirmOccId }
        if (billItem != null && occ != null) billItem to occ else null
    }

    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val isExpectedIncomeTab = tab == 1
    val items = state.recurringBills.filter { !it.bill.isArchived && it.bill.isExpectedIncome == isExpectedIncomeTab }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Recurring Bills & Income",
                subtitle = "Manual confirmation required — never auto-deducted",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add recurring schedule")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text("Bills & Subscriptions")
                    }
                    SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text("Expected Income")
                    }
                }
            }

            if (items.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.EventRepeat,
                        title = if (isExpectedIncomeTab) "No recurring expected income" else "No recurring bills yet",
                        description = if (isExpectedIncomeTab) {
                            "Track expected monthly salary or retainers. Expected income never inflates balances until confirmed."
                        } else {
                            "Track internet, mobile, electricity, water, rent, subscriptions, and insurance with month-end & leap-year handling."
                        },
                        actionLabel = if (isExpectedIncomeTab) "Add Expected Income" else "Add Recurring Bill",
                        onAction = { showAddDialog = true },
                    )
                }
            } else {
                items(items, key = { it.bill.id }) { item ->
                    val bill = item.bill
                    val nextOcc = item.nextActionableOccurrence
                    WalletoraCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bill.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${bill.frequency.displayName}${if (bill.isVariableAmount) " • Variable amount" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BalanceText(bill.expectedAmountMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceMedium)
                        }
                        if (nextOcc != null) {
                            Spacer(Modifier.height(10.dp))
                            val pill = when (nextOcc.status) {
                                BillOccurrenceStatus.OVERDUE -> semantic.expenseContainer to semantic.expense
                                BillOccurrenceStatus.PARTIALLY_PAID -> semantic.warningContainer to semantic.warning
                                else -> semantic.transferContainer to semantic.transfer
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    StatusPill(nextOcc.status.displayName, pill.first, pill.second)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Due ${formatDateMillis(nextOcc.dueDateMillis, state.prefs.dateFormat)}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.skipBillOccurrence(nextOcc.id) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) { Text("Skip") }
                                    Button(
                                        onClick = {
                                            confirmBillId = bill.id
                                            confirmOccId = nextOcc.id
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    ) { Text(if (bill.isExpectedIncome) "Confirm Receipt" else "Confirm Paid") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var billSaved by rememberSaveable("add_bill_saved") { mutableStateOf(false) }
        AddRecurringBillDialog(
            isExpectedIncome = isExpectedIncomeTab,
            state = state,
            formSaved = billSaved,
            onDismiss = { showAddDialog = false },
            onSubmit = { req ->
                viewModel.createRecurringBill(
                    request = req,
                    onSuccess = {
                        billSaved = true
                        showAddDialog = false
                    },
                )
            },
        )
    }

    confirmOccTarget?.let { (billItem, occ) ->
        var occSaved by rememberSaveable("confirm_occ_saved_${occ.id}") { mutableStateOf(false) }
        ConfirmBillOccurrenceDialog(
            billItem = billItem,
            occurrence = occ,
            state = state,
            formSaved = occSaved,
            onDismiss = {
                confirmBillId = null
                confirmOccId = null
            },
            onSubmit = { req ->
                viewModel.confirmBillOccurrence(
                    request = req,
                    onSuccess = {
                        occSaved = true
                        confirmBillId = null
                        confirmOccId = null
                    },
                )
            },
        )
    }
}

@Composable
private fun AddRecurringBillDialog(
    isExpectedIncome: Boolean,
    state: WalletoraUiState,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (CreateRecurringBillRequest) -> Unit,
) {
    val cats = state.categories.filter {
        !it.isArchived && it.categoryType == if (isExpectedIncome) CategoryType.INCOME else CategoryType.EXPENSE
    }
    val todayEpochDay = remember { LocalDate.now().toEpochDay() }
    var name by rememberSaveable { mutableStateOf("") }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var isVariable by rememberSaveable { mutableStateOf(false) }
    var frequencyName by rememberSaveable { mutableStateOf(RecurrenceFrequency.MONTHLY.name) }
    var customDays by rememberSaveable { mutableStateOf("30") }
    var firstDueEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var categoryId by rememberSaveable { mutableStateOf(cats.firstOrNull()?.id) }
    LaunchedEffect(cats) {
        if (categoryId == null && cats.isNotEmpty()) {
            categoryId = cats.first().id
        }
    }
    var preferredAccId by rememberSaveable { mutableStateOf(state.activeLiquidAccounts.firstOrNull()?.account?.id) }
    var notes by rememberSaveable { mutableStateOf("") }

    val frequency = runCatching { RecurrenceFrequency.valueOf(frequencyName) }.getOrDefault(RecurrenceFrequency.MONTHLY)
    val firstDueDate = LocalDate.ofEpochDay(firstDueEpochDay)
    val parsed = Money.parseToMinorUnits(amountInput)
    val hasUnsavedChanges = name.isNotBlank() || amountInput.isNotBlank() || notes.isNotBlank() || isVariable

    WalletoraFullScreenFormDialog(
        title = if (isExpectedIncome) "Add Expected Income" else "Add Recurring Bill",
        subtitle = "Manual confirmation required — never auto-deducted",
        primaryActionLabel = "Save Schedule",
        primaryActionEnabled = !state.isSaving && name.isNotBlank() && parsed is Money.ParseResult.Success,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            onSubmit(
                CreateRecurringBillRequest(
                    name = name.trim(),
                    categoryId = categoryId,
                    expectedAmountMinor = (parsed as Money.ParseResult.Success).minorUnits,
                    isVariableAmount = isVariable,
                    frequency = frequency,
                    customIntervalDays = if (frequency == RecurrenceFrequency.CUSTOM_DAYS) customDays.toIntOrNull() else null,
                    firstDueDate = firstDueDate,
                    preferredAccountId = preferredAccId,
                    isExpectedIncome = isExpectedIncome,
                    notes = notes.ifBlank { null },
                )
            )
        },
    ) {
        WalletoraTextField(
            value = name,
            onValueChange = { name = it },
            label = if (isExpectedIncome) "Income schedule name (e.g., Monthly Salary)" else "Bill name (e.g., SLT Fiber, CEB Electricity)",
            imeAction = ImeAction.Next,
        )
        AmountInputField(
            value = amountInput,
            onValueChange = { amountInput = it },
            currency = state.prefs.currency,
            label = "Expected amount",
            errorMessage = if (amountInput.isNotBlank()) (parsed as? Money.ParseResult.Error)?.message else null,
            imeAction = ImeAction.Next,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Variable bill amount", style = MaterialTheme.typography.bodySmall)
            Switch(checked = isVariable, onCheckedChange = { isVariable = it })
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(RecurrenceFrequency.entries) { f ->
                FilterChip(selected = frequency == f, onClick = { frequencyName = f.name }, label = { Text(f.displayName) })
            }
        }
        if (frequency == RecurrenceFrequency.CUSTOM_DAYS) {
            WalletoraTextField(
                value = customDays,
                onValueChange = { customDays = it.filter(Char::isDigit).take(3) },
                label = "Repeat every N days",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            )
        }
        LocalDatePickerButton(
            label = "Next Due Date",
            selectedDate = firstDueDate,
            onDateSelected = { firstDueEpochDay = it.toEpochDay() },
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(cats, key = { it.id }) { c ->
                FilterChip(selected = categoryId == c.id, onClick = { categoryId = c.id }, label = { Text(c.name) })
            }
        }
        AccountPickerDropdown(
            label = "Preferred Account",
            accounts = state.activeLiquidAccounts,
            selectedAccountId = preferredAccId,
            onSelect = { preferredAccId = it.account.id },
            currency = state.prefs.currency,
            hideBalances = state.prefs.hideBalances,
        )
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
    }
}

@Composable
private fun ConfirmBillOccurrenceDialog(
    billItem: RecurringBillWithOccurrences,
    occurrence: BillOccurrenceEntity,
    state: WalletoraUiState,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (ConfirmBillOccurrenceRequest) -> Unit,
) {
    val rem = (occurrence.expectedAmountMinor - occurrence.actualPaidAmountMinor).coerceAtLeast(0L)
    val initialAmount = remember(occurrence.id) { Money.formatInputValue(rem) }
    var amountInput by rememberSaveable(occurrence.id) { mutableStateOf(initialAmount) }
    var accId by rememberSaveable(occurrence.id) {
        mutableStateOf(billItem.bill.preferredAccountId ?: state.activeLiquidAccounts.firstOrNull()?.account?.id)
    }
    var paidAtMillis by rememberSaveable(occurrence.id) {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var markFull by rememberSaveable(occurrence.id) { mutableStateOf(true) }
    var notes by rememberSaveable(occurrence.id) { mutableStateOf("") }
    val idempotencyKey = rememberSaveable(occurrence.id) { UUID.randomUUID().toString() }

    val parsed = Money.parseToMinorUnits(amountInput)
    val hasUnsavedChanges = amountInput != initialAmount || notes.isNotBlank() || !markFull

    WalletoraFullScreenFormDialog(
        title = "Confirm ${billItem.bill.name}",
        subtitle = "Due: ${formatDateMillis(occurrence.dueDateMillis, state.prefs.dateFormat)}",
        primaryActionLabel = if (billItem.bill.isExpectedIncome) "Confirm Receipt" else "Confirm Paid",
        primaryActionEnabled = !state.isSaving && parsed is Money.ParseResult.Success && accId != null,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            onSubmit(
                ConfirmBillOccurrenceRequest(
                    occurrenceId = occurrence.id,
                    actualAmountMinor = (parsed as Money.ParseResult.Success).minorUnits,
                    accountId = accId!!,
                    paidAtMillis = paidAtMillis,
                    markFullySettled = markFull,
                    notes = notes.ifBlank { null },
                    idempotencyKey = idempotencyKey,
                )
            )
        },
    ) {
        AmountInputField(
            value = amountInput,
            onValueChange = { amountInput = it },
            currency = state.prefs.currency,
            label = "Actual paid / received amount",
            errorMessage = (parsed as? Money.ParseResult.Error)?.message,
            imeAction = ImeAction.Next,
        )
        AccountPickerDropdown(
            label = if (billItem.bill.isExpectedIncome) "Receiving account" else "Paying account",
            accounts = state.activeAccounts,
            selectedAccountId = accId,
            onSelect = { accId = it.account.id },
            currency = state.prefs.currency,
            hideBalances = state.prefs.hideBalances,
        )
        DateAndTimePickerRow(
            label = "Payment Date",
            dateMillis = paidAtMillis,
            dateFormat = state.prefs.dateFormat,
            onDateTimeChanged = { paidAtMillis = it },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mark this occurrence fully settled", style = MaterialTheme.typography.bodySmall)
            Switch(checked = markFull, onCheckedChange = { markFull = it })
        }
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Reference / Note",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
    }
}

// =========================================================================
// 4. FINANCIAL CALENDAR
// =========================================================================

@Composable
fun FinancialCalendarScreen(
    state: WalletoraUiState,
    onBack: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenInstallments: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenLoans: () -> Unit,
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances

    val txsByDate = remember(state.postedTransactions) {
        state.postedTransactions.groupBy { RecurrenceDateCalculator.millisToLocalDate(it.header.occurredAtMillis) }
    }
    val upcomingByDate = remember(state.upcomingPayments) {
        state.upcomingPayments.groupBy { RecurrenceDateCalculator.millisToLocalDate(it.dueDateMillis) }
    }

    val firstOfMonth = displayedMonth.atDay(1)
    val startOffset = (firstOfMonth.dayOfWeek.value - 1) // Monday = 0
    val daysInMonth = displayedMonth.lengthOfMonth()
    val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy") }

    val selectedDayTxs = txsByDate[selectedDate].orEmpty()
    val selectedDayDue = upcomingByDate[selectedDate].orEmpty()

    Scaffold(
        topBar = { WalletoraTopBar(title = "Financial Calendar", subtitle = "Daily activity & upcoming due dates", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            item {
                WalletoraCard {
                    // Month navigation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(displayedMonth.format(monthFmt), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                        }
                    }

                    // Weekday headers (Mon..Sun)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Text(
                                text = d,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            )
                        }
                    }

                    // Calendar grid rows
                    for (row in 0 until totalCells / 7) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNum = cellIndex - startOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val date = displayedMonth.atDay(dayNum)
                                    val isSel = date == selectedDate
                                    val isToday = date == LocalDate.now()
                                    val dayTxs = txsByDate[date].orEmpty()
                                    val dayDue = upcomingByDate[date].orEmpty()
                                    val hasIncome = dayTxs.any { it.postings.any { p -> p.accountId == SystemAccountIds.INCOME } }
                                    val hasExpense = dayTxs.any { it.postings.any { p -> p.accountId == SystemAccountIds.EXPENSE } }
                                    val hasOverdue = dayDue.any { it.isOverdue }
                                    val hasUpcoming = dayDue.isNotEmpty()

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    isSel -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable { selectedDate = date }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isSel || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (hasIncome) Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSel) Color(0xFF86EFAC) else semantic.income))
                                            if (hasExpense) Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSel) Color.White else semantic.expense))
                                            if (hasOverdue) Box(Modifier.size(5.dp).clip(CircleShape).background(semantic.expense))
                                            else if (hasUpcoming) Box(Modifier.size(5.dp).clip(CircleShape).background(semantic.warning))
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(48.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendDot("Income", semantic.income)
                        LegendDot("Expense", semantic.expense)
                        LegendDot("Due / Bill", semantic.warning)
                    }
                }
            }

            item {
                SectionHeader(title = selectedDate.format(dayFmt))
            }

            if (selectedDayDue.isEmpty() && selectedDayTxs.isEmpty()) {
                item {
                    WalletoraCard {
                        Text(
                            "No transactions or scheduled payments on this day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(selectedDayDue, key = { it.id }) { due ->
                    WalletoraCard(
                        onClick = {
                            when (due.kind) {
                                com.example.myapplication.walletora.data.repository.UpcomingPaymentKind.INSTALLMENT -> onOpenInstallments()
                                com.example.myapplication.walletora.data.repository.UpcomingPaymentKind.RECURRING_BILL -> onOpenBills()
                                com.example.myapplication.walletora.data.repository.UpcomingPaymentKind.LOAN -> onOpenLoans()
                            }
                        }
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(
                                    text = if (due.isOverdue) "Overdue ${due.kind.label}" else due.kind.label,
                                    containerColor = if (due.isOverdue) semantic.expenseContainer else semantic.warningContainer,
                                    contentColor = if (due.isOverdue) semantic.expense else semantic.warning,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(due.title, style = MaterialTheme.typography.titleSmall)
                                Text(due.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            BalanceText(due.amountMinor, currency, hide, style = WalletoraThemeTokens.numeric.balanceSmall)
                        }
                    }
                }
                items(selectedDayTxs, key = { it.header.id }) { tx ->
                    WalletoraCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        TransactionRowItem(
                            tx = tx,
                            categoriesById = state.categoriesById,
                            accountsById = state.accountsById,
                            dateFormat = state.prefs.dateFormat,
                            hideBalances = hide,
                            onClick = { onOpenTransaction(tx.header.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
