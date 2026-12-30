package com.example.myapplication.walletora.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.util.UUID

/**
 * Improved main Add Transaction sheet with clear, uncrowded primary actions:
 * 1. Add Expense (Single / Multiple Expenses)
 * 2. Add Income
 * 3. Payments & Transfers (Bank Transfer, Card Payment, ATM Withdrawal, KOKO Payment, Other Movements)
 * Plus compact shortcuts to Refund, KOKO Plans, Loans, and Recurring Bills.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddActionSheet(
    onDismiss: () -> Unit,
    onSelectExpense: () -> Unit,
    onSelectMultipleExpenses: () -> Unit,
    onSelectIncome: () -> Unit,
    onSelectPaymentsAndTransfers: () -> Unit,
    onSelectRefund: () -> Unit,
    onSelectInstallment: () -> Unit,
    onSelectLoan: () -> Unit,
    onSelectBills: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = WalletoraRadius.sheet, topEnd = WalletoraRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WalletoraSpacing.lg)
                .padding(bottom = WalletoraSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Record Transaction", style = MaterialTheme.typography.titleLarge)
            Text(
                "All entries update your unified offline ledger atomically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))

            QuickActionRow(
                icon = Icons.AutoMirrored.Rounded.TrendingDown,
                title = "Add Expense",
                subtitle = "Single expense or record a full day's multiple expenses",
                tint = semantic.expense,
                bg = semantic.expenseContainer,
                onClick = { onDismiss(); onSelectExpense() },
            )
            QuickActionRow(
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                title = "Add Income",
                subtitle = "Salary, freelance, business, bonus, or interest (supports past dates)",
                tint = semantic.income,
                bg = semantic.incomeContainer,
                onClick = { onDismiss(); onSelectIncome() },
            )
            QuickActionRow(
                icon = Icons.AutoMirrored.Rounded.CompareArrows,
                title = "Payments & Transfers",
                subtitle = "Bank transfer, card payment, ATM withdrawal, KOKO & account moves",
                tint = MaterialTheme.colorScheme.primary,
                bg = MaterialTheme.colorScheme.primaryContainer,
                onClick = { onDismiss(); onSelectPaymentsAndTransfers() },
            )

            Spacer(Modifier.height(2.dp))
            Text(
                "Quick Shortcuts",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickCompactTile(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Multi Expense",
                    tint = semantic.expense,
                    onClick = { onDismiss(); onSelectMultipleExpenses() },
                    modifier = Modifier.weight(1f),
                )
                QuickCompactTile(
                    icon = Icons.Rounded.Replay,
                    label = "Refund",
                    tint = semantic.income,
                    onClick = { onDismiss(); onSelectRefund() },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickCompactTile(
                    icon = Icons.Rounded.CalendarMonth,
                    label = "KOKO Plans",
                    tint = semantic.warning,
                    onClick = { onDismiss(); onSelectInstallment() },
                    modifier = Modifier.weight(1f),
                )
                QuickCompactTile(
                    icon = Icons.Rounded.Handshake,
                    label = "Loans",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { onDismiss(); onSelectLoan() },
                    modifier = Modifier.weight(1f),
                )
                QuickCompactTile(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    label = "Bills",
                    tint = semantic.transfer,
                    onClick = { onDismiss(); onSelectBills() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
) {
    WalletoraCard(onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickCompactTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WalletoraCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(12.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/**
 * Unified "Add Expenses" screen supporting both:
 * 1. Single Expense (fast manual entry, quick templates, receipts)
 * 2. Multiple Expenses (full daily batch with presets, mixed payment methods, atomic commit)
 */
@Composable
fun AddExpenseScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    initialTemplateId: String? = null,
    duplicateTxId: String? = null,
    initialMultipleMode: Boolean = false,
    onBack: () -> Unit,
    onFixOpeningBalanceDate: ((String) -> Unit)? = null,
) {
    var multipleMode by rememberSaveable { mutableStateOf(initialMultipleMode && initialTemplateId == null && duplicateTxId == null) }

    if (multipleMode) {
        MultipleExpensesScreenContent(
            state = state,
            viewModel = viewModel,
            onSwitchToSingle = { multipleMode = false },
            onBack = onBack,
        )
        return
    }

    val semantic = WalletoraThemeTokens.semantic
    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }
    val initialTemplate = remember(initialTemplateId, state.templates) {
        initialTemplateId?.let { id -> state.templates.find { it.id == id } }
    }
    val duplicateTx = remember(duplicateTxId, state.visibleTransactions) {
        duplicateTxId?.let { id -> state.visibleTransactions.find { it.header.id == id } }
    }

    val startAmount = initialTemplate?.amountMinor?.let { Money.formatInputValue(it) }
        ?: duplicateTx?.header?.displayAmountMinor?.let { Money.formatInputValue(it) }
        ?: ""
    val startMerchant = initialTemplate?.merchantOrRecipient ?: duplicateTx?.header?.merchantOrRecipient ?: ""
    val startNotes = initialTemplate?.notes ?: duplicateTx?.header?.notes ?: ""

    var amountInput by rememberSaveable { mutableStateOf(startAmount) }
    var selectedCategoryId by rememberSaveable {
        mutableStateOf(
            initialTemplate?.categoryId
                ?: duplicateTx?.header?.categoryId
                ?: expenseCategories.firstOrNull()?.id
        )
    }
    var paymentMethodName by rememberSaveable {
        mutableStateOf(
            (initialTemplate?.paymentMethod
                ?: duplicateTx?.header?.paymentMethod
                ?: PaymentMethod.CASH).name
        )
    }
    val paymentMethod = runCatching { PaymentMethod.valueOf(paymentMethodName) }.getOrDefault(PaymentMethod.CASH)

    var selectedAccountId by rememberSaveable {
        mutableStateOf(
            initialTemplate?.accountId
                ?: duplicateTx?.postings?.firstOrNull { state.accountsById[it.accountId]?.isSystem == false }?.accountId
                ?: state.activeCashWallets.firstOrNull()?.account?.id
                ?: state.activeAccounts.firstOrNull()?.account?.id
        )
    }
    var selectedCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var merchant by rememberSaveable { mutableStateOf(startMerchant) }
    var occurredAtMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var friendName by rememberSaveable { mutableStateOf("") }
    var mergeIntoExistingFriendTab by rememberSaveable { mutableStateOf(true) }
    var hasRepaymentDueDate by rememberSaveable { mutableStateOf(false) }
    var repaymentDueEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().plusDays(7).toEpochDay()) }
    var reference by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf(startNotes) }
    var allowOverdraft by rememberSaveable { mutableStateOf(false) }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var attachedUriStrings by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var usedTemplateId by rememberSaveable { mutableStateOf(initialTemplateId) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachedUriStrings = attachedUriStrings + uri.toString()
    }

    val isFriendPaid = paymentMethod == PaymentMethod.FRIEND_PAID
    val matchingOpenFriendLoan = remember(friendName, state.activeLoansIOwe) {
        val q = friendName.trim()
        if (q.isBlank()) null
        else state.activeLoansIOwe.firstOrNull { it.loan.counterpartyName.equals(q, ignoreCase = true) }
    }

    val eligibleAccounts = remember(state.activeAccounts, paymentMethod) {
        when (paymentMethod) {
            PaymentMethod.CASH -> state.activeCashWallets.ifEmpty { state.activeAccounts }
            PaymentMethod.CREDIT_CARD -> state.activeCreditCards.ifEmpty { state.activeAccounts }
            PaymentMethod.DEBIT_CARD, PaymentMethod.ONLINE_BANK_TRANSFER -> state.activeBankAccounts.ifEmpty { state.activeAccounts }
            PaymentMethod.FRIEND_PAID -> emptyList()
            PaymentMethod.OTHER -> state.activeAccounts
        }
    }

    LaunchedEffect(expenseCategories) {
        if (selectedCategoryId == null && expenseCategories.isNotEmpty()) {
            selectedCategoryId = expenseCategories.first().id
        }
    }

    LaunchedEffect(paymentMethod, eligibleAccounts) {
        if (!isFriendPaid && eligibleAccounts.none { it.account.id == selectedAccountId }) {
            selectedAccountId = eligibleAccounts.firstOrNull()?.account?.id
        }
    }

    val selectedAccount = if (isFriendPaid) null else state.activeAccounts.find { it.account.id == selectedAccountId }
    val parsedAmount = Money.parseToMinorUnits(amountInput)
    val amountError = if (amountInput.isNotBlank() && parsedAmount is Money.ParseResult.Error) parsedAmount.message else null
    val isFormValid = parsedAmount is Money.ParseResult.Success &&
        selectedCategoryId != null &&
        if (isFriendPaid) friendName.isNotBlank() else selectedAccountId != null
    val hasUnsaved = amountInput != startAmount ||
        merchant != startMerchant ||
        friendName.isNotBlank() ||
        reference.isNotBlank() ||
        notes != startNotes ||
        attachedUriStrings.isNotEmpty()

    WalletoraFormScreenScaffold(
        title = "Add Expenses",
        subtitle = "Single expense or batch daily entry",
        primaryActionLabel = if (isFriendPaid) "Save Friend-Paid Expense" else "Save Expense",
        primaryActionEnabled = isFormValid,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        onPrimaryAction = {
            val amt = (parsedAmount as Money.ParseResult.Success).minorUnits
            inlineError = null
            if (isFriendPaid) {
                val dueMillis = if (hasRepaymentDueDate) {
                    RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.ofEpochDay(repaymentDueEpochDay))
                } else null
                viewModel.recordFriendPaidExpense(
                    request = RecordFriendPaidExpenseRequest(
                        amountMinor = amt,
                        categoryId = selectedCategoryId,
                        friendName = friendName.trim(),
                        existingLoanId = if (mergeIntoExistingFriendTab) matchingOpenFriendLoan?.loan?.id else null,
                        merchantOrRecipient = merchant.ifBlank { null },
                        occurredAtMillis = occurredAtMillis,
                        dueDateMillis = dueMillis,
                        referenceNumber = reference.ifBlank { null },
                        notes = notes.ifBlank { null },
                        idempotencyKey = idempotencyKey,
                    ),
                    attachmentUris = attachedUriStrings.map(Uri::parse),
                    onSuccess = {
                        formSaved = true
                        closeOnce()
                    },
                    onError = { err -> inlineError = err },
                )
            } else {
                viewModel.recordExpense(
                    request = RecordExpenseRequest(
                        amountMinor = amt,
                        categoryId = selectedCategoryId,
                        paymentMethod = paymentMethod,
                        sourceAccountId = selectedAccountId!!,
                        linkedCardId = selectedCardId,
                        merchantOrRecipient = merchant.ifBlank { null },
                        occurredAtMillis = occurredAtMillis,
                        referenceNumber = reference.ifBlank { null },
                        notes = notes.ifBlank { null },
                        allowNegativeBalance = allowOverdraft,
                        allowPredatingOpening = allowPredatingOpening,
                        idempotencyKey = idempotencyKey,
                    ),
                    attachmentUris = attachedUriStrings.map(Uri::parse),
                    templateUsedId = usedTemplateId,
                    onSuccess = {
                        formSaved = true
                        closeOnce()
                    },
                    onError = { err -> inlineError = err },
                )
            }
        },
    ) {
        // Single Expense / Multiple Expenses mode selector
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = true,
                onClick = {},
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("Single Expense") }
            SegmentedButton(
                selected = false,
                onClick = { multipleMode = true },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("Multiple Expenses") }
        }

        // Quick Reusable Templates Strip
        if (state.templates.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Quick Daily Favourites", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.templates.filter { it.transactionType == TransactionType.EXPENSE }, key = { it.id }) { tpl ->
                        AssistChip(
                            onClick = {
                                tpl.amountMinor?.let { amountInput = Money.formatInputValue(it) }
                                tpl.categoryId?.let { selectedCategoryId = it }
                                paymentMethodName = tpl.paymentMethod.name
                                tpl.accountId?.let { selectedAccountId = it }
                                merchant = tpl.merchantOrRecipient ?: tpl.name
                                notes = tpl.notes ?: ""
                                usedTemplateId = tpl.id
                                inlineError = null
                            },
                            label = {
                                val amtLabel = tpl.amountMinor?.let { " • ${Money.formatCompact(it, state.prefs.currency)}" } ?: ""
                                Text("${tpl.name}$amtLabel")
                            },
                            leadingIcon = { Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
        }

        // Amount Input Card
        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = state.prefs.currency,
                label = "Expense amount",
                errorMessage = amountError,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("100", "250", "500", "1000", "2500", "5000").forEach { quick ->
                    item {
                        SuggestionChip(
                            onClick = { amountInput = quick; inlineError = null },
                            label = { Text("+ $quick") },
                        )
                    }
                }
            }
        }

        // Prominent Transaction Date Card (immediately visible without scrolling past notes/receipts)
        WalletoraCard {
            DateAndTimePickerRow(
                label = "Transaction Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
            )
        }

        // Category Selection
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(expenseCategories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                        leadingIcon = {
                            Icon(
                                imageVector = categoryIconForKey(cat.iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }

        // Payment Method Selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Payment Method", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PaymentMethod.entries) { method ->
                    FilterChip(
                        selected = paymentMethod == method,
                        onClick = {
                            paymentMethodName = method.name
                            selectedCardId = null
                            inlineError = null
                        },
                        label = { Text(method.displayName) },
                    )
                }
            }
        }

        if (isFriendPaid) {
            WalletoraCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Handshake,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Your Cash & Bank balances stay untouched. This expense counts in your Reports & Budgets and is added to Personal Loans → Money I Owe. When you pay your friend back later, it won't double-count the expense.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            if (state.activeLoansIOwe.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Friends you currently owe", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.activeLoansIOwe.distinctBy { it.loan.counterpartyName.lowercase() }, key = { it.loan.id }) { loanItem ->
                            val selected = friendName.trim().equals(loanItem.loan.counterpartyName, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    friendName = loanItem.loan.counterpartyName
                                    mergeIntoExistingFriendTab = true
                                    inlineError = null
                                },
                                label = {
                                    Text(
                                        "${loanItem.loan.counterpartyName} (${Money.formatCompact(loanItem.outstandingPrincipalMinor, state.prefs.currency, hideAmount = state.prefs.hideBalances)})"
                                    )
                                },
                            )
                        }
                    }
                }
            }

            WalletoraTextField(
                value = friendName,
                onValueChange = { friendName = it; inlineError = null },
                label = "Friend who paid *",
                placeholder = "e.g., Kasun, Nimal",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )

            matchingOpenFriendLoan?.let { existingLoan ->
                WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Add to ${existingLoan.loan.counterpartyName}'s open balance",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                            )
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Set repayment due date & reminder", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text("Optional — appears in Upcoming Payments", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = hasRepaymentDueDate, onCheckedChange = { hasRepaymentDueDate = it })
            }
            if (hasRepaymentDueDate) {
                LocalDatePickerButton(
                    label = "Repayment Due Date",
                    selectedDate = LocalDate.ofEpochDay(repaymentDueEpochDay),
                    dateFormat = state.prefs.dateFormat,
                    allowFutureDates = true,
                    showQuickChips = false,
                    onDateSelected = { repaymentDueEpochDay = it.toEpochDay() },
                )
            }
        } else {
            // Source Account / Wallet Picker
            AccountPickerDropdown(
                label = if (paymentMethod == PaymentMethod.CREDIT_CARD) "Credit Card Account" else "Source Account / Wallet",
                accounts = eligibleAccounts,
                selectedAccountId = selectedAccountId,
                onSelect = {
                    selectedAccountId = it.account.id
                    selectedCardId = null
                    inlineError = null
                },
                currency = state.prefs.currency,
                hideBalances = state.prefs.hideBalances,
            )

            if (selectedAccount != null && selectedAccount.linkedCards.isNotEmpty() && paymentMethod == PaymentMethod.DEBIT_CARD) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(selectedAccount.linkedCards, key = { it.id }) { card ->
                        FilterChip(
                            selected = selectedCardId == card.id,
                            onClick = { selectedCardId = if (selectedCardId == card.id) null else card.id },
                            label = { Text("${card.cardNickname}${card.lastFourDigits?.let { " ••••$it" } ?: ""}") },
                            leadingIcon = { Icon(Icons.Rounded.CreditCard, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }

            if (selectedAccount != null && parsedAmount is Money.ParseResult.Success) {
                val isCc = selectedAccount.account.accountType == AccountType.CREDIT_CARD
                val projected = if (isCc) {
                    selectedAccount.displayBalanceMinor + parsedAmount.minorUnits
                } else {
                    selectedAccount.displayBalanceMinor - parsedAmount.minorUnits
                }
                val isShort = !isCc && projected < 0L
                WalletoraCard(
                    containerColor = if (isShort) semantic.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (isCc) "Projected card debt" else "Projected ${selectedAccount.account.nickname} balance",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            Money.format(projected, state.prefs.currency, hideAmount = state.prefs.hideBalances),
                            style = WalletoraThemeTokens.numeric.balanceSmall,
                            color = if (isShort) semantic.warning else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (isShort) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        ) {
                            Text("Allow negative/backdated balance", style = MaterialTheme.typography.labelSmall)
                            Switch(checked = allowOverdraft, onCheckedChange = { allowOverdraft = it })
                        }
                    }
                }
            }
        }

        WalletoraTextField(
            value = merchant,
            onValueChange = { merchant = it },
            label = "Merchant / Payee (optional)",
            placeholder = "e.g., Keells, PickMe, Cafe",
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next,
        )

        WalletoraTextField(
            value = reference,
            onValueChange = { reference = it },
            label = "Reference / Receipt # (optional)",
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
                viewModel.prepareForExternalSystemFlow()
                docPicker.launch(arrayOf("image/*", "application/pdf"))
            },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.AttachFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (attachedUriStrings.isEmpty()) "Attach Receipt Photo or PDF" else "${attachedUriStrings.size} attachment(s) ready")
        }

        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
                    selectedAccountId?.let { accId ->
                        onFixOpeningBalanceDate?.let { fix ->
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { fix(accId) },
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Adjust Account Opening Balance Date")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow predating opening balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowPredatingOpening, onCheckedChange = { allowPredatingOpening = it; inlineError = null })
                    }
                }
            }
        }
    }
}

private enum class BankTransferPurposeOption(
    val label: String,
    val ledgerMode: OnlineTransferMode,
    val defaultCategoryId: String?,
    val helperText: String,
) {
    PERSONAL("Personal payment", OnlineTransferMode.EXTERNAL_EXPENSE, "cat_exp_other", "Recognizes transfer + fee as an expense."),
    SHOPPING("Shopping", OnlineTransferMode.EXTERNAL_EXPENSE, "cat_exp_shopping", "Recognizes purchase + fee under Shopping."),
    FAMILY("Family support", OnlineTransferMode.EXTERNAL_EXPENSE, "cat_exp_family", "Recognizes transfer + fee under Family."),
    BILLS("Bills", OnlineTransferMode.EXTERNAL_EXPENSE, "cat_exp_utilities", "Recognizes bill payment + fee under Utility Bills."),
    LOAN_GIVEN("Loan given", OnlineTransferMode.LOAN_GIVEN, null, "Creates a Money Owed To Me receivable (principal not counted as expense; fee recorded separately)."),
    DEBT_REPAYMENT("Debt repayment", OnlineTransferMode.DEBT_REPAYMENT, null, "Reduces an existing Money I Owe debt (principal not counted as expense; fee recorded separately)."),
    OTHER("Other", OnlineTransferMode.EXTERNAL_EXPENSE, "cat_exp_other", "Choose any expense category for this external bank transfer."),
}

/**
 * Complete External Bank Transfer recording workflow.
 * Supports saved recipients, Sri Lankan bank presets, live projected balance preview,
 * clear purpose classification (Personal payment, Shopping, Family support, Bills,
 * Loan given, Debt repayment linked to active loans, Other), transfer fee separation,
 * historical dates, receipt attachments, and guaranteed post-save navigation back.
 */
@Composable
fun OnlineBankTransferScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onFixOpeningBalanceDate: ((String) -> Unit)? = null,
) {
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val semantic = WalletoraThemeTokens.semantic

    val activeRecipients = remember(state.recipients) { state.recipients.filter { !it.isArchived } }
    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }
    val activeDebtsIOwe = remember(state.loans) {
        state.loans.filter { it.loan.direction == LoanDirection.I_OWE && it.loan.status != LoanStatus.SETTLED && it.outstandingPrincipalMinor > 0L }
    }

    var purposeName by rememberSaveable { mutableStateOf(BankTransferPurposeOption.PERSONAL.name) }
    val selectedPurpose = runCatching { BankTransferPurposeOption.valueOf(purposeName) }.getOrDefault(BankTransferPurposeOption.PERSONAL)
    val mode = selectedPurpose.ledgerMode

    var senderAccountId by rememberSaveable {
        mutableStateOf(state.activeBankAccounts.firstOrNull()?.account?.id ?: state.activeLiquidAccounts.firstOrNull()?.account?.id)
    }
    var senderName by rememberSaveable { mutableStateOf(state.prefs.displayName) }
    var selectedRecipientId by rememberSaveable { mutableStateOf<String?>(null) }
    var receiverName by rememberSaveable { mutableStateOf("") }
    var receiverBankPresetCode by rememberSaveable { mutableStateOf(WalletoraPresets.sriLankanBanks.first().shortCode) }
    var customReceiverBank by rememberSaveable { mutableStateOf("") }
    var receiverEnding by rememberSaveable { mutableStateOf("") }
    var saveRecipient by rememberSaveable { mutableStateOf(false) }

    var selectedLoanId by rememberSaveable { mutableStateOf(activeDebtsIOwe.firstOrNull()?.loan?.id) }
    var loanDueDateEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }

    var amountInput by rememberSaveable { mutableStateOf("") }
    var feeInput by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.id) }
    var occurredAtMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var reference by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var allowNegative by rememberSaveable { mutableStateOf(false) }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var attachedUriStrings by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachedUriStrings = attachedUriStrings + uri.toString()
    }

    val selectedBankPreset = WalletoraPresets.sriLankanBanks.find { it.shortCode == receiverBankPresetCode }
        ?: WalletoraPresets.sriLankanBanks.last()
    val resolvedReceiverBank = if (selectedBankPreset.shortCode == "BANK") customReceiverBank.trim() else selectedBankPreset.name
    val senderAccount = state.activeLiquidAccounts.find { it.account.id == senderAccountId }

    val parsedAmount = Money.parseToMinorUnits(amountInput)
    val parsedFee = if (feeInput.isBlank()) Money.ParseResult.Success(0L) else Money.parseToMinorUnits(feeInput, allowZero = true)
    val isValid = parsedAmount is Money.ParseResult.Success &&
        parsedFee is Money.ParseResult.Success &&
        senderAccountId != null &&
        when (mode) {
            OnlineTransferMode.DEBT_REPAYMENT -> selectedLoanId != null
            else -> receiverName.isNotBlank()
        }

    val hasUnsaved = amountInput.isNotBlank() ||
        feeInput.isNotBlank() ||
        receiverName.isNotBlank() ||
        customReceiverBank.isNotBlank() ||
        reference.isNotBlank() ||
        notes.isNotBlank() ||
        attachedUriStrings.isNotEmpty()

    WalletoraFormScreenScaffold(
        title = "Bank Transfer",
        subtitle = "Record money sent to a person or business (offline only)",
        primaryActionLabel = "Save Transfer",
        primaryActionEnabled = isValid,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        onPrimaryAction = {
            val amt = (parsedAmount as Money.ParseResult.Success).minorUnits
            val fee = (parsedFee as Money.ParseResult.Success).minorUnits
            inlineError = null
            val chosenLoan = activeDebtsIOwe.find { it.loan.id == selectedLoanId }
            val effectiveReceiver = if (mode == OnlineTransferMode.DEBT_REPAYMENT && receiverName.isBlank()) {
                chosenLoan?.loan?.counterpartyName ?: "Debt Repayment"
            } else {
                receiverName.trim()
            }
            val dueMillis = loanDueDateEpochDay?.let { RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.ofEpochDay(it)) }
            viewModel.recordOnlineBankTransaction(
                request = RecordOnlineTransactionRequest(
                    mode = mode,
                    senderAccountId = senderAccountId!!,
                    senderName = senderName.ifBlank { null },
                    receiverName = effectiveReceiver,
                    receiverBankName = resolvedReceiverBank.ifBlank { null },
                    receiverAccountEnding = receiverEnding.ifBlank { null },
                    linkedLoanIdForRepayment = if (mode == OnlineTransferMode.DEBT_REPAYMENT) selectedLoanId else null,
                    recipientId = selectedRecipientId,
                    amountMinor = amt,
                    feeMinor = fee,
                    categoryId = if (mode == OnlineTransferMode.EXTERNAL_EXPENSE) selectedCategoryId else null,
                    occurredAtMillis = occurredAtMillis,
                    dueDateMillisForLoan = if (mode == OnlineTransferMode.LOAN_GIVEN) dueMillis else null,
                    referenceNumber = reference.ifBlank { null },
                    notes = notes.ifBlank { null },
                    allowNegativeBalance = allowNegative,
                    allowPredatingOpening = allowPredatingOpening,
                    idempotencyKey = idempotencyKey,
                ),
                attachmentUris = attachedUriStrings.map(Uri::parse),
                saveNewRecipient = saveRecipient && effectiveReceiver.isNotBlank(),
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { err -> inlineError = err },
            )
        },
    ) {
        // 1. Sender Account + Sender Name
        WalletoraCard {
            AccountPickerDropdown(
                label = "Sender Bank Account",
                accounts = state.activeBankAccounts.ifEmpty { state.activeLiquidAccounts },
                selectedAccountId = senderAccountId,
                onSelect = { senderAccountId = it.account.id; inlineError = null },
                currency = currency,
                hideBalances = hide,
            )
            Spacer(Modifier.height(10.dp))
            WalletoraTextField(
                value = senderName,
                onValueChange = { senderName = it },
                label = "Sender name (optional)",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
        }

        // 2. Payment Purpose Classification
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Payment Purpose", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BankTransferPurposeOption.entries) { opt ->
                    FilterChip(
                        selected = selectedPurpose == opt,
                        onClick = {
                            purposeName = opt.name
                            inlineError = null
                            opt.defaultCategoryId?.let { defCat ->
                                if (expenseCategories.any { it.id == defCat }) selectedCategoryId = defCat
                            }
                            if (opt == BankTransferPurposeOption.DEBT_REPAYMENT && selectedLoanId != null) {
                                activeDebtsIOwe.find { it.loan.id == selectedLoanId }?.let { loan ->
                                    if (receiverName.isBlank()) receiverName = loan.loan.counterpartyName
                                }
                            }
                        },
                        label = { Text(opt.label) },
                    )
                }
            }
            Text(
                text = selectedPurpose.helperText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 3. Linked Existing Debt Picker (when Purpose = Debt Repayment)
        if (mode == OnlineTransferMode.DEBT_REPAYMENT) {
            if (activeDebtsIOwe.isEmpty()) {
                WalletoraCard(containerColor = semantic.warningContainer) {
                    Text(
                        "You have no active Money I Owe loans right now. Add the loan in Personal Loans first, or choose another purpose.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.warning,
                    )
                }
            } else {
                WalletoraCard {
                    Text("Select Debt to Repay", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(activeDebtsIOwe, key = { it.loan.id }) { loanItem ->
                            FilterChip(
                                selected = selectedLoanId == loanItem.loan.id,
                                onClick = {
                                    selectedLoanId = loanItem.loan.id
                                    receiverName = loanItem.loan.counterpartyName
                                    if (amountInput.isBlank()) {
                                        amountInput = Money.formatInputValue(loanItem.outstandingPrincipalMinor)
                                    }
                                    inlineError = null
                                },
                                label = {
                                    Text("${loanItem.loan.counterpartyName} (${Money.formatCompact(loanItem.outstandingPrincipalMinor, currency)})")
                                },
                            )
                        }
                    }
                }
            }
        }

        // 4. Receiver Details + Saved Recipients + Sri Lankan Bank Preset Dropdown
        WalletoraCard {
            Text("Receiver Details", style = MaterialTheme.typography.titleSmall)
            if (activeRecipients.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Saved Recipients", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(activeRecipients, key = { it.id }) { rec ->
                        FilterChip(
                            selected = selectedRecipientId == rec.id,
                            onClick = {
                                selectedRecipientId = rec.id
                                receiverName = rec.name
                                val matchedPreset = WalletoraPresets.sriLankanBanks.find {
                                    it.name.equals(rec.bankName, ignoreCase = true) || it.shortCode.equals(rec.bankName, ignoreCase = true)
                                }
                                if (matchedPreset != null) {
                                    receiverBankPresetCode = matchedPreset.shortCode
                                    customReceiverBank = ""
                                } else {
                                    receiverBankPresetCode = "BANK"
                                    customReceiverBank = rec.bankName
                                }
                                receiverEnding = rec.maskedAccountEnding ?: ""
                                rec.defaultCategoryId?.let { selectedCategoryId = it }
                                inlineError = null
                            },
                            label = { Text("${rec.name} (${rec.bankName})") },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            WalletoraTextField(
                value = receiverName,
                onValueChange = { receiverName = it; selectedRecipientId = null; inlineError = null },
                label = "Receiver name",
                placeholder = "Person or business receiving the transfer",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )

            Spacer(Modifier.height(10.dp))
            var bankMenuExpanded by remember { mutableStateOf(false) }
            @OptIn(ExperimentalMaterial3Api::class)
            ExposedDropdownMenuBox(
                expanded = bankMenuExpanded,
                onExpandedChange = { bankMenuExpanded = !bankMenuExpanded },
            ) {
                OutlinedTextField(
                    value = selectedBankPreset.name,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Receiver bank") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenuExpanded) },
                    shape = RoundedCornerShape(WalletoraRadius.input),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = bankMenuExpanded,
                    onDismissRequest = { bankMenuExpanded = false },
                ) {
                    WalletoraPresets.sriLankanBanks.forEach { preset ->
                        DropdownMenuItem(
                            text = { Text(preset.name) },
                            onClick = {
                                receiverBankPresetCode = preset.shortCode
                                bankMenuExpanded = false
                            },
                        )
                    }
                }
            }

            if (selectedBankPreset.shortCode == "BANK") {
                Spacer(Modifier.height(10.dp))
                WalletoraTextField(
                    value = customReceiverBank,
                    onValueChange = { customReceiverBank = it },
                    label = "Custom bank name",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                )
            }

            Spacer(Modifier.height(10.dp))
            WalletoraTextField(
                value = receiverEnding,
                onValueChange = { receiverEnding = it.filter(Char::isDigit).take(4) },
                label = "Receiver account last 4 digits (optional)",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            )

            if (selectedRecipientId == null && receiverName.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Save as reusable recipient", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = saveRecipient, onCheckedChange = { saveRecipient = it })
                }
            }
        }

        // 5. Amount + Optional Fee + Projected Balance Preview
        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = currency,
                label = "Transfer amount",
                errorMessage = if (amountInput.isNotBlank()) (parsedAmount as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            AmountInputField(
                value = feeInput,
                onValueChange = { feeInput = it; inlineError = null },
                currency = currency,
                label = "Transfer fee / CEFTS charge (optional)",
                errorMessage = if (feeInput.isNotBlank()) (parsedFee as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
        }

        if (senderAccount != null && parsedAmount is Money.ParseResult.Success && parsedFee is Money.ParseResult.Success) {
            val totalDebit = Money.safeAdd(parsedAmount.minorUnits, parsedFee.minorUnits)
            val projected = senderAccount.displayBalanceMinor - totalDebit
            val isShort = projected < 0L
            WalletoraCard(
                containerColor = if (isShort) semantic.warningContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Text(
                    "Projected Balance Impact",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isShort) semantic.warning else MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Current ${senderAccount.account.nickname}", style = MaterialTheme.typography.bodySmall)
                    Text(Money.format(senderAccount.displayBalanceMinor, currency, hideAmount = hide), style = WalletoraThemeTokens.numeric.balanceSmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total deduction (amount + fee)", style = MaterialTheme.typography.bodySmall)
                    Text("-${Money.format(totalDebit, currency)}", style = WalletoraThemeTokens.numeric.balanceSmall, color = semantic.expense)
                }
                HorizontalDivider(color = semantic.divider, modifier = Modifier.padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Projected remaining balance", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        Money.format(projected, currency, hideAmount = hide),
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                        color = if (isShort) semantic.expense else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (isShort) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow negative/backdated balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowNegative, onCheckedChange = { allowNegative = it })
                    }
                }
            }
        }

        if (mode == OnlineTransferMode.LOAN_GIVEN) {
            LocalDatePickerButton(
                label = "Expected Repayment Due Date (optional)",
                selectedDate = loanDueDateEpochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now().plusDays(30),
                onDateSelected = { loanDueDateEpochDay = it.toEpochDay() },
            )
        }

        if (mode == OnlineTransferMode.EXTERNAL_EXPENSE) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Expense Category", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(expenseCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) },
                            leadingIcon = { Icon(categoryIconForKey(cat.iconKey), contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
        }

        WalletoraCard {
            DateAndTimePickerRow(
                label = "Transfer Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
            )
        }

        WalletoraTextField(
            value = reference,
            onValueChange = { reference = it },
            label = "Transaction reference (optional)",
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
                viewModel.prepareForExternalSystemFlow()
                docPicker.launch(arrayOf("image/*", "application/pdf"))
            },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (attachedUriStrings.isEmpty()) "Attach Transfer Receipt Screenshot" else "${attachedUriStrings.size} receipt(s) attached")
        }

        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
                    senderAccountId?.let { accId ->
                        onFixOpeningBalanceDate?.let { fix ->
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { fix(accId) },
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Adjust Account Opening Balance Date")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow predating opening balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowPredatingOpening, onCheckedChange = { allowPredatingOpening = it; inlineError = null })
                    }
                }
            }
        }
    }
}

@Composable
fun AddIncomeScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onFixOpeningBalanceDate: ((String) -> Unit)? = null,
) {
    val semantic = WalletoraThemeTokens.semantic
    val incomeCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.INCOME && !it.isArchived }
    }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var sourceName by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf(incomeCategories.firstOrNull()?.id) }
    LaunchedEffect(incomeCategories) {
        if (selectedCategoryId == null && incomeCategories.isNotEmpty()) {
            selectedCategoryId = incomeCategories.first().id
        }
    }
    var receivingAccountId by rememberSaveable { mutableStateOf(state.activeLiquidAccounts.firstOrNull()?.account?.id) }
    LaunchedEffect(state.activeLiquidAccounts) {
        if (receivingAccountId == null && state.activeLiquidAccounts.isNotEmpty()) {
            receivingAccountId = state.activeLiquidAccounts.first().account.id
        }
    }
    var occurredAtMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var notes by rememberSaveable { mutableStateOf("") }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var attachedUriStrings by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachedUriStrings = attachedUriStrings + uri.toString()
    }

    val parsedAmount = Money.parseToMinorUnits(amountInput)
    val hasUnsaved = amountInput.isNotBlank() || sourceName.isNotBlank() || notes.isNotBlank() || attachedUriStrings.isNotEmpty()

    WalletoraFormScreenScaffold(
        title = "Add Income",
        subtitle = "Earned income & receipts (supports historical dates)",
        primaryActionLabel = "Save Income",
        primaryActionEnabled = parsedAmount is Money.ParseResult.Success && receivingAccountId != null,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        onPrimaryAction = {
            val amt = (parsedAmount as Money.ParseResult.Success).minorUnits
            inlineError = null
            viewModel.recordIncome(
                request = RecordIncomeRequest(
                    amountMinor = amt,
                    categoryId = selectedCategoryId,
                    receivingAccountId = receivingAccountId!!,
                    sourceName = sourceName.ifBlank { null },
                    occurredAtMillis = occurredAtMillis,
                    notes = notes.ifBlank { null },
                    allowPredatingOpening = allowPredatingOpening,
                    idempotencyKey = idempotencyKey,
                ),
                attachmentUris = attachedUriStrings.map(Uri::parse),
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { err -> inlineError = err },
            )
        },
    ) {
        WalletoraCard(containerColor = semantic.incomeContainer) {
            Text(
                "Note: Record refunds, borrowed money, and loan repayments in their dedicated sections so your earned income remains accurate.",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.income,
            )
        }

        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = state.prefs.currency,
                label = "Income amount",
                errorMessage = if (amountInput.isNotBlank()) (parsedAmount as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
        }

        WalletoraCard {
            DateAndTimePickerRow(
                label = "Income Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
            )
        }

        WalletoraTextField(
            value = sourceName,
            onValueChange = { sourceName = it },
            label = "Income source (e.g., Employer, Client)",
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Income Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(incomeCategories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                        leadingIcon = { Icon(categoryIconForKey(cat.iconKey), contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            }
        }

        AccountPickerDropdown(
            label = "Receiving Account / Cash Wallet",
            accounts = state.activeLiquidAccounts,
            selectedAccountId = receivingAccountId,
            onSelect = { receivingAccountId = it.account.id; inlineError = null },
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

        OutlinedButton(
            onClick = {
                viewModel.prepareForExternalSystemFlow()
                docPicker.launch(arrayOf("image/*", "application/pdf"))
            },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.AttachFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (attachedUriStrings.isEmpty()) "Attach Income Receipt / Slip" else "${attachedUriStrings.size} receipt(s) attached")
        }

        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
                    receivingAccountId?.let { accId ->
                        onFixOpeningBalanceDate?.let { fix ->
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { fix(accId) },
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Adjust Account Opening Balance Date")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow predating opening balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowPredatingOpening, onCheckedChange = { allowPredatingOpening = it; inlineError = null })
                    }
                }
            }
        }
    }
}

/**
 * Dedicated internal money movement workflows:
 * - ATM Withdrawal (auto-selects default Cash Wallet when only 1 exists)
 * - Cash Deposit (auto-selects default Cash Wallet when only 1 exists)
 * - Between My Accounts (internal bank/account transfer)
 * - Between Cash Wallets (shown ONLY when multiple active cash wallets exist)
 */
@Composable
fun TransferAndAtmScreen(
    initialMode: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onFixOpeningBalanceDate: ((String) -> Unit)? = null,
) {
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val semantic = WalletoraThemeTokens.semantic

    val hasMultipleCashWallets = state.activeCashWallets.size > 1
    val defaultCashWallet = state.activeCashWallets.firstOrNull { it.account.isDefaultCashWallet }
        ?: state.activeCashWallets.firstOrNull()
    val bankAccounts = state.activeBankAccounts
    val cashWallets = state.activeCashWallets

    val parsedInitial = runCatching { TransactionType.valueOf(initialMode) }.getOrDefault(TransactionType.INTERNAL_TRANSFER)
    val safeInitial = if (parsedInitial == TransactionType.WALLET_TRANSFER && !hasMultipleCashWallets) {
        TransactionType.INTERNAL_TRANSFER
    } else {
        parsedInitial
    }

    var txTypeName by rememberSaveable { mutableStateOf(safeInitial.name) }
    val txType = runCatching { TransactionType.valueOf(txTypeName) }.getOrDefault(TransactionType.INTERNAL_TRANSFER)

    var fromId by rememberSaveable {
        mutableStateOf(
            when (txType) {
                TransactionType.ATM_WITHDRAWAL -> bankAccounts.firstOrNull()?.account?.id ?: state.activeLiquidAccounts.firstOrNull()?.account?.id
                TransactionType.CASH_DEPOSIT, TransactionType.WALLET_TRANSFER -> defaultCashWallet?.account?.id
                else -> bankAccounts.firstOrNull()?.account?.id ?: state.activeLiquidAccounts.firstOrNull()?.account?.id
            }
        )
    }
    var toId by rememberSaveable {
        mutableStateOf(
            when (txType) {
                TransactionType.ATM_WITHDRAWAL -> defaultCashWallet?.account?.id
                TransactionType.CASH_DEPOSIT -> bankAccounts.firstOrNull()?.account?.id
                TransactionType.WALLET_TRANSFER -> cashWallets.firstOrNull { it.account.id != defaultCashWallet?.account?.id }?.account?.id
                else -> state.activeLiquidAccounts.firstOrNull { it.account.id != fromId }?.account?.id
            }
        )
    }

    // Keep accounts synced when switching modes
    fun applyDefaultsFor(target: TransactionType) {
        txTypeName = target.name
        when (target) {
            TransactionType.ATM_WITHDRAWAL -> {
                fromId = bankAccounts.firstOrNull()?.account?.id
                toId = defaultCashWallet?.account?.id
            }
            TransactionType.CASH_DEPOSIT -> {
                fromId = defaultCashWallet?.account?.id
                toId = bankAccounts.firstOrNull()?.account?.id
            }
            TransactionType.WALLET_TRANSFER -> {
                fromId = defaultCashWallet?.account?.id
                toId = cashWallets.firstOrNull { it.account.id != defaultCashWallet?.account?.id }?.account?.id
            }
            else -> {
                fromId = bankAccounts.firstOrNull()?.account?.id ?: state.activeLiquidAccounts.firstOrNull()?.account?.id
                toId = state.activeLiquidAccounts.firstOrNull { it.account.id != fromId }?.account?.id
            }
        }
    }

    var amountInput by rememberSaveable { mutableStateOf("") }
    var feeInput by rememberSaveable { mutableStateOf("") }
    var occurredAtMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var notes by rememberSaveable { mutableStateOf("") }
    var allowNegative by rememberSaveable { mutableStateOf(false) }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val parsedAmount = Money.parseToMinorUnits(amountInput)
    val parsedFee = if (feeInput.isBlank()) Money.ParseResult.Success(0L) else Money.parseToMinorUnits(feeInput, allowZero = true)
    val sameAccountError = fromId != null && fromId == toId
    val canSubmit = parsedAmount is Money.ParseResult.Success &&
        parsedFee is Money.ParseResult.Success &&
        fromId != null &&
        toId != null &&
        !sameAccountError
    val hasUnsaved = amountInput.isNotBlank() || feeInput.isNotBlank() || notes.isNotBlank()

    val screenTitle = when (txType) {
        TransactionType.ATM_WITHDRAWAL -> "ATM Withdrawal"
        TransactionType.CASH_DEPOSIT -> "Cash Deposit"
        TransactionType.WALLET_TRANSFER -> "Between Cash Wallets"
        else -> "Between My Accounts"
    }
    val screenSubtitle = when (txType) {
        TransactionType.ATM_WITHDRAWAL -> "Move money from your bank account to Cash Wallet"
        TransactionType.CASH_DEPOSIT -> "Move physical cash into your bank account"
        TransactionType.WALLET_TRANSFER -> "Move cash between your physical cash wallets"
        else -> "Internal transfer — principal is never counted as expense"
    }
    val primaryLabel = when (txType) {
        TransactionType.ATM_WITHDRAWAL -> "Save ATM Withdrawal"
        TransactionType.CASH_DEPOSIT -> "Save Cash Deposit"
        else -> "Save Transfer"
    }

    val availableModes = buildList {
        add(TransactionType.ATM_WITHDRAWAL to "ATM Withdrawal")
        add(TransactionType.INTERNAL_TRANSFER to "Between My Accounts")
        add(TransactionType.CASH_DEPOSIT to "Cash Deposit")
        if (hasMultipleCashWallets) {
            add(TransactionType.WALLET_TRANSFER to "Between Cash Wallets")
        }
    }

    val sourceChoices = when (txType) {
        TransactionType.ATM_WITHDRAWAL -> bankAccounts
        TransactionType.CASH_DEPOSIT, TransactionType.WALLET_TRANSFER -> cashWallets
        else -> state.activeLiquidAccounts
    }
    val destChoices = when (txType) {
        TransactionType.ATM_WITHDRAWAL, TransactionType.WALLET_TRANSFER -> cashWallets
        TransactionType.CASH_DEPOSIT -> bankAccounts
        else -> state.activeLiquidAccounts.filter { it.account.id != fromId }
    }

    WalletoraFormScreenScaffold(
        title = screenTitle,
        subtitle = screenSubtitle,
        primaryActionLabel = primaryLabel,
        primaryActionEnabled = canSubmit,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        onPrimaryAction = {
            val amt = (parsedAmount as Money.ParseResult.Success).minorUnits
            val fee = (parsedFee as Money.ParseResult.Success).minorUnits
            inlineError = null
            viewModel.recordInternalTransfer(
                request = RecordTransferRequest(
                    transactionType = txType,
                    fromAccountId = fromId!!,
                    toAccountId = toId!!,
                    amountMinor = amt,
                    feeMinor = fee,
                    occurredAtMillis = occurredAtMillis,
                    notes = notes.ifBlank { null },
                    allowNegativeBalance = allowNegative,
                    allowPredatingOpening = allowPredatingOpening,
                    idempotencyKey = idempotencyKey,
                ),
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { err -> inlineError = err },
            )
        },
    ) {
        // Movement type switcher (only shows Between Cash Wallets when >1 wallet exists)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(availableModes, key = { it.first.name }) { (type, label) ->
                FilterChip(
                    selected = txType == type,
                    onClick = { applyDefaultsFor(type); inlineError = null },
                    label = { Text(label) },
                )
            }
        }

        if (state.activeLiquidAccounts.size < 2 || (txType in setOf(TransactionType.ATM_WITHDRAWAL, TransactionType.CASH_DEPOSIT) && bankAccounts.isEmpty())) {
            WalletoraCard(containerColor = semantic.warningContainer) {
                Text(
                    "Add at least one bank account in the Accounts tab to record bank transfers, ATM withdrawals, or cash deposits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
            }
        }

        // Source Account / Auto-Selected Default Cash Wallet
        if (txType == TransactionType.CASH_DEPOSIT && cashWallets.size == 1 && defaultCashWallet != null) {
            WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentPadding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Source Cash Wallet (Auto-selected)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(defaultCashWallet.account.nickname, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        Money.format(defaultCashWallet.displayBalanceMinor, currency, hideAmount = hide),
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            AccountPickerDropdown(
                label = when (txType) {
                    TransactionType.ATM_WITHDRAWAL -> "Withdraw from Bank Account"
                    TransactionType.CASH_DEPOSIT -> "Source Cash Wallet"
                    TransactionType.WALLET_TRANSFER -> "From Cash Wallet"
                    else -> "Source Account"
                },
                accounts = sourceChoices,
                selectedAccountId = fromId,
                onSelect = {
                    fromId = it.account.id
                    if (toId == it.account.id) {
                        toId = destChoices.firstOrNull { d -> d.account.id != it.account.id }?.account?.id
                    }
                    inlineError = null
                },
                currency = currency,
                hideBalances = hide,
            )
        }

        // Destination Account / Auto-Selected Default Cash Wallet
        if (txType == TransactionType.ATM_WITHDRAWAL && cashWallets.size == 1 && defaultCashWallet != null) {
            WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentPadding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Destination Cash Wallet (Auto-selected)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(defaultCashWallet.account.nickname, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        Money.format(defaultCashWallet.displayBalanceMinor, currency, hideAmount = hide),
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            AccountPickerDropdown(
                label = when (txType) {
                    TransactionType.ATM_WITHDRAWAL -> "Destination Cash Wallet"
                    TransactionType.CASH_DEPOSIT -> "Destination Bank Account"
                    TransactionType.WALLET_TRANSFER -> "To Cash Wallet"
                    else -> "Destination Account"
                },
                accounts = destChoices,
                selectedAccountId = toId,
                onSelect = { toId = it.account.id; inlineError = null },
                currency = currency,
                hideBalances = hide,
            )
        }

        if (sameAccountError) {
            Text(
                "Source and destination accounts must be different.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = currency,
                label = when (txType) {
                    TransactionType.ATM_WITHDRAWAL -> "Withdrawn amount"
                    TransactionType.CASH_DEPOSIT -> "Deposit amount"
                    else -> "Transfer amount"
                },
                errorMessage = if (amountInput.isNotBlank()) (parsedAmount as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            AmountInputField(
                value = feeInput,
                onValueChange = { feeInput = it; inlineError = null },
                currency = currency,
                label = when (txType) {
                    TransactionType.ATM_WITHDRAWAL -> "ATM fee (optional, recorded separately as expense)"
                    TransactionType.CASH_DEPOSIT -> "Deposit fee (optional, recorded separately as expense)"
                    else -> "Transfer fee (optional, recorded separately as expense)"
                },
                errorMessage = if (feeInput.isNotBlank()) (parsedFee as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
        }

        val fromAcc = state.activeLiquidAccounts.find { it.account.id == fromId }
        val toAcc = state.activeLiquidAccounts.find { it.account.id == toId }
        if (fromAcc != null && toAcc != null && fromAcc.account.id != toAcc.account.id && parsedAmount is Money.ParseResult.Success && parsedFee is Money.ParseResult.Success) {
            val newFrom = fromAcc.displayBalanceMinor - parsedAmount.minorUnits - parsedFee.minorUnits
            val newTo = toAcc.displayBalanceMinor + parsedAmount.minorUnits
            val isShort = newFrom < 0L
            WalletoraCard(containerColor = if (isShort) semantic.warningContainer else semantic.transferContainer) {
                Text(
                    "Projected Account Movement",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isShort) semantic.warning else semantic.transfer,
                )
                Spacer(Modifier.height(6.dp))
                Text("${fromAcc.account.nickname}: ${Money.format(newFrom, currency, hideAmount = hide)}", style = WalletoraThemeTokens.numeric.balanceSmall)
                Text("${toAcc.account.nickname}: ${Money.format(newTo, currency, hideAmount = hide)}", style = WalletoraThemeTokens.numeric.balanceSmall)
                Spacer(Modifier.height(4.dp))
                if (parsedFee.minorUnits > 0L) {
                    Text("Separate Fee Expense: ${Money.format(parsedFee.minorUnits, currency)}", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Total Available Money stays unchanged (Ordinary Expense: ${Money.format(0L, currency)}).", style = MaterialTheme.typography.bodySmall)
                }
                if (isShort) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow negative/backdated source balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowNegative, onCheckedChange = { allowNegative = it })
                    }
                }
            }
        }

        WalletoraCard {
            DateAndTimePickerRow(
                label = "Transaction Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
            )
        }

        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )

        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
                    fromId?.let { accId ->
                        onFixOpeningBalanceDate?.let { fix ->
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { fix(accId) },
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Adjust Account Opening Balance Date")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow predating opening balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowPredatingOpening, onCheckedChange = { allowPredatingOpening = it; inlineError = null })
                    }
                }
            }
        }
    }
}

@Composable
fun AddRefundScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onFixOpeningBalanceDate: ((String) -> Unit)? = null,
) {
    val semantic = WalletoraThemeTokens.semantic
    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var accountId by rememberSaveable { mutableStateOf(state.activeAccounts.firstOrNull()?.account?.id) }
    var categoryId by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.id) }
    var merchant by rememberSaveable { mutableStateOf("") }
    var paymentMethodName by rememberSaveable { mutableStateOf(PaymentMethod.ONLINE_BANK_TRANSFER.name) }
    val paymentMethod = runCatching { PaymentMethod.valueOf(paymentMethodName) }.getOrDefault(PaymentMethod.ONLINE_BANK_TRANSFER)
    var occurredAtMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var notes by rememberSaveable { mutableStateOf("") }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val parsed = Money.parseToMinorUnits(amountInput)
    val hasUnsaved = amountInput.isNotBlank() || merchant.isNotBlank() || notes.isNotBlank()

    WalletoraFormScreenScaffold(
        title = "Record Refund",
        subtitle = "Reduces net expenses without inflating income",
        primaryActionLabel = "Save Refund",
        primaryActionEnabled = parsed is Money.ParseResult.Success && accountId != null,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        onPrimaryAction = {
            inlineError = null
            viewModel.recordRefund(
                request = RecordRefundRequest(
                    amountMinor = (parsed as Money.ParseResult.Success).minorUnits,
                    receivingAccountId = accountId!!,
                    categoryId = categoryId,
                    merchantOrRecipient = merchant.ifBlank { null },
                    paymentMethod = paymentMethod,
                    occurredAtMillis = occurredAtMillis,
                    notes = notes.ifBlank { null },
                    allowPredatingOpening = allowPredatingOpening,
                    idempotencyKey = idempotencyKey,
                ),
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { err -> inlineError = err },
            )
        },
    ) {
        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = state.prefs.currency,
                label = "Refund amount",
                errorMessage = if (amountInput.isNotBlank()) (parsed as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
        }
        AccountPickerDropdown(
            label = "Credited Account / Credit Card",
            accounts = state.activeAccounts,
            selectedAccountId = accountId,
            onSelect = { accountId = it.account.id },
            currency = state.prefs.currency,
            hideBalances = state.prefs.hideBalances,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(expenseCategories, key = { it.id }) { cat ->
                FilterChip(
                    selected = categoryId == cat.id,
                    onClick = { categoryId = cat.id },
                    label = { Text(cat.name) },
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PaymentMethod.entries.filter { it != PaymentMethod.FRIEND_PAID }) { m ->
                FilterChip(selected = paymentMethod == m, onClick = { paymentMethodName = m.name }, label = { Text(m.displayName) })
            }
        }
        WalletoraTextField(
            value = merchant,
            onValueChange = { merchant = it },
            label = "Merchant / Source",
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next,
        )
        WalletoraCard {
            DateAndTimePickerRow(
                label = "Refund Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
            )
        }
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
                    accountId?.let { accId ->
                        onFixOpeningBalanceDate?.let { fix ->
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { fix(accId) },
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Adjust Account Opening Balance Date")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow predating opening balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowPredatingOpening, onCheckedChange = { allowPredatingOpening = it; inlineError = null })
                    }
                }
            }
        }
    }
}
