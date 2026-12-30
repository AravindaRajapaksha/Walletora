package com.example.myapplication.walletora.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.local.entity.CategoryEntity
import com.example.myapplication.walletora.data.local.entity.TransactionTemplateEntity
import com.example.myapplication.walletora.data.repository.AccountWithBalance
import com.example.myapplication.walletora.domain.ledger.RecordBatchExpenseItem
import com.example.myapplication.walletora.domain.ledger.RecordExpenseBatchRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.util.UUID

/**
 * Editable draft state for a single row inside Multiple Expenses entry.
 * Preserved cleanly across recomposition, keyboard visibility changes, and configuration rotation.
 */
data class MultipleExpenseRowDraft(
    val rowId: String = UUID.randomUUID().toString(),
    val description: String = "",
    val amountInput: String = "",
    val categoryId: String? = "cat_exp_food",
    val paymentMethodOverride: PaymentMethod? = null, // null = inherit batch default
    val accountIdOverride: String? = null,            // null = inherit batch default
    val linkedCardIdOverride: String? = null,
    val friendNameOverride: String = "",
    val merchantOrRecipient: String = "",
    val notes: String = "",
    val dateOverrideMillis: Long? = null,             // null = inherit batch default date/time
    val attachmentUriStrings: List<String> = emptyList(),
    val expanded: Boolean = false,
) {
    val isCompletelyBlank: Boolean
        get() = description.isBlank() &&
            amountInput.isBlank() &&
            merchantOrRecipient.isBlank() &&
            notes.isBlank() &&
            attachmentUriStrings.isEmpty()
}

private val MultipleExpenseRowsSaver = listSaver<List<MultipleExpenseRowDraft>, List<String>>(
    save = { rows ->
        rows.map { r ->
            listOf(
                r.rowId,
                r.description,
                r.amountInput,
                r.categoryId.orEmpty(),
                r.paymentMethodOverride?.name.orEmpty(),
                r.accountIdOverride.orEmpty(),
                r.linkedCardIdOverride.orEmpty(),
                r.merchantOrRecipient,
                r.notes,
                r.dateOverrideMillis?.toString().orEmpty(),
                r.attachmentUriStrings.joinToString("\u001F"),
                r.expanded.toString(),
                r.friendNameOverride,
            )
        }
    },
    restore = { saved ->
        saved.map { parts ->
            MultipleExpenseRowDraft(
                rowId = parts.getOrElse(0) { UUID.randomUUID().toString() },
                description = parts.getOrElse(1) { "" },
                amountInput = parts.getOrElse(2) { "" },
                categoryId = parts.getOrElse(3) { "" }.ifBlank { null },
                paymentMethodOverride = parts.getOrElse(4) { "" }.ifBlank { null }?.let {
                    runCatching { PaymentMethod.valueOf(it) }.getOrNull()
                },
                accountIdOverride = parts.getOrElse(5) { "" }.ifBlank { null },
                linkedCardIdOverride = parts.getOrElse(6) { "" }.ifBlank { null },
                merchantOrRecipient = parts.getOrElse(7) { "" },
                notes = parts.getOrElse(8) { "" },
                dateOverrideMillis = parts.getOrElse(9) { "" }.toLongOrNull(),
                attachmentUriStrings = parts.getOrElse(10) { "" }.split("\u001F").filter { it.isNotBlank() },
                expanded = parts.getOrElse(11) { "false" }.toBoolean(),
                friendNameOverride = parts.getOrElse(12) { "" },
            )
        }
    },
)

/**
 * Complete Multiple Expenses workflow embedded inside the "Add Expenses" screen.
 *
 * Allows recording a full day's expenses in a single session with:
 * - Shared default historical date/time, payment method, and source account/card
 * - Quick daily expense presets mapped to existing categories (always blank amounts, repeatable)
 * - Per-row payment method/source override, merchant, notes, date override, and receipt attachment
 * - Live review breakdown by payment method and per-account projected remaining balances
 * - Single atomic commit via `viewModel.recordExpenseBatch(...)` with clean auto-close on success
 */
@Composable
fun MultipleExpensesScreenContent(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onSwitchToSingle: () -> Unit,
    onBack: () -> Unit,
) {
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val semantic = WalletoraThemeTokens.semantic

    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }
    val favouriteTemplates = remember(state.templates) {
        state.templates.filter { it.transactionType == TransactionType.EXPENSE }
    }

    var sharedDateMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var defaultMethodName by rememberSaveable { mutableStateOf(PaymentMethod.CASH.name) }
    val defaultMethod = runCatching { PaymentMethod.valueOf(defaultMethodName) }.getOrDefault(PaymentMethod.CASH)

    fun eligibleAccountsFor(method: PaymentMethod): List<AccountWithBalance> = when (method) {
        PaymentMethod.CASH -> state.activeCashWallets.ifEmpty { state.activeAccounts }
        PaymentMethod.CREDIT_CARD -> state.activeCreditCards.ifEmpty { state.activeAccounts }
        PaymentMethod.DEBIT_CARD, PaymentMethod.ONLINE_BANK_TRANSFER -> state.activeBankAccounts.ifEmpty { state.activeAccounts }
        PaymentMethod.FRIEND_PAID -> emptyList()
        PaymentMethod.OTHER -> state.activeAccounts
    }

    val defaultEligibleAccounts = remember(state.activeAccounts, defaultMethod) {
        eligibleAccountsFor(defaultMethod)
    }
    var defaultAccountId by rememberSaveable {
        mutableStateOf(
            state.activeCashWallets.firstOrNull()?.account?.id
                ?: state.activeAccounts.firstOrNull()?.account?.id
        )
    }
    var defaultCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var defaultFriendName by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(defaultMethod, defaultEligibleAccounts) {
        if (defaultMethod != PaymentMethod.FRIEND_PAID && defaultEligibleAccounts.none { it.account.id == defaultAccountId }) {
            defaultAccountId = defaultEligibleAccounts.firstOrNull()?.account?.id
            defaultCardId = null
        }
    }

    var rows by rememberSaveable(stateSaver = MultipleExpenseRowsSaver) {
        mutableStateOf(
            listOf(
                MultipleExpenseRowDraft(
                    description = "",
                    amountInput = "",
                    categoryId = expenseCategories.firstOrNull()?.id,
                )
            )
        )
    }

    var allowNegativeBalance by rememberSaveable { mutableStateOf(false) }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAttachRowId by rememberSaveable { mutableStateOf<String?>(null) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val batchId = rememberSaveable { UUID.randomUUID().toString() }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val rowDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val targetId = pendingAttachRowId
        if (uri != null && targetId != null) {
            rows = rows.map { r ->
                if (r.rowId == targetId) r.copy(attachmentUriStrings = r.attachmentUriStrings + uri.toString()) else r
            }
        }
        pendingAttachRowId = null
    }

    fun updateRow(rowId: String, transform: (MultipleExpenseRowDraft) -> MultipleExpenseRowDraft) {
        inlineError = null
        rows = rows.map { if (it.rowId == rowId) transform(it) else it }
    }

    fun addPresetRow(label: String, categoryId: String?, method: PaymentMethod? = null, accId: String? = null) {
        inlineError = null
        val targetCategoryId = categoryId?.takeIf { id -> expenseCategories.any { it.id == id } }
            ?: expenseCategories.firstOrNull()?.id
        val newRow = MultipleExpenseRowDraft(
            description = label,
            amountInput = "", // Never populate fabricated transaction amounts!
            categoryId = targetCategoryId,
            paymentMethodOverride = method,
            accountIdOverride = accId,
        )
        // Replace single completely blank starter row so tapping a preset feels instant and tidy
        rows = if (rows.size == 1 && rows.first().isCompletelyBlank) {
            listOf(newRow)
        } else {
            rows + newRow
        }
    }

    // Evaluate all non-blank rows live for totals, method breakdown, account projections & validation
    val nonBlankRows = remember(rows) { rows.filter { !it.isCompletelyBlank } }
    data class EvaluatedRow(
        val draft: MultipleExpenseRowDraft,
        val method: PaymentMethod,
        val account: AccountWithBalance?,
        val linkedCardId: String?,
        val friendName: String?,
        val existingFriendLoanId: String?,
        val parsedAmount: Money.ParseResult,
        val effectiveDateMillis: Long,
        val error: String?,
    )

    val evaluated = remember(
        nonBlankRows,
        defaultMethod,
        defaultAccountId,
        defaultCardId,
        defaultFriendName,
        sharedDateMillis,
        state.activeAccounts,
        state.activeLoansIOwe,
    ) {
        nonBlankRows.map { row ->
            val method = row.paymentMethodOverride ?: defaultMethod
            val isFriend = method == PaymentMethod.FRIEND_PAID
            val resolvedFriend = if (isFriend) {
                row.friendNameOverride.trim().ifBlank { defaultFriendName.trim() }
            } else null
            val matchedLoanId = if (isFriend && !resolvedFriend.isNullOrBlank()) {
                state.activeLoansIOwe.firstOrNull {
                    it.loan.counterpartyName.equals(resolvedFriend, ignoreCase = true)
                }?.loan?.id
            } else null
            val eligible = eligibleAccountsFor(method)
            val resolvedAccId = if (isFriend) null else {
                row.accountIdOverride
                    ?.takeIf { id -> eligible.any { it.account.id == id } }
                    ?: if (row.paymentMethodOverride == null) defaultAccountId else eligible.firstOrNull()?.account?.id
            }
            val acc = resolvedAccId?.let { id -> state.activeAccounts.find { it.account.id == id } }
            val cardId = if (isFriend) null else if (row.paymentMethodOverride == null && row.accountIdOverride == null) {
                defaultCardId
            } else {
                row.linkedCardIdOverride
            }
            val parsed = if (row.amountInput.isBlank()) {
                Money.ParseResult.Error("Enter an amount")
            } else {
                Money.parseToMinorUnits(row.amountInput)
            }
            val err = when {
                parsed is Money.ParseResult.Error -> parsed.message
                isFriend && resolvedFriend.isNullOrBlank() -> "Enter the friend's name who paid"
                !isFriend && acc == null -> "Select a source account for ${method.displayName}"
                method == PaymentMethod.CREDIT_CARD && acc != null && acc.account.accountType != AccountType.CREDIT_CARD ->
                    "No active credit card account selected"
                else -> null
            }
            EvaluatedRow(
                draft = row,
                method = method,
                account = acc,
                linkedCardId = cardId,
                friendName = resolvedFriend?.ifBlank { null },
                existingFriendLoanId = matchedLoanId,
                parsedAmount = parsed,
                effectiveDateMillis = row.dateOverrideMillis ?: sharedDateMillis,
                error = err,
            )
        }
    }

    val validRows = evaluated.filter { it.error == null && it.parsedAmount is Money.ParseResult.Success }
    val hasInvalidNonBlankRow = evaluated.any { it.error != null }
    val grandTotalMinor = validRows.fold(0L) { sum, r ->
        Money.safeAdd(sum, (r.parsedAmount as Money.ParseResult.Success).minorUnits)
    }

    val totalsByMethod = remember(validRows) {
        validRows.groupBy { it.method }.mapValues { (_, list) ->
            list.fold(0L) { s, r -> Money.safeAdd(s, (r.parsedAmount as Money.ParseResult.Success).minorUnits) }
        }
    }

    val outflowByAccount = remember(validRows) {
        validRows.mapNotNull { r ->
            val acc = r.account ?: return@mapNotNull null
            val amt = (r.parsedAmount as Money.ParseResult.Success).minorUnits
            acc to amt
        }.groupBy({ it.first.account.id }) { it }
            .values
            .map { pairs ->
                val acc = pairs.first().first
                val sum = pairs.fold(0L) { s, p -> Money.safeAdd(s, p.second) }
                acc to sum
            }
    }

    val anyInsufficientAccount = outflowByAccount.any { (acc, out) ->
        acc.account.accountType.isLiquidAsset && (acc.displayBalanceMinor - out) < 0L
    }

    val hasUnsavedChanges = nonBlankRows.isNotEmpty() || rows.size > 1
    val canSaveAll = validRows.isNotEmpty() && !hasInvalidNonBlankRow

    WalletoraFormScreenScaffold(
        title = "Add Expenses",
        subtitle = "Record multiple daily expenses in one session",
        primaryActionLabel = if (validRows.isEmpty()) "Save All Expenses" else "Save All (${validRows.size})",
        primaryActionEnabled = canSaveAll,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        bottomBarHeader = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WalletoraSpacing.md, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${validRows.size} expense${if (validRows.size == 1) "" else "s"} ready",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Total: ${Money.format(grandTotalMinor, currency)}",
                    style = WalletoraThemeTokens.numeric.balanceMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        onPrimaryAction = {
            if (hasInvalidNonBlankRow) {
                inlineError = evaluated.firstOrNull { it.error != null }?.let {
                    "${it.draft.description.ifBlank { "Expense row" }}: ${it.error}"
                }
                return@WalletoraFormScreenScaffold
            }
            if (validRows.isEmpty()) {
                inlineError = "Add at least one valid expense with an amount."
                return@WalletoraFormScreenScaffold
            }
            inlineError = null
            val items = validRows.map { r ->
                val amt = (r.parsedAmount as Money.ParseResult.Success).minorUnits
                val catName = r.draft.categoryId?.let { state.categoriesById[it]?.name }
                RecordBatchExpenseItem(
                    description = r.draft.description.trim().ifBlank { catName ?: "Expense" },
                    amountMinor = amt,
                    categoryId = r.draft.categoryId,
                    paymentMethod = r.method,
                    sourceAccountId = r.account?.account?.id.orEmpty(),
                    linkedCardId = r.linkedCardId,
                    merchantOrRecipient = r.draft.merchantOrRecipient.trim().ifBlank { null },
                    occurredAtMillis = r.effectiveDateMillis,
                    notes = r.draft.notes.trim().ifBlank { null },
                    friendName = r.friendName,
                    existingLoanId = r.existingFriendLoanId,
                )
            }
            val rowAttachments = validRows.mapIndexedNotNull { idx, r ->
                if (r.draft.attachmentUriStrings.isEmpty()) null
                else idx to r.draft.attachmentUriStrings.map(Uri::parse)
            }.toMap()

            viewModel.recordExpenseBatch(
                request = RecordExpenseBatchRequest(
                    batchId = batchId,
                    items = items,
                    allowNegativeBalance = allowNegativeBalance,
                    allowPredatingOpening = allowPredatingOpening,
                    idempotencyKey = idempotencyKey,
                ),
                rowAttachments = rowAttachments,
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { err -> inlineError = err },
            )
        },
    ) {
        // 1. Single / Multiple Mode Segmented Control
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = false,
                onClick = onSwitchToSingle,
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("Single Expense") }
            SegmentedButton(
                selected = true,
                onClick = {},
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("Multiple Expenses") }
        }

        // 2. Shared Batch Defaults (Date/Time + Default Payment Method + Source)
        WalletoraCard {
            Text("Shared Defaults (Applies to All Rows Unless Overridden)", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            DateAndTimePickerRow(
                label = "Shared Expense Date",
                dateMillis = sharedDateMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { sharedDateMillis = it; inlineError = null },
            )
            Spacer(Modifier.height(12.dp))
            Text("Default Payment Method", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PaymentMethod.entries) { m ->
                    FilterChip(
                        selected = defaultMethod == m,
                        onClick = {
                            defaultMethodName = m.name
                            defaultCardId = null
                            inlineError = null
                        },
                        label = { Text(m.displayName) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (defaultMethod == PaymentMethod.FRIEND_PAID) {
                if (state.activeLoansIOwe.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.activeLoansIOwe.distinctBy { it.loan.counterpartyName.lowercase() }, key = { "def_f_${it.loan.id}" }) { loanItem ->
                            FilterChip(
                                selected = defaultFriendName.trim().equals(loanItem.loan.counterpartyName, ignoreCase = true),
                                onClick = { defaultFriendName = loanItem.loan.counterpartyName; inlineError = null },
                                label = { Text(loanItem.loan.counterpartyName) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                WalletoraTextField(
                    value = defaultFriendName,
                    onValueChange = { defaultFriendName = it; inlineError = null },
                    label = "Default Friend Who Paid *",
                    placeholder = "e.g., Kasun",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                )
            } else {
                AccountPickerDropdown(
                    label = if (defaultMethod == PaymentMethod.CREDIT_CARD) "Default Credit Card" else "Default Source Account / Wallet",
                    accounts = defaultEligibleAccounts,
                    selectedAccountId = defaultAccountId,
                    onSelect = {
                        defaultAccountId = it.account.id
                        defaultCardId = null
                        inlineError = null
                    },
                    currency = currency,
                    hideBalances = hide,
                )
                val defAcc = state.activeAccounts.find { it.account.id == defaultAccountId }
                if (defAcc != null && defAcc.linkedCards.isNotEmpty() && defaultMethod == PaymentMethod.DEBIT_CARD) {
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(defAcc.linkedCards, key = { it.id }) { card ->
                            FilterChip(
                                selected = defaultCardId == card.id,
                                onClick = { defaultCardId = if (defaultCardId == card.id) null else card.id },
                                label = { Text("${card.cardNickname}${card.lastFourDigits?.let { " ••••$it" } ?: ""}") },
                                leadingIcon = { Icon(Icons.Rounded.CreditCard, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
            }
        }

        // 3. Quick Expense Presets & Saved Favourites (Tap to add a new row with blank amount)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Quick Add Presets (tap to add row)", style = MaterialTheme.typography.labelLarge)
            if (favouriteTemplates.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favouriteTemplates, key = { "fav_${it.id}" }) { tpl ->
                        AssistChip(
                            onClick = {
                                addPresetRow(
                                    label = tpl.name,
                                    categoryId = tpl.categoryId,
                                    method = tpl.paymentMethod,
                                    accId = tpl.accountId,
                                )
                            },
                            label = { Text(tpl.name) },
                            leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WalletoraPresets.defaultExpenseQuickPresets, key = { it.label }) { preset ->
                    AssistChip(
                        onClick = { addPresetRow(preset.label, preset.categoryId) },
                        label = { Text(preset.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = categoryIconForKey(preset.iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }

        // 4. Editable Expense Rows
        rows.forEachIndexed { index, row ->
            val rowMethod = row.paymentMethodOverride ?: defaultMethod
            val rowEligibleAccounts = eligibleAccountsFor(rowMethod)
            val rowAccId = row.accountIdOverride
                ?.takeIf { id -> rowEligibleAccounts.any { it.account.id == id } }
                ?: if (row.paymentMethodOverride == null) defaultAccountId else rowEligibleAccounts.firstOrNull()?.account?.id
            val rowAcc = if (rowMethod == PaymentMethod.FRIEND_PAID) null else state.activeAccounts.find { it.account.id == rowAccId }
            val rowEffectiveFriend = if (rowMethod == PaymentMethod.FRIEND_PAID) {
                row.friendNameOverride.trim().ifBlank { defaultFriendName.trim() }
            } else ""
            val rowParsed = if (row.amountInput.isBlank()) null else Money.parseToMinorUnits(row.amountInput)
            val rowCategory = row.categoryId?.let { state.categoriesById[it] }

            MultipleExpenseRowCard(
                index = index,
                row = row,
                currency = currency,
                hideBalances = hide,
                dateFormat = state.prefs.dateFormat,
                effectiveDateMillis = row.dateOverrideMillis ?: sharedDateMillis,
                effectiveMethod = rowMethod,
                effectiveAccount = rowAcc,
                effectiveFriendName = rowEffectiveFriend,
                activeFriendNames = state.activeLoansIOwe.map { it.loan.counterpartyName }.distinctBy { it.lowercase() },
                eligibleAccountsForRow = rowEligibleAccounts,
                expenseCategories = expenseCategories,
                amountError = (rowParsed as? Money.ParseResult.Error)?.message,
                canRemove = rows.size > 1,
                onChange = { updated -> updateRow(row.rowId) { updated } },
                onRemove = {
                    inlineError = null
                    rows = rows.filterNot { it.rowId == row.rowId }
                },
                onAttachReceipt = {
                    pendingAttachRowId = row.rowId
                    viewModel.prepareForExternalSystemFlow()
                    rowDocPicker.launch(arrayOf("image/*", "application/pdf"))
                },
                onSaveAsFavourite = {
                    val label = row.description.trim().ifBlank { rowCategory?.name ?: "Expense" }
                    val now = System.currentTimeMillis()
                    viewModel.saveTemplate(
                        TransactionTemplateEntity(
                            id = UUID.randomUUID().toString(),
                            name = label,
                            transactionType = TransactionType.EXPENSE,
                            amountMinor = null, // Keep favourite preset amount-free unless customized later
                            categoryId = row.categoryId,
                            paymentMethod = rowMethod,
                            accountId = rowAcc?.account?.id,
                            merchantOrRecipient = row.merchantOrRecipient.ifBlank { null },
                            notes = row.notes.ifBlank { null },
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        )
                    )
                },
            )
        }

        // 5. Add Another Expense Button
        OutlinedButton(
            onClick = {
                inlineError = null
                rows = rows + MultipleExpenseRowDraft(
                    description = "",
                    amountInput = "",
                    categoryId = expenseCategories.firstOrNull()?.id,
                )
            },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add Another Expense", fontWeight = FontWeight.SemiBold)
        }

        // 6. Live Review & Financial Breakdown Summary
        if (validRows.isNotEmpty()) {
            WalletoraCard(
                containerColor = if (anyInsufficientAccount) semantic.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Batch Summary (${validRows.size} independent expense${if (validRows.size == 1) "" else "s"})",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        Money.format(grandTotalMinor, currency),
                        style = WalletoraThemeTokens.numeric.balanceMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                totalsByMethod.forEach { (method, total) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(method.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Money.format(total, currency), style = WalletoraThemeTokens.numeric.balanceSmall)
                    }
                }
                HorizontalDivider(color = semantic.divider, modifier = Modifier.padding(vertical = 8.dp))
                Text("Projected Account Impact", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                outflowByAccount.forEach { (accItem, totalOut) ->
                    val isCc = accItem.account.accountType == AccountType.CREDIT_CARD
                    val projected = if (isCc) {
                        accItem.displayBalanceMinor + totalOut
                    } else {
                        accItem.displayBalanceMinor - totalOut
                    }
                    val isShort = !isCc && projected < 0L
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isCc) "${accItem.account.nickname} (+${Money.format(totalOut, currency)} debt)" else "${accItem.account.nickname} (-${Money.format(totalOut, currency)})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isCc) "Debt ${Money.format(projected, currency, hideAmount = hide)}" else Money.format(projected, currency, hideAmount = hide),
                            style = WalletoraThemeTokens.numeric.balanceSmall,
                            color = if (isShort || isCc) semantic.expense else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (anyInsufficientAccount) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Combined expenses exceed the recorded balance of one or more accounts.",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.warning,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow negative/backdated balance", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = allowNegativeBalance, onCheckedChange = { allowNegativeBalance = it })
                    }
                }
            }
        }

        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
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
private fun MultipleExpenseRowCard(
    index: Int,
    row: MultipleExpenseRowDraft,
    currency: String,
    hideBalances: Boolean,
    dateFormat: DateFormatOption,
    effectiveDateMillis: Long,
    effectiveMethod: PaymentMethod,
    effectiveAccount: AccountWithBalance?,
    effectiveFriendName: String,
    activeFriendNames: List<String>,
    eligibleAccountsForRow: List<AccountWithBalance>,
    expenseCategories: List<CategoryEntity>,
    amountError: String?,
    canRemove: Boolean,
    onChange: (MultipleExpenseRowDraft) -> Unit,
    onRemove: () -> Unit,
    onAttachReceipt: () -> Unit,
    onSaveAsFavourite: () -> Unit,
) {
    WalletoraCard(contentPadding = PaddingValues(12.dp)) {
        // Compact header: Row #, active source badge, expand details, remove
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = if (effectiveMethod == PaymentMethod.FRIEND_PAID) {
                        "Paid by ${effectiveFriendName.ifBlank { "Friend (enter name)" }}"
                    } else {
                        "${effectiveMethod.displayName}${effectiveAccount?.let { " • ${it.account.nickname}" } ?: ""}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onChange(row.copy(expanded = !row.expanded)) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (row.expanded) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                        contentDescription = if (row.expanded) "Hide details" else "Edit payment source & details",
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (canRemove) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove expense row",
                            tint = WalletoraThemeTokens.semantic.expense,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Main compact inputs: Description + Amount side-by-side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            WalletoraTextField(
                value = row.description,
                onValueChange = { onChange(row.copy(description = it)) },
                label = "Expense",
                placeholder = "e.g., Lunch, Bus Fare",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1.25f),
            )
            AmountInputField(
                value = row.amountInput,
                onValueChange = { onChange(row.copy(amountInput = it)) },
                currency = currency,
                label = "Amount",
                errorMessage = amountError,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))

        // Always-visible Row Effective Date Chip (tap to override this row's individual date!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WalletoraCompactDateChip(
                selectedDate = WalletoraDateHelper.toLocalDate(effectiveDateMillis),
                isOverridden = row.dateOverrideMillis != null,
                dateFormat = dateFormat,
                onDateSelected = { pickedDate ->
                    val existingTime = WalletoraDateHelper.extractExplicitTimeOrNull(effectiveDateMillis)
                    onChange(
                        row.copy(
                            dateOverrideMillis = WalletoraDateHelper.combineDateAndOptionalTime(pickedDate, existingTime)
                        )
                    )
                },
                onResetToShared = if (row.dateOverrideMillis != null) {
                    { onChange(row.copy(dateOverrideMillis = null)) }
                } else null,
            )
            if (row.dateOverrideMillis == null) {
                Text(
                    text = "Tap date to override row",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Compact category chips strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(expenseCategories, key = { "${row.rowId}_${it.id}" }) { cat ->
                FilterChip(
                    selected = row.categoryId == cat.id,
                    onClick = { onChange(row.copy(categoryId = cat.id)) },
                    label = { Text(cat.name, maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = categoryIconForKey(cat.iconKey),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                )
            }
        }

        // Expandable details: per-row payment method/source override, merchant, notes, date override, receipt, save favourite
        AnimatedVisibility(visible = row.expanded) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HorizontalDivider(color = WalletoraThemeTokens.semantic.divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Payment Method for Row #${index + 1}", style = MaterialTheme.typography.labelMedium)
                    if (row.paymentMethodOverride != null || row.accountIdOverride != null) {
                        TextButton(
                            onClick = {
                                onChange(
                                    row.copy(
                                        paymentMethodOverride = null,
                                        accountIdOverride = null,
                                        linkedCardIdOverride = null,
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        ) { Text("Use Default") }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PaymentMethod.entries) { m ->
                        FilterChip(
                            selected = effectiveMethod == m,
                            onClick = {
                                onChange(
                                    row.copy(
                                        paymentMethodOverride = m,
                                        accountIdOverride = null,
                                        linkedCardIdOverride = null,
                                    )
                                )
                            },
                            label = { Text(m.displayName) },
                        )
                    }
                }
                if (effectiveMethod == PaymentMethod.FRIEND_PAID) {
                    if (activeFriendNames.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(activeFriendNames, key = { "${row.rowId}_f_$it" }) { fName ->
                                FilterChip(
                                    selected = effectiveFriendName.equals(fName, ignoreCase = true),
                                    onClick = { onChange(row.copy(friendNameOverride = fName)) },
                                    label = { Text(fName) },
                                )
                            }
                        }
                    }
                    WalletoraTextField(
                        value = row.friendNameOverride,
                        onValueChange = { onChange(row.copy(friendNameOverride = it)) },
                        label = "Friend who paid (blank = default)",
                        placeholder = effectiveFriendName.ifBlank { "e.g., Kasun" },
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    )
                } else {
                    AccountPickerDropdown(
                        label = if (effectiveMethod == PaymentMethod.CREDIT_CARD) "Credit Card" else "Source Account / Wallet",
                        accounts = eligibleAccountsForRow,
                        selectedAccountId = effectiveAccount?.account?.id,
                        onSelect = { acc ->
                            onChange(
                                row.copy(
                                    paymentMethodOverride = effectiveMethod,
                                    accountIdOverride = acc.account.id,
                                    linkedCardIdOverride = null,
                                )
                            )
                        },
                        currency = currency,
                        hideBalances = hideBalances,
                    )
                    if (effectiveAccount != null && effectiveAccount.linkedCards.isNotEmpty() && effectiveMethod == PaymentMethod.DEBIT_CARD) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(effectiveAccount.linkedCards, key = { it.id }) { card ->
                                FilterChip(
                                    selected = row.linkedCardIdOverride == card.id,
                                    onClick = {
                                        onChange(
                                            row.copy(
                                                paymentMethodOverride = effectiveMethod,
                                                accountIdOverride = effectiveAccount.account.id,
                                                linkedCardIdOverride = if (row.linkedCardIdOverride == card.id) null else card.id,
                                            )
                                        )
                                    },
                                    label = { Text("${card.cardNickname}${card.lastFourDigits?.let { " ••••$it" } ?: ""}") },
                                )
                            }
                        }
                    }
                }
                WalletoraTextField(
                    value = row.merchantOrRecipient,
                    onValueChange = { onChange(row.copy(merchantOrRecipient = it)) },
                    label = "Merchant / Recipient (optional)",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                )
                WalletoraTextField(
                    value = row.notes,
                    onValueChange = { onChange(row.copy(notes = it)) },
                    label = "Note (optional)",
                    imeAction = ImeAction.Done,
                )
                DateAndTimePickerRow(
                    label = "Row Expense Date",
                    dateMillis = effectiveDateMillis,
                    dateFormat = dateFormat,
                    onDateTimeChanged = { onChange(row.copy(dateOverrideMillis = it)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onAttachReceipt,
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (row.attachmentUriStrings.isEmpty()) "Receipt" else "${row.attachmentUriStrings.size} file(s)",
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onSaveAsFavourite,
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.StarOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Preset", maxLines = 1)
                    }
                }
            }
        }
    }
}
