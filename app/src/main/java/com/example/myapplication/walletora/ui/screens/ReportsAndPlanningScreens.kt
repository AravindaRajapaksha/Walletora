package com.example.myapplication.walletora.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.myapplication.walletora.data.local.entity.BudgetEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import com.example.myapplication.walletora.data.local.entity.savingsMode
import com.example.myapplication.walletora.data.repository.SavingsGoalWithProgress
import com.example.myapplication.walletora.domain.calculator.*
import com.example.myapplication.walletora.domain.ledger.CreateSavingsGoalRequest
import com.example.myapplication.walletora.domain.ledger.SpendFromSavingsRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.ExportFormat
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

// =========================================================================
// 1. REPORTS & ANALYTICS (Charts, Statements, Filters, PDF / CSV / XLSX)
// =========================================================================

@Composable
fun ReportsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onOpenTransactionDetail: (String) -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenSavingsGoals: () -> Unit,
) {
    var preset by remember { mutableStateOf(ReportDateRangePreset.THIS_MONTH) }
    var customStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }

    var filterAccountId by remember { mutableStateOf<String?>(null) }
    var filterCategoryId by remember { mutableStateOf<String?>(null) }
    var filterMethod by remember { mutableStateOf<PaymentMethod?>(null) }
    var filterType by remember { mutableStateOf<TransactionType?>(null) }
    var showFilterDialog by remember { mutableStateOf(false) }

    var breakdownTab by remember { mutableIntStateOf(0) } // 0=Summary/Charts, 1=Expenses, 2=Income, 3=Debts & KOKO, 4=Transactions
    var showBalanceTrendChart by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var pendingSaveFormat by remember { mutableStateOf<ExportFormat?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances

    val dateRange = remember(preset, customStart, customEnd, state.prefs.weekStartDayOfWeek) {
        DateRangeCalculator.resolvePreset(
            preset = preset,
            weekStartDayOfWeek = state.prefs.weekStartDayOfWeek,
            customStart = customStart,
            customEnd = customEnd,
        )
    }

    val filter = remember(filterAccountId, filterCategoryId, filterMethod, filterType) {
        ReportFilter(
            accountId = filterAccountId,
            categoryId = filterCategoryId,
            paymentMethod = filterMethod,
            transactionType = filterType,
        )
    }

    val rawAccounts = remember(state.accounts) { state.accounts.map { it.account } }
    val summary = remember(state.postedTransactions, rawAccounts, dateRange, filter) {
        ReportingCalculator.computeSummary(state.postedTransactions, rawAccounts, dateRange, filter)
    }
    val periodTxs = remember(state.postedTransactions, dateRange, filter) {
        ReportingCalculator.filterTransactions(
            state.postedTransactions.filter {
                it.header.occurredAtMillis >= dateRange.startInclusiveMillis &&
                    it.header.occurredAtMillis < dateRange.endExclusiveMillis
            },
            filter,
        )
    }
    val expenseByCategory = remember(periodTxs, state.categoriesById) {
        ReportingCalculator.expenseByCategory(periodTxs, state.categoriesById)
    }
    val incomeByCategory = remember(periodTxs, state.categoriesById) {
        ReportingCalculator.incomeByCategory(periodTxs, state.categoriesById)
    }
    val expenseByMethod = remember(periodTxs) { ReportingCalculator.expenseByPaymentMethod(periodTxs) }
    val expenseByAccount = remember(periodTxs, state.accountsById) {
        ReportingCalculator.expenseByAccount(periodTxs, state.accountsById)
    }
    val expenseByMerchant = remember(periodTxs) { ReportingCalculator.expenseByMerchant(periodTxs) }
    val incomeByAccount = remember(periodTxs, state.accountsById) {
        ReportingCalculator.incomeByReceivingAccount(periodTxs, state.accountsById)
    }
    val dailyTrend = remember(state.postedTransactions, rawAccounts, dateRange) {
        ReportingCalculator.dailyTrendPoints(state.postedTransactions, rawAccounts, dateRange)
    }

    val reportTitle = remember(preset, filterAccountId, state.accountsById, state.isPracticeMode) {
        val accName = filterAccountId?.let { state.accountsById[it]?.nickname }
        val baseTitle = if (accName != null) "$accName Statement — ${preset.displayName}" else "Walletora ${preset.displayName} Report"
        if (state.isPracticeMode) "[PRACTICE MODE] $baseTitle" else baseTitle
    }

    // SAF CreateDocument launcher for exporting directly to user-selected folder
    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val fmt = pendingSaveFormat
        if (uri != null && fmt != null) {
            scope.launch {
                try {
                    val bytes = viewModel.generateReportBytes(fmt, reportTitle, dateRange, filter)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    viewModel.showMessage("${fmt.label} saved successfully")
                } catch (e: Exception) {
                    viewModel.showMessage("Export failed: ${e.message}", isError = true)
                }
            }
        }
        pendingSaveFormat = null
    }

    fun shareExport(fmt: ExportFormat) {
        scope.launch {
            try {
                val bytes = viewModel.generateReportBytes(fmt, reportTitle, dateRange, filter)
                val outFile = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val prefix = if (state.isPracticeMode) "walletora_practice" else "walletora"
                    val file = File(dir, "${prefix}_${dateRange.startDate}_to_${dateRange.endDateInclusive}.${fmt.extension}")
                    file.writeBytes(bytes)
                    file
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = fmt.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, reportTitle)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                viewModel.prepareForExternalSystemFlow()
                context.startActivity(Intent.createChooser(shareIntent, "Share ${fmt.label}"))
            } catch (e: Exception) {
                viewModel.showMessage("Share failed: ${e.message}", isError = true)
            }
        }
    }

    val activeFilters = listOfNotNull(filterAccountId, filterCategoryId, filterMethod, filterType).size

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Reports & Analytics",
                subtitle = "${dateRange.startDate} → ${dateRange.endDateInclusive}",
                actions = {
                    IconButton(onClick = { showFilterDialog = true }) {
                        BadgedBox(badge = { if (activeFilters > 0) Badge { Text("$activeFilters") } }) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "Filter report")
                        }
                    }
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Export report")
                        }
                        DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                            ExportFormat.entries.forEach { fmt ->
                                DropdownMenuItem(
                                    text = { Text("Save ${fmt.label}") },
                                    leadingIcon = { Icon(Icons.Rounded.SaveAlt, contentDescription = null) },
                                    onClick = {
                                        showExportMenu = false
                                        pendingSaveFormat = fmt
                                        viewModel.prepareForExternalSystemFlow()
                                        val prefix = if (state.isPracticeMode) "walletora_practice" else "walletora"
                                        safExportLauncher.launch("${prefix}_${dateRange.startDate}.${fmt.extension}")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Share ${fmt.label}") },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = {
                                        showExportMenu = false
                                        shareExport(fmt)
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
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 104.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            if (state.isPracticeMode) {
                item {
                    WalletoraCard(
                        containerColor = semantic.warningContainer,
                        borderColor = semantic.warning.copy(alpha = 0.4f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(18.dp))
                            Text(
                                "Practice Mode Report — Showing isolated sample workspace data only. Exports are clearly labeled [PRACTICE MODE].",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.warning,
                            )
                        }
                    }
                }
            }
            // Date Range Presets
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReportDateRangePreset.entries) { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = {
                                preset = p
                                if (p == ReportDateRangePreset.CUSTOM) showCustomRangeDialog = true
                            },
                            label = { Text(p.displayName) },
                        )
                    }
                }
            }

            // Planning Quick Links (Budgets & Savings)
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenBudgets,
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PieChartOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Budgets (${state.budgets.count { !it.budget.isArchived }})")
                    }
                    OutlinedButton(
                        onClick = onOpenSavingsGoals,
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Savings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Goals (${state.savingsGoals.count { it.goal.status == SavingsGoalStatus.ACTIVE }})")
                    }
                }
            }

            // Report Section Tabs
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Overview & Charts", "Expense Breakdown", "Income Breakdown", "Debts & KOKO", "Transactions (${periodTxs.size})").forEachIndexed { idx, label ->
                        item {
                            FilterChip(selected = breakdownTab == idx, onClick = { breakdownTab = idx }, label = { Text(label) })
                        }
                    }
                }
            }

            when (breakdownTab) {
                0 -> {
                    // Complete Accounting Financial Summary Card
                    item {
                        WalletoraCard {
                            Text("Financial Summary", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            SummaryMetricRow("Opening Cash & Bank", summary.openingLiquidBalanceMinor, currency, hide)
                            SummaryMetricRow("Closing Cash & Bank", summary.closingLiquidBalanceMinor, currency, hide, bold = true)
                            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                            SummaryMetricRow("Total Earned Income", summary.earnedIncomeMinor, currency, hide, semantic.income)
                            SummaryMetricRow("Recognized Expenses (Net)", summary.netRecognizedExpensesMinor, currency, hide, semantic.expense)
                            SummaryMetricRow("Refunds Received", summary.refundsMinor, currency, hide, semantic.income)
                            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                            SummaryMetricRow("External Cash Inflows", summary.externalCashInflowsMinor, currency, hide)
                            SummaryMetricRow("External Cash Outflows", summary.externalCashOutflowsMinor, currency, hide)
                            SummaryMetricRow("Net Cash Flow", summary.netCashFlowMinor, currency, hide, if (summary.netCashFlowMinor >= 0) semantic.income else semantic.expense, bold = true)
                            SummaryMetricRow("Internal Transfers (Separate)", summary.internalTransfersTotalMinor, currency, hide, semantic.transfer)
                            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                            SummaryMetricRow("Outstanding Liabilities", summary.totalOutstandingLiabilitiesMinor, currency, hide, semantic.expense)
                            SummaryMetricRow("Outstanding Receivables", summary.totalOutstandingReceivablesMinor, currency, hide, semantic.transfer)
                        }
                    }

                    // Donut Chart: Category Distribution
                    item {
                        WalletoraCard {
                            Text("Expense Category Distribution", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            CategoryDonutChart(expenseByCategory, currency, hide)
                        }
                    }

                    // Bar Chart: Income vs Expenses
                    item {
                        WalletoraCard {
                            Text("Earned Income vs Recognized Expenses", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            IncomeVsExpenseBarChart(summary.earnedIncomeMinor, summary.netRecognizedExpensesMinor, currency, hide)
                        }
                    }

                    // Line Chart: Spending Trend / Account Balance Trend Toggle
                    item {
                        WalletoraCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (showBalanceTrendChart) "Account Balance Trend" else "Daily Spending Trend",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                TextButton(onClick = { showBalanceTrendChart = !showBalanceTrendChart }) {
                                    Text(if (showBalanceTrendChart) "Show Spending" else "Show Balance")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            FinancialTrendLineChart(dailyTrend, showBalanceTrendChart, currency, hide)
                        }
                    }
                }
                1 -> {
                    item { BreakdownListCard("Spending by Category", expenseByCategory.map { NamedBreakdownItem(it.categoryId ?: "none", it.categoryName, it.amountMinor, it.transactionCount) }, currency, hide) }
                    item { BreakdownListCard("Spending by Payment Method", expenseByMethod, currency, hide) }
                    item { BreakdownListCard("Spending by Account", expenseByAccount, currency, hide) }
                    item { BreakdownListCard("Spending by Merchant", expenseByMerchant, currency, hide) }
                }
                2 -> {
                    item { BreakdownListCard("Income by Category", incomeByCategory.map { NamedBreakdownItem(it.categoryId ?: "none", it.categoryName, it.amountMinor, it.transactionCount) }, currency, hide) }
                    item { BreakdownListCard("Income by Receiving Account", incomeByAccount, currency, hide) }
                }
                3 -> {
                    item {
                        WalletoraCard {
                            Text("Obligations & Credit Snapshot", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            SummaryMetricRow("Credit Card Debt", summary.outstandingCreditCardDebtMinor, currency, hide, semantic.expense)
                            SummaryMetricRow("Remaining KOKO & Installments", summary.outstandingInstallmentsMinor, currency, hide, semantic.warning)
                            SummaryMetricRow("Personal Loans I Owe", summary.outstandingLoanPayablesMinor, currency, hide, semantic.expense)
                            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = semantic.cardBorder)
                            SummaryMetricRow("Total Liabilities", summary.totalOutstandingLiabilitiesMinor, currency, hide, semantic.expense, bold = true)
                            SummaryMetricRow("Money Owed To Me (Receivables)", summary.totalOutstandingReceivablesMinor, currency, hide, semantic.transfer)
                        }
                    }
                    if (state.installmentPlans.isNotEmpty()) {
                        item {
                            WalletoraCard {
                                Text("Installment Plans Report", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                state.installmentPlans.forEach { p ->
                                    SummaryMetricRow(
                                        "${p.plan.providerName} — ${p.plan.productName} (${p.paidInstallmentsCount}/${p.schedules.size})",
                                        p.remainingMinor,
                                        currency,
                                        hide,
                                    )
                                }
                            }
                        }
                    }
                    if (state.loans.isNotEmpty()) {
                        item {
                            WalletoraCard {
                                Text("Personal Loans Report", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                state.loans.forEach { l ->
                                    SummaryMetricRow(
                                        "${l.loan.counterpartyName} (${l.loan.direction.displayName})",
                                        l.outstandingPrincipalMinor,
                                        currency,
                                        hide,
                                    )
                                }
                            }
                        }
                    }
                }
                4 -> {
                    if (periodTxs.isEmpty()) {
                        item {
                            WalletoraEmptyState(
                                icon = Icons.Rounded.Receipt,
                                title = "No transactions in this range",
                                description = "Adjust the date range or filters to inspect recorded transactions.",
                            )
                        }
                    } else {
                        items(periodTxs, key = { it.header.id }) { tx ->
                            WalletoraCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                TransactionRowItem(
                                    tx = tx,
                                    categoriesById = state.categoriesById,
                                    accountsById = state.accountsById,
                                    dateFormat = state.prefs.dateFormat,
                                    hideBalances = hide,
                                    onClick = { onOpenTransactionDetail(tx.header.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        AlertDialog(
            onDismissRequest = { showCustomRangeDialog = false },
            title = { Text("Custom Date Range") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LocalDatePickerButton(label = "From", selectedDate = customStart, onDateSelected = { customStart = it })
                    LocalDatePickerButton(label = "To", selectedDate = customEnd, onDateSelected = { customEnd = it })
                }
            },
            confirmButton = { Button(onClick = { showCustomRangeDialog = false }) { Text("Apply") } },
        )
    }

    if (showFilterDialog) {
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text("Report Filters") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account / Statement", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = filterAccountId == null, onClick = { filterAccountId = null }, label = { Text("All Accounts") }) }
                        items(state.accounts, key = { it.account.id }) { acc ->
                            FilterChip(selected = filterAccountId == acc.account.id, onClick = { filterAccountId = acc.account.id }, label = { Text(acc.account.nickname) })
                        }
                    }
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = filterCategoryId == null, onClick = { filterCategoryId = null }, label = { Text("All") }) }
                        items(state.categories.filter { !it.isArchived }, key = { it.id }) { c ->
                            FilterChip(selected = filterCategoryId == c.id, onClick = { filterCategoryId = c.id }, label = { Text(c.name) })
                        }
                    }
                    Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = filterMethod == null, onClick = { filterMethod = null }, label = { Text("All") }) }
                        items(PaymentMethod.entries) { pm ->
                            FilterChip(selected = filterMethod == pm, onClick = { filterMethod = pm }, label = { Text(pm.displayName) })
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showFilterDialog = false }) { Text("Apply") } },
            dismissButton = {
                TextButton(
                    onClick = {
                        filterAccountId = null
                        filterCategoryId = null
                        filterMethod = null
                        filterType = null
                        showFilterDialog = false
                    }
                ) { Text("Reset") }
            },
        )
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    minor: Long,
    currency: String,
    hide: Boolean,
    color: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = Money.format(minor, currency, hideAmount = hide),
            style = if (bold) WalletoraThemeTokens.numeric.balanceMedium else WalletoraThemeTokens.numeric.balanceSmall,
            color = color,
        )
    }
}

@Composable
private fun BreakdownListCard(
    title: String,
    items: List<NamedBreakdownItem>,
    currency: String,
    hide: Boolean,
) {
    WalletoraCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) {
            Text("No data for this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val total = items.sumOf { it.amountMinor }.coerceAtLeast(1L)
            items.forEach { item ->
                val frac = (item.amountMinor.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                Column(modifier = Modifier.padding(vertical = 5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${item.label} (${item.transactionCount})", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(Money.format(item.amountMinor, currency, hideAmount = hide), style = WalletoraThemeTokens.numeric.balanceSmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
        }
    }
}

// =========================================================================
// 2. BUDGET MANAGEMENT
// =========================================================================

@Composable
fun BudgetsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val activeBudgets = state.budgets.filter { !it.budget.isArchived }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Budgets",
                subtitle = "Derived from recognized expenses only",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create budget")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            if (activeBudgets.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.PieChartOutline,
                        title = "No budgets configured",
                        description = "Create overall or category budgets (daily, weekly, monthly) with 50%, 80%, and 100% progress alerts.",
                        actionLabel = "Create Budget",
                        onAction = { showAddDialog = true },
                    )
                }
            } else {
                items(activeBudgets, key = { it.budget.id }) { item ->
                    val b = item.budget
                    val barColor = when {
                        item.percentUsed >= 100 -> semantic.expense
                        item.percentUsed >= 80 -> semantic.warning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    WalletoraCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${b.period.displayName} • ${item.category?.name ?: "Overall Spending"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = "${item.percentUsed}%",
                                containerColor = barColor.copy(alpha = 0.14f),
                                contentColor = barColor,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Spent: ${Money.format(item.spentMinor, currency, hideAmount = hide)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                if (item.overBudgetMinor > 0L) {
                                    "Over by ${Money.format(item.overBudgetMinor, currency, hideAmount = hide)}"
                                } else {
                                    "Left: ${Money.format(item.remainingMinor, currency, hideAmount = hide)}"
                                },
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = if (item.overBudgetMinor > 0L) semantic.expense else semantic.income,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { viewModel.saveBudget(b.copy(isArchived = true)) }) {
                                Text("Archive")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val expenseCats = state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
        var name by rememberSaveable { mutableStateOf("Monthly Overall") }
        var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
        var periodName by rememberSaveable { mutableStateOf(BudgetPeriod.MONTHLY.name) }
        var limitInput by rememberSaveable { mutableStateOf("") }

        val period = runCatching { BudgetPeriod.valueOf(periodName) }.getOrDefault(BudgetPeriod.MONTHLY)
        val parsed = Money.parseToMinorUnits(limitInput)
        val hasUnsavedChanges = name != "Monthly Overall" ||
            categoryId != null ||
            period != BudgetPeriod.MONTHLY ||
            limitInput.isNotBlank()

        WalletoraFullScreenFormDialog(
            title = "Create Budget",
            subtitle = "Tracks recognized expenses only",
            primaryActionLabel = "Save Budget",
            primaryActionEnabled = !state.isSaving && name.isNotBlank() && parsed is Money.ParseResult.Success,
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismissConfirmed = { showAddDialog = false },
            onPrimaryAction = {
                val now = System.currentTimeMillis()
                viewModel.saveBudget(
                    budget = BudgetEntity(
                        id = UUID.randomUUID().toString(),
                        name = name.trim(),
                        categoryId = categoryId,
                        period = period,
                        limitMinor = (parsed as Money.ParseResult.Success).minorUnits,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    ),
                    onSuccess = { showAddDialog = false },
                )
            },
        ) {
            WalletoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Budget name",
                imeAction = ImeAction.Next,
            )
            Text("Period", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BudgetPeriod.entries.forEach { p ->
                    FilterChip(selected = period == p, onClick = { periodName = p.name }, label = { Text(p.displayName) })
                }
            }
            Text("Scope", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = categoryId == null,
                        onClick = { categoryId = null; name = "${period.displayName} Overall" },
                        label = { Text("Overall Spending") },
                    )
                }
                items(expenseCats, key = { it.id }) { cat ->
                    FilterChip(
                        selected = categoryId == cat.id,
                        onClick = { categoryId = cat.id; name = "${cat.name} (${period.displayName})" },
                        label = { Text(cat.name) },
                    )
                }
            }
            AmountInputField(
                value = limitInput,
                onValueChange = { limitInput = it },
                currency = currency,
                label = "Budget limit",
                errorMessage = if (limitInput.isNotBlank()) (parsed as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Done,
            )
        }
    }
}

// =========================================================================
// 3. SAVINGS GOALS
// =========================================================================

@Composable
fun SavingsGoalsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var showAddGoal by rememberSaveable { mutableStateOf(false) }
    var allocateGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    var allocateIsContribution by rememberSaveable { mutableStateOf(true) }
    val allocateTarget = remember(allocateGoalId, allocateIsContribution, state.savingsGoals) {
        allocateGoalId?.let { id -> state.savingsGoals.find { it.goal.id == id } }?.let { it to allocateIsContribution }
    }
    val semantic = WalletoraThemeTokens.semantic
    val currency = state.prefs.currency
    val hide = state.prefs.hideBalances
    val goals = state.savingsGoals.filter { it.goal.status != SavingsGoalStatus.ARCHIVED }
    val separateTotal = state.totalSeparateSavingsMinor
    val virtualTotal = state.totalVirtualSavingsMinor
    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
    }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Savings & Piggy Bank",
                subtitle = "Separate savings stay excluded from account balances",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddGoal = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add savings goal")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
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
                    Text(
                        "Separate Savings Balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.heroContentSecondary,
                    )
                    BalanceText(
                        separateTotal,
                        currency,
                        hide,
                        style = WalletoraThemeTokens.numeric.balanceHero,
                        color = semantic.heroAccent,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Kept completely separate from your Bank & Cash account balances (${Money.format(state.totalAvailableLiquidMinor, currency, hideAmount = hide)}). Withdraw to Cash Wallet / Bank or spend directly anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.heroContentSecondary,
                    )
                    if (virtualTotal > 0L) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Virtual reservations (inside accounts)",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroContentSecondary,
                            )
                            Text(
                                Money.format(virtualTotal, currency, hideAmount = hide),
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = semantic.heroContentPrimary,
                            )
                        }
                    }
                }
            }

            if (goals.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.Savings,
                        title = "No savings plans yet",
                        description = "Create a Separate Savings jar / piggy bank kept outside your Account balances, and withdraw to Cash Wallet or spend from it whenever needed.",
                        actionLabel = "Create Savings Plan",
                        onAction = { showAddGoal = true },
                    )
                }
            } else {
                items(goals, key = { it.goal.id }) { item ->
                    val g = item.goal
                    val mode = g.savingsMode
                    WalletoraCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(g.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    when (mode) {
                                        SavingsGoalMode.SEPARATE_RESERVE -> "Separate Savings • Excluded from accounts"
                                        SavingsGoalMode.VIRTUAL_RESERVATION -> "Virtual reservation (inside accounts)"
                                        SavingsGoalMode.LINKED_ACCOUNT_TRANSFER -> "Linked account (${item.linkedAccountName ?: "Linked"})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = if (g.status == SavingsGoalStatus.COMPLETED) "Completed" else "${item.percentComplete}%",
                                containerColor = semantic.incomeContainer,
                                contentColor = semantic.income,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${if (mode == SavingsGoalMode.SEPARATE_RESERVE) "Saved" else "Reserved"}: ${Money.format(item.currentReservedMinor, currency, hideAmount = hide)}",
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                            )
                            Text(
                                "Target: ${Money.format(g.targetAmountMinor, currency, hideAmount = hide)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = {
                                    allocateGoalId = g.id
                                    allocateIsContribution = true
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WalletoraRadius.input),
                            ) {
                                Text(if (mode == SavingsGoalMode.SEPARATE_RESERVE) "+ Save Money" else "+ Contribute")
                            }
                            OutlinedButton(
                                onClick = {
                                    allocateGoalId = g.id
                                    allocateIsContribution = false
                                },
                                enabled = item.currentReservedMinor > 0L,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WalletoraRadius.input),
                            ) {
                                Text(if (mode == SavingsGoalMode.SEPARATE_RESERVE) "Withdraw / Use" else "Withdraw")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGoal) {
        var name by rememberSaveable { mutableStateOf("") }
        var targetInput by rememberSaveable { mutableStateOf("") }
        var modeName by rememberSaveable { mutableStateOf(SavingsGoalMode.SEPARATE_RESERVE.name) }
        var initialSavedInput by rememberSaveable { mutableStateOf("") }
        var linkedAccountId by rememberSaveable { mutableStateOf(state.activeBankAccounts.firstOrNull()?.account?.id) }
        var notes by rememberSaveable { mutableStateOf("") }
        var inlineError by rememberSaveable { mutableStateOf<String?>(null) }
        var formSaved by rememberSaveable { mutableStateOf(false) }
        val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }

        val mode = runCatching { SavingsGoalMode.valueOf(modeName) }.getOrDefault(SavingsGoalMode.SEPARATE_RESERVE)
        val parsedTarget = Money.parseToMinorUnits(targetInput)
        val parsedInitial = if (initialSavedInput.isBlank()) {
            Money.ParseResult.Success(0L)
        } else {
            Money.parseToMinorUnits(initialSavedInput, allowZero = true)
        }
        val hasUnsavedChanges = name.isNotBlank() ||
            targetInput.isNotBlank() ||
            initialSavedInput.isNotBlank() ||
            notes.isNotBlank() ||
            mode != SavingsGoalMode.SEPARATE_RESERVE

        WalletoraFullScreenFormDialog(
            title = "New Savings Plan",
            subtitle = "Piggy bank, separate reserve, or virtual goal",
            primaryActionLabel = "Create Savings Plan",
            primaryActionEnabled = !state.isSaving &&
                name.isNotBlank() &&
                parsedTarget is Money.ParseResult.Success &&
                parsedInitial is Money.ParseResult.Success &&
                (mode != SavingsGoalMode.LINKED_ACCOUNT_TRANSFER || linkedAccountId != null),
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            formSaved = formSaved,
            onDismissConfirmed = { showAddGoal = false },
            onPrimaryAction = {
                inlineError = null
                val targetMinor = (parsedTarget as Money.ParseResult.Success).minorUnits
                val initialMinor = (parsedInitial as Money.ParseResult.Success).minorUnits
                viewModel.createSavingsGoal(
                    request = CreateSavingsGoalRequest(
                        name = name.trim(),
                        targetAmountMinor = targetMinor,
                        mode = mode,
                        linkedAccountId = if (mode == SavingsGoalMode.LINKED_ACCOUNT_TRANSFER) linkedAccountId else null,
                        initialSavedMinor = if (mode == SavingsGoalMode.SEPARATE_RESERVE) initialMinor else 0L,
                        initialSavedSourceAccountId = null, // Already saved before Walletora — does not touch Cash/Bank
                        notes = notes.ifBlank { null },
                        idempotencyKey = idempotencyKey,
                    ),
                    onSuccess = {
                        formSaved = true
                        showAddGoal = false
                    },
                    onError = { err -> inlineError = err },
                )
            },
        ) {
            WalletoraTextField(
                value = name,
                onValueChange = { name = it; inlineError = null },
                label = "Savings name *",
                placeholder = "e.g., Piggy Bank, Emergency Jar, Laptop",
                imeAction = ImeAction.Next,
            )
            AmountInputField(
                value = targetInput,
                onValueChange = { targetInput = it; inlineError = null },
                currency = currency,
                label = "Target amount *",
                errorMessage = if (targetInput.isNotBlank()) (parsedTarget as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )

            Text("How should this savings balance be tracked?", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SavingsGoalMode.entries) { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { modeName = m.name; inlineError = null },
                        label = {
                            Text(
                                when (m) {
                                    SavingsGoalMode.SEPARATE_RESERVE -> "Separate Savings"
                                    SavingsGoalMode.VIRTUAL_RESERVATION -> "Virtual Reservation"
                                    SavingsGoalMode.LINKED_ACCOUNT_TRANSFER -> "Linked Account"
                                }
                            )
                        },
                    )
                }
            }
            WalletoraCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                contentPadding = PaddingValues(12.dp),
            ) {
                Text(
                    text = mode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            if (mode == SavingsGoalMode.SEPARATE_RESERVE) {
                AmountInputField(
                    value = initialSavedInput,
                    onValueChange = { initialSavedInput = it; inlineError = null },
                    currency = currency,
                    label = "Already saved inside (optional)",
                    errorMessage = if (initialSavedInput.isNotBlank()) (parsedInitial as? Money.ParseResult.Error)?.message else null,
                    imeAction = ImeAction.Next,
                )
                Text(
                    "If you already have money saved in your piggy bank / jar before today, enter it here. Your Cash Wallet & Bank balances won't change.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (mode == SavingsGoalMode.LINKED_ACCOUNT_TRANSFER) {
                AccountPickerDropdown(
                    label = "Linked Savings Account",
                    accounts = state.activeLiquidAccounts,
                    selectedAccountId = linkedAccountId,
                    onSelect = { linkedAccountId = it.account.id },
                    currency = currency,
                    hideBalances = hide,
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
                WalletoraCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = semantic.expenseContainer,
                ) {
                    Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    allocateTarget?.let { (goalItem, isContribution) ->
        val mode = goalItem.goal.savingsMode
        val isSeparate = mode == SavingsGoalMode.SEPARATE_RESERVE
        val defaultAccountId = remember(goalItem.goal.id, isContribution, state.activeCashWallets, state.activeLiquidAccounts) {
            if (isSeparate) {
                state.activeCashWallets.firstOrNull()?.account?.id
                    ?: state.activeLiquidAccounts.firstOrNull()?.account?.id
            } else {
                state.activeLiquidAccounts.firstOrNull { it.account.id != goalItem.goal.linkedAccountId }?.account?.id
            }
        }

        var amountInput by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf("") }
        var sourceAccId by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf(defaultAccountId) }
        var isExternalMoney by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf(false) }
        var withdrawMode by rememberSaveable(goalItem.goal.id, isContribution) { mutableIntStateOf(0) } // 0 = Move to Cash/Bank, 1 = Spend Directly
        var spendCategoryId by rememberSaveable(goalItem.goal.id, isContribution) {
            mutableStateOf(expenseCategories.firstOrNull()?.id)
        }
        LaunchedEffect(expenseCategories) {
            if (spendCategoryId == null && expenseCategories.isNotEmpty()) {
                spendCategoryId = expenseCategories.first().id
            }
        }
        var spendMerchant by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf("") }
        var occurredAtMillis by rememberSaveable(goalItem.goal.id, isContribution) {
            mutableLongStateOf(WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null))
        }
        var allowNegative by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf(false) }
        var allowPredatingOpening by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf(false) }
        var notes by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf("") }
        var inlineError by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf<String?>(null) }
        var formSaved by rememberSaveable(goalItem.goal.id, isContribution) { mutableStateOf(false) }
        val idempotencyKey = rememberSaveable(goalItem.goal.id, isContribution) { UUID.randomUUID().toString() }

        val isSpendDirectly = isSeparate && !isContribution && withdrawMode == 1
        val parsed = Money.parseToMinorUnits(amountInput)
        val eligibleAccounts = if (isSeparate) {
            state.activeLiquidAccounts
        } else {
            state.activeLiquidAccounts.filter { it.account.id != goalItem.goal.linkedAccountId }
        }
        val selectedAcc = eligibleAccounts.find { it.account.id == sourceAccId }

        val primaryEnabled = !state.isSaving &&
            parsed is Money.ParseResult.Success &&
            when {
                isSpendDirectly -> spendCategoryId != null
                isSeparate && isContribution && isExternalMoney -> true
                isSeparate -> sourceAccId != null
                mode == SavingsGoalMode.VIRTUAL_RESERVATION -> true
                else -> sourceAccId != null
            }

        val hasUnsavedChanges = amountInput.isNotBlank() || spendMerchant.isNotBlank() || notes.isNotBlank()

        val dialogTitle = when {
            isContribution && isSeparate -> "Save to ${goalItem.goal.name}"
            isContribution -> "Contribute to ${goalItem.goal.name}"
            isSpendDirectly -> "Spend from ${goalItem.goal.name}"
            else -> "Withdraw from ${goalItem.goal.name}"
        }
        val primaryLabel = when {
            isContribution && isSeparate -> "Save Money"
            isContribution -> "Confirm Contribution"
            isSpendDirectly -> "Record Savings Expense"
            isSeparate -> "Withdraw to Account"
            else -> "Confirm Withdrawal"
        }

        WalletoraFullScreenFormDialog(
            title = dialogTitle,
            subtitle = "Currently saved: ${Money.format(goalItem.currentReservedMinor, currency, hideAmount = hide)}",
            primaryActionLabel = primaryLabel,
            primaryActionEnabled = primaryEnabled,
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            formSaved = formSaved,
            onDismissConfirmed = { allocateGoalId = null },
            onPrimaryAction = {
                inlineError = null
                val amt = (parsed as Money.ParseResult.Success).minorUnits
                if (isSpendDirectly) {
                    viewModel.spendFromSavings(
                        request = SpendFromSavingsRequest(
                            goalId = goalItem.goal.id,
                            amountMinor = amt,
                            categoryId = spendCategoryId,
                            merchantOrRecipient = spendMerchant.trim().ifBlank { null },
                            occurredAtMillis = occurredAtMillis,
                            notes = notes.ifBlank { null },
                            idempotencyKey = idempotencyKey,
                        ),
                        onSuccess = {
                            formSaved = true
                            allocateGoalId = null
                        },
                        onError = { err -> inlineError = err },
                    )
                } else {
                    viewModel.allocateSavings(
                        goalId = goalItem.goal.id,
                        signedMinor = if (isContribution) amt else -amt,
                        sourceAccountIdForTransfer = if (isSeparate && isContribution && isExternalMoney) null else sourceAccId,
                        notes = notes.ifBlank { null },
                        occurredAtMillis = occurredAtMillis,
                        isExternalMoney = isSeparate && isContribution && isExternalMoney,
                        allowNegativeBalance = allowNegative,
                        allowPredatingOpening = allowPredatingOpening,
                        onSuccess = {
                            formSaved = true
                            allocateGoalId = null
                        },
                        onError = { err -> inlineError = err },
                    )
                }
            },
        ) {
            // For Separate Savings Withdrawal: choose Move to Cash/Bank vs Spend Directly
            if (isSeparate && !isContribution) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = withdrawMode == 0,
                        onClick = { withdrawMode = 0; inlineError = null },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("Move to Cash / Bank") }
                    SegmentedButton(
                        selected = withdrawMode == 1,
                        onClick = { withdrawMode = 1; inlineError = null },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("Spend Directly") }
                }
            }

            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it; inlineError = null },
                currency = currency,
                label = "Amount",
                errorMessage = if (amountInput.isNotBlank()) (parsed as? Money.ParseResult.Error)?.message else null,
                imeAction = ImeAction.Next,
            )

            WalletoraCard {
                DateAndTimePickerRow(
                    label = when {
                        isContribution -> "Saved Date"
                        isSpendDirectly -> "Expense Date"
                        else -> "Withdrawal Date"
                    },
                    dateMillis = occurredAtMillis,
                    dateFormat = state.prefs.dateFormat,
                    onDateTimeChanged = { occurredAtMillis = it; inlineError = null },
                )
            }

            if (isSeparate && isContribution) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("External / outside cash (don't deduct accounts)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("Turn ON for gifts or cash already outside your wallet", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isExternalMoney, onCheckedChange = { isExternalMoney = it; inlineError = null })
                }
            }

            if (isSpendDirectly) {
                Text("Expense Category", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(expenseCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = spendCategoryId == cat.id,
                            onClick = { spendCategoryId = cat.id },
                            label = { Text(cat.name) },
                            leadingIcon = {
                                Icon(categoryIconForKey(cat.iconKey), contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
                WalletoraTextField(
                    value = spendMerchant,
                    onValueChange = { spendMerchant = it },
                    label = "What did you buy? (optional)",
                    placeholder = "e.g., Medicine, Repair, Gift",
                    imeAction = ImeAction.Next,
                )
                if (parsed is Money.ParseResult.Success) {
                    val remaining = goalItem.currentReservedMinor - parsed.minorUnits
                    WalletoraCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (remaining < 0L) semantic.expenseContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(
                            text = if (remaining < 0L) {
                                "Exceeds saved balance (${Money.format(goalItem.currentReservedMinor, currency, hideAmount = hide)})"
                            } else {
                                "Records ${Money.format(parsed.minorUnits, currency, hideAmount = hide)} expense directly from '${goalItem.goal.name}' (new saved balance: ${Money.format(remaining, currency, hideAmount = hide)}). Cash Wallet & Bank remain unchanged."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (remaining < 0L) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if ((isSeparate && !(isContribution && isExternalMoney)) || mode == SavingsGoalMode.LINKED_ACCOUNT_TRANSFER) {
                AccountPickerDropdown(
                    label = when {
                        isSeparate && isContribution -> "Take money from account"
                        isSeparate && !isContribution -> "Put money into account (e.g., Cash Wallet)"
                        isContribution -> "Transfer from account"
                        else -> "Transfer back to account"
                    },
                    accounts = eligibleAccounts,
                    selectedAccountId = sourceAccId,
                    onSelect = { sourceAccId = it.account.id; inlineError = null },
                    currency = currency,
                    hideBalances = hide,
                )

                if (selectedAcc != null && parsed is Money.ParseResult.Success) {
                    val projectedAcc = if (isContribution) {
                        selectedAcc.displayBalanceMinor - parsed.minorUnits
                    } else {
                        selectedAcc.displayBalanceMinor + parsed.minorUnits
                    }
                    val projectedSavings = if (isContribution) {
                        goalItem.currentReservedMinor + parsed.minorUnits
                    } else {
                        goalItem.currentReservedMinor - parsed.minorUnits
                    }
                    val isShort = isContribution && projectedAcc < 0L
                    WalletoraCard(
                        containerColor = if (isShort) semantic.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("New ${selectedAcc.account.nickname} balance", style = MaterialTheme.typography.bodySmall)
                            Text(
                                Money.format(projectedAcc, currency, hideAmount = hide),
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                                color = if (isShort) semantic.warning else semantic.income,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("New ${goalItem.goal.name} balance", style = MaterialTheme.typography.bodySmall)
                            Text(
                                Money.format(projectedSavings.coerceAtLeast(0L), currency, hideAmount = hide),
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                            )
                        }
                        if (isSeparate && !isContribution) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Increases ${selectedAcc.account.nickname} without counting as earned income.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isShort) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Allow negative account balance", style = MaterialTheme.typography.labelSmall)
                                Switch(checked = allowNegative, onCheckedChange = { allowNegative = it })
                            }
                        }
                    }
                }
            }

            WalletoraTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Note (optional)",
                singleLine = false,
                imeAction = ImeAction.Done,
            )

            inlineError?.let { err ->
                WalletoraCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = semantic.expenseContainer,
                ) {
                    Text(err, color = semantic.expense, style = MaterialTheme.typography.bodySmall)
                    if (err.contains("negative", ignoreCase = true) || err.contains("Insufficient", ignoreCase = true)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Allow negative account balance", style = MaterialTheme.typography.labelSmall)
                            Switch(checked = allowNegative, onCheckedChange = { allowNegative = it; inlineError = null })
                        }
                    }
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
}
