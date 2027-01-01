package com.example.myapplication.walletora.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.launch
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.data.repository.AccountWithBalance
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.ledger.RecordCreditCardRepaymentRequest
import com.example.myapplication.walletora.domain.ledger.UpdateOpeningBalanceRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.util.UUID

@Composable
fun AccountsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onOpenAccountDetail: (String) -> Unit,
    onOpenAddAccount: (AccountType) -> Unit,
    onOpenTransfer: (String) -> Unit,
) {
    var showAddCardDialog by rememberSaveable { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var repayCreditCardAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var clearAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteAccountId by rememberSaveable { mutableStateOf<String?>(null) }

    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Accounts & Cards",
                subtitle = "Manually recorded local balances",
                actions = {
                    IconButton(onClick = { showAddCardDialog = true }) {
                        Icon(Icons.Rounded.AddCard, contentDescription = "Add card")
                    }
                    IconButton(onClick = { onOpenAddAccount(AccountType.SAVINGS) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add account")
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
                bottom = innerPadding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            item {
                WalletoraCard(containerColor = semantic.heroBackground, borderColor = Color.Transparent) {
                    Text(
                        "Total Available Liquid Money",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.heroContentSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    BalanceText(
                        minorUnits = state.totalAvailableLiquidMinor,
                        currency = currency,
                        hideAmount = hide,
                        style = WalletoraThemeTokens.numeric.balanceHero,
                        color = semantic.heroContentPrimary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bank & Digital", style = MaterialTheme.typography.labelSmall, color = semantic.heroContentSecondary)
                            BalanceText(
                                minorUnits = state.totalBankBalanceMinor,
                                currency = currency,
                                hideAmount = hide,
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = semantic.heroContentPrimary,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Physical Cash", style = MaterialTheme.typography.labelSmall, color = semantic.heroContentSecondary)
                            BalanceText(
                                minorUnits = state.totalCashBalanceMinor,
                                currency = currency,
                                hideAmount = hide,
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = semantic.heroAccent,
                            )
                        }
                    }
                    if (state.totalCreditCardDebtMinor > 0L) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Credit Card Liabilities (excluded from cash)",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroContentSecondary,
                            )
                            Text(
                                Money.format(state.totalCreditCardDebtMinor, currency, hideAmount = hide),
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = Color(0xFFFDA4AF),
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onOpenAddAccount(AccountType.SAVINGS) },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Bank", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onOpenTransfer("PAYMENTS_AND_TRANSFERS") },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Payments", maxLines = 1)
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Cash Wallets",
                    actionLabel = "+ Add Wallet",
                    onActionClick = { onOpenAddAccount(AccountType.CASH_WALLET) },
                )
            }
            items(state.activeCashWallets, key = { it.account.id }) { wallet ->
                AccountListCard(
                    item = wallet,
                    currency = currency,
                    hideBalances = hide,
                    onClick = { onOpenAccountDetail(wallet.account.id) },
                    onClearData = { clearAccountId = wallet.account.id },
                    onDeleteAccount = if (!wallet.account.isDefaultCashWallet) ({ deleteAccountId = wallet.account.id }) else null,
                )
            }

            item {
                SectionHeader(
                    title = "Bank & Digital Accounts (${state.activeBankAccounts.size})",
                    actionLabel = "+ Add Account",
                    onActionClick = { onOpenAddAccount(AccountType.SAVINGS) },
                )
            }
            if (state.activeBankAccounts.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.AccountBalance,
                        title = "No bank accounts yet",
                        description = "Add BOC, Sampath, Commercial, HNB, People's Bank, or any custom account to track balances and debit cards.",
                        actionLabel = "Add Bank Account",
                        onAction = { onOpenAddAccount(AccountType.SAVINGS) },
                    )
                }
            } else {
                items(state.activeBankAccounts, key = { it.account.id }) { bank ->
                    AccountListCard(
                        item = bank,
                        currency = currency,
                        hideBalances = hide,
                        onClick = { onOpenAccountDetail(bank.account.id) },
                        onClearData = { clearAccountId = bank.account.id },
                        onDeleteAccount = { deleteAccountId = bank.account.id },
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Credit Cards — Liabilities (${state.activeCreditCards.size})",
                    actionLabel = "+ Add Card",
                    onActionClick = { onOpenAddAccount(AccountType.CREDIT_CARD) },
                )
            }
            if (state.activeCreditCards.isEmpty()) {
                item {
                    WalletoraCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("No credit cards added", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Credit cards are tracked as liabilities. Credit limits are never added to available cash.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                items(state.activeCreditCards, key = { it.account.id }) { cc ->
                    CreditCardLiabilityCard(
                        item = cc,
                        currency = currency,
                        hideBalances = hide,
                        onOpenDetail = { onOpenAccountDetail(cc.account.id) },
                        onRecordRepayment = { repayCreditCardAccountId = cc.account.id },
                        onClearData = { clearAccountId = cc.account.id },
                        onDeleteAccount = { deleteAccountId = cc.account.id },
                    )
                }
            }

            if (state.archivedAccounts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showArchived = !showArchived }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Archived Accounts (${state.archivedAccounts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            if (showArchived) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle archived accounts",
                        )
                    }
                }
                if (showArchived) {
                    items(state.archivedAccounts, key = { "arch_${it.account.id}" }) { arch ->
                        WalletoraCard(onClick = { onOpenAccountDetail(arch.account.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(arch.account.nickname, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${arch.account.bankName} • Recorded: ${Money.format(arch.displayBalanceMinor, currency, hideAmount = hide)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { viewModel.restoreAccount(arch.account.id) }) {
                                    Text("Restore")
                                }
                                IconButton(onClick = { deleteAccountId = arch.account.id }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${arch.account.nickname}",
                                        tint = semantic.expense,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    clearAccountId?.let { targetId ->
        ClearAccountDataConfirmationDialog(
            accountId = targetId,
            state = state,
            viewModel = viewModel,
            onDismiss = { clearAccountId = null },
            onCleared = { clearAccountId = null },
        )
    }

    deleteAccountId?.let { targetId ->
        DeleteAccountConfirmationDialog(
            accountId = targetId,
            state = state,
            viewModel = viewModel,
            onDismiss = { deleteAccountId = null },
            onArchiveInstead = {
                deleteAccountId = null
                onOpenAccountDetail(targetId)
            },
            onDeleted = { deleteAccountId = null },
        )
    }

    if (showAddCardDialog) {
        var cardSaved by rememberSaveable("accounts_add_card_saved") { mutableStateOf(false) }
        AddCardFullScreenDialog(
            accounts = state.activeAccounts,
            isSaving = state.isSaving,
            formSaved = cardSaved,
            onDismiss = { showAddCardDialog = false },
            onSave = { card ->
                viewModel.saveCard(
                    card = card,
                    onSuccess = {
                        cardSaved = true
                        showAddCardDialog = false
                    },
                )
            },
        )
    }

    val repayTarget = repayCreditCardAccountId?.let { id -> state.accounts.find { it.account.id == id } }
    if (repayTarget != null) {
        var repaySaved by rememberSaveable("accounts_repay_cc_saved_${repayTarget.account.id}") { mutableStateOf(false) }
        CreditCardRepaymentFullScreenDialog(
            creditCard = repayTarget,
            payingAccounts = state.activeLiquidAccounts,
            currency = currency,
            dateFormat = state.prefs.dateFormat,
            hideBalances = hide,
            isSaving = state.isSaving,
            formSaved = repaySaved,
            onDismiss = { repayCreditCardAccountId = null },
            onSubmit = { req ->
                viewModel.recordCreditCardRepayment(
                    request = req,
                    onSuccess = {
                        repaySaved = true
                        repayCreditCardAccountId = null
                    },
                )
            },
        )
    }
}

/**
 * Dedicated full-screen Add Account / Bank / Cash Wallet / Credit Card form.
 * Replaces the cramped AlertDialog popup so every field is smoothly scrollable,
 * the Save Account button stays pinned above the keyboard, outside taps cannot lose data,
 * screen rotation preserves all inputs via rememberSaveable, and unsaved edits trigger Discard confirmation.
 */
@Composable
fun AddAccountScreen(
    initialTypeName: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var formSaved by rememberSaveable { mutableStateOf(false) }
    var submitError by rememberSaveable { mutableStateOf<String?>(null) }
    val closeOnce = rememberOneShotClose(onBack)
    AddAccountFormScreen(
        initialTypeName = initialTypeName,
        currency = state.prefs.currency,
        dateFormat = state.prefs.dateFormat,
        isSaving = state.isSaving,
        formSaved = formSaved,
        externalError = submitError,
        onBack = closeOnce,
        onSubmit = { req ->
            submitError = null
            viewModel.createAccount(
                request = req,
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { err -> submitError = err },
            )
        },
    )
}

@Composable
fun AddAccountFormScreen(
    initialTypeName: String,
    currency: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSubmit: (CreateAccountRequest) -> Unit,
    formSaved: Boolean = false,
    dateFormat: DateFormatOption = DateFormatOption.DD_MMM_YYYY,
    externalError: String? = null,
) {
    val startType = remember(initialTypeName) {
        runCatching { AccountType.valueOf(initialTypeName) }.getOrDefault(AccountType.SAVINGS)
    }
    var accountTypeName by rememberSaveable { mutableStateOf(startType.name) }
    val accountType = runCatching { AccountType.valueOf(accountTypeName) }.getOrDefault(AccountType.SAVINGS)

    var selectedBankCode by rememberSaveable { mutableStateOf(WalletoraPresets.sriLankanBanks.first().shortCode) }
    val selectedBank = WalletoraPresets.sriLankanBanks.find { it.shortCode == selectedBankCode }
        ?: WalletoraPresets.sriLankanBanks.first()

    val todayEpochDay = remember { LocalDate.now().toEpochDay() }
    var customBankName by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable {
        mutableStateOf(if (startType == AccountType.CASH_WALLET) "Secondary Cash" else "")
    }
    var openingBalanceInput by rememberSaveable { mutableStateOf("") }
    var openingDateEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    val openingDate = remember(openingDateEpochDay) { LocalDate.ofEpochDay(openingDateEpochDay) }
    var creditLimitInput by rememberSaveable { mutableStateOf("") }
    var statementDay by rememberSaveable { mutableStateOf("") }
    var dueDay by rememberSaveable { mutableStateOf("") }
    var maskedEnding by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var selectedColor by rememberSaveable { mutableLongStateOf(selectedBank.defaultColorHex) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }

    val userTypes = listOf(
        AccountType.SAVINGS,
        AccountType.CURRENT,
        AccountType.DIGITAL_WALLET,
        AccountType.CASH_WALLET,
        AccountType.CREDIT_CARD,
        AccountType.OTHER_ASSET,
    )

    val defaultNickname = if (startType == AccountType.CASH_WALLET) "Secondary Cash" else ""
    val hasUnsavedChanges = nickname != defaultNickname ||
        customBankName.isNotBlank() ||
        openingBalanceInput.isNotBlank() ||
        openingDateEpochDay != todayEpochDay ||
        creditLimitInput.isNotBlank() ||
        statementDay.isNotBlank() ||
        dueDay.isNotBlank() ||
        maskedEnding.isNotBlank() ||
        notes.isNotBlank()

    val bankResolved = when {
        accountType == AccountType.CASH_WALLET -> "Physical Cash"
        selectedBank.shortCode == "BANK" -> customBankName.trim()
        else -> selectedBank.name
    }
    val openingParse = if (openingBalanceInput.isBlank()) Money.ParseResult.Success(0L) else Money.parseToMinorUnits(openingBalanceInput, allowZero = true)
    val limitParse = if (accountType == AccountType.CREDIT_CARD) Money.parseToMinorUnits(creditLimitInput) else Money.ParseResult.Success(0L)
    val canSubmit = bankResolved.isNotBlank() &&
        nickname.isNotBlank() &&
        openingParse is Money.ParseResult.Success &&
        (accountType != AccountType.CREDIT_CARD || limitParse is Money.ParseResult.Success)

    WalletoraFormScreenScaffold(
        title = "Add Account",
        subtitle = "Bank, cash wallet, or credit card",
        primaryActionLabel = "Save Account",
        primaryActionEnabled = canSubmit,
        isSaving = isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onCloseConfirmed = onBack,
        onPrimaryAction = {
            val latestBank = when {
                accountType == AccountType.CASH_WALLET -> "Physical Cash"
                selectedBank.shortCode == "BANK" -> customBankName.trim()
                else -> selectedBank.name
            }
            if (latestBank.isBlank()) {
                errorText = "Enter a bank or institution name."
                return@WalletoraFormScreenScaffold
            }
            if (nickname.isBlank()) {
                errorText = "Enter an account nickname."
                return@WalletoraFormScreenScaffold
            }
            val latestOpening = if (openingBalanceInput.isBlank()) {
                Money.ParseResult.Success(0L)
            } else {
                Money.parseToMinorUnits(openingBalanceInput, allowZero = true)
            }
            val openingMinor = when (latestOpening) {
                is Money.ParseResult.Success -> latestOpening.minorUnits
                is Money.ParseResult.Error -> {
                    errorText = latestOpening.message
                    return@WalletoraFormScreenScaffold
                }
            }
            val limitMinor = if (accountType == AccountType.CREDIT_CARD) {
                when (val latestLimit = Money.parseToMinorUnits(creditLimitInput)) {
                    is Money.ParseResult.Success -> latestLimit.minorUnits
                    is Money.ParseResult.Error -> {
                        errorText = "Credit limit: ${latestLimit.message}"
                        return@WalletoraFormScreenScaffold
                    }
                }
            } else null

            onSubmit(
                CreateAccountRequest(
                    bankName = latestBank,
                    nickname = nickname.trim(),
                    accountType = accountType,
                    openingBalanceMinor = openingMinor,
                    openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(openingDate),
                    currency = currency,
                    maskedAccountEnding = maskedEnding.ifBlank { null },
                    colorHex = selectedColor,
                    notes = notes.ifBlank { null },
                    creditLimitMinor = limitMinor,
                    statementDayOfMonth = statementDay.toIntOrNull()?.coerceIn(1, 31),
                    paymentDueDayOfMonth = dueDay.toIntOrNull()?.coerceIn(1, 31),
                    idempotencyKey = idempotencyKey,
                )
            )
        },
    ) {
        WalletoraCard {
            Text("Account Type", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(userTypes) { t ->
                    FilterChip(
                        selected = accountType == t,
                        onClick = { accountTypeName = t.name; errorText = null },
                        label = { Text(t.displayName) },
                    )
                }
            }
        }

        if (accountType != AccountType.CASH_WALLET) {
            WalletoraCard {
                var bankMenu by remember { mutableStateOf(false) }
                @OptIn(ExperimentalMaterial3Api::class)
                ExposedDropdownMenuBox(expanded = bankMenu, onExpandedChange = { bankMenu = !bankMenu }) {
                    OutlinedTextField(
                        value = selectedBank.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Bank / Issuer") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenu) },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = bankMenu, onDismissRequest = { bankMenu = false }) {
                        WalletoraPresets.sriLankanBanks.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(preset.name) },
                                onClick = {
                                    selectedBankCode = preset.shortCode
                                    selectedColor = preset.defaultColorHex
                                    bankMenu = false
                                },
                            )
                        }
                    }
                }
                if (selectedBank.shortCode == "BANK") {
                    Spacer(Modifier.height(10.dp))
                    WalletoraTextField(
                        value = customBankName,
                        onValueChange = { customBankName = it; errorText = null },
                        label = "Custom bank or provider name",
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    )
                }
            }
        }

        WalletoraCard {
            WalletoraTextField(
                value = nickname,
                onValueChange = { nickname = it; errorText = null },
                label = "Account nickname",
                placeholder = if (accountType == AccountType.CREDIT_CARD) "e.g., HNB Platinum Visa" else "e.g., Salary Savings",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            AmountInputField(
                value = openingBalanceInput,
                onValueChange = { openingBalanceInput = it; errorText = null },
                currency = currency,
                label = if (accountType == AccountType.CREDIT_CARD) "Existing outstanding debt (optional)" else "Opening balance (optional)",
                errorMessage = if (openingBalanceInput.isNotBlank()) (openingParse as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            LocalDatePickerButton(
                label = "Opening Balance Date",
                selectedDate = openingDate,
                dateFormat = dateFormat,
                allowFutureDates = false,
                showQuickChips = true,
                supportingText = "Enter the balance your account had at the beginning of the selected date, before recording that day's transactions.",
                onDateSelected = { openingDateEpochDay = it.toEpochDay(); errorText = null },
            )

            if (accountType == AccountType.CREDIT_CARD) {
                Spacer(Modifier.height(12.dp))
                AmountInputField(
                    value = creditLimitInput,
                    onValueChange = { creditLimitInput = it; errorText = null },
                    currency = currency,
                    label = "Credit limit",
                    errorMessage = if (creditLimitInput.isNotBlank()) (limitParse as? Money.ParseResult.Error)?.message else null,
                    imeAction = ImeAction.Next,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    WalletoraTextField(
                        value = statementDay,
                        onValueChange = { statementDay = it.filter(Char::isDigit).take(2) },
                        label = "Statement day (1-31)",
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(1f),
                    )
                    WalletoraTextField(
                        value = dueDay,
                        onValueChange = { dueDay = it.filter(Char::isDigit).take(2) },
                        label = "Due day (1-31)",
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (accountType != AccountType.CASH_WALLET) {
                Spacer(Modifier.height(12.dp))
                WalletoraTextField(
                    value = maskedEnding,
                    onValueChange = { maskedEnding = it.filter(Char::isDigit).take(4) },
                    label = "Last 4 digits (optional)",
                    supportingText = "Never enter full card numbers, CVV, or PINs.",
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                )
            }
        }

        WalletoraCard {
            Text("Card Color", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(WalletoraPresets.accountColorPalette) { colorHex ->
                    val isSelected = selectedColor == colorHex
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(colorHex))
                            .then(
                                if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable { selectedColor = colorHex },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            WalletoraTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (optional)",
                singleLine = false,
                imeAction = ImeAction.Done,
            )
        }

        (errorText ?: externalError)?.let { err ->
            val semantic = WalletoraThemeTokens.semantic
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Dedicated full-screen Edit Account form with saveable state and discard confirmation.
 */
@Composable
fun EditAccountScreen(
    accountId: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    val item = state.accounts.find { it.account.id == accountId }
    val account = item?.account
    if (account == null) {
        Scaffold(topBar = { WalletoraTopBar(title = "Edit Account", onBack = onBack) }) { pad ->
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("Account not found")
            }
        }
        return
    }

    val hasLedgerHistory = remember(state.visibleTransactions, account.id) {
        state.visibleTransactions.any { tx -> tx.postings.any { it.accountId == account.id } }
    }
    val userSelectableTypes = remember {
        listOf(
            AccountType.SAVINGS,
            AccountType.CURRENT,
            AccountType.DIGITAL_WALLET,
            AccountType.OTHER_ASSET,
            AccountType.CASH_WALLET,
            AccountType.CREDIT_CARD,
        )
    }

    val initLimit = account.creditLimitMinor?.let { Money.formatInputValue(it) } ?: ""
    val initMinPay = account.manualMinimumPaymentMinor?.let { Money.formatInputValue(it) } ?: ""
    val openingTx = remember(state.postedTransactions, account.id) {
        state.postedTransactions.firstOrNull {
            it.header.transactionType == TransactionType.OPENING_BALANCE &&
                it.header.relatedEntityType == "ACCOUNT" &&
                it.header.relatedEntityId == account.id
        }
    }
    val nonOpeningTxCount = remember(state.postedTransactions, account.id) {
        state.postedTransactions.count { tx ->
            tx.header.transactionType != TransactionType.OPENING_BALANCE &&
                tx.postings.any { it.accountId == account.id }
        }
    }
    val initOpeningMinor = openingTx?.header?.displayAmountMinor ?: 0L
    val initOpeningInput = if (initOpeningMinor != 0L) Money.formatInputValue(initOpeningMinor) else ""
    val initOpeningEpochDay = remember(account.id, openingTx?.header?.occurredAtMillis) {
        RecurrenceDateCalculator.millisToLocalDate(
            openingTx?.header?.occurredAtMillis ?: account.openingBalanceDateMillis
        ).toEpochDay()
    }

    var nickname by rememberSaveable(account.id) { mutableStateOf(account.nickname) }
    var bankName by rememberSaveable(account.id) { mutableStateOf(account.bankName) }
    var selectedTypeName by rememberSaveable(account.id) { mutableStateOf(account.accountType.name) }
    val selectedType = runCatching { AccountType.valueOf(selectedTypeName) }.getOrDefault(account.accountType)
    var maskedEnding by rememberSaveable(account.id) { mutableStateOf(account.maskedAccountEnding ?: "") }
    var notes by rememberSaveable(account.id) { mutableStateOf(account.notes ?: "") }
    var creditLimitInput by rememberSaveable(account.id) { mutableStateOf(initLimit) }
    var minPaymentInput by rememberSaveable(account.id) { mutableStateOf(initMinPay) }
    var selectedColor by rememberSaveable(account.id) { mutableLongStateOf(account.colorHex) }
    var openingBalanceInput by rememberSaveable(account.id) { mutableStateOf(initOpeningInput) }
    var openingDateEpochDay by rememberSaveable(account.id) { mutableLongStateOf(initOpeningEpochDay) }
    var showOpeningConfirmDialog by rememberSaveable(account.id) { mutableStateOf(false) }
    var editingCardId by rememberSaveable(account.id) { mutableStateOf<String?>(null) }
    var formSaved by rememberSaveable(account.id) { mutableStateOf(false) }
    val closeOnce = rememberOneShotClose(onBack)

    val openingDate = remember(openingDateEpochDay) { LocalDate.ofEpochDay(openingDateEpochDay) }
    val openingChanged = openingBalanceInput != initOpeningInput || openingDateEpochDay != initOpeningEpochDay
    val openingParse = if (openingBalanceInput.isBlank()) {
        Money.ParseResult.Success(0L)
    } else {
        Money.parseToMinorUnits(openingBalanceInput, allowZero = true)
    }

    val hasUnsavedChanges = nickname != account.nickname ||
        bankName != account.bankName ||
        selectedType != account.accountType ||
        maskedEnding != (account.maskedAccountEnding ?: "") ||
        notes != (account.notes ?: "") ||
        creditLimitInput != initLimit ||
        minPaymentInput != initMinPay ||
        selectedColor != account.colorHex ||
        openingChanged

    fun performSave(confirmHistoricalOpeningChange: Boolean) {
        val limitMinor = if (selectedType == AccountType.CREDIT_CARD) {
            (Money.parseToMinorUnits(creditLimitInput) as? Money.ParseResult.Success)?.minorUnits ?: account.creditLimitMinor
        } else null
        val minPayMinor = if (minPaymentInput.isBlank()) null else {
            (Money.parseToMinorUnits(minPaymentInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits
        }
        val updatedAccount = account.copy(
            nickname = nickname.trim(),
            bankName = bankName.trim(),
            accountType = selectedType,
            accountGroup = selectedType.group,
            maskedAccountEnding = maskedEnding.ifBlank { null },
            notes = notes.ifBlank { null },
            creditLimitMinor = limitMinor,
            manualMinimumPaymentMinor = minPayMinor,
            colorHex = selectedColor,
        )
        if (openingChanged && openingParse is Money.ParseResult.Success) {
            viewModel.updateAccountOpeningBalance(
                request = UpdateOpeningBalanceRequest(
                    accountId = account.id,
                    newOpeningBalanceMinor = openingParse.minorUnits,
                    newOpeningBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(openingDate),
                    confirmHistoricalImpact = confirmHistoricalOpeningChange,
                ),
                onSuccess = {
                    viewModel.updateAccountMetadata(
                        account = updatedAccount.copy(
                            openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(openingDate)
                        ),
                        onSuccess = {
                            formSaved = true
                            closeOnce()
                        },
                    )
                },
            )
        } else {
            viewModel.updateAccountMetadata(
                account = updatedAccount,
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
            )
        }
    }

    WalletoraFormScreenScaffold(
        title = "Edit Account",
        subtitle = selectedType.displayName,
        primaryActionLabel = "Save Changes",
        primaryActionEnabled = nickname.isNotBlank() && bankName.isNotBlank() && openingParse is Money.ParseResult.Success,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        onPrimaryAction = {
            if (openingChanged && nonOpeningTxCount > 0) {
                showOpeningConfirmDialog = true
            } else {
                performSave(confirmHistoricalOpeningChange = false)
            }
        },
    ) {
        WalletoraCard {
            WalletoraTextField(
                value = nickname,
                onValueChange = { nickname = it },
                label = "Account nickname",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            WalletoraTextField(
                value = bankName,
                onValueChange = { bankName = it },
                label = "Bank / Institution",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            Text("Account Type", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(userSelectableTypes) { type ->
                    val compatible = viewModel.container.ledgerEngine.isAccountTypeChangeCompatible(
                        currentType = account.accountType,
                        newType = type,
                        hasLedgerHistory = hasLedgerHistory,
                        isDefaultCashWallet = account.isDefaultCashWallet,
                    )
                    FilterChip(
                        selected = selectedType == type,
                        enabled = compatible,
                        onClick = { if (compatible) selectedTypeName = type.name },
                        label = { Text(type.displayName) },
                    )
                }
            }
            if (hasLedgerHistory || account.isDefaultCashWallet) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (account.isDefaultCashWallet) {
                        "Default Cash Wallet type is locked to keep physical cash tracking consistent."
                    } else {
                        "Only financially compatible types are enabled so existing ledger history remains valid."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selectedType != AccountType.CASH_WALLET) {
                Spacer(Modifier.height(12.dp))
                WalletoraTextField(
                    value = maskedEnding,
                    onValueChange = { maskedEnding = it.filter(Char::isDigit).take(4) },
                    label = "Last 4 digits (optional)",
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                )
            }
            if (selectedType == AccountType.CREDIT_CARD) {
                Spacer(Modifier.height(12.dp))
                AmountInputField(
                    value = creditLimitInput,
                    onValueChange = { creditLimitInput = it },
                    currency = account.currency,
                    label = "Credit limit",
                )
                Spacer(Modifier.height(12.dp))
                AmountInputField(
                    value = minPaymentInput,
                    onValueChange = { minPaymentInput = it },
                    currency = account.currency,
                    label = "Manual minimum payment (optional)",
                )
            }
        }
        if (item.linkedCards.isNotEmpty()) {
            WalletoraCard {
                Text("Linked Cards (${item.linkedCards.size})", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                item.linkedCards.forEach { card ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingCardId = card.id }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(card.cardNickname, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                listOfNotNull(
                                    card.cardType.displayName,
                                    card.cardNetwork,
                                    card.lastFourDigits?.let { "•••• $it" },
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("Edit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        WalletoraCard {
            Text("Opening Balance & Effective Date", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Enter the balance your account had at the beginning of the selected date, before transactions recorded for that day.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            AmountInputField(
                value = openingBalanceInput,
                onValueChange = { openingBalanceInput = it },
                currency = account.currency,
                label = if (account.accountType == AccountType.CREDIT_CARD) "Opening debt" else "Opening balance",
                errorMessage = if (openingBalanceInput.isNotBlank()) (openingParse as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            LocalDatePickerButton(
                label = "Opening Balance Date",
                selectedDate = openingDate,
                dateFormat = state.prefs.dateFormat,
                allowFutureDates = false,
                showQuickChips = true,
                onDateSelected = { openingDateEpochDay = it.toEpochDay() },
            )
            if (nonOpeningTxCount > 0 && openingChanged) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Warning: $nonOpeningTxCount historical transaction(s) exist on this account. Changing the opening balance or date will require confirmation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WalletoraThemeTokens.semantic.warning,
                )
            }
        }
        WalletoraCard {
            Text("Card Color", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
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
            Spacer(Modifier.height(14.dp))
            WalletoraTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (optional)",
                singleLine = false,
                imeAction = ImeAction.Done,
            )
        }
    }

    if (showOpeningConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showOpeningConfirmDialog = false },
            title = { Text("Update historical opening balance?") },
            text = {
                Text(
                    "This account already has $nonOpeningTxCount recorded transaction(s). Changing the opening balance or date will recalculate your ledger balance and historical reports from $openingDate without counting the opening balance as earned income."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOpeningConfirmDialog = false
                        performSave(confirmHistoricalOpeningChange = true)
                    },
                ) { Text("Confirm Update") }
            },
            dismissButton = {
                TextButton(onClick = { showOpeningConfirmDialog = false }) { Text("Cancel") }
            },
        )
    }

    val editingCard = editingCardId?.let { cid -> item.linkedCards.find { it.id == cid } }
    if (editingCard != null) {
        EditCardFullScreenDialog(
            card = editingCard,
            isSaving = state.isSaving,
            onDismiss = { editingCardId = null },
            onSave = { updated ->
                viewModel.saveCard(updated, onSuccess = { editingCardId = null })
            },
        )
    }
}

@Composable
private fun AccountListCard(
    item: AccountWithBalance,
    currency: String,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onClearData: (() -> Unit)? = null,
    onDeleteAccount: (() -> Unit)? = null,
) {
    val acc = item.account
    val accentColor = Color(acc.colorHex)
    val semantic = WalletoraThemeTokens.semantic
    var showMenu by remember { mutableStateOf(false) }

    WalletoraCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = accountTypeIcon(acc.accountType),
                    contentDescription = acc.accountType.displayName,
                    tint = accentColor,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = acc.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val ending = acc.maskedAccountEnding?.let { " •••• $it" } ?: ""
                Text(
                    text = "${acc.bankName}$ending",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.linkedCards.isNotEmpty()) {
                    Text(
                        text = "${item.linkedCards.size} linked card${if (item.linkedCards.size == 1) "" else "s"} (shared balance)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                BalanceText(
                    minorUnits = item.displayBalanceMinor,
                    currency = currency,
                    hideAmount = hideBalances,
                    style = WalletoraThemeTokens.numeric.balanceMedium,
                )
                Text(
                    text = acc.accountType.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onClearData != null || onDeleteAccount != null) {
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Manage ${acc.nickname}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open Account Details") },
                            leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onClick()
                            },
                        )
                        if (onClearData != null) {
                            DropdownMenuItem(
                                text = { Text("Clear Account Data & History", color = semantic.expense) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = semantic.expense)
                                },
                                onClick = {
                                    showMenu = false
                                    onClearData()
                                },
                            )
                        }
                        if (onDeleteAccount != null) {
                            DropdownMenuItem(
                                text = { Text("Delete Account", color = semantic.expense) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = semantic.expense)
                                },
                                onClick = {
                                    showMenu = false
                                    onDeleteAccount()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditCardLiabilityCard(
    item: AccountWithBalance,
    currency: String,
    hideBalances: Boolean,
    onOpenDetail: () -> Unit,
    onRecordRepayment: () -> Unit,
    onClearData: (() -> Unit)? = null,
    onDeleteAccount: (() -> Unit)? = null,
) {
    val acc = item.account
    val semantic = WalletoraThemeTokens.semantic
    val limit = acc.creditLimitMinor ?: 0L
    val debt = item.displayBalanceMinor
    val available = item.availableCreditMinor ?: 0L
    val util = if (limit > 0L) (debt.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
    var showMenu by remember { mutableStateOf(false) }

    WalletoraCard(onClick = onOpenDetail) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(acc.nickname, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${acc.bankName}${acc.maskedAccountEnding?.let { " •••• $it" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill("Liability", semantic.expenseContainer, semantic.expense)
            if (onClearData != null || onDeleteAccount != null) {
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Manage ${acc.nickname}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open Card Details") },
                            leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onOpenDetail()
                            },
                        )
                        if (onClearData != null) {
                            DropdownMenuItem(
                                text = { Text("Clear Account Data & History", color = semantic.expense) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = semantic.expense)
                                },
                                onClick = {
                                    showMenu = false
                                    onClearData()
                                },
                            )
                        }
                        if (onDeleteAccount != null) {
                            DropdownMenuItem(
                                text = { Text("Delete Credit Card", color = semantic.expense) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = semantic.expense)
                                },
                                onClick = {
                                    showMenu = false
                                    onDeleteAccount()
                                },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Current Debt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BalanceText(
                    minorUnits = debt,
                    currency = currency,
                    hideAmount = hideBalances,
                    style = WalletoraThemeTokens.numeric.balanceMedium,
                    color = if (debt > 0L) semantic.expense else MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Available Credit (Not Cash)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BalanceText(
                    minorUnits = available,
                    currency = currency,
                    hideAmount = hideBalances,
                    style = WalletoraThemeTokens.numeric.balanceSmall,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { util },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = if (util > 0.8f) semantic.expense else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val datesInfo = buildList {
                acc.statementDayOfMonth?.let { add("Stmt: Day $it") }
                acc.paymentDueDayOfMonth?.let { add("Due: Day $it") }
            }.joinToString(" • ").ifBlank { "Limit: ${Money.format(limit, currency, hideAmount = hideBalances)}" }
            Text(datesInfo, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(
                onClick = onRecordRepayment,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Record Payment", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun AccountDetailScreen(
    accountId: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onOpenEditAccount: (String) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenAddExpense: () -> Unit = {},
    onOpenAddIncome: () -> Unit = {},
) {
    val item = state.accounts.find { it.account.id == accountId }
    if (item == null) {
        Scaffold(topBar = { WalletoraTopBar(title = "Account", onBack = onBack) }) { pad ->
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("Account not found")
            }
        }
        return
    }

    val acc = item.account
    val accountTxs = remember(state.visibleTransactions, accountId) {
        state.visibleTransactions.filter { tx -> tx.postings.any { it.accountId == accountId } }
    }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAdjustBalanceDialog by rememberSaveable { mutableStateOf(false) }
    var showEditOpeningDialog by rememberSaveable { mutableStateOf(false) }
    var showClearAccountDataDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }
    var showAddCardDialog by rememberSaveable { mutableStateOf(false) }
    var editingCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchiveConfirm by rememberSaveable { mutableStateOf(false) }
    var showRepayCcDialog by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val isCredit = acc.accountType == AccountType.CREDIT_CARD
    val historySectionIndex = if (acc.accountType != AccountType.CASH_WALLET) {
        3 + maxOf(1, item.linkedCards.size)
    } else {
        2
    }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = acc.nickname,
                subtitle = "${acc.bankName} • ${acc.accountType.displayName}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onOpenEditAccount(acc.id) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit account")
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Account management menu")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit Account") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenEditAccount(acc.id)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Opening Balance") },
                                leadingIcon = { Icon(Icons.Rounded.HistoryEdu, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showEditOpeningDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Adjust Current Balance") },
                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showAdjustBalanceDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Transaction History") },
                                leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    scope.launch { listState.animateScrollToItem(historySectionIndex) }
                                },
                            )
                            HorizontalDivider(color = semantic.cardBorder)
                            DropdownMenuItem(
                                text = { Text("Clear Account Data", color = semantic.expense) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.CleaningServices,
                                        contentDescription = null,
                                        tint = semantic.expense,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showClearAccountDataDialog = true
                                },
                            )
                            if (!acc.isDefaultCashWallet) {
                                if (acc.isArchived) {
                                    DropdownMenuItem(
                                        text = { Text("Restore Account") },
                                        leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.restoreAccount(acc.id)
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Archive Account") },
                                        leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showArchiveConfirm = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete Account", color = semantic.expense) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteForever,
                                            contentDescription = null,
                                            tint = semantic.expense,
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteAccountDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            state = listState,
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
                    containerColor = Color(acc.colorHex),
                    borderColor = Color.Transparent,
                ) {
                    Text(
                        text = if (isCredit) "Current Recorded Debt" else "Current Recorded Balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(4.dp))
                    BalanceText(
                        minorUnits = item.displayBalanceMinor,
                        currency = currency,
                        hideAmount = hide,
                        style = WalletoraThemeTokens.numeric.balanceHero,
                        color = Color.White,
                    )
                    if (isCredit && acc.creditLimitMinor != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Available credit: ${Money.format(item.availableCreditMinor ?: 0L, currency, hideAmount = hide)} of ${Money.format(acc.creditLimitMinor, currency, hideAmount = hide)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        acc.manualMinimumPaymentMinor?.let { minPay ->
                            Text(
                                text = "Manual minimum payment: ${Money.format(minPay, currency, hideAmount = hide)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }
                    acc.maskedAccountEnding?.let {
                        Spacer(Modifier.height(6.dp))
                        Text("Account ending •••• $it", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { showAdjustBalanceDialog = true },
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Adjust Balance")
                        }
                        OutlinedButton(
                            onClick = { showEditOpeningDialog = true },
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.HistoryEdu, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Opening Bal.")
                        }
                    }
                    if (isCredit) {
                        Button(
                            onClick = { showRepayCcDialog = true },
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Pay Card")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showClearAccountDataDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (acc.isDefaultCashWallet) "Clear Data & History" else "Clear Data", maxLines = 1)
                        }
                        if (!acc.isDefaultCashWallet) {
                            OutlinedButton(
                                onClick = { showDeleteAccountDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (acc.accountType != AccountType.CASH_WALLET) {
                item {
                    SectionHeader(
                        title = "Linked Cards (${item.linkedCards.size})",
                        actionLabel = "+ Link Card",
                        onActionClick = { showAddCardDialog = true },
                    )
                }
                if (item.linkedCards.isEmpty()) {
                    item {
                        WalletoraCard {
                            Text(
                                "Link one or more debit/credit cards to this account for payment tracking. Card balances are never duplicated.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(item.linkedCards, key = { it.id }) { card ->
                        WalletoraCard(onClick = { editingCardId = card.id }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = Color(card.colorHex))
                                    Column {
                                        Text(card.cardNickname, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            listOfNotNull(
                                                card.cardType.displayName,
                                                card.cardNetwork,
                                                card.lastFourDigits?.let { "•••• $it" },
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { editingCardId = card.id }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit card")
                                    }
                                    IconButton(onClick = { viewModel.archiveCard(card.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove card")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Account History (${accountTxs.size})",
                    actionLabel = if (accountTxs.isNotEmpty() || item.displayBalanceMinor != 0L) "Clear History" else null,
                    onActionClick = if (accountTxs.isNotEmpty() || item.displayBalanceMinor != 0L) ({ showClearAccountDataDialog = true }) else null,
                )
            }
            if (accountTxs.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.History,
                        title = "No transactions on this account",
                        description = "Expenses, income, transfers, and reconciliations for ${acc.nickname} will appear here.",
                    )
                }
            } else {
                items(accountTxs, key = { it.header.id }) { tx ->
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

    if (showAdjustBalanceDialog) {
        AdjustCurrentBalanceDialog(
            item = item,
            state = state,
            viewModel = viewModel,
            onDismiss = { showAdjustBalanceDialog = false },
            onRecordMissingExpense = onOpenAddExpense,
            onRecordMissingIncome = onOpenAddIncome,
        )
    }

    if (showEditOpeningDialog) {
        EditOpeningBalanceDialog(
            item = item,
            state = state,
            viewModel = viewModel,
            onDismiss = { showEditOpeningDialog = false },
        )
    }

    if (showClearAccountDataDialog) {
        ClearAccountDataConfirmationDialog(
            accountId = acc.id,
            state = state,
            viewModel = viewModel,
            onDismiss = { showClearAccountDataDialog = false },
            onCleared = { showClearAccountDataDialog = false },
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmationDialog(
            accountId = acc.id,
            state = state,
            viewModel = viewModel,
            onDismiss = { showDeleteAccountDialog = false },
            onArchiveInstead = { showArchiveConfirm = true },
            onDeleted = {
                showDeleteAccountDialog = false
                onBack()
            },
        )
    }

    val editingCard = editingCardId?.let { cid -> item.linkedCards.find { it.id == cid } }
    if (editingCard != null) {
        EditCardFullScreenDialog(
            card = editingCard,
            isSaving = state.isSaving,
            onDismiss = { editingCardId = null },
            onSave = { updated ->
                viewModel.saveCard(updated, onSuccess = { editingCardId = null })
            },
        )
    }

    if (showAddCardDialog) {
        var detailCardSaved by rememberSaveable("detail_add_card_saved_${item.account.id}") { mutableStateOf(false) }
        AddCardFullScreenDialog(
            accounts = listOf(item),
            isSaving = state.isSaving,
            formSaved = detailCardSaved,
            onDismiss = { showAddCardDialog = false },
            onSave = { card ->
                viewModel.saveCard(
                    card = card,
                    onSuccess = {
                        detailCardSaved = true
                        showAddCardDialog = false
                    },
                )
            },
        )
    }

    if (showRepayCcDialog) {
        var detailRepaySaved by rememberSaveable("detail_repay_cc_saved_${item.account.id}") { mutableStateOf(false) }
        CreditCardRepaymentFullScreenDialog(
            creditCard = item,
            payingAccounts = state.activeLiquidAccounts,
            currency = currency,
            dateFormat = state.prefs.dateFormat,
            hideBalances = hide,
            isSaving = state.isSaving,
            formSaved = detailRepaySaved,
            onDismiss = { showRepayCcDialog = false },
            onSubmit = { req ->
                viewModel.recordCreditCardRepayment(
                    request = req,
                    onSuccess = {
                        detailRepaySaved = true
                        showRepayCcDialog = false
                    },
                )
            },
        )
    }

    if (showArchiveConfirm) {
        val hasBalance = item.displayBalanceMinor != 0L
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            title = { Text("Archive ${acc.nickname}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Archive Account hides this account from active usage while preserving historical financial records. You can restore it anytime."
                    )
                    if (hasBalance) {
                        Text(
                            "This account has a non-zero recorded balance (${Money.format(item.displayBalanceMinor, currency)}). Transfer or reconcile it to zero first before removing its balance from active totals.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                if (hasBalance) {
                    Button(
                        onClick = {
                            showArchiveConfirm = false
                            showAdjustBalanceDialog = true
                        }
                    ) {
                        Text("Adjust Balance First")
                    }
                } else {
                    Button(
                        onClick = {
                            viewModel.archiveAccount(
                                accountId = acc.id,
                                forceNonZero = false,
                                onSuccess = { showArchiveConfirm = false },
                            )
                        }
                    ) {
                        Text("Archive Account")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun AddCardFullScreenDialog(
    accounts: List<AccountWithBalance>,
    isSaving: Boolean,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (CardEntity) -> Unit,
) {
    val eligibleAccounts = accounts.filter { it.account.accountType != AccountType.CASH_WALLET }
    var cardNickname by rememberSaveable { mutableStateOf("") }
    var selectedAccountId by rememberSaveable { mutableStateOf(eligibleAccounts.firstOrNull()?.account?.id) }
    var cardTypeName by rememberSaveable { mutableStateOf(CardType.DEBIT.name) }
    val cardType = runCatching { CardType.valueOf(cardTypeName) }.getOrDefault(CardType.DEBIT)
    var selectedNetwork by rememberSaveable { mutableStateOf("Visa") }
    var lastFour by rememberSaveable { mutableStateOf("") }
    var selectedColor by rememberSaveable { mutableLongStateOf(0xFF3730A3L) }

    val hasUnsaved = cardNickname.isNotBlank() || lastFour.isNotBlank()

    WalletoraFullScreenFormDialog(
        title = "Link Debit or Credit Card",
        subtitle = "Never stores full card numbers, CVV, or PINs",
        primaryActionLabel = "Save Card",
        primaryActionEnabled = eligibleAccounts.isNotEmpty() && cardNickname.isNotBlank() && selectedAccountId != null,
        isSaving = isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val now = System.currentTimeMillis()
            onSave(
                CardEntity(
                    id = UUID.randomUUID().toString(),
                    cardNickname = cardNickname.trim(),
                    linkedAccountId = selectedAccountId!!,
                    cardType = cardType,
                    cardNetwork = selectedNetwork,
                    lastFourDigits = lastFour.ifBlank { null },
                    colorHex = selectedColor,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            )
        },
    ) {
        if (eligibleAccounts.isEmpty()) {
            WalletoraCard {
                Text("Add a bank or credit card account first before linking cards.")
            }
        } else {
            WalletoraCard(containerColor = WalletoraThemeTokens.semantic.incomeContainer) {
                Text(
                    "Security note: Walletora never stores full card numbers, CVV, or PINs. Multiple debit cards linked to one bank share its balance cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WalletoraThemeTokens.semantic.income,
                )
            }
            WalletoraCard {
                WalletoraTextField(
                    value = cardNickname,
                    onValueChange = { cardNickname = it },
                    label = "Card nickname",
                    placeholder = "e.g., Sampath Visa Debit",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                )
                Spacer(Modifier.height(12.dp))
                AccountPickerDropdown(
                    label = "Linked Account",
                    accounts = eligibleAccounts,
                    selectedAccountId = selectedAccountId,
                    onSelect = {
                        selectedAccountId = it.account.id
                        cardTypeName = if (it.account.accountType == AccountType.CREDIT_CARD) CardType.CREDIT.name else CardType.DEBIT.name
                    },
                    currency = Money.DEFAULT_CURRENCY,
                    hideBalances = false,
                )
                Spacer(Modifier.height(12.dp))
                Text("Card Type", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardType.entries.forEach { t ->
                        FilterChip(selected = cardType == t, onClick = { cardTypeName = t.name }, label = { Text(t.displayName) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Card Network", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WalletoraPresets.cardNetworks) { net ->
                        FilterChip(selected = selectedNetwork == net, onClick = { selectedNetwork = net }, label = { Text(net) })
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
}

@Composable
private fun CreditCardRepaymentFullScreenDialog(
    creditCard: AccountWithBalance,
    payingAccounts: List<AccountWithBalance>,
    currency: String,
    dateFormat: DateFormatOption,
    hideBalances: Boolean,
    isSaving: Boolean,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (RecordCreditCardRepaymentRequest) -> Unit,
) {
    val initAmount = if (creditCard.displayBalanceMinor > 0L) Money.formatInputValue(creditCard.displayBalanceMinor) else ""
    var amountInput by rememberSaveable(creditCard.account.id) { mutableStateOf(initAmount) }
    var feeInput by rememberSaveable(creditCard.account.id) { mutableStateOf("") }
    var payingAccId by rememberSaveable(creditCard.account.id) { mutableStateOf(payingAccounts.firstOrNull()?.account?.id) }
    var occurredAtMillis by rememberSaveable(creditCard.account.id) {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var notes by rememberSaveable(creditCard.account.id) { mutableStateOf("") }
    val parsedAmt = Money.parseToMinorUnits(amountInput)
    val idempotencyKey = rememberSaveable(creditCard.account.id) { UUID.randomUUID().toString() }
    val hasUnsaved = amountInput != initAmount || feeInput.isNotBlank() || notes.isNotBlank()

    WalletoraFullScreenFormDialog(
        title = "Pay ${creditCard.account.nickname}",
        subtitle = "Reduces liability without duplicate expense",
        primaryActionLabel = "Confirm Repayment",
        primaryActionEnabled = parsedAmt is Money.ParseResult.Success && payingAccId != null,
        isSaving = isSaving,
        hasUnsavedChanges = hasUnsaved,
        formSaved = formSaved,
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            val amt = (parsedAmt as Money.ParseResult.Success).minorUnits
            val fee = if (feeInput.isBlank()) 0L else {
                (Money.parseToMinorUnits(feeInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits ?: 0L
            }
            onSubmit(
                RecordCreditCardRepaymentRequest(
                    creditCardAccountId = creditCard.account.id,
                    payingAccountId = payingAccId!!,
                    amountMinor = amt,
                    feeMinor = fee,
                    occurredAtMillis = occurredAtMillis,
                    notes = notes.ifBlank { null },
                    idempotencyKey = idempotencyKey,
                )
            )
        },
    ) {
        WalletoraCard(containerColor = WalletoraThemeTokens.semantic.expenseContainer) {
            Text(
                "Current recorded debt: ${Money.format(creditCard.displayBalanceMinor, currency, hideAmount = hideBalances)}",
                style = WalletoraThemeTokens.numeric.balanceMedium,
                color = WalletoraThemeTokens.semantic.expense,
            )
        }
        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it },
                currency = currency,
                label = "Repayment amount",
                errorMessage = if (amountInput.isNotBlank()) (parsedAmt as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            AmountInputField(
                value = feeInput,
                onValueChange = { feeInput = it },
                currency = currency,
                label = "Transfer fee (optional)",
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            AccountPickerDropdown(
                label = "Pay from account",
                accounts = payingAccounts,
                selectedAccountId = payingAccId,
                onSelect = { payingAccId = it.account.id },
                currency = currency,
                hideBalances = hideBalances,
            )
            Spacer(Modifier.height(12.dp))
            DateAndTimePickerRow(
                label = "Payment Date",
                dateMillis = occurredAtMillis,
                dateFormat = dateFormat,
                onDateTimeChanged = { occurredAtMillis = it },
            )
            Spacer(Modifier.height(12.dp))
            WalletoraTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Note / Reference (optional)",
                imeAction = ImeAction.Done,
            )
        }
    }
}
