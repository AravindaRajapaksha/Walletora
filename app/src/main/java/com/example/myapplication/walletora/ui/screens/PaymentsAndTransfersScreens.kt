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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.data.repository.AccountWithBalance
import com.example.myapplication.walletora.domain.ledger.RecordExpenseRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.util.UUID

/**
 * Redesigned "Payments & Transfers" hub replacing the technical transfer menu.
 *
 * Primary actions:
 * 1. Bank Transfer
 * 2. Card Payment
 * 3. ATM Withdrawal
 * 4. KOKO Payment
 *
 * Secondary section ("Other Money Movements"):
 * - Between My Accounts
 * - Cash Deposit
 * - Between Cash Wallets (shown ONLY when multiple eligible active cash wallets exist)
 *
 * Recording workflows only — Walletora never executes live bank or card payments.
 */
@Composable
fun PaymentsAndTransfersScreen(
    state: WalletoraUiState,
    onBack: () -> Unit,
    onBankTransfer: () -> Unit,
    onCardPayment: () -> Unit,
    onAtmWithdrawal: () -> Unit,
    onKokoPayment: () -> Unit,
    onBetweenMyAccounts: () -> Unit,
    onCashDeposit: () -> Unit,
    onBetweenCashWallets: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val hasMultipleCashWallets = state.activeCashWallets.size > 1
    val activeKokoCount = remember(state.installmentPlans) {
        state.installmentPlans.count { it.plan.status == InstallmentPlanStatus.ACTIVE && it.remainingMinor > 0L }
    }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Payments & Transfers",
                subtitle = "Record completed payments and money movements",
                onBack = onBack,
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
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Offline personal ledger only — these options record completed real-world payments and never move money from your bank.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Primary Payments",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PaymentOptionCard(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Bank Transfer",
                        description = "Record money sent to another person or business.",
                        tint = MaterialTheme.colorScheme.primary,
                        badgeBg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onBankTransfer,
                    )
                    PaymentOptionCard(
                        icon = Icons.Rounded.CreditCard,
                        title = "Card Payment",
                        description = "Record a debit or credit card purchase.",
                        tint = semantic.expense,
                        badgeBg = semantic.expenseContainer,
                        onClick = onCardPayment,
                    )
                    PaymentOptionCard(
                        icon = Icons.Rounded.LocalAtm,
                        title = "ATM Withdrawal",
                        description = "Move money from your bank account to your Cash Wallet.",
                        tint = semantic.transfer,
                        badgeBg = semantic.transferContainer,
                        onClick = onAtmWithdrawal,
                    )
                    PaymentOptionCard(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "KOKO Payment",
                        description = if (activeKokoCount > 0) {
                            "Record a payment toward an existing installment plan ($activeKokoCount active)."
                        } else {
                            "Record a payment toward an existing installment plan."
                        },
                        tint = semantic.warning,
                        badgeBg = semantic.warningContainer,
                        onClick = onKokoPayment,
                    )
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Other Money Movements",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                WalletoraCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SecondaryMovementRow(
                        icon = Icons.AutoMirrored.Rounded.CompareArrows,
                        title = "Between My Accounts",
                        description = "Move money between accounts you own.",
                        onClick = onBetweenMyAccounts,
                    )
                    HorizontalDivider(
                        color = semantic.divider,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    SecondaryMovementRow(
                        icon = Icons.Rounded.Savings,
                        title = "Cash Deposit",
                        description = "Move physical cash into your bank account.",
                        onClick = onCashDeposit,
                    )
                    if (hasMultipleCashWallets) {
                        HorizontalDivider(
                            color = semantic.divider,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SecondaryMovementRow(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "Between Cash Wallets",
                            description = "Move money between your own physical cash wallets.",
                            onClick = onBetweenCashWallets,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    tint: Color,
    badgeBg: Color,
    onClick: () -> Unit,
) {
    WalletoraCard(
        onClick = onClick,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SecondaryMovementRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Unified selectable card item combining saved debit/credit [CardEntity] records AND
 * standalone active [AccountType.CREDIT_CARD] accounts so users can immediately record
 * card purchases using every card they added.
 */
private data class SelectablePaymentCard(
    val key: String,
    val cardId: String?,
    val accountItem: AccountWithBalance,
    val nickname: String,
    val bankName: String,
    val cardType: CardType,
    val lastFour: String?,
    val colorHex: Long,
)

/**
 * Dedicated Card Payment recording workflow accessible from Payments & Transfers.
 *
 * - Debit card purchases deduct from the linked bank account (zero duplicate card balances).
 * - Credit card purchases recognize the expense and increase credit card liability (zero
 *   unrelated bank cash deduction).
 * - Reuses the centralized `recordExpense` ledger engine so card payments automatically appear
 *   in expense reports, transaction history, account statements, category reports, payment
 *   method reports, and budgets without double-counting.
 */
@Composable
fun CardPaymentScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onOpenAddAccount: (AccountType) -> Unit,
    onFixOpeningBalanceDate: ((String) -> Unit)? = null,
) {
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val semantic = WalletoraThemeTokens.semantic

    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }

    val selectableCards = remember(state.activeAccounts) {
        buildList {
            val coveredCreditAccountIds = mutableSetOf<String>()
            state.activeAccounts.forEach { accItem ->
                accItem.linkedCards.filter { !it.isArchived }.forEach { card ->
                    if (card.cardType == CardType.CREDIT) {
                        coveredCreditAccountIds.add(accItem.account.id)
                    }
                    add(
                        SelectablePaymentCard(
                            key = "card_${card.id}",
                            cardId = card.id,
                            accountItem = accItem,
                            nickname = card.cardNickname,
                            bankName = accItem.account.bankName,
                            cardType = card.cardType,
                            lastFour = card.lastFourDigits ?: accItem.account.maskedAccountEnding,
                            colorHex = card.colorHex,
                        )
                    )
                }
            }
            // Also include active Credit Card liability accounts without an explicit CardEntity row
            state.activeCreditCards.forEach { cc ->
                if (cc.account.id !in coveredCreditAccountIds) {
                    add(
                        SelectablePaymentCard(
                            key = "cc_acc_${cc.account.id}",
                            cardId = null,
                            accountItem = cc,
                            nickname = cc.account.nickname,
                            bankName = cc.account.bankName,
                            cardType = CardType.CREDIT,
                            lastFour = cc.account.maskedAccountEnding,
                            colorHex = cc.account.colorHex,
                        )
                    )
                }
            }
            // If user has bank accounts but hasn't registered a debit CardEntity yet, expose them cleanly as debit card sources
            if (none { it.cardType == CardType.DEBIT }) {
                state.activeBankAccounts.forEach { bank ->
                    add(
                        SelectablePaymentCard(
                            key = "bank_debit_${bank.account.id}",
                            cardId = null,
                            accountItem = bank,
                            nickname = "${bank.account.nickname} Debit",
                            bankName = bank.account.bankName,
                            cardType = CardType.DEBIT,
                            lastFour = bank.account.maskedAccountEnding,
                            colorHex = bank.account.colorHex,
                        )
                    )
                }
            }
        }
    }

    var selectedCardKey by rememberSaveable { mutableStateOf(selectableCards.firstOrNull()?.key) }
    LaunchedEffect(selectableCards) {
        if (selectableCards.none { it.key == selectedCardKey }) {
            selectedCardKey = selectableCards.firstOrNull()?.key
        }
    }
    val selectedCard = selectableCards.find { it.key == selectedCardKey }

    var merchant by rememberSaveable { mutableStateOf("") }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.id) }
    LaunchedEffect(expenseCategories) {
        if (selectedCategoryId == null && expenseCategories.isNotEmpty()) {
            selectedCategoryId = expenseCategories.first().id
        }
    }
    var occurredAtMillis by rememberSaveable {
        mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
    }
    var reference by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var allowNegative by rememberSaveable { mutableStateOf(false) }
    var allowPredatingOpening by rememberSaveable { mutableStateOf(false) }
    var attachedUriStrings by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var showAddCardDialog by rememberSaveable { mutableStateOf(false) }
    var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
    var formSaved by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }
    val closeOnce = rememberOneShotClose(onBack)

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachedUriStrings = attachedUriStrings + uri.toString()
    }

    val parsedAmount = Money.parseToMinorUnits(amountInput)
    val canSubmit = selectedCard != null &&
        parsedAmount is Money.ParseResult.Success &&
        selectedCategoryId != null

    val hasUnsavedChanges = amountInput.isNotBlank() ||
        merchant.isNotBlank() ||
        reference.isNotBlank() ||
        notes.isNotBlank() ||
        attachedUriStrings.isNotEmpty()

    WalletoraFormScreenScaffold(
        title = "Card Payment",
        subtitle = "Record a debit or credit card purchase",
        primaryActionLabel = "Save Card Payment",
        primaryActionEnabled = canSubmit,
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onCloseConfirmed = closeOnce,
        topBarActions = {
            if (state.activeAccounts.any { it.account.accountType != AccountType.CASH_WALLET }) {
                TextButton(onClick = { showAddCardDialog = true }) {
                    Text("+ Add Card")
                }
            }
        },
        onPrimaryAction = {
            val card = selectedCard ?: return@WalletoraFormScreenScaffold
            val amt = (parsedAmount as? Money.ParseResult.Success)?.minorUnits ?: return@WalletoraFormScreenScaffold
            inlineError = null
            val method = if (card.cardType == CardType.CREDIT) PaymentMethod.CREDIT_CARD else PaymentMethod.DEBIT_CARD
            viewModel.recordExpense(
                request = RecordExpenseRequest(
                    amountMinor = amt,
                    categoryId = selectedCategoryId,
                    paymentMethod = method,
                    sourceAccountId = card.accountItem.account.id,
                    linkedCardId = card.cardId,
                    merchantOrRecipient = merchant.trim().ifBlank { null },
                    occurredAtMillis = occurredAtMillis,
                    referenceNumber = reference.trim().ifBlank { null },
                    notes = notes.trim().ifBlank { null },
                    allowNegativeBalance = allowNegative,
                    allowPredatingOpening = allowPredatingOpening,
                    idempotencyKey = idempotencyKey,
                ),
                attachmentUris = attachedUriStrings.map(Uri::parse),
                successMessage = "Card payment recorded",
                onSuccess = {
                    formSaved = true
                    closeOnce()
                },
                onError = { msg -> inlineError = msg },
            )
        },
    ) {
        if (selectableCards.isEmpty()) {
            WalletoraEmptyState(
                icon = Icons.Rounded.CreditCard,
                title = "No bank accounts or cards yet",
                description = "Add a bank account or credit card first to record debit or credit card purchases.",
                actionLabel = "Add Bank / Credit Card",
                onAction = { onOpenAddAccount(AccountType.SAVINGS) },
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select Payment Card", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(selectableCards, key = { it.key }) { card ->
                        val isSelected = card.key == selectedCardKey
                        val isCredit = card.cardType == CardType.CREDIT
                        val cardBg = Color(card.colorHex)
                        Surface(
                            onClick = { selectedCardKey = card.key; inlineError = null },
                            shape = RoundedCornerShape(WalletoraRadius.card),
                            color = cardBg,
                            border = if (isSelected) {
                                BorderStroke(3.dp, MaterialTheme.colorScheme.onBackground)
                            } else {
                                BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            },
                            modifier = Modifier.width(230.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = card.bankName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.2f),
                                    ) {
                                        Text(
                                            text = if (isCredit) "Credit" else "Debit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = card.nickname,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = card.lastFour?.let { "•••• $it" } ?: card.accountItem.account.nickname,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f),
                                )
                                val subMetric = if (isCredit) {
                                    val avail = card.accountItem.availableCreditMinor
                                    if (avail != null) {
                                        "Avail. credit: ${Money.format(avail, currency, hideAmount = hide)}"
                                    } else {
                                        "Debt: ${Money.format(card.accountItem.displayBalanceMinor, currency, hideAmount = hide)}"
                                    }
                                } else {
                                    "Linked balance: ${Money.format(card.accountItem.displayBalanceMinor, currency, hideAmount = hide)}"
                                }
                                Text(
                                    text = subMetric,
                                    style = WalletoraThemeTokens.numeric.balanceSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedCard != null) {
            val isCredit = selectedCard.cardType == CardType.CREDIT
            WalletoraCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isCredit) "Liability Account (Credit Card)" else "Linked Bank Account (Debit Card)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${selectedCard.accountItem.account.nickname} • ${selectedCard.bankName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        text = Money.format(selectedCard.accountItem.displayBalanceMinor, currency, hideAmount = hide),
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                        color = if (isCredit) semantic.expense else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        WalletoraCard {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = currency,
                label = "Payment amount",
                errorMessage = if (amountInput.isNotBlank()) (parsedAmount as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(12.dp))
            WalletoraTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = "Merchant or shop name",
                placeholder = "e.g., Keells Super, Odel, Dialog",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
        }

        WalletoraCard {
            DateAndTimePickerRow(
                label = "Payment Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Expense Category", style = MaterialTheme.typography.labelLarge)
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

        if (selectedCard != null && parsedAmount is Money.ParseResult.Success) {
            val isCredit = selectedCard.cardType == CardType.CREDIT
            if (isCredit) {
                val newDebt = selectedCard.accountItem.displayBalanceMinor + parsedAmount.minorUnits
                val newAvailCredit = selectedCard.accountItem.account.creditLimitMinor?.let { (it - newDebt).coerceAtLeast(0L) }
                WalletoraCard(containerColor = semantic.expenseContainer.copy(alpha = 0.65f)) {
                    Text("Projected Credit Card Effect", style = MaterialTheme.typography.labelLarge, color = semantic.expense)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Updated outstanding debt: ${Money.format(newDebt, currency, hideAmount = hide)}",
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                    )
                    if (newAvailCredit != null) {
                        Text(
                            "Estimated available credit: ${Money.format(newAvailCredit, currency, hideAmount = hide)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Recognizes expense immediately without deducting an unrelated bank account.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val remaining = selectedCard.accountItem.displayBalanceMinor - parsedAmount.minorUnits
                val isShort = remaining < 0L
                WalletoraCard(
                    containerColor = if (isShort) semantic.warningContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                ) {
                    Text(
                        "Projected Bank Account Effect",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isShort) semantic.warning else MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${selectedCard.accountItem.account.nickname}: ${Money.format(remaining, currency, hideAmount = hide)}",
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                    )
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
        }

        WalletoraTextField(
            value = reference,
            onValueChange = { reference = it },
            label = "Reference / POS slip # (optional)",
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
            Text(if (attachedUriStrings.isEmpty()) "Attach Receipt (optional)" else "${attachedUriStrings.size} receipt(s) attached")
        }

        inlineError?.let { err ->
            WalletoraCard(containerColor = semantic.expenseContainer) {
                Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                if (err.contains("opening balance date", ignoreCase = true)) {
                    selectedCard?.accountItem?.account?.id?.let { accId ->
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

    if (showAddCardDialog) {
        var cardSaved by rememberSaveable("card_pay_add_card_saved") { mutableStateOf(false) }
        AddCardFullScreenDialog(
            accounts = state.activeAccounts,
            isSaving = state.isSaving,
            formSaved = cardSaved,
            onDismiss = { showAddCardDialog = false },
            onSave = { newCard ->
                viewModel.saveCard(
                    card = newCard,
                    onSuccess = {
                        cardSaved = true
                        showAddCardDialog = false
                    },
                )
            },
        )
    }
}
