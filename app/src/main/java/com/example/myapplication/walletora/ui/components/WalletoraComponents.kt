package com.example.myapplication.walletora.ui.components

import android.content.Context
import android.content.ContextWrapper
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.local.dao.TransactionWithPostings
import com.example.myapplication.walletora.data.local.entity.AccountEntity
import com.example.myapplication.walletora.data.local.entity.CategoryEntity
import com.example.myapplication.walletora.data.repository.AccountWithBalance
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun categoryIconForKey(key: String): ImageVector = when (key) {
    "restaurant" -> Icons.Rounded.Restaurant
    "directions_bus" -> Icons.Rounded.DirectionsBus
    "shopping_cart" -> Icons.Rounded.ShoppingCart
    "shopping_bag" -> Icons.Rounded.ShoppingBag
    "smartphone" -> Icons.Rounded.Smartphone
    "bolt" -> Icons.Rounded.Bolt
    "school" -> Icons.Rounded.School
    "medical_services" -> Icons.Rounded.MedicalServices
    "movie" -> Icons.Rounded.Movie
    "subscriptions" -> Icons.Rounded.Subscriptions
    "family_restroom" -> Icons.Rounded.FamilyRestroom
    "card_giftcard" -> Icons.Rounded.CardGiftcard
    "work" -> Icons.Rounded.Work
    "flight" -> Icons.Rounded.Flight
    "spa" -> Icons.Rounded.Spa
    "payments" -> Icons.Rounded.Payments
    "laptop" -> Icons.Rounded.Laptop
    "store" -> Icons.Rounded.Store
    "stars" -> Icons.Rounded.Stars
    "redeem" -> Icons.Rounded.Redeem
    "savings" -> Icons.Rounded.Savings
    "attach_money" -> Icons.Rounded.AttachMoney
    "home" -> Icons.Rounded.Home
    "car" -> Icons.Rounded.DirectionsCar
    "pets" -> Icons.Rounded.Pets
    "coffee" -> Icons.Rounded.LocalCafe
    else -> Icons.Rounded.Category
}

val AvailableCategoryIconKeys = listOf(
    "restaurant", "directions_bus", "shopping_cart", "shopping_bag", "smartphone",
    "bolt", "school", "medical_services", "movie", "subscriptions", "family_restroom",
    "card_giftcard", "work", "flight", "spa", "payments", "laptop", "store",
    "savings", "home", "car", "coffee", "pets", "category",
)

fun accountTypeIcon(type: AccountType): ImageVector = when (type) {
    AccountType.CASH_WALLET -> Icons.Rounded.AccountBalanceWallet
    AccountType.SAVINGS, AccountType.CURRENT -> Icons.Rounded.AccountBalance
    AccountType.DIGITAL_WALLET -> Icons.Rounded.PhonelinkRing
    AccountType.CREDIT_CARD -> Icons.Rounded.CreditCard
    AccountType.OTHER_ASSET, AccountType.SYSTEM_CONTROL -> Icons.Rounded.Savings
}

fun formatDateMillis(
    millis: Long,
    formatOption: DateFormatOption = DateFormatOption.DD_MMM_YYYY,
    includeTime: Boolean = false,
): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val pattern = if (includeTime) "${formatOption.pattern}, HH:mm" else formatOption.pattern
    return zdt.format(DateTimeFormatter.ofPattern(pattern))
}

fun formatTimeMillis(millis: Long): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return zdt.format(DateTimeFormatter.ofPattern("HH:mm"))
}

@Composable
fun WalletoraCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = WalletoraThemeTokens.semantic.cardBorder,
    cornerRadius: Dp = WalletoraRadius.card,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(WalletoraSpacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
        ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun WalletoraTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    @OptIn(ExperimentalMaterial3Api::class)
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
fun BalanceText(
    minorUnits: Long,
    currency: String = Money.DEFAULT_CURRENCY,
    hideAmount: Boolean = false,
    showSign: Boolean = false,
    style: TextStyle = WalletoraThemeTokens.numeric.balanceMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val formatted = Money.format(minorUnits, currency, showSign = showSign, hideAmount = hideAmount)
    val reducedMotion = WalletoraThemeTokens.reducedMotion
    if (reducedMotion) {
        Text(text = formatted, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
    } else {
        AnimatedContent(
            targetState = formatted,
            transitionSpec = {
                fadeIn(tween(WalletoraMotion.FAST_MS)) togetherWith fadeOut(tween(WalletoraMotion.FAST_MS))
            },
            label = "balance_transition",
            modifier = modifier,
        ) { target ->
            Text(text = target, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = WalletoraSpacing.xs, vertical = WalletoraSpacing.xxs),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun WalletoraEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    WalletoraCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(WalletoraSpacing.xl),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.xs),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(WalletoraSpacing.xxs))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(WalletoraSpacing.xs))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(WalletoraRadius.input),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun AmountInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    currency: String = Money.DEFAULT_CURRENCY,
    label: String = "Amount",
    errorMessage: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() || it == '.' }
                val parts = filtered.split('.')
                val sanitized = when {
                    parts.size <= 1 -> filtered
                    else -> parts[0] + "." + parts[1].take(2)
                }
                if (sanitized.length <= 14) onValueChange(sanitized)
            },
            label = { Text(label) },
            prefix = {
                Text(
                    text = "$currency ",
                    style = WalletoraThemeTokens.numeric.balanceMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            textStyle = WalletoraThemeTokens.numeric.balanceLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            singleLine = true,
            isError = errorMessage != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onNext = {
                    if (onImeAction != null) onImeAction() else focusManager.moveFocus(FocusDirection.Down)
                },
                onDone = {
                    if (onImeAction != null) {
                        onImeAction()
                    } else {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                },
            ),
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier
                .fillMaxWidth()
                .walletoraBringIntoViewOnFocus()
                .semantics { contentDescription = "$label in $currency" },
        )
        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
    }
}

@Composable
fun AccountPickerDropdown(
    label: String,
    accounts: List<AccountWithBalance>,
    selectedAccountId: String?,
    onSelect: (AccountWithBalance) -> Unit,
    currency: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = accounts.find { it.account.id == selectedAccountId }

    @OptIn(ExperimentalMaterial3Api::class)
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected?.let {
                val balStr = Money.format(it.displayBalanceMinor, it.account.currency, hideAmount = hideBalances)
                val suffix = if (it.account.accountType == AccountType.CREDIT_CARD) "Debt: $balStr" else balStr
                "${it.account.nickname}  •  $suffix"
            } ?: "Select account",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            accounts.forEach { acc ->
                val balLabel = if (acc.account.accountType == AccountType.CREDIT_CARD) {
                    "Debt ${Money.format(acc.displayBalanceMinor, currency, hideAmount = hideBalances)}"
                } else {
                    Money.format(acc.displayBalanceMinor, currency, hideAmount = hideBalances)
                }
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.account.nickname, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${acc.account.bankName} • ${acc.account.accountType.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = balLabel,
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    onClick = {
                        onSelect(acc)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun TransactionRowItem(
    tx: TransactionWithPostings,
    categoriesById: Map<String, CategoryEntity>,
    accountsById: Map<String, AccountEntity>,
    dateFormat: DateFormatOption,
    hideBalances: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = WalletoraThemeTokens.semantic
    val h = tx.header
    val cat = h.categoryId?.let { categoriesById[it] }

    val isIncome = tx.postings.any { it.accountId == SystemAccountIds.INCOME }
    val isRefund = h.transactionType == TransactionType.REFUND
    val isExpense = tx.postings.any { it.accountId == SystemAccountIds.EXPENSE } && !isIncome
    val isInternal = h.transactionType in setOf(
        TransactionType.INTERNAL_TRANSFER,
        TransactionType.ATM_WITHDRAWAL,
        TransactionType.CASH_DEPOSIT,
        TransactionType.WALLET_TRANSFER,
    )
    val isVoided = h.status == TransactionStatus.VOIDED

    val amountColor = when {
        isVoided -> semantic.neutral
        isIncome || isRefund -> semantic.income
        isInternal -> semantic.transfer
        isExpense -> semantic.expense
        else -> MaterialTheme.colorScheme.onSurface
    }
    val signPrefix = when {
        isVoided -> ""
        isIncome || isRefund -> "+"
        isInternal -> ""
        isExpense || h.transactionType in setOf(
            TransactionType.INSTALLMENT_PAYMENT,
            TransactionType.CREDIT_CARD_REPAYMENT,
            TransactionType.LOAN_GIVEN,
            TransactionType.LOAN_REPAYMENT_PAID,
        ) -> "-"
        h.transactionType in setOf(TransactionType.LOAN_RECEIVED, TransactionType.LOAN_REPAYMENT_RECEIVED) -> "+"
        else -> ""
    }

    val title = h.merchantOrRecipient?.takeIf { it.isNotBlank() }
        ?: cat?.name
        ?: h.transactionType.displayName

    val accountName = tx.postings
        .firstOrNull { p -> accountsById[p.accountId]?.isSystem == false }
        ?.let { accountsById[it.accountId]?.nickname }
        ?: ""

    val subtitleParts = buildList {
        cat?.name?.let { if (it != title) add(it) }
        if (accountName.isNotBlank()) add(accountName)
        add(h.paymentMethod.displayName)
        add(formatTimeMillis(h.occurredAtMillis))
    }

    val badgeColor = when {
        cat != null -> Color(cat.colorHex).copy(alpha = 0.14f)
        isIncome -> semantic.incomeContainer
        isInternal -> semantic.transferContainer
        else -> semantic.neutralContainer
    }
    val iconTint = when {
        cat != null -> Color(cat.colorHex)
        isIncome -> semantic.income
        isInternal -> semantic.transfer
        else -> MaterialTheme.colorScheme.primary
    }
    val iconVector = when {
        cat != null -> categoryIconForKey(cat.iconKey)
        isInternal -> Icons.AutoMirrored.Rounded.CompareArrows
        isIncome -> Icons.AutoMirrored.Rounded.TrendingUp
        isRefund -> Icons.Rounded.Replay
        else -> Icons.AutoMirrored.Rounded.ReceiptLong
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(WalletoraIconSize.badge)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = iconVector,
                contentDescription = cat?.name ?: h.transactionType.displayName,
                tint = iconTint,
                modifier = Modifier.size(WalletoraIconSize.sm),
            )
        }
        Spacer(Modifier.width(WalletoraSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isVoided) semantic.neutral else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isVoided) {
                    StatusPill("Voided", semantic.neutralContainer, semantic.neutral)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitleParts.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(WalletoraSpacing.xs))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (hideBalances) "${h.currency} ••••••" else "$signPrefix${Money.format(h.displayAmountMinor, h.currency)}",
                style = WalletoraThemeTokens.numeric.balanceSmall,
                color = amountColor,
                maxLines = 1,
            )
            Text(
                text = formatDateMillis(h.occurredAtMillis, dateFormat),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateAndTimePickerRow(
    dateMillis: Long,
    dateFormat: DateFormatOption,
    onDateTimeChanged: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val zdt = remember(dateMillis) { Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WalletoraSpacing.sm),
    ) {
        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(formatDateMillis(dateMillis, dateFormat), maxLines = 1)
        }
        OutlinedButton(
            onClick = { showTimePicker = true },
            shape = RoundedCornerShape(WalletoraRadius.input),
            modifier = Modifier.weight(0.7f),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(formatTimeMillis(dateMillis), maxLines = 1)
        }
    }

    if (showDatePicker) {
        val utcInitialMillis = zdt.toLocalDate().atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        @OptIn(ExperimentalMaterial3Api::class)
        val dateState = rememberDatePickerState(initialSelectedDateMillis = utcInitialMillis)
        @OptIn(ExperimentalMaterial3Api::class)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let { pickedUtc ->
                            val pickedDate = Instant.ofEpochMilli(pickedUtc).atZone(ZoneId.of("UTC")).toLocalDate()
                            val combined = pickedDate.atTime(zdt.toLocalTime()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            onDateTimeChanged(combined)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        @OptIn(ExperimentalMaterial3Api::class)
        val timeState = rememberTimePickerState(
            initialHour = zdt.hour,
            initialMinute = zdt.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select time") },
            text = {
                @OptIn(ExperimentalMaterial3Api::class)
                TimePicker(state = timeState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val combined = zdt.toLocalDate()
                            .atTime(LocalTime.of(timeState.hour, timeState.minute))
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        onDateTimeChanged(combined)
                        showTimePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun LocalDatePickerButton(
    label: String,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val display = selectedDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy"))

    OutlinedButton(
        onClick = { open = true },
        shape = RoundedCornerShape(WalletoraRadius.input),
        modifier = modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("$label: $display")
    }

    if (open) {
        val utcMillis = selectedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        @OptIn(ExperimentalMaterial3Api::class)
        val state = rememberDatePickerState(initialSelectedDateMillis = utcMillis)
        @OptIn(ExperimentalMaterial3Api::class)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { picked ->
                            onDateSelected(Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate())
                        }
                        open = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { open = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/**
 * Persistent accessible amber banner rendered across screens whenever Practice Mode is active,
 * ensuring users never confuse sample balances with their real Personal Workspace.
 */
@Composable
fun PracticeModeBanner(
    onExitPracticeMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = WalletoraThemeTokens.semantic
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = semantic.warningContainer,
        contentColor = semantic.warning,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = WalletoraSpacing.md, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = "Practice Mode active",
                        tint = semantic.warning,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PRACTICE MODE",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.warning,
                        )
                        Text(
                            text = "Your real financial records are not affected.",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.warning,
                            maxLines = 2,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onExitPracticeMode,
                    border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.warning),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(WalletoraRadius.input),
                    modifier = Modifier.heightIn(min = 36.dp),
                ) {
                    Text(
                        text = "Exit",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            HorizontalDivider(color = semantic.warning.copy(alpha = 0.25f), thickness = 1.dp)
        }
    }
}

