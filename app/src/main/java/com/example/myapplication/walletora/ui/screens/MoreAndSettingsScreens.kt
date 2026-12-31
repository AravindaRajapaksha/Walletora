package com.example.myapplication.walletora.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.myapplication.BuildConfig
import com.example.myapplication.walletora.backup.BackupDecodeResult
import com.example.myapplication.walletora.backup.DecodedBackupBundle
import com.example.myapplication.walletora.data.local.entity.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.security.FingerprintCapabilityStatus
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

// =========================================================================
// 1. MORE HUB SCREEN
// =========================================================================

@Composable
fun MoreScreen(
    state: WalletoraUiState,
    onNavigate: (String) -> Unit,
) {
    val activeLoansCount = state.loans.count { it.loan.status != LoanStatus.SETTLED }
    val activeInstallmentsCount = state.installmentPlans.count { it.plan.status == InstallmentPlanStatus.ACTIVE }
    val activeBillsCount = state.recurringBills.count { !it.bill.isArchived }

    Scaffold(
        topBar = { WalletoraTopBar(title = "More", subtitle = "Financial modules, tools & security") },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 104.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.sm),
        ) {
            item { Text("Obligations & Schedule", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                WalletoraCard(contentPadding = PaddingValues(0.dp)) {
                    MoreMenuRow(Icons.Rounded.CreditScore, "KOKO & Installments", "$activeInstallmentsCount active plan(s)") {
                        onNavigate("koko_installments")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.Handshake, "Personal Loans & Debts", "$activeLoansCount active record(s)") {
                        onNavigate("loans")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.EventRepeat, "Recurring Bills & Expected Income", "$activeBillsCount schedule(s)") {
                        onNavigate("recurring_bills")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.CalendarMonth, "Financial Calendar", "Daily activity & upcoming payments") {
                        onNavigate("calendar")
                    }
                }
            }

            item { Spacer(Modifier.height(4.dp)); Text("Planning & Records", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                WalletoraCard(contentPadding = PaddingValues(0.dp)) {
                    MoreMenuRow(Icons.Rounded.History, "Transaction History & Search", "${state.visibleTransactions.size} recorded entries") {
                        onNavigate("transaction_history")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.PieChartOutline, "Budgets", "${state.budgets.count { !it.budget.isArchived }} active budget(s)") {
                        onNavigate("budgets")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.Savings, "Savings Goals", "${state.savingsGoals.count { it.goal.status == SavingsGoalStatus.ACTIVE }} active goal(s)") {
                        onNavigate("savings_goals")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.PhotoLibrary, "Receipt Gallery", "${state.attachments.size} encrypted attachment(s)") {
                        onNavigate("receipt_gallery")
                    }
                }
            }

            item { Spacer(Modifier.height(4.dp)); Text("Organization & Preferences", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                WalletoraCard(contentPadding = PaddingValues(0.dp)) {
                    MoreMenuRow(Icons.Rounded.Bolt, "Transaction Templates", "${state.templates.size} quick daily favourite(s)") {
                        onNavigate("templates")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.PeopleOutline, "Saved Recipients", "${state.recipients.count { !it.isArchived }} bank transfer recipient(s)") {
                        onNavigate("recipients")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.Category, "Categories", "${state.categories.count { !it.isArchived }} active categories") {
                        onNavigate("categories")
                    }
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    MoreMenuRow(Icons.Rounded.Settings, "Settings, Appearance & Data", "Light/Dark theme, fingerprint lock, backup, Practice Mode, reset") {
                        onNavigate("settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// =========================================================================
// 2. CATEGORIES, RECIPIENTS, TEMPLATES, RECEIPT GALLERY
// =========================================================================

@Composable
fun CategoriesScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editingCatId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val editingCat = remember(editingCatId, state.categories) {
        editingCatId?.let { id -> state.categories.find { it.id == id } }
    }
    val targetType = if (tab == 0) CategoryType.EXPENSE else CategoryType.INCOME
    val list = state.categories.filter { it.categoryType == targetType }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Categories",
                onBack = onBack,
                actions = { IconButton(onClick = { showAdd = true }) { Icon(Icons.Rounded.Add, contentDescription = "Add category") } },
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Expense") }
                    SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Income") }
                }
            }
            items(list, key = { it.id }) { cat ->
                WalletoraCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(cat.colorHex).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(categoryIconForKey(cat.iconKey), contentDescription = null, tint = Color(cat.colorHex))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                            if (cat.isArchived) Text("Archived", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { editingCatId = cat.id }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                        TextButton(onClick = { viewModel.archiveCategory(cat.id, !cat.isArchived) }) {
                            Text(if (cat.isArchived) "Restore" else "Archive")
                        }
                    }
                }
            }
        }
    }

    if (showAdd || editingCat != null) {
        val initial = editingCat
        val initialName = initial?.name ?: ""
        val initialIconKey = initial?.iconKey ?: "category"
        val initialColorHex = initial?.colorHex ?: 0xFF3730A3L
        var name by rememberSaveable(initial?.id) { mutableStateOf(initialName) }
        var iconKey by rememberSaveable(initial?.id) { mutableStateOf(initialIconKey) }
        var colorHex by rememberSaveable(initial?.id) { mutableLongStateOf(initialColorHex) }

        val hasUnsavedChanges = name != initialName || iconKey != initialIconKey || colorHex != initialColorHex

        WalletoraFullScreenFormDialog(
            title = if (initial == null) "Add ${targetType.displayName} Category" else "Edit Category",
            primaryActionLabel = "Save Category",
            primaryActionEnabled = !state.isSaving && name.isNotBlank(),
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismissConfirmed = { showAdd = false; editingCatId = null },
            onPrimaryAction = {
                val now = System.currentTimeMillis()
                viewModel.saveCategory(
                    category = initial?.copy(name = name.trim(), iconKey = iconKey, colorHex = colorHex, updatedAtMillis = now)
                        ?: CategoryEntity(
                            id = "cat_custom_${UUID.randomUUID()}",
                            name = name.trim(),
                            categoryType = targetType,
                            iconKey = iconKey,
                            colorHex = colorHex,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        ),
                    onSuccess = {
                        showAdd = false
                        editingCatId = null
                    },
                )
            },
        ) {
            WalletoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Category name",
                imeAction = ImeAction.Done,
            )
            Text("Icon", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AvailableCategoryIconKeys) { key ->
                    FilterChip(
                        selected = iconKey == key,
                        onClick = { iconKey = key },
                        label = { Icon(categoryIconForKey(key), contentDescription = key, modifier = Modifier.size(18.dp)) },
                    )
                }
            }
            Text("Color", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WalletoraPresets.accountColorPalette) { c ->
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                            .then(if (colorHex == c) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable { colorHex = c },
                    )
                }
            }
        }
    }
}

@Composable
fun RecipientsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = remember(editingId, state.recipients) {
        editingId?.let { id -> state.recipients.find { it.id == id } }
    }

    val list = remember(state.recipients, query) {
        val q = query.trim().lowercase()
        state.recipients.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.bankName.lowercase().contains(q) }
    }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Saved Recipients",
                onBack = onBack,
                actions = { IconButton(onClick = { showAdd = true }) { Icon(Icons.Rounded.PersonAdd, contentDescription = "Add recipient") } },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search recipients or banks...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier.fillMaxWidth().padding(horizontal = WalletoraSpacing.md, vertical = 8.dp),
            )
            LazyColumn(
                contentPadding = PaddingValues(horizontal = WalletoraSpacing.md, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (list.isEmpty()) {
                    item {
                        WalletoraEmptyState(
                            icon = Icons.Rounded.PeopleOutline,
                            title = "No saved recipients",
                            description = "Save frequent online bank transfer recipients (name, bank, masked last 4 digits) for fast logging.",
                            actionLabel = "Add Recipient",
                            onAction = { showAdd = true },
                        )
                    }
                } else {
                    items(list, key = { it.id }) { rec ->
                        WalletoraCard(contentPadding = PaddingValues(14.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        rec.bankName + (rec.maskedAccountEnding?.let { " •••• $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { editingId = rec.id }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                                TextButton(onClick = { viewModel.archiveRecipient(rec.id, !rec.isArchived) }) {
                                    Text(if (rec.isArchived) "Restore" else "Archive")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd || editing != null) {
        val init = editing
        val initName = init?.name ?: ""
        val initBank = init?.bankName ?: ""
        val initEnding = init?.maskedAccountEnding ?: ""
        val initNotes = init?.notes ?: ""
        var name by rememberSaveable(init?.id) { mutableStateOf(initName) }
        var bank by rememberSaveable(init?.id) { mutableStateOf(initBank) }
        var ending by rememberSaveable(init?.id) { mutableStateOf(initEnding) }
        var notes by rememberSaveable(init?.id) { mutableStateOf(initNotes) }

        val hasUnsavedChanges = name != initName || bank != initBank || ending != initEnding || notes != initNotes

        WalletoraFullScreenFormDialog(
            title = if (init == null) "Add Recipient" else "Edit Recipient",
            subtitle = "Save frequent online transfer recipients",
            primaryActionLabel = "Save Recipient",
            primaryActionEnabled = !state.isSaving && name.isNotBlank() && bank.isNotBlank(),
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismissConfirmed = { showAdd = false; editingId = null },
            onPrimaryAction = {
                val now = System.currentTimeMillis()
                viewModel.saveRecipient(
                    recipient = init?.copy(name = name.trim(), bankName = bank.trim(), maskedAccountEnding = ending.ifBlank { null }, notes = notes.ifBlank { null }, updatedAtMillis = now)
                        ?: RecipientEntity(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            bankName = bank.trim(),
                            maskedAccountEnding = ending.ifBlank { null },
                            notes = notes.ifBlank { null },
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        ),
                    onSuccess = {
                        showAdd = false
                        editingId = null
                    },
                )
            },
        ) {
            WalletoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Recipient name",
                imeAction = ImeAction.Next,
            )
            WalletoraTextField(
                value = bank,
                onValueChange = { bank = it },
                label = "Bank name",
                imeAction = ImeAction.Next,
            )
            WalletoraTextField(
                value = ending,
                onValueChange = { ending = it.filter(Char::isDigit).take(4) },
                label = "Account last 4 digits (optional)",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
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
}

@Composable
fun TemplatesScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onUseTemplate: (String) -> Unit,
) {
    var showAdd by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Transaction Templates",
                subtitle = "1-tap quick daily expense presets",
                onBack = onBack,
                actions = { IconButton(onClick = { showAdd = true }) { Icon(Icons.Rounded.Add, contentDescription = "Add template") } },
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.templates.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.Bolt,
                        title = "No templates yet",
                        description = "Create reusable favourite templates for daily expenses like Bus Fare, Lunch, Tea, or Mobile Data.",
                        actionLabel = "Create Template",
                        onAction = { showAdd = true },
                    )
                }
            } else {
                items(state.templates, key = { it.id }) { tpl ->
                    val cat = tpl.categoryId?.let { state.categoriesById[it] }
                    WalletoraCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tpl.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOfNotNull(
                                        cat?.name,
                                        tpl.paymentMethod.displayName,
                                        tpl.amountMinor?.let { Money.format(it, state.prefs.currency, hideAmount = state.prefs.hideBalances) },
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalButton(onClick = { onUseTemplate(tpl.id) }) { Text("Use") }
                            IconButton(onClick = { viewModel.deleteTemplate(tpl.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete template")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        val cats = state.categories.filter { it.categoryType == CategoryType.EXPENSE && !it.isArchived }
        var name by rememberSaveable { mutableStateOf("") }
        var amountInput by rememberSaveable { mutableStateOf("") }
        var catId by rememberSaveable { mutableStateOf(cats.firstOrNull()?.id) }
        var methodName by rememberSaveable { mutableStateOf(PaymentMethod.CASH.name) }
        var accId by rememberSaveable {
            mutableStateOf(state.activeCashWallets.firstOrNull()?.account?.id ?: state.activeAccounts.firstOrNull()?.account?.id)
        }
        var merchant by rememberSaveable { mutableStateOf("") }

        val method = runCatching { PaymentMethod.valueOf(methodName) }.getOrDefault(PaymentMethod.CASH)
        val hasUnsavedChanges = name.isNotBlank() || amountInput.isNotBlank() || merchant.isNotBlank()

        WalletoraFullScreenFormDialog(
            title = "Create Quick Template",
            subtitle = "1-tap reusable daily expense preset",
            primaryActionLabel = "Save Template",
            primaryActionEnabled = !state.isSaving && name.isNotBlank(),
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismissConfirmed = { showAdd = false },
            onPrimaryAction = {
                val now = System.currentTimeMillis()
                val amt = if (amountInput.isBlank()) null else (Money.parseToMinorUnits(amountInput) as? Money.ParseResult.Success)?.minorUnits
                viewModel.saveTemplate(
                    template = TransactionTemplateEntity(
                        id = UUID.randomUUID().toString(),
                        name = name.trim(),
                        transactionType = TransactionType.EXPENSE,
                        amountMinor = amt,
                        categoryId = catId,
                        paymentMethod = method,
                        accountId = accId,
                        merchantOrRecipient = merchant.ifBlank { null },
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    ),
                    onSuccess = { showAdd = false },
                )
            },
        ) {
            WalletoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Template name (e.g., Morning Bus Fare)",
                imeAction = ImeAction.Next,
            )
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it },
                currency = state.prefs.currency,
                label = "Default amount (optional)",
                imeAction = ImeAction.Next,
            )
            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(cats, key = { it.id }) { c ->
                    FilterChip(selected = catId == c.id, onClick = { catId = c.id }, label = { Text(c.name) })
                }
            }
            Text("Payment Method", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PaymentMethod.entries) { m ->
                    FilterChip(selected = method == m, onClick = { methodName = m.name }, label = { Text(m.displayName) })
                }
            }
            if (method != PaymentMethod.FRIEND_PAID) {
                AccountPickerDropdown("Default Account", state.activeAccounts, accId, { accId = it.account.id }, state.prefs.currency, state.prefs.hideBalances)
            }
            WalletoraTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = "Default merchant (optional)",
                imeAction = ImeAction.Done,
            )
        }
    }
}

@Composable
fun ReceiptGalleryScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onOpenTransaction: (String) -> Unit,
) {
    val context = LocalContext.current
    var previewAtt by remember { mutableStateOf<AttachmentEntity?>(null) }

    Scaffold(
        topBar = { WalletoraTopBar(title = "Receipt Gallery", subtitle = "AES-256-GCM encrypted app-private files", onBack = onBack) },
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.attachments.isEmpty()) {
                item {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "No receipts stored yet",
                        description = "Attach receipt images or PDFs when recording expenses, transfers, income, or installment purchases.",
                    )
                }
            } else {
                items(state.attachments, key = { it.id }) { att ->
                    val exists = viewModel.activeAttachmentStore().exists(att)
                    WalletoraCard(
                        onClick = {
                            if (att.mimeType == "application/pdf") {
                                val tmp = viewModel.activeAttachmentStore().writeTempPreviewFile(att)
                                if (tmp != null) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/pdf")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        viewModel.prepareForExternalSystemFlow()
                                        context.startActivity(intent)
                                    }.onFailure { viewModel.showMessage("No PDF viewer app found", isError = true) }
                                } else {
                                    viewModel.showMessage("Receipt file is missing", isError = true)
                                }
                            } else {
                                previewAtt = att
                            }
                        }
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (att.mimeType == "application/pdf") Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                                contentDescription = null,
                                tint = if (exists) MaterialTheme.colorScheme.primary else WalletoraThemeTokens.semantic.expense,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(att.displayFileName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${formatDateMillis(att.createdAtMillis, state.prefs.dateFormat)} • ${att.sizeBytes / 1024} KB" +
                                        if (!exists) " • Missing file" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (exists) MaterialTheme.colorScheme.onSurfaceVariant else WalletoraThemeTokens.semantic.expense,
                                )
                            }
                            if (att.transactionId != null) {
                                TextButton(onClick = { onOpenTransaction(att.transactionId) }) { Text("Tx") }
                            }
                            IconButton(onClick = { viewModel.deleteAttachment(att) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }

    previewAtt?.let { att ->
        EncryptedReceiptImageDialog(att, viewModel) { previewAtt = null }
    }
}

// =========================================================================
// 3. SETTINGS, SECURITY, NOTIFICATIONS, ENCRYPTED BACKUP & RESTORE
// =========================================================================

@Composable
fun SettingsScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit = {},
    onOpenReportsExport: () -> Unit,
    onAfterFinancialReset: () -> Unit = onBack,
    onAfterFullReset: () -> Unit,
    onWorkspaceSwitched: () -> Unit = onBack,
) {
    val scope = rememberCoroutineScope()
    val prefs = state.prefs
    val semantic = WalletoraThemeTokens.semantic

    var showNameDialog by rememberSaveable { mutableStateOf(false) }
    var showBackupPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var pendingBackupUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRestoreUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var showRestorePasswordDialog by rememberSaveable { mutableStateOf(false) }
    var decodedRestoreBundle by remember { mutableStateOf<DecodedBackupBundle?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showAuditLogDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showPracticeModeDialog by rememberSaveable { mutableStateOf(false) }
    var showClearAllHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var showFinancialResetDialog by rememberSaveable { mutableStateOf(false) }
    var showFactoryResetDialog by rememberSaveable { mutableStateOf(false) }

    val pendingBackupUri = pendingBackupUriString?.let(Uri::parse)
    val pendingRestoreUri = pendingRestoreUriString?.let(Uri::parse)
    val lockState = state.lockState
    val fingerprintProtectionActive = lockState.protectionActive ||
        lockState.capability == FingerprintCapabilityStatus.AVAILABLE
    val fingerprintSupportedNotEnrolled = !fingerprintProtectionActive &&
        lockState.capability == FingerprintCapabilityStatus.NOT_ENROLLED

    val notificationPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.showMessage(if (granted) "Notification permission granted" else "Notification permission denied; enable in Android Settings if needed")
    }

    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            pendingBackupUriString = uri.toString()
            showBackupPasswordDialog = true
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingRestoreUriString = uri.toString()
            restoreError = null
            showRestorePasswordDialog = true
        }
    }

    Scaffold(
        topBar = { WalletoraTopBar(title = "Settings & Security", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            // 1. Appearance (Dedicated Light / Dark / System Default settings entry)
            item {
                WalletoraCard(onClick = onOpenAppearance) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when (prefs.themeMode) {
                                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                                        ThemeMode.SYSTEM -> Icons.Rounded.PhoneAndroid
                                    },
                                    contentDescription = "Appearance theme",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${prefs.themeMode.displayName} • ${prefs.themeMode.description}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open Appearance settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 2. Profile & Display Preferences
            item {
                WalletoraCard {
                    Text("Profile & Display", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    SettingsClickRow("Display Name", prefs.displayName.ifBlank { "Not set" }) { showNameDialog = true }
                    HorizontalDivider(color = semantic.cardBorder)
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Currency Display", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("LKR", "USD", "EUR", "GBP", "AUD").forEach { cur ->
                                FilterChip(
                                    selected = prefs.currency == cur,
                                    onClick = { viewModel.updateCurrency(cur) },
                                    label = { Text(cur) },
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Date Format", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(DateFormatOption.entries) { df ->
                                FilterChip(selected = prefs.dateFormat == df, onClick = { viewModel.updateDateFormat(df) }, label = { Text(df.displayName) })
                            }
                        }
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Safe-to-Spend Horizon (${prefs.safeToSpendHorizonDays} days)", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(7, 14, 30, 60).forEach { d ->
                                FilterChip(selected = prefs.safeToSpendHorizonDays == d, onClick = { viewModel.updateSafeToSpendHorizon(d) }, label = { Text("${d}d") })
                            }
                        }
                    }
                }
            }

            // 2. Security & Privacy (Dynamically adapts to device fingerprint capability)
            item {
                WalletoraCard {
                    Text("Security & Privacy", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    SettingsSwitchRow(
                        title = "Hide Balances by Default",
                        subtitle = "Mask financial figures across dashboard and screens",
                        checked = prefs.hideBalances,
                        onCheckedChange = { viewModel.toggleHideBalances() },
                    )
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingsSwitchRow(
                        title = "Screenshot Protection",
                        subtitle = "Block screenshots and hide app preview in recent apps (FLAG_SECURE)",
                        checked = prefs.screenshotProtectionEnabled,
                        onCheckedChange = { viewModel.updateScreenshotProtection(it) },
                    )

                    if (fingerprintProtectionActive) {
                        HorizontalDivider(color = semantic.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Fingerprint Protection", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Unlocks Walletora using your enrolled Android fingerprint",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = "Active",
                                containerColor = semantic.incomeContainer,
                                contentColor = semantic.income,
                            )
                        }

                        HorizontalDivider(color = semantic.cardBorder)
                        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Auto-Lock Duration", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "Locks automatically after backgrounding and whenever the device screen locks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(AutoLockDuration.supportedOptions) { dur ->
                                    FilterChip(
                                        selected = prefs.autoLockDuration == dur,
                                        onClick = { viewModel.updateAutoLockDuration(dur) },
                                        label = { Text(dur.displayName) },
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = semantic.cardBorder)
                        SettingsClickRow(
                            title = "Lock Now",
                            subtitle = "Immediately lock Walletora and require fingerprint verification",
                        ) {
                            viewModel.lockNow()
                        }
                    } else if (fingerprintSupportedNotEnrolled) {
                        HorizontalDivider(color = semantic.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Fingerprint Protection", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Becomes available automatically after enrolling a fingerprint in Android Settings. Walletora remains fully usable without fingerprint setup.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = "Not Enrolled",
                                containerColor = semantic.neutralContainer,
                                contentColor = semantic.neutral,
                            )
                        }
                    }
                }
            }

            // 3. Data Management (Encrypted Backup, Restore, Export, Practice Mode, Resets)
            item {
                WalletoraCard {
                    Text("Data Management", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = prefs.lastBackupAtMillis?.let {
                            "Last personal backup: ${formatDateMillis(it, prefs.dateFormat, includeTime = true)}"
                        } ?: "No external personal backup created yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (prefs.lastBackupAtMillis == null) semantic.warning else semantic.income,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "All data stays offline on this device. Encrypted backups capture your Personal Workspace exclusively (Practice Mode records are never mixed in).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsClickRow(
                        title = "Create Encrypted Backup",
                        subtitle = "Save a password-protected `.walletora` backup of Personal records",
                    ) {
                        viewModel.prepareForExternalSystemFlow()
                        createBackupLauncher.launch("walletora_backup_${LocalDate.now()}.walletora")
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingsClickRow(
                        title = "Restore Backup",
                        subtitle = "Decrypt and restore a Personal `.walletora` backup file",
                    ) {
                        viewModel.prepareForExternalSystemFlow()
                        openBackupLauncher.launch(arrayOf("*/*"))
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingsClickRow(
                        title = "Export Financial Data",
                        subtitle = "Generate PDF, CSV, or Excel (.xlsx) reports",
                    ) {
                        onOpenReportsExport()
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPracticeModeDialog = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Practice Mode", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (state.isPracticeMode) "Active — isolated test database (Personal records untouched)"
                                else "Test Walletora safely with isolated sample data",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.isPracticeMode) {
                            StatusPill(
                                text = "ACTIVE",
                                containerColor = semantic.warningContainer,
                                contentColor = semantic.warning,
                            )
                        } else {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClearAllHistoryDialog = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Clear All Transaction History", style = MaterialTheme.typography.titleSmall, color = semantic.expense)
                            Text(
                                "Delete all transaction history & reset account balances to 0.00 while keeping accounts, cards, and settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = semantic.expense)
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFinancialResetDialog = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reset Financial Data", style = MaterialTheme.typography.titleSmall, color = semantic.expense)
                            Text(
                                "Remove financial records & reset Cash Wallet to 0.00 while keeping settings, theme, and custom categories",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = semantic.expense)
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFactoryResetDialog = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Factory Reset", style = MaterialTheme.typography.titleSmall, color = semantic.expense)
                            Text(
                                "Erase all local Personal & Practice data, custom categories, profile, and settings back to onboarding",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = semantic.expense)
                    }
                }
            }

            // 4. Local Notifications & Reminders
            item {
                WalletoraCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Local Reminders", style = MaterialTheme.typography.titleMedium)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            TextButton(
                                onClick = {
                                    viewModel.prepareForExternalSystemFlow()
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            ) {
                                Text("Permission")
                            }
                        }
                    }
                    Text(
                        "Notifications stay 100% local and hide private amounts on the lock screen by default. Standard Android background scheduling may not deliver exact-to-the-minute alerts on every device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    state.reminderPreferences.forEach { rp ->
                        SettingsSwitchRow(
                            title = rp.moduleType.displayName,
                            subtitle = rp.moduleType.description,
                            checked = rp.enabled,
                            onCheckedChange = { enabled ->
                                viewModel.saveReminderPreference(rp.copy(enabled = enabled))
                            },
                        )
                    }
                }
            }

            // 5. About, Privacy, Audit Log & Danger Zone
            item {
                WalletoraCard {
                    Text("Information & Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    SettingsClickRow("Privacy & Offline Architecture", "Zero internet permission, zero trackers, SQLCipher + Keystore") {
                        showPrivacyDialog = true
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingsClickRow("Financial Audit Log", "${state.auditEvents.size} recorded event(s)") {
                        showAuditLogDialog = true
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingsClickRow("About Walletora", "Version ${BuildConfig.VERSION_NAME} • Your money. Your control.") {
                        showAboutDialog = true
                    }
                }
            }
        }
    }

    // --- Dialogs ---

    if (showNameDialog) {
        var nameInput by rememberSaveable { mutableStateOf(prefs.displayName) }
        val hasUnsavedChanges = nameInput != prefs.displayName
        WalletoraFullScreenFormDialog(
            title = "Display Name",
            subtitle = "Shown in your local Home greeting",
            primaryActionLabel = "Save Name",
            primaryActionEnabled = !state.isSaving,
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismissConfirmed = { showNameDialog = false },
            onPrimaryAction = {
                viewModel.updateDisplayName(nameInput)
                showNameDialog = false
            },
        ) {
            WalletoraTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = "Name",
                placeholder = "e.g., Shehan",
                imeAction = ImeAction.Done,
            )
        }
    }

    if (showBackupPasswordDialog && pendingBackupUri != null) {
        // Security: Backup password stays strictly in memory (never persisted or saved to Bundle)
        var pw1 by remember { mutableStateOf("") }
        var pw2 by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        val hasUnsavedChanges = pw1.isNotEmpty() || pw2.isNotEmpty()
        WalletoraFullScreenFormDialog(
            title = "Encrypt Backup File",
            subtitle = "AES-256-GCM + PBKDF2-HMAC-SHA256",
            primaryActionLabel = if (state.isSaving) "Encrypting..." else "Encrypt & Save",
            primaryActionEnabled = !state.isSaving && pw1.isNotEmpty() && pw2.isNotEmpty(),
            isSaving = state.isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismissConfirmed = { showBackupPasswordDialog = false; pendingBackupUriString = null },
            onPrimaryAction = {
                if (pw1.length < 6) { err = "Use at least 6 characters"; return@WalletoraFullScreenFormDialog }
                if (pw1 != pw2) { err = "Passwords do not match"; return@WalletoraFullScreenFormDialog }
                viewModel.exportEncryptedBackup(
                    uri = pendingBackupUri,
                    password = pw1,
                    onDone = {
                        showBackupPasswordDialog = false
                        pendingBackupUriString = null
                    },
                )
            },
        ) {
            Text(
                "Your backup is encrypted with AES-256-GCM + PBKDF2-HMAC-SHA256 (210,000 iterations) and includes all records and receipt attachments. Walletora does not store this password — remember it safely.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WalletoraTextField(
                value = pw1,
                onValueChange = { pw1 = it; err = null },
                label = "Backup password (min 6 chars)",
                keyboardType = KeyboardType.Password,
                capitalization = KeyboardCapitalization.None,
                visualTransformation = PasswordVisualTransformation(),
                imeAction = ImeAction.Next,
            )
            WalletoraTextField(
                value = pw2,
                onValueChange = { pw2 = it; err = null },
                label = "Confirm password",
                keyboardType = KeyboardType.Password,
                capitalization = KeyboardCapitalization.None,
                visualTransformation = PasswordVisualTransformation(),
                errorMessage = err,
                imeAction = ImeAction.Done,
            )
        }
    }

    if (showRestorePasswordDialog && pendingRestoreUri != null) {
        // Security: Restore password stays strictly in memory (never saved to Bundle)
        var pw by remember { mutableStateOf("") }
        WalletoraFullScreenFormDialog(
            title = "Decrypt Walletora Backup",
            subtitle = "Validates integrity before replacing local data",
            primaryActionLabel = "Verify Backup",
            primaryActionEnabled = !state.isSaving && pw.isNotEmpty(),
            isSaving = state.isSaving,
            hasUnsavedChanges = pw.isNotEmpty(),
            onDismissConfirmed = { showRestorePasswordDialog = false; pendingRestoreUriString = null; restoreError = null },
            onPrimaryAction = {
                scope.launch {
                    when (val res = viewModel.decodeBackupFromUri(pendingRestoreUri, pw)) {
                        is BackupDecodeResult.Success -> {
                            decodedRestoreBundle = res.bundle
                            showRestorePasswordDialog = false
                        }
                        is BackupDecodeResult.WrongPassword -> restoreError = res.message
                        is BackupDecodeResult.CorruptedOrInvalid -> restoreError = res.message
                        is BackupDecodeResult.IncompatibleSchema -> restoreError = res.message
                    }
                }
            },
        ) {
            Text(
                "Enter the backup password to validate file integrity and inspect contents before replacing local data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WalletoraTextField(
                value = pw,
                onValueChange = { pw = it; restoreError = null },
                label = "Backup password",
                keyboardType = KeyboardType.Password,
                capitalization = KeyboardCapitalization.None,
                visualTransformation = PasswordVisualTransformation(),
                errorMessage = restoreError,
                imeAction = ImeAction.Done,
            )
        }
    }

    decodedRestoreBundle?.let { bundle ->
        val m = bundle.manifest
        AlertDialog(
            onDismissRequest = { decodedRestoreBundle = null },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("Confirm Atomic Restore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Backup verified (SHA-256 & AES-GCM tag valid).", color = semantic.income, style = MaterialTheme.typography.labelLarge)
                    Text("Created: ${formatDateMillis(m.createdAtMillis, prefs.dateFormat, includeTime = true)}", style = MaterialTheme.typography.bodySmall)
                    Text("Contains: ${m.accountCount} accounts, ${m.transactionCount} transactions, ${m.loanCount} loans, ${m.installmentPlanCount} installment plans, ${m.attachmentCount} receipts.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Warning: Restoring will REPLACE all current local Walletora data atomically (an automatic recovery snapshot is saved first).",
                        color = semantic.expense,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.isSaving,
                    onClick = {
                        viewModel.confirmRestoreBackup(
                            bundle = bundle,
                            onDone = {
                                decodedRestoreBundle = null
                                pendingRestoreUriString = null
                            },
                        )
                    },
                ) { Text("Replace & Restore") }
            },
            dismissButton = { TextButton(onClick = { decodedRestoreBundle = null }) { Text("Cancel") } },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Security Architecture") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• 100% Offline: Walletora requests zero INTERNET permissions, contains no analytics, ads, Firebase, or third-party trackers.")
                    Text("• Encryption at Rest: Your Room database is encrypted with SQLCipher using a random 256-bit passphrase wrapped in Android Keystore. Receipt attachments are encrypted individually with AES-256-GCM.")
                    Text("• Conditional Fingerprint Protection: On devices with supported and enrolled fingerprint hardware, Walletora locks automatically using official Android BiometricPrompt (BIOMETRIC_STRONG) without storing raw biometric data. Devices without fingerprint hardware operate normally without forcing lock setup.")
                    Text("• No Live Banking Credentials: Walletora never asks for bank logins, full card numbers, CVVs, or ATM PINs. All balances reflect manually recorded entries.")
                    Text("• Cloud Auto Backup Disabled: Unintended OS cloud backup and device transfer are disabled in Android manifest rules so your ledger never leaves this phone unless you export an encrypted backup.")
                }
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } },
        )
    }

    if (showAuditLogDialog) {
        AlertDialog(
            onDismissRequest = { showAuditLogDialog = false },
            title = { Text("Financial Audit History") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.auditEvents.isEmpty()) {
                        Text("No audit events recorded yet.")
                    } else {
                        state.auditEvents.forEach { ev ->
                            Column {
                                Text("${ev.action} • ${formatDateMillis(ev.createdAtMillis, prefs.dateFormat, includeTime = true)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(ev.summary, style = MaterialTheme.typography.bodySmall)
                                HorizontalDivider(Modifier.padding(top = 6.dp), color = semantic.cardBorder)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAuditLogDialog = false }) { Text("Close") } },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About Walletora") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Walletora ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Your money. Your control.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "Offline-first personal finance manager built with a double-entry SQLCipher encrypted ledger, Sri Lankan bank & KOKO installment support, separate savings reserves, friend-paid expense tracking, and isolated Practice Mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "All balances reflect manually recorded entries stored locally on your device with zero cloud tracking or ads.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } },
        )
    }

    if (showPracticeModeDialog) {
        PracticeModeManagementDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = { showPracticeModeDialog = false },
            onWorkspaceSwitched = {
                showPracticeModeDialog = false
                onWorkspaceSwitched()
            },
        )
    }

    if (showClearAllHistoryDialog) {
        ClearAllHistoryConfirmationDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = { showClearAllHistoryDialog = false },
            onCleared = { showClearAllHistoryDialog = false },
        )
    }

    if (showFinancialResetDialog) {
        ResetFinancialDataDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = { showFinancialResetDialog = false },
            onResetComplete = {
                showFinancialResetDialog = false
                onAfterFinancialReset()
            },
        )
    }

    if (showFactoryResetDialog) {
        FactoryResetDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = { showFactoryResetDialog = false },
            onFactoryResetComplete = {
                showFactoryResetDialog = false
                onAfterFullReset()
            },
        )
    }
}

@Composable
private fun SettingsClickRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
