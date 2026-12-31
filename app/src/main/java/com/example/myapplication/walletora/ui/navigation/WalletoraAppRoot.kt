package com.example.myapplication.walletora.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.myapplication.walletora.data.repository.UpcomingPaymentKind
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.LocalWalletoraIsAppLocked
import com.example.myapplication.walletora.ui.components.PracticeModeBanner
import com.example.myapplication.walletora.ui.screens.*
import com.example.myapplication.walletora.ui.theme.WalletoraBrandColors
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens

@Composable
fun WalletoraAppRoot(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
) {
    if (!state.isReady) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    // Track whether the user has unlocked at least once in this process.
    // - On cold start while locked: DO NOT compose financial screens at all before verified auth.
    // - After unlock: keep NavHost & active forms mounted (invisible & excluded from accessibility)
    //   behind the opaque FingerprintLockScreen overlay so unsaved form drafts and navigation
    //   destination survive screen locks and background timeouts intact!
    var hasUnlockedThisProcess by remember { mutableStateOf(false) }
    LaunchedEffect(state.isLocked) {
        if (!state.isLocked) {
            hasUnlockedThisProcess = true
        }
    }

    CompositionLocalProvider(LocalWalletoraIsAppLocked provides state.isLocked) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (hasUnlockedThisProcess || !state.isLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (state.isLocked) {
                                Modifier
                                    .alpha(0f)
                                    .clearAndSetSemantics {}
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    WalletoraAuthenticatedContent(
                        state = state,
                        viewModel = viewModel,
                    )
                }
            }

            AnimatedVisibility(
                visible = state.isLocked,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                FingerprintLockScreen(
                    state = state,
                    viewModel = viewModel,
                )
            }
        }
    }
}

@Composable
private fun WalletoraAuthenticatedContent(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showQuickAddSheet by remember { mutableStateOf(false) }
    var showConfirmExitPracticeOnForm by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbar?.id) {
        val fb = state.snackbar ?: return@LaunchedEffect
        val actionLabel = when {
            fb.undoBatchId != null -> "Undo All"
            fb.undoTransactionId != null -> "Undo"
            else -> null
        }
        val result = snackbarHostState.showSnackbar(
            message = fb.message,
            actionLabel = actionLabel,
            duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) {
            when {
                fb.undoBatchId != null -> viewModel.voidExpenseBatch(fb.undoBatchId, reason = "Batch undone by user")
                fb.undoTransactionId != null -> viewModel.voidTransaction(fb.undoTransactionId, reason = "Undone by user")
            }
        }
        viewModel.dismissSnackbar()
    }

    val startDestination = remember(state.prefs.onboardingCompleted) {
        if (state.prefs.onboardingCompleted) WalletoraRoutes.HOME else WalletoraRoutes.ONBOARDING
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topLevelRoutes = setOf(
        WalletoraRoutes.HOME,
        WalletoraRoutes.ACCOUNTS,
        WalletoraRoutes.REPORTS,
        WalletoraRoutes.MORE,
    )
    val showBottomBar = currentRoute in topLevelRoutes

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun resetNavigationToHome() {
        navController.navigate(WalletoraRoutes.HOME) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = WalletoraBrandColors.ElectricIndigo,
                    contentColor = Color.White,
                    actionColor = WalletoraBrandColors.IndigoAccent,
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                WalletoraBottomBar(
                    currentRoute = currentRoute,
                    onSelectTab = ::navigateTopLevel,
                    onOpenAddSheet = { showQuickAddSheet = true },
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (state.isPracticeMode && currentRoute != WalletoraRoutes.ONBOARDING) {
                PracticeModeBanner(
                    onExitPracticeMode = {
                        if (currentRoute !in topLevelRoutes && currentRoute != WalletoraRoutes.SETTINGS) {
                            showConfirmExitPracticeOnForm = true
                        } else {
                            viewModel.exitPracticeMode {
                                resetNavigationToHome()
                            }
                        }
                    },
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(
                        if (state.isPracticeMode && currentRoute != WalletoraRoutes.ONBOARDING) {
                            Modifier.consumeWindowInsets(WindowInsets.statusBars)
                        } else {
                            Modifier
                        }
                    ),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize(),
                ) {
            composable(WalletoraRoutes.ONBOARDING) {
                OnboardingScreen(
                    state = state,
                    viewModel = viewModel,
                    onFinished = {
                        navController.navigate(WalletoraRoutes.HOME) {
                            popUpTo(WalletoraRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                )
            }

            composable(WalletoraRoutes.HOME) {
                HomeScreen(
                    state = state,
                    viewModel = viewModel,
                    onAddExpense = { navController.navigate(WalletoraRoutes.addExpense()) },
                    onAddIncome = { navController.navigate(WalletoraRoutes.ADD_INCOME) },
                    onTransferMoney = { navController.navigate(WalletoraRoutes.PAYMENTS_AND_TRANSFERS) },
                    onAtmWithdrawal = { navController.navigate(WalletoraRoutes.transferMoney("ATM_WITHDRAWAL")) },
                    onOpenUpcoming = { navController.navigate(WalletoraRoutes.CALENDAR) },
                    onOpenAccounts = { navigateTopLevel(WalletoraRoutes.ACCOUNTS) },
                    onOpenAccountDetail = { id -> navController.navigate(WalletoraRoutes.accountDetail(id)) },
                    onOpenHistory = { navController.navigate(WalletoraRoutes.TRANSACTION_HISTORY) },
                    onOpenTransactionDetail = { id -> navController.navigate(WalletoraRoutes.transactionDetail(id)) },
                    onOpenSettings = { navController.navigate(WalletoraRoutes.SETTINGS) },
                    onOpenUpcomingTarget = { item ->
                        when (item.kind) {
                            UpcomingPaymentKind.INSTALLMENT -> navController.navigate(WalletoraRoutes.KOKO_INSTALLMENTS)
                            UpcomingPaymentKind.RECURRING_BILL -> navController.navigate(WalletoraRoutes.RECURRING_BILLS)
                            UpcomingPaymentKind.LOAN -> navController.navigate(WalletoraRoutes.LOANS)
                        }
                    },
                    onOpenSavingsGoals = { navController.navigate(WalletoraRoutes.SAVINGS_GOALS) },
                )
            }

            composable(WalletoraRoutes.ACCOUNTS) {
                AccountsScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenAccountDetail = { id -> navController.navigate(WalletoraRoutes.accountDetail(id)) },
                    onOpenAddAccount = { type -> navController.navigate(WalletoraRoutes.addAccount(type.name)) },
                    onOpenTransfer = { navController.navigate(WalletoraRoutes.PAYMENTS_AND_TRANSFERS) },
                )
            }

            composable(
                route = WalletoraRoutes.ADD_ACCOUNT,
                arguments = listOf(navArgument("initialType") { type = NavType.StringType; defaultValue = "SAVINGS" }),
            ) { entry ->
                AddAccountScreen(
                    initialTypeName = entry.arguments?.getString("initialType") ?: "SAVINGS",
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = WalletoraRoutes.EDIT_ACCOUNT,
                arguments = listOf(navArgument("accountId") { type = NavType.StringType }),
            ) { entry ->
                EditAccountScreen(
                    accountId = entry.arguments?.getString("accountId").orEmpty(),
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = WalletoraRoutes.ACCOUNT_DETAIL,
                arguments = listOf(navArgument("accountId") { type = NavType.StringType }),
            ) { entry ->
                val accId = entry.arguments?.getString("accountId").orEmpty()
                AccountDetailScreen(
                    accountId = accId,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenEditAccount = { id -> navController.navigate(WalletoraRoutes.editAccount(id)) },
                    onOpenTransaction = { txId -> navController.navigate(WalletoraRoutes.transactionDetail(txId)) },
                    onOpenAddExpense = { navController.navigate(WalletoraRoutes.addExpense()) },
                    onOpenAddIncome = { navController.navigate(WalletoraRoutes.ADD_INCOME) },
                )
            }

            composable(WalletoraRoutes.REPORTS) {
                ReportsScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenTransactionDetail = { txId -> navController.navigate(WalletoraRoutes.transactionDetail(txId)) },
                    onOpenBudgets = { navController.navigate(WalletoraRoutes.BUDGETS) },
                    onOpenSavingsGoals = { navController.navigate(WalletoraRoutes.SAVINGS_GOALS) },
                )
            }

            composable(WalletoraRoutes.MORE) {
                MoreScreen(
                    state = state,
                    onNavigate = { route -> navController.navigate(route) },
                )
            }

            composable(
                route = WalletoraRoutes.ADD_EXPENSE,
                arguments = listOf(
                    navArgument("templateId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("duplicateTxId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("multiple") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                AddExpenseScreen(
                    state = state,
                    viewModel = viewModel,
                    initialTemplateId = entry.arguments?.getString("templateId"),
                    duplicateTxId = entry.arguments?.getString("duplicateTxId"),
                    initialMultipleMode = entry.arguments?.getBoolean("multiple") ?: false,
                    onBack = { navController.popBackStack() },
                    onFixOpeningBalanceDate = { accId -> navController.navigate(WalletoraRoutes.editAccount(accId)) },
                )
            }

            composable(WalletoraRoutes.PAYMENTS_AND_TRANSFERS) {
                PaymentsAndTransfersScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onBankTransfer = { navController.navigate(WalletoraRoutes.ONLINE_TRANSFER) },
                    onCardPayment = { navController.navigate(WalletoraRoutes.CARD_PAYMENT) },
                    onAtmWithdrawal = { navController.navigate(WalletoraRoutes.transferMoney("ATM_WITHDRAWAL")) },
                    onKokoPayment = { navController.navigate(WalletoraRoutes.KOKO_PAYMENT) },
                    onBetweenMyAccounts = { navController.navigate(WalletoraRoutes.transferMoney("INTERNAL_TRANSFER")) },
                    onCashDeposit = { navController.navigate(WalletoraRoutes.transferMoney("CASH_DEPOSIT")) },
                    onBetweenCashWallets = { navController.navigate(WalletoraRoutes.transferMoney("WALLET_TRANSFER")) },
                )
            }

            composable(WalletoraRoutes.CARD_PAYMENT) {
                CardPaymentScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAddAccount = { type -> navController.navigate(WalletoraRoutes.addAccount(type.name)) },
                    onFixOpeningBalanceDate = { accId -> navController.navigate(WalletoraRoutes.editAccount(accId)) },
                )
            }

            composable(WalletoraRoutes.KOKO_PAYMENT) {
                KokoPaymentQuickScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onCreateInstallmentPlan = { navController.navigate(WalletoraRoutes.KOKO_INSTALLMENTS) },
                )
            }

            composable(WalletoraRoutes.ONLINE_TRANSFER) {
                OnlineBankTransferScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onFixOpeningBalanceDate = { accId -> navController.navigate(WalletoraRoutes.editAccount(accId)) },
                )
            }

            composable(WalletoraRoutes.ADD_INCOME) {
                AddIncomeScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onFixOpeningBalanceDate = { accId -> navController.navigate(WalletoraRoutes.editAccount(accId)) },
                )
            }

            composable(
                route = WalletoraRoutes.TRANSFER_MONEY,
                arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "INTERNAL_TRANSFER" }),
            ) { entry ->
                TransferAndAtmScreen(
                    initialMode = entry.arguments?.getString("mode") ?: "INTERNAL_TRANSFER",
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onFixOpeningBalanceDate = { accId -> navController.navigate(WalletoraRoutes.editAccount(accId)) },
                )
            }

            composable(WalletoraRoutes.ADD_REFUND) {
                AddRefundScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onFixOpeningBalanceDate = { accId -> navController.navigate(WalletoraRoutes.editAccount(accId)) },
                )
            }

            composable(WalletoraRoutes.TRANSACTION_HISTORY) {
                TransactionHistoryScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { txId -> navController.navigate(WalletoraRoutes.transactionDetail(txId)) },
                    viewModel = viewModel,
                )
            }

            composable(
                route = WalletoraRoutes.TRANSACTION_DETAIL,
                arguments = listOf(navArgument("txId") { type = NavType.StringType }),
            ) { entry ->
                TransactionDetailScreen(
                    txId = entry.arguments?.getString("txId").orEmpty(),
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onDuplicateAsDraft = { dupId ->
                        navController.navigate(WalletoraRoutes.addExpense(duplicateTxId = dupId))
                    },
                )
            }

            composable(WalletoraRoutes.LOANS) {
                LoansScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.KOKO_INSTALLMENTS) {
                KokoInstallmentsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.RECURRING_BILLS) {
                RecurringBillsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.CALENDAR) {
                FinancialCalendarScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { txId -> navController.navigate(WalletoraRoutes.transactionDetail(txId)) },
                    onOpenInstallments = { navController.navigate(WalletoraRoutes.KOKO_INSTALLMENTS) },
                    onOpenBills = { navController.navigate(WalletoraRoutes.RECURRING_BILLS) },
                    onOpenLoans = { navController.navigate(WalletoraRoutes.LOANS) },
                )
            }

            composable(WalletoraRoutes.BUDGETS) {
                BudgetsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.SAVINGS_GOALS) {
                SavingsGoalsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.CATEGORIES) {
                CategoriesScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.RECIPIENTS) {
                RecipientsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable(WalletoraRoutes.TEMPLATES) {
                TemplatesScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onUseTemplate = { tplId -> navController.navigate(WalletoraRoutes.addExpense(templateId = tplId)) },
                )
            }

            composable(WalletoraRoutes.RECEIPT_GALLERY) {
                ReceiptGalleryScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { txId -> navController.navigate(WalletoraRoutes.transactionDetail(txId)) },
                )
            }

            composable(WalletoraRoutes.SETTINGS) {
                SettingsScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAppearance = { navController.navigate(WalletoraRoutes.APPEARANCE) },
                    onOpenReportsExport = { navigateTopLevel(WalletoraRoutes.REPORTS) },
                    onAfterFinancialReset = { resetNavigationToHome() },
                    onAfterFullReset = {
                        navController.navigate(WalletoraRoutes.ONBOARDING) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onWorkspaceSwitched = { resetNavigationToHome() },
                )
            }

            composable(WalletoraRoutes.APPEARANCE) {
                AppearanceScreen(
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }
                }
            }
        }
    }

    if (showQuickAddSheet) {
        QuickAddActionSheet(
            onDismiss = { showQuickAddSheet = false },
            onSelectExpense = { navController.navigate(WalletoraRoutes.addExpense()) },
            onSelectMultipleExpenses = { navController.navigate(WalletoraRoutes.addExpense(multiple = true)) },
            onSelectIncome = { navController.navigate(WalletoraRoutes.ADD_INCOME) },
            onSelectPaymentsAndTransfers = { navController.navigate(WalletoraRoutes.PAYMENTS_AND_TRANSFERS) },
            onSelectRefund = { navController.navigate(WalletoraRoutes.ADD_REFUND) },
            onSelectInstallment = { navController.navigate(WalletoraRoutes.KOKO_INSTALLMENTS) },
            onSelectLoan = { navController.navigate(WalletoraRoutes.LOANS) },
            onSelectBills = { navController.navigate(WalletoraRoutes.RECURRING_BILLS) },
        )
    }

    if (showConfirmExitPracticeOnForm) {
        AlertDialog(
            onDismissRequest = { showConfirmExitPracticeOnForm = false },
            title = { Text("Exit Practice Mode?") },
            text = {
                Text(
                    "Leaving this screen now will close any open details or unsaved Practice entries and switch back to your Personal Workspace."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmExitPracticeOnForm = false
                        viewModel.exitPracticeMode {
                            resetNavigationToHome()
                        }
                    },
                ) { Text("Exit to Personal") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmExitPracticeOnForm = false }) {
                    Text("Keep Editing")
                }
            },
        )
    }
}

@Composable
internal fun WalletoraBottomBar(
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
    onOpenAddSheet: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 4.dp,
    ) {
        Column {
            HorizontalDivider(color = semantic.divider, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(70.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomTabItem(
                    icon = Icons.Rounded.Home,
                    label = "Home",
                    selected = currentRoute == WalletoraRoutes.HOME,
                    onClick = { onSelectTab(WalletoraRoutes.HOME) },
                    modifier = Modifier.weight(1f),
                )
                BottomTabItem(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    label = "Accounts",
                    selected = currentRoute == WalletoraRoutes.ACCOUNTS,
                    onClick = { onSelectTab(WalletoraRoutes.ACCOUNTS) },
                    modifier = Modifier.weight(1f),
                )

                // Prominent Center Add Transaction Action
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        onClick = onOpenAddSheet,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Transaction",
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }

                BottomTabItem(
                    icon = Icons.Rounded.BarChart,
                    label = "Reports",
                    selected = currentRoute == WalletoraRoutes.REPORTS,
                    onClick = { onSelectTab(WalletoraRoutes.REPORTS) },
                    modifier = Modifier.weight(1f),
                )
                BottomTabItem(
                    icon = Icons.Rounded.GridView,
                    label = "More",
                    selected = currentRoute == WalletoraRoutes.MORE,
                    onClick = { onSelectTab(WalletoraRoutes.MORE) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = WalletoraThemeTokens.semantic
    val activeColor = semantic.selectedNavIcon
    val inactiveColor = semantic.inactiveNavIcon
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) semantic.selectedNavBackground else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeColor else inactiveColor,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) activeColor else inactiveColor,
            maxLines = 1,
        )
    }
}
