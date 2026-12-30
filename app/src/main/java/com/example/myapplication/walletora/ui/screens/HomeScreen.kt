package com.example.myapplication.walletora.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.data.repository.AccountWithBalance
import com.example.myapplication.walletora.data.repository.UpcomingPaymentItem
import com.example.myapplication.walletora.data.repository.UpcomingPaymentKind
import com.example.myapplication.walletora.domain.calculator.SafeToSpendBreakdown
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun HomeScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onTransferMoney: () -> Unit,
    onAtmWithdrawal: () -> Unit,
    onOpenUpcoming: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenAccountDetail: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTransactionDetail: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpcomingTarget: (UpcomingPaymentItem) -> Unit,
    onOpenSavingsGoals: () -> Unit = {},
) {
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    var showSafeToSpendSheet by remember { mutableStateOf(false) }

    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Welcome back"
        }
    }

    val overdueCount = remember(state.upcomingPayments) { state.upcomingPayments.count { it.isOverdue } }
    val todayStartMillis = remember {
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val todayTransactions = remember(state.postedTransactions, todayStartMillis) {
        state.postedTransactions.filter { it.header.occurredAtMillis >= todayStartMillis }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.sm,
                bottom = innerPadding.calculateBottomPadding() + 104.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            // 1. Contextual Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = state.prefs.displayName.ifBlank { "Walletora" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.toggleHideBalances() }) {
                            Icon(
                                imageVector = if (hide) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (hide) "Show balances" else "Hide balances",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onOpenUpcoming) {
                            BadgedBox(
                                badge = {
                                    if (overdueCount > 0) {
                                        Badge(containerColor = semantic.expense) {
                                            Text(overdueCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsNone,
                                    contentDescription = "Upcoming payments & reminders",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 2. Hero Financial Overview Card
            item {
                val month = state.monthSummary
                val sts = state.safeToSpend
                Surface(
                    shape = RoundedCornerShape(WalletoraRadius.hero),
                    color = semantic.heroBackground,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(WalletoraSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total Available Money",
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.heroContentSecondary,
                            )
                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "Manually Recorded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.heroAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        BalanceText(
                            minorUnits = state.totalAvailableLiquidMinor,
                            currency = currency,
                            hideAmount = hide,
                            style = WalletoraThemeTokens.numeric.balanceHero,
                            color = semantic.heroContentPrimary,
                        )

                        // Bank vs Cash split
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HeroSplitPill(
                                label = "Bank Accounts",
                                amountMinor = state.totalBankBalanceMinor,
                                currency = currency,
                                hide = hide,
                                modifier = Modifier.weight(1f),
                            )
                            HeroSplitPill(
                                label = "Physical Cash",
                                amountMinor = state.totalCashBalanceMinor,
                                currency = currency,
                                hide = hide,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                        // Current Month Income / Expenses / Net Cash Flow
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            HeroMonthMetric(
                                label = "Month Income",
                                value = Money.formatCompact(month?.earnedIncomeMinor ?: 0L, currency, hideAmount = hide),
                                valueColor = Color(0xFF86EFAC),
                            )
                            HeroMonthMetric(
                                label = "Month Expenses",
                                value = Money.formatCompact(month?.netRecognizedExpensesMinor ?: 0L, currency, hideAmount = hide),
                                valueColor = Color(0xFFFDA4AF),
                            )
                            HeroMonthMetric(
                                label = "Net Flow",
                                value = Money.formatCompact(month?.netCashFlowMinor ?: 0L, currency, hideAmount = hide),
                                valueColor = semantic.heroContentPrimary,
                            )
                        }

                        // Safe-to-Spend Estimate Pill (tappable for breakdown)
                        if (sts != null) {
                            val isShortage = sts.safeToSpendMinor < 0L
                            Surface(
                                onClick = { showSafeToSpendSheet = true },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isShortage) Color(0xFF5B1D2A) else Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isShortage) "Projected Shortage (${sts.horizonDays}d est.)" else "Estimated Safe-to-Spend (${sts.horizonDays}d)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isShortage) Color(0xFFFDA4AF) else semantic.heroContentSecondary,
                                        )
                                        BalanceText(
                                            minorUnits = sts.safeToSpendMinor,
                                            currency = currency,
                                            hideAmount = hide,
                                            style = WalletoraThemeTokens.numeric.balanceMedium,
                                            color = if (isShortage) Color(0xFFFDA4AF) else semantic.heroAccent,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = "Safe-to-spend details",
                                        tint = semantic.heroContentSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Quick Actions Row
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        DashboardQuickAction(
                            icon = Icons.AutoMirrored.Rounded.TrendingDown,
                            label = "Expense",
                            tint = semantic.expense,
                            bg = semantic.expenseContainer,
                            onClick = onAddExpense,
                        )
                    }
                    item {
                        DashboardQuickAction(
                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                            label = "Income",
                            tint = semantic.income,
                            bg = semantic.incomeContainer,
                            onClick = onAddIncome,
                        )
                    }
                    item {
                        DashboardQuickAction(
                            icon = Icons.AutoMirrored.Rounded.CompareArrows,
                            label = "Payments",
                            tint = semantic.transfer,
                            bg = semantic.transferContainer,
                            onClick = onTransferMoney,
                        )
                    }
                    item {
                        DashboardQuickAction(
                            icon = Icons.Rounded.LocalAtm,
                            label = "ATM",
                            tint = MaterialTheme.colorScheme.primary,
                            bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            onClick = onAtmWithdrawal,
                        )
                    }
                    item {
                        DashboardQuickAction(
                            icon = Icons.AutoMirrored.Rounded.EventNote,
                            label = "Upcoming",
                            tint = semantic.warning,
                            bg = semantic.warningContainer,
                            onClick = onOpenUpcoming,
                        )
                    }
                    item {
                        DashboardQuickAction(
                            icon = Icons.Rounded.Savings,
                            label = "Savings",
                            tint = semantic.income,
                            bg = semantic.incomeContainer,
                            onClick = onOpenSavingsGoals,
                        )
                    }
                }
            }

            // 4. My Accounts Horizontal Cards
            item {
                SectionHeader(
                    title = "My Accounts",
                    actionLabel = "Manage",
                    onActionClick = onOpenAccounts,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.activeLiquidAccounts, key = { it.account.id }) { acc ->
                        DashboardAccountCard(
                            item = acc,
                            currency = currency,
                            hideBalances = hide,
                            onClick = { onOpenAccountDetail(acc.account.id) },
                        )
                    }
                    items(state.activeCreditCards, key = { it.account.id }) { cc ->
                        DashboardAccountCard(
                            item = cc,
                            currency = currency,
                            hideBalances = hide,
                            onClick = { onOpenAccountDetail(cc.account.id) },
                        )
                    }
                }
            }

            // 4b. Separate Savings Banner (only when user has separate savings — NEVER mixed into Total Available Money!)
            if (state.totalSeparateSavingsMinor > 0L) {
                item {
                    WalletoraCard(
                        onClick = onOpenSavingsGoals,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(semantic.incomeContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Savings,
                                    contentDescription = null,
                                    tint = semantic.income,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Separate Savings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Excluded from account balances • Tap to withdraw or save",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BalanceText(
                                minorUnits = state.totalSeparateSavingsMinor,
                                currency = currency,
                                hideAmount = hide,
                                style = WalletoraThemeTokens.numeric.balanceMedium,
                                color = semantic.income,
                            )
                        }
                    }
                }
            }

            // 5. Today's Financial Activity
            item {
                SectionHeader(
                    title = "Today's Activity",
                    actionLabel = "History",
                    onActionClick = onOpenHistory,
                )
            }
            item {
                val today = state.todaySummary
                WalletoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TodayStatCol("Income", today?.earnedIncomeMinor ?: 0L, currency, hide, semantic.income)
                        TodayStatCol("Expenses", today?.netRecognizedExpensesMinor ?: 0L, currency, hide, semantic.expense)
                        TodayStatCol("Cash Outflow", today?.externalCashOutflowsMinor ?: 0L, currency, hide, MaterialTheme.colorScheme.onSurface)
                    }

                    val recentList = if (todayTransactions.isNotEmpty()) todayTransactions.take(5) else state.visibleTransactions.take(4)
                    if (recentList.isEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = semantic.cardBorder)
                        Spacer(Modifier.height(14.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "No transactions recorded yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "Tap the + button below to log your first expense, income, or transfer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = semantic.cardBorder)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (todayTransactions.isNotEmpty()) "Today's Transactions" else "Recent Transactions",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        recentList.forEachIndexed { idx, tx ->
                            TransactionRowItem(
                                tx = tx,
                                categoriesById = state.categoriesById,
                                accountsById = state.accountsById,
                                dateFormat = state.prefs.dateFormat,
                                hideBalances = hide,
                                onClick = { onOpenTransactionDetail(tx.header.id) },
                            )
                            if (idx < recentList.lastIndex) {
                                HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }

            // 6. Upcoming Payments (KOKO, Recurring Bills, Loans, Overdue)
            item {
                SectionHeader(
                    title = "Upcoming Payments",
                    actionLabel = "Calendar",
                    onActionClick = onOpenUpcoming,
                )
            }
            if (state.upcomingPayments.isEmpty()) {
                item {
                    WalletoraCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.EventAvailable, contentDescription = null, tint = semantic.income)
                            Column {
                                Text("All clear for now", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Upcoming KOKO installments, recurring bills, and loan due dates will appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    WalletoraCard {
                        state.upcomingPayments.take(5).forEachIndexed { idx, up ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUpcomingTarget(up) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            up.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (up.isOverdue) {
                                            StatusPill("Overdue", semantic.expenseContainer, semantic.expense)
                                        } else {
                                            StatusPill(up.kind.label, semantic.warningContainer, semantic.warning)
                                        }
                                    }
                                    Text(
                                        "${up.subtitle} • Due ${formatDateMillis(up.dueDateMillis, state.prefs.dateFormat)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    Money.format(up.amountMinor, currency, hideAmount = hide),
                                    style = WalletoraThemeTokens.numeric.balanceSmall,
                                    color = if (up.isOverdue) semantic.expense else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (idx < minOf(4, state.upcomingPayments.lastIndex)) {
                                HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }

            // 7. Data-Driven Local Financial Insights (only shown when backed by real data!)
            if (state.localInsights.isNotEmpty()) {
                item {
                    SectionHeader(title = "Financial Insights")
                }
                item {
                    WalletoraCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.localInsights.forEach { insight ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoGraph,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp).padding(top = 2.dp),
                                    )
                                    Text(
                                        text = insight,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSafeToSpendSheet && state.safeToSpend != null) {
        SafeToSpendDetailModal(
            breakdown = state.safeToSpend,
            currency = currency,
            hideBalances = hide,
            onHorizonChanged = { viewModel.updateSafeToSpendHorizon(it) },
            onDismiss = { showSafeToSpendSheet = false },
        )
    }
}

@Composable
private fun HeroSplitPill(
    label: String,
    amountMinor: Long,
    currency: String,
    hide: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.09f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = WalletoraThemeTokens.semantic.heroContentSecondary)
            Spacer(Modifier.height(2.dp))
            BalanceText(
                minorUnits = amountMinor,
                currency = currency,
                hideAmount = hide,
                style = WalletoraThemeTokens.numeric.balanceSmall,
                color = WalletoraThemeTokens.semantic.heroContentPrimary,
            )
        }
    }
}

@Composable
private fun HeroMonthMetric(
    label: String,
    value: String,
    valueColor: Color,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = WalletoraThemeTokens.semantic.heroContentSecondary)
        Text(value, style = WalletoraThemeTokens.numeric.balanceSmall, color = valueColor)
    }
}

@Composable
private fun DashboardQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
    }
}

@Composable
private fun DashboardAccountCard(
    item: AccountWithBalance,
    currency: String,
    hideBalances: Boolean,
    onClick: () -> Unit,
) {
    val acc = item.account
    val isCredit = acc.accountType == AccountType.CREDIT_CARD
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(WalletoraRadius.card),
        color = Color(acc.colorHex),
        modifier = Modifier
            .width(196.dp)
            .height(118.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = acc.bankName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = accountTypeIcon(acc.accountType),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }
            Column {
                Text(
                    text = acc.nickname + (acc.maskedAccountEnding?.let { " ••$it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                BalanceText(
                    minorUnits = item.displayBalanceMinor,
                    currency = currency,
                    hideAmount = hideBalances,
                    style = WalletoraThemeTokens.numeric.balanceMedium,
                    color = Color.White,
                )
                Text(
                    text = if (isCredit) "Credit Debt (Liability)" else acc.accountType.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
private fun TodayStatCol(
    label: String,
    minor: Long,
    currency: String,
    hide: Boolean,
    color: Color,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = Money.formatCompact(minor, currency, hideAmount = hide),
            style = WalletoraThemeTokens.numeric.balanceSmall,
            color = color,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeToSpendDetailModal(
    breakdown: SafeToSpendBreakdown,
    currency: String,
    hideBalances: Boolean,
    onHorizonChanged: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = WalletoraRadius.sheet, topEnd = WalletoraRadius.sheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WalletoraSpacing.lg)
                .padding(bottom = WalletoraSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Estimated Safe-to-Spend", style = MaterialTheme.typography.titleLarge)
            Text(
                "This is a local estimate calculated from your manually recorded ledger — not an official bank balance or guarantee. Future unpaid expected income is excluded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Commitment Horizon", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 14, 30, 60).forEach { days ->
                    FilterChip(
                        selected = breakdown.horizonDays == days,
                        onClick = { onHorizonChanged(days) },
                        label = { Text("${days}d") },
                    )
                }
            }

            WalletoraCard {
                SafeRow("Available Liquid Cash & Bank", breakdown.availableLiquidBalanceMinor, currency, hideBalances, semantic.income)
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                SafeRow("− Upcoming Installments (${breakdown.horizonDays}d)", -breakdown.upcomingInstallmentsMinor, currency, hideBalances, semantic.expense)
                SafeRow("− Unpaid Recurring Bills (${breakdown.horizonDays}d)", -breakdown.upcomingBillsMinor, currency, hideBalances, semantic.expense)
                SafeRow("− Personal Loans Due (${breakdown.horizonDays}d)", -breakdown.upcomingLoanRepaymentsMinor, currency, hideBalances, semantic.expense)
                SafeRow("− Active Virtual Savings Reservations", -breakdown.activeVirtualSavingsMinor, currency, hideBalances, semantic.warning)
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                SafeRow(
                    label = if (breakdown.safeToSpendMinor < 0L) "Projected Shortage" else "Estimated Safe-to-Spend",
                    minor = breakdown.safeToSpendMinor,
                    currency = currency,
                    hide = hideBalances,
                    color = if (breakdown.safeToSpendMinor < 0L) semantic.expense else MaterialTheme.colorScheme.primary,
                    bold = true,
                )
            }
        }
    }
}

@Composable
private fun SafeRow(
    label: String,
    minor: Long,
    currency: String,
    hide: Boolean,
    color: Color,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = Money.format(minor, currency, hideAmount = hide),
            style = if (bold) WalletoraThemeTokens.numeric.balanceMedium else WalletoraThemeTokens.numeric.balanceSmall,
            color = color,
        )
    }
}
