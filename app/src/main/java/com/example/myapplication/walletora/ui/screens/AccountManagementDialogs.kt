package com.example.myapplication.walletora.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.data.repository.AccountWithBalance
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.ledger.AccountDeletionImpact
import com.example.myapplication.walletora.domain.ledger.BalanceAdjustmentReasons
import com.example.myapplication.walletora.domain.ledger.LedgerResult
import com.example.myapplication.walletora.domain.ledger.OpeningBalanceImpactPreview
import com.example.myapplication.walletora.domain.ledger.UpdateOpeningBalanceRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.util.UUID

/**
 * Dedicated full-screen scrollable Edit Opening Balance dialog.
 * Previews the exact effect on current balance, subsequent transactions, and historical
 * statements before requiring explicit confirmation. Never classifies opening balances as income.
 */
@Composable
fun EditOpeningBalanceDialog(
    item: AccountWithBalance,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
) {
    val acc = item.account
    val currency = state.prefs.currency
    val semantic = WalletoraThemeTokens.semantic

    val existingOpeningTx = remember(state.postedTransactions, acc.id) {
        state.postedTransactions.firstOrNull {
            it.header.transactionType == TransactionType.OPENING_BALANCE &&
                it.header.relatedEntityType == "ACCOUNT" &&
                it.header.relatedEntityId == acc.id
        }
    }
    val initialOpeningMinor = remember(existingOpeningTx, acc.id, acc.accountType) {
        if (existingOpeningTx != null) {
            val postingSum = existingOpeningTx.postings
                .filter { it.accountId == acc.id }
                .sumOf { it.amountMinor }
            if (acc.accountType == AccountType.CREDIT_CARD) -postingSum else postingSum
        } else {
            0L
        }
    }
    val initialOpeningInput = remember(initialOpeningMinor) {
        Money.formatInputValue(initialOpeningMinor)
    }
    val initialOpeningEpochDay = remember(existingOpeningTx, acc.openingBalanceDateMillis) {
        RecurrenceDateCalculator.millisToLocalDate(
            existingOpeningTx?.header?.occurredAtMillis ?: acc.openingBalanceDateMillis
        ).toEpochDay()
    }

    var openingInput by rememberSaveable(acc.id, "edit_opening_amt") { mutableStateOf(initialOpeningInput) }
    var openingEpochDay by rememberSaveable(acc.id, "edit_opening_day") { mutableLongStateOf(initialOpeningEpochDay) }
    var reason by rememberSaveable(acc.id, "edit_opening_reason") { mutableStateOf("") }
    var showConfirm by rememberSaveable(acc.id, "edit_opening_confirm") { mutableStateOf(false) }
    var formSaved by rememberSaveable(acc.id, "edit_opening_saved") { mutableStateOf(false) }
    var preview by remember { mutableStateOf<OpeningBalanceImpactPreview?>(null) }

    val selectedDate = remember(openingEpochDay) { LocalDate.ofEpochDay(openingEpochDay) }
    val selectedDateMillis = remember(selectedDate) {
        RecurrenceDateCalculator.localDateToStartOfDayMillis(selectedDate)
    }
    val parsed = if (openingInput.isBlank()) {
        Money.ParseResult.Success(0L)
    } else {
        Money.parseToMinorUnits(
            openingInput,
            allowZero = true,
            allowNegative = acc.accountType != AccountType.CREDIT_CARD,
        )
    }
    val proposedMinor = (parsed as? Money.ParseResult.Success)?.minorUnits

    LaunchedEffect(acc.id, proposedMinor, selectedDateMillis) {
        if (proposedMinor != null) {
            val res = viewModel.previewOpeningBalanceImpact(acc.id, proposedMinor, selectedDateMillis)
            if (res is LedgerResult.Success) {
                preview = res.data
            }
        }
    }

    val changed = openingInput != initialOpeningInput || openingEpochDay != initialOpeningEpochDay || reason.isNotBlank()
    val closeOnce = rememberOneShotClose(onDismiss)

    WalletoraFullScreenFormDialog(
        title = "Edit Opening Balance",
        subtitle = acc.nickname,
        primaryActionLabel = "Update Opening Balance",
        primaryActionEnabled = parsed is Money.ParseResult.Success &&
            (proposedMinor != initialOpeningMinor || openingEpochDay != initialOpeningEpochDay) &&
            !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = changed,
        formSaved = formSaved,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = { showConfirm = true },
    ) {
        WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
                "Enter the balance your account had at the beginning of the selected date, before transactions recorded for that day. Opening balance corrections are recorded as ledger equity entries — never as earned income or ordinary expenses.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        WalletoraCard {
            AmountInputField(
                value = openingInput,
                onValueChange = { openingInput = it },
                currency = currency,
                label = if (acc.accountType == AccountType.CREDIT_CARD) "Original opening debt" else "Original opening balance",
                errorMessage = if (openingInput.isNotBlank()) (parsed as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            LocalDatePickerButton(
                label = "Opening Balance Date",
                selectedDate = selectedDate,
                dateFormat = state.prefs.dateFormat,
                allowFutureDates = false,
                showQuickChips = true,
                onDateSelected = { openingEpochDay = it.toEpochDay() },
            )
            Spacer(Modifier.height(12.dp))
            WalletoraTextField(
                value = reason,
                onValueChange = { reason = it },
                label = "Correction reason (optional)",
                placeholder = "e.g., Corrected bank statement starting balance",
                imeAction = ImeAction.Done,
            )
        }

        preview?.let { impact ->
            WalletoraCard {
                Text("Expected Ledger Impact", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                ImpactRow("Current Opening Balance", Money.format(impact.currentOpeningBalanceMinor, currency))
                ImpactRow("Current Recorded Balance", Money.format(impact.currentBalanceMinor, currency))
                ImpactRow(
                    "Balance Change",
                    Money.format(impact.balanceDeltaMinor, currency, showSign = true),
                    valueColor = if (impact.balanceDeltaMinor >= 0L) semantic.income else semantic.expense,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                ImpactRow(
                    "Projected New Balance",
                    Money.format(impact.projectedNewBalanceMinor, currency),
                    bold = true,
                    valueColor = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Updates opening balances in reports and affects ${impact.subsequentTransactionCount} subsequent transaction(s) on this account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            impact.historicalWarningMessage?.let { warning ->
                WalletoraCard(
                    containerColor = semantic.warningContainer,
                    borderColor = semantic.warning.copy(alpha = 0.4f),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(20.dp))
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.warning,
                        )
                    }
                }
            }
        }
    }

    if (showConfirm && proposedMinor != null) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Confirm opening balance correction?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Opening balance for ${acc.nickname} will be set to ${Money.format(proposedMinor, currency)} as of $selectedDate."
                    )
                    preview?.let { impact ->
                        Text(
                            "Projected account balance: ${Money.format(impact.projectedNewBalanceMinor, currency)} (${Money.format(impact.balanceDeltaMinor, currency, showSign = true)}).",
                            fontWeight = FontWeight.SemiBold,
                        )
                        impact.historicalWarningMessage?.let { warn ->
                            Text(warn, style = MaterialTheme.typography.bodySmall, color = semantic.warning)
                        }
                    }
                    Text(
                        "An audited correction record will be logged in your ledger history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirm = false
                        viewModel.updateAccountOpeningBalance(
                            request = UpdateOpeningBalanceRequest(
                                accountId = acc.id,
                                newOpeningBalanceMinor = proposedMinor,
                                newOpeningBalanceDateMillis = selectedDateMillis,
                                reason = reason.ifBlank { null },
                                confirmHistoricalImpact = true,
                            ),
                            onSuccess = {
                                formSaved = true
                                closeOnce()
                            },
                        )
                    },
                ) { Text("Confirm Correction") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Dedicated full-screen Adjust Current Balance / Balance Reconciliation workflow.
 * Features read-only Walletora recorded balance, real-world balance entry, live exact integer
 * minor-unit difference & projected balance preview, reason presets, shortcut to record a missing
 * transaction instead, confirmation dialog, and fresh fingerprint verification when active.
 */
@Composable
fun AdjustCurrentBalanceDialog(
    item: AccountWithBalance,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onRecordMissingExpense: () -> Unit,
    onRecordMissingIncome: () -> Unit,
) {
    val acc = item.account
    val currency = state.prefs.currency
    val semantic = WalletoraThemeTokens.semantic
    val activity = LocalContext.current.findFragmentActivity()

    val initialVal = remember(item.account.id, item.displayBalanceMinor) {
        Money.formatInputValue(item.displayBalanceMinor)
    }
    var actualInput by rememberSaveable(acc.id, "adj_actual") { mutableStateOf(initialVal) }
    var selectedReason by rememberSaveable(acc.id, "adj_reason") { mutableStateOf(BalanceAdjustmentReasons.presets.first()) }
    var note by rememberSaveable(acc.id, "adj_note") { mutableStateOf("") }
    var occurredAtMillis by rememberSaveable(acc.id, "adj_date") {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var showConfirm by rememberSaveable(acc.id, "adj_confirm") { mutableStateOf(false) }
    var formSaved by rememberSaveable(acc.id, "adj_saved") { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable(acc.id, "adj_idem") { UUID.randomUUID().toString() }

    val parsed = Money.parseToMinorUnits(
        actualInput,
        allowZero = true,
        allowNegative = acc.accountType != AccountType.CREDIT_CARD,
    )
    val actualMinor = (parsed as? Money.ParseResult.Success)?.minorUnits
    val diffMinor = actualMinor?.let { it - item.displayBalanceMinor }
    val hasUnsaved = actualInput != initialVal || selectedReason != BalanceAdjustmentReasons.presets.first() || note.isNotBlank()
    val closeOnce = rememberOneShotClose(onDismiss)

    WalletoraFullScreenFormDialog(
        title = "Adjust Current Balance",
        subtitle = acc.nickname,
        primaryActionLabel = "Save Adjustment",
        primaryActionEnabled = parsed is Money.ParseResult.Success && diffMinor != null && diffMinor != 0L && !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = { showConfirm = true },
    ) {
        // Read-only current balance card
        WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
                if (acc.accountType == AccountType.CREDIT_CARD) "Current Walletora Recorded Debt" else "Current Walletora Recorded Balance",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            BalanceText(
                minorUnits = item.displayBalanceMinor,
                currency = currency,
                hideAmount = false,
                style = WalletoraThemeTokens.numeric.balanceLarge,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Balance adjustments are logged explicitly in reconciliation statements — never counted as earned income or ordinary spending.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Shortcut if the user already knows the missing transaction
        WalletoraCard {
            Text("Know which transaction is missing?", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "If a specific expense or income wasn't recorded yet, log that transaction directly instead of creating a balance adjustment.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        closeOnce()
                        onRecordMissingExpense()
                    },
                    shape = RoundedCornerShape(WalletoraRadius.input),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Add Expense")
                }
                if (acc.accountType != AccountType.CREDIT_CARD) {
                    OutlinedButton(
                        onClick = {
                            closeOnce()
                            onRecordMissingIncome()
                        },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Add Income")
                    }
                }
            }
        }

        // Main adjustment input card
        WalletoraCard {
            AmountInputField(
                value = actualInput,
                onValueChange = { actualInput = it },
                currency = currency,
                label = if (acc.accountType == AccountType.CREDIT_CARD) "Actual real-world debt" else "Actual real-world balance",
                errorMessage = (parsed as? Money.ParseResult.Error)?.message,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            DateAndTimePickerRow(
                label = "Effective Adjustment Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it },
            )
            Spacer(Modifier.height(12.dp))
            Text("Adjustment Reason", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BalanceAdjustmentReasons.presets) { preset ->
                    FilterChip(
                        selected = selectedReason == preset,
                        onClick = { selectedReason = preset },
                        label = { Text(preset) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            WalletoraTextField(
                value = note,
                onValueChange = { note = it },
                label = "Optional note",
                placeholder = "Additional details for your reconciliation log",
                singleLine = false,
                imeAction = ImeAction.Done,
            )
        }

        // Live exact minor-unit preview card
        if (actualMinor != null && diffMinor != null) {
            WalletoraCard(
                containerColor = if (diffMinor == 0L) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Text("Adjustment Summary", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                ImpactRow("Recorded Balance", Money.format(item.displayBalanceMinor, currency))
                ImpactRow("Actual Balance", Money.format(actualMinor, currency))
                ImpactRow(
                    "Adjustment Difference",
                    Money.format(diffMinor, currency, showSign = true),
                    valueColor = when {
                        diffMinor > 0L -> semantic.income
                        diffMinor < 0L -> semantic.expense
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    bold = true,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                ImpactRow(
                    "Projected New Balance",
                    Money.format(actualMinor, currency),
                    bold = true,
                    valueColor = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (showConfirm && actualMinor != null && diffMinor != null) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Confirm balance adjustment?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Record an audited ledger adjustment of ${Money.format(diffMinor, currency, showSign = true)} on ${acc.nickname}?"
                    )
                    Text(
                        "New recorded balance: ${Money.format(actualMinor, currency)}\nReason: $selectedReason",
                        fontWeight = FontWeight.Medium,
                    )
                    if (state.lockState.protectionActive) {
                        Text(
                            "Fresh fingerprint verification will be requested before applying this balance correction.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirm = false
                        viewModel.verifySensitiveAction(
                            activity = activity,
                            title = "Confirm Balance Adjustment",
                            subtitle = "Verify fingerprint to adjust ${acc.nickname} by ${Money.format(diffMinor, currency, showSign = true)}",
                            onApproved = {
                                viewModel.reconcileAccount(
                                    accountId = acc.id,
                                    actualMinor = actualMinor,
                                    reason = selectedReason,
                                    notes = note.ifBlank { null },
                                    occurredAtMillis = occurredAtMillis,
                                    idempotencyKey = idempotencyKey,
                                    onSuccess = {
                                        formSaved = true
                                        closeOnce()
                                    },
                                )
                            },
                        )
                    },
                ) { Text("Confirm Adjustment") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Full-screen destructive account deletion review & confirmation workflow.
 * - Inspects every ledger, card, transfer, loan, KOKO installment, recurring bill, and goal dependency.
 * - Blocks unsafe permanent deletion with clear explanations and Archive fallback.
 * - Requires exact typed `DELETE` confirmation + fresh fingerprint authentication when active.
 */
@Composable
fun DeleteAccountConfirmationDialog(
    accountId: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onArchiveInstead: () -> Unit,
    onDeleted: () -> Unit,
) {
    val currency = state.prefs.currency
    val semantic = WalletoraThemeTokens.semantic
    val activity = LocalContext.current.findFragmentActivity()

    var impact by remember { mutableStateOf<AccountDeletionImpact?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var confirmText by rememberSaveable(accountId, "del_confirm") { mutableStateOf("") }
    var approveCascadeLinked by rememberSaveable(accountId, "del_cascade_linked") { mutableStateOf(false) }
    var showFinalApprove by rememberSaveable(accountId, "del_final_approve") { mutableStateOf(false) }
    var formSaved by rememberSaveable(accountId, "del_saved") { mutableStateOf(false) }

    LaunchedEffect(accountId) {
        when (val res = viewModel.inspectAccountDeletionImpact(accountId)) {
            is LedgerResult.Success -> impact = res.data
            is LedgerResult.ValidationError -> loadError = res.message
        }
    }

    val closeOnce = rememberOneShotClose(onDismiss)
    val deletedOnce = rememberOneShotClose(onDeleted)
    val isProtectedSystemOrDefault = impact?.let { it.account.isSystem || it.account.isDefaultCashWallet } == true
    val hasLinkedBlockers = impact != null && !impact!!.canSafelyDeletePermanently && !isProtectedSystemOrDefault
    val canProceedWithDelete = impact != null && !isProtectedSystemOrDefault && (
        impact!!.canSafelyDeletePermanently || approveCascadeLinked
    )
    val typedValid = confirmText.trim() == "DELETE"

    WalletoraFullScreenFormDialog(
        title = "Delete account?",
        subtitle = impact?.account?.nickname ?: "Review dependencies",
        primaryActionLabel = if (isProtectedSystemOrDefault) "Cannot Delete Default Wallet" else "Delete Account Permanently",
        primaryActionEnabled = canProceedWithDelete && typedValid && !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = confirmText.isNotEmpty() || approveCascadeLinked,
        formSaved = formSaved,
        isDestructivePrimary = true,
        secondaryActionLabel = if (impact != null && !impact!!.account.isDefaultCashWallet && !impact!!.account.isArchived) {
            "Archive Instead"
        } else null,
        onSecondaryAction = if (impact != null && !impact!!.account.isDefaultCashWallet && !impact!!.account.isArchived) {
            {
                closeOnce()
                onArchiveInstead()
            }
        } else null,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            if (canProceedWithDelete && typedValid) {
                showFinalApprove = true
            }
        },
    ) {
        if (loadError != null) {
            WalletoraCard(modifier = Modifier.fillMaxWidth(), containerColor = semantic.expenseContainer) {
                Text(loadError!!, color = semantic.expense, style = MaterialTheme.typography.bodyMedium)
            }
            return@WalletoraFullScreenFormDialog
        }

        val dep = impact
        if (dep == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@WalletoraFullScreenFormDialog
        }

        // Clear Archive vs Delete explanation
        WalletoraCard(modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Text("Archive vs Delete", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "• Archive Account: Hide an account from active usage while preserving historical financial records.\n• Delete Account: Permanently remove the account and its associated records after approval & fingerprint verification.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Warning header
        WalletoraCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = semantic.expenseContainer,
            borderColor = semantic.expense.copy(alpha = 0.4f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = semantic.expense)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "This action permanently removes this account and its associated financial records.",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.expense,
                    )
                    Text(
                        "${dep.account.nickname} (${dep.account.bankName}) • Current Balance: ${Money.format(dep.currentBalanceMinor, currency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense,
                    )
                }
            }
        }

        // Dependency breakdown card
        WalletoraCard(modifier = Modifier.fillMaxWidth()) {
            Text("Affected Financial Records", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            ImpactRow("Current Recorded Balance", Money.format(dep.currentBalanceMinor, currency))
            ImpactRow("Associated Transactions", "${dep.totalTransactionCount}")
            ImpactRow("Linked Cards", "${dep.linkedCardCount}")
            ImpactRow("Linked Cross-Account Transfers", "${dep.linkedTransferCount}", valueColor = if (dep.linkedTransferCount > 0) semantic.expense else null)
            ImpactRow("Linked KOKO / Installment Plans", "${dep.linkedInstallmentPlanCount}", valueColor = if (dep.linkedInstallmentPlanCount > 0) semantic.expense else null)
            ImpactRow("Linked Loans", "${dep.linkedLoanCount}", valueColor = if (dep.linkedLoanCount > 0) semantic.expense else null)
            ImpactRow("Linked Recurring Bills", "${dep.linkedRecurringBillCount}", valueColor = if (dep.linkedRecurringBillCount > 0) semantic.expense else null)
            ImpactRow("Linked Savings Goals", "${dep.linkedSavingsGoalCount}", valueColor = if (dep.linkedSavingsGoalCount > 0) semantic.expense else null)
            ImpactRow("Encrypted Receipt Attachments", "${dep.attachmentCount}")
        }

        if (isProtectedSystemOrDefault) {
            WalletoraCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = semantic.warningContainer,
                borderColor = semantic.warning.copy(alpha = 0.45f),
            ) {
                Text(
                    "Default Cash Wallet Cannot Be Removed",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.warning,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Walletora requires an active default Cash Wallet. Use 'Clear Account Data' in the account menu to erase all Cash Wallet history and reset its balance to 0.00.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
            }
        } else {
            if (hasLinkedBlockers) {
                WalletoraCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = semantic.warningContainer,
                    borderColor = semantic.warning.copy(alpha = 0.45f),
                ) {
                    Text(
                        "Linked Financial Records Detected",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.warning,
                    )
                    Spacer(Modifier.height(6.dp))
                    dep.blockingReasons.forEach { reason ->
                        Text(
                            "• $reason",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.warning,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                "Approve removing linked transfers & unlinking related records",
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.warning,
                            )
                            Text(
                                "Both sides of linked transfers are removed atomically and related KOKO, loan, bill, or savings balances are recalculated cleanly.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = approveCascadeLinked,
                            onCheckedChange = { approveCascadeLinked = it },
                        )
                    }
                }
            } else if (dep.cascadeSummaryItems.isNotEmpty()) {
                WalletoraCard(modifier = Modifier.fillMaxWidth(), borderColor = semantic.expense.copy(alpha = 0.35f)) {
                    Text("Records to be Permanently Removed Atomically", style = MaterialTheme.typography.titleSmall, color = semantic.expense)
                    Spacer(Modifier.height(6.dp))
                    dep.cascadeSummaryItems.forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Both sides of each standalone journal entry will be removed together inside one atomic database transaction. Other accounts will not be altered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (canProceedWithDelete) {
                WalletoraCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Type DELETE in capital letters to enable permanent deletion.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    WalletoraTextField(
                        value = confirmText,
                        onValueChange = { confirmText = it },
                        label = "Type DELETE to confirm",
                        capitalization = KeyboardCapitalization.Characters,
                        errorMessage = if (confirmText.isNotBlank() && !typedValid) "Enter exact word DELETE in uppercase" else null,
                        imeAction = ImeAction.Done,
                    )
                    if (state.lockState.protectionActive) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Fresh fingerprint verification will be required after your final approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    if (showFinalApprove && impact != null) {
        val target = impact!!
        AlertDialog(
            onDismissRequest = { showFinalApprove = false },
            title = { Text("Approve Permanent Account Deletion?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Permanently delete '${target.account.nickname}' (${target.totalTransactionCount} transaction(s), ${target.linkedCardCount} card(s))? This cannot be undone."
                    )
                    if (state.lockState.protectionActive) {
                        Text(
                            "You will be asked to verify your fingerprint immediately after approving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        showFinalApprove = false
                        viewModel.verifySensitiveAction(
                            activity = activity,
                            title = "Confirm Permanent Account Deletion",
                            subtitle = "Verify fingerprint to permanently delete ${target.account.nickname}",
                            onApproved = {
                                viewModel.deleteAccountPermanently(
                                    accountId = target.account.id,
                                    allowCascadeOwnTransactions = true,
                                    allowCascadeLinkedDependencies = approveCascadeLinked,
                                    onSuccess = {
                                        formSaved = true
                                        deletedOnce()
                                    },
                                )
                            },
                        )
                    },
                ) { Text("Approve & Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showFinalApprove = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Full-screen confirmation workflow to clear ALL transaction history & data for ANY account
 * (Bank Accounts, Cash Wallet, Digital Wallets, Credit Cards) while keeping the account itself
 * active at LKR 0.00.
 * Requires explicit typed `CLEAR` confirmation + final approval dialog + fresh fingerprint auth.
 */
@Composable
fun ClearAccountDataConfirmationDialog(
    accountId: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onCleared: () -> Unit,
) {
    val currency = state.prefs.currency
    val semantic = WalletoraThemeTokens.semantic
    val activity = LocalContext.current.findFragmentActivity()

    var impact by remember { mutableStateOf<AccountDeletionImpact?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var confirmText by rememberSaveable(accountId, "clear_acc_confirm") { mutableStateOf("") }
    var showFinalApprove by rememberSaveable(accountId, "clear_acc_final") { mutableStateOf(false) }
    var formSaved by rememberSaveable(accountId, "clear_acc_saved") { mutableStateOf(false) }

    LaunchedEffect(accountId) {
        when (val res = viewModel.inspectAccountDeletionImpact(accountId)) {
            is LedgerResult.Success -> impact = res.data
            is LedgerResult.ValidationError -> loadError = res.message
        }
    }

    val closeOnce = rememberOneShotClose(onDismiss)
    val clearedOnce = rememberOneShotClose(onCleared)
    val typedValid = confirmText.trim() == "CLEAR"

    WalletoraFullScreenFormDialog(
        title = "Clear Account Data?",
        subtitle = impact?.account?.nickname ?: "Review account records",
        primaryActionLabel = "Clear Account Data",
        primaryActionEnabled = impact != null && typedValid && !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = confirmText.isNotEmpty(),
        formSaved = formSaved,
        isDestructivePrimary = true,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            if (impact != null && typedValid) {
                showFinalApprove = true
            }
        },
    ) {
        if (loadError != null) {
            WalletoraCard(modifier = Modifier.fillMaxWidth(), containerColor = semantic.expenseContainer) {
                Text(loadError!!, color = semantic.expense, style = MaterialTheme.typography.bodyMedium)
            }
            return@WalletoraFullScreenFormDialog
        }

        val dep = impact
        if (dep == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@WalletoraFullScreenFormDialog
        }

        WalletoraCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = semantic.expenseContainer,
            borderColor = semantic.expense.copy(alpha = 0.4f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = semantic.expense)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Permanently erase all transaction history for ${dep.account.nickname} and reset its balance to ${Money.format(0L, currency)}.",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.expense,
                    )
                    Text(
                        "The account itself and any linked cards remain active and ready for fresh entries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense,
                    )
                }
            }
        }

        WalletoraCard(modifier = Modifier.fillMaxWidth()) {
            Text("Records to Be Cleared", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            ImpactRow("Current Recorded Balance", Money.format(dep.currentBalanceMinor, currency))
            ImpactRow("New Balance After Clear", Money.format(0L, currency), valueColor = MaterialTheme.colorScheme.primary, bold = true)
            ImpactRow("Transactions to Remove", "${dep.totalTransactionCount}")
            ImpactRow("Linked Transfers Affected", "${dep.linkedTransferCount}", valueColor = if (dep.linkedTransferCount > 0) semantic.warning else null)
            ImpactRow("Encrypted Receipts to Remove", "${dep.attachmentCount}")
            if (dep.linkedTransferCount > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Note: Both sides of ${dep.linkedTransferCount} linked transfer(s) will be removed atomically so your other accounts stay accurately balanced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
            }
            if (dep.linkedInstallmentPlanCount > 0 || dep.linkedLoanCount > 0 || dep.linkedRecurringBillCount > 0 || dep.linkedSavingsGoalCount > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Related KOKO, loan, bill, or savings payment statuses tied to removed transactions will be recalculated cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        WalletoraCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Type CLEAR in capital letters below to approve wiping this account's history.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(8.dp))
            WalletoraTextField(
                value = confirmText,
                onValueChange = { confirmText = it },
                label = "Type CLEAR to confirm",
                capitalization = KeyboardCapitalization.Characters,
                errorMessage = if (confirmText.isNotBlank() && !typedValid) "Enter exact word CLEAR in uppercase" else null,
                imeAction = ImeAction.Done,
            )
            if (state.lockState.protectionActive) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Fresh fingerprint verification will be required after your final approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (showFinalApprove && impact != null) {
        val target = impact!!
        AlertDialog(
            onDismissRequest = { showFinalApprove = false },
            title = { Text("Approve Clear Account Data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Erase ${target.totalTransactionCount} transaction(s) from '${target.account.nickname}' and reset its balance to ${Money.format(0L, currency)}? This cannot be undone."
                    )
                    if (state.lockState.protectionActive) {
                        Text(
                            "Touch your fingerprint sensor when prompted to authorize this action.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        showFinalApprove = false
                        viewModel.verifySensitiveAction(
                            activity = activity,
                            title = "Confirm Clear Account Data",
                            subtitle = "Verify fingerprint to permanently clear ${target.account.nickname}",
                            onApproved = {
                                viewModel.clearAccountData(
                                    accountId = target.account.id,
                                    onSuccess = {
                                        formSaved = true
                                        clearedOnce()
                                    },
                                )
                            },
                        )
                    },
                ) { Text("Approve & Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showFinalApprove = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Full-screen dialog to edit metadata of an existing linked debit or credit card
 * without altering account balances or transaction history.
 */
@Composable
fun EditCardFullScreenDialog(
    card: CardEntity,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (CardEntity) -> Unit,
) {
    var cardNickname by rememberSaveable(card.id) { mutableStateOf(card.cardNickname) }
    var selectedNetwork by rememberSaveable(card.id) { mutableStateOf(card.cardNetwork ?: "Visa") }
    var lastFour by rememberSaveable(card.id) { mutableStateOf(card.lastFourDigits ?: "") }
    var selectedColor by rememberSaveable(card.id) { mutableLongStateOf(card.colorHex) }
    var formSaved by rememberSaveable(card.id, "card_saved") { mutableStateOf(false) }

    val hasUnsaved = cardNickname != card.cardNickname ||
        selectedNetwork != (card.cardNetwork ?: "Visa") ||
        lastFour != (card.lastFourDigits ?: "") ||
        selectedColor != card.colorHex
    val closeOnce = rememberOneShotClose(onDismiss)

    WalletoraFullScreenFormDialog(
        title = "Edit Card Details",
        subtitle = card.cardType.displayName,
        primaryActionLabel = "Save Card",
        primaryActionEnabled = cardNickname.isNotBlank() && !isSaving,
        isSaving = isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            formSaved = true
            onSave(
                card.copy(
                    cardNickname = cardNickname.trim(),
                    cardNetwork = selectedNetwork,
                    lastFourDigits = lastFour.ifBlank { null },
                    colorHex = selectedColor,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
        },
    ) {
        WalletoraCard {
            WalletoraTextField(
                value = cardNickname,
                onValueChange = { cardNickname = it },
                label = "Card nickname",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            Text("Network", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(WalletoraPresets.cardNetworks) { net ->
                    FilterChip(
                        selected = selectedNetwork == net,
                        onClick = { selectedNetwork = net },
                        label = { Text(net) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            WalletoraTextField(
                value = lastFour,
                onValueChange = { lastFour = it.filter(Char::isDigit).take(4) },
                label = "Last 4 digits (optional)",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            )
        }
        WalletoraCard {
            Text("Card Accent Color", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(WalletoraPresets.accountColorPalette) { c ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .then(if (selectedColor == c) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable { selectedColor = c },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ImpactRow(
    label: String,
    value: String,
    valueColor: Color? = null,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = if (bold) WalletoraThemeTokens.numeric.balanceMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}
