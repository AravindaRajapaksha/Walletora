package com.example.myapplication.walletora.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.myapplication.walletora.data.local.dao.TransactionWithPostings
import com.example.myapplication.walletora.data.local.entity.AttachmentEntity
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.calculator.ReportFilter
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.ledger.EditTransactionRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter

private enum class HistorySortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    HIGHEST("Highest Amount"),
    LOWEST("Lowest Amount"),
}

@Composable
fun TransactionHistoryScreen(
    state: WalletoraUiState,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    viewModel: WalletoraViewModel? = null,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedMethodName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTypeName by rememberSaveable { mutableStateOf<String?>(null) }
    var minAmountInput by rememberSaveable { mutableStateOf("") }
    var maxAmountInput by rememberSaveable { mutableStateOf("") }
    var sortOptionName by rememberSaveable { mutableStateOf(HistorySortOption.NEWEST.name) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var showClearAllHistoryDialog by rememberSaveable { mutableStateOf(false) }

    val semantic = WalletoraThemeTokens.semantic
    val selectedMethod = selectedMethodName?.let { runCatching { PaymentMethod.valueOf(it) }.getOrNull() }
    val selectedType = selectedTypeName?.let { runCatching { TransactionType.valueOf(it) }.getOrNull() }
    val sortOption = runCatching { HistorySortOption.valueOf(sortOptionName) }.getOrDefault(HistorySortOption.NEWEST)

    val filtered = remember(
        state.visibleTransactions,
        searchQuery,
        selectedAccountId,
        selectedCategoryId,
        selectedMethod,
        selectedType,
        minAmountInput,
        maxAmountInput,
        sortOption,
    ) {
        val minMinor = (Money.parseToMinorUnits(minAmountInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits
        val maxMinor = (Money.parseToMinorUnits(maxAmountInput, allowZero = true) as? Money.ParseResult.Success)?.minorUnits
        val base = ReportingCalculator.filterTransactions(
            state.visibleTransactions,
            ReportFilter(
                accountId = selectedAccountId,
                categoryId = selectedCategoryId,
                paymentMethod = selectedMethod,
                transactionType = selectedType,
                merchantQuery = searchQuery,
                minAmountMinor = minMinor,
                maxAmountMinor = maxMinor,
            ),
        )
        when (sortOption) {
            HistorySortOption.NEWEST -> base.sortedByDescending { it.header.occurredAtMillis }
            HistorySortOption.OLDEST -> base.sortedBy { it.header.occurredAtMillis }
            HistorySortOption.HIGHEST -> base.sortedByDescending { it.header.displayAmountMinor }
            HistorySortOption.LOWEST -> base.sortedBy { it.header.displayAmountMinor }
        }
    }

    val groupedByDate = remember(filtered) {
        filtered.groupBy { RecurrenceDateCalculator.millisToLocalDate(it.header.occurredAtMillis) }
    }
    val dateHeaderFmt = remember { DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy") }
    val activeFilterCount = listOfNotNull(
        selectedAccountId,
        selectedCategoryId,
        selectedMethod,
        selectedType,
        minAmountInput.takeIf { it.isNotBlank() },
        maxAmountInput.takeIf { it.isNotBlank() },
    ).size

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Transaction History",
                subtitle = "${filtered.size} transaction${if (filtered.size == 1) "" else "s"}",
                onBack = onBack,
                actions = {
                    if (viewModel != null && state.visibleTransactions.isNotEmpty()) {
                        IconButton(onClick = { showClearAllHistoryDialog = true }) {
                            Icon(
                                Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear all transaction history",
                                tint = semantic.expense,
                            )
                        }
                    }
                    IconButton(onClick = { showFilterSheet = true }) {
                        BadgedBox(badge = { if (activeFilterCount > 0) Badge { Text("$activeFilterCount") } }) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "Filter transactions")
                        }
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search merchant, bank, reference, note...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WalletoraSpacing.md, vertical = WalletoraSpacing.xs),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = WalletoraSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(HistorySortOption.entries) { opt ->
                    FilterChip(
                        selected = sortOption == opt,
                        onClick = { sortOptionName = opt.name },
                        label = { Text(opt.label) },
                    )
                }
                if (activeFilterCount > 0) {
                    item {
                        AssistChip(
                            onClick = {
                                selectedAccountId = null
                                selectedCategoryId = null
                                selectedMethodName = null
                                selectedTypeName = null
                                minAmountInput = ""
                                maxAmountInput = ""
                            },
                            label = { Text("Reset filters") },
                        )
                    }
                }
            }

            if (viewModel != null && state.visibleTransactions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WalletoraSpacing.md, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${filtered.size} of ${state.visibleTransactions.size} shown",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { showClearAllHistoryDialog = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = semantic.expense),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All History")
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(WalletoraSpacing.md), contentAlignment = Alignment.Center) {
                    WalletoraEmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "No matching transactions",
                        description = "Try clearing your search or filters, or record a new transaction.",
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = WalletoraSpacing.md,
                        end = WalletoraSpacing.md,
                        top = WalletoraSpacing.sm,
                        bottom = 32.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groupedByDate.forEach { (localDate, txs) ->
                        item(key = "hdr_$localDate") {
                            Text(
                                text = localDate.format(dateHeaderFmt),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        items(txs, key = { it.header.id }) { tx ->
                            WalletoraCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                TransactionRowItem(
                                    tx = tx,
                                    categoriesById = state.categoriesById,
                                    accountsById = state.accountsById,
                                    dateFormat = state.prefs.dateFormat,
                                    hideBalances = state.prefs.hideBalances,
                                    onClick = { onOpenDetail(tx.header.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        WalletoraFullScreenFormDialog(
            title = "Filter Transactions",
            subtitle = "Refine by account, category, method, or amount",
            primaryActionLabel = "Apply Filters",
            primaryActionEnabled = true,
            isSaving = false,
            hasUnsavedChanges = false,
            onDismissConfirmed = { showFilterSheet = false },
            onPrimaryAction = { showFilterSheet = false },
            secondaryActionLabel = "Clear All",
            onSecondaryAction = {
                selectedAccountId = null
                selectedCategoryId = null
                selectedMethodName = null
                selectedTypeName = null
                minAmountInput = ""
                maxAmountInput = ""
                showFilterSheet = false
            },
        ) {
            Text("Account", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = selectedAccountId == null, onClick = { selectedAccountId = null }, label = { Text("All") }) }
                items(state.accounts, key = { it.account.id }) { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.account.id,
                        onClick = { selectedAccountId = acc.account.id },
                        label = { Text(acc.account.nickname) },
                    )
                }
            }

            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = selectedCategoryId == null, onClick = { selectedCategoryId = null }, label = { Text("All") }) }
                items(state.categories.filter { !it.isArchived }, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                    )
                }
            }

            Text("Payment Method", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = selectedMethod == null, onClick = { selectedMethodName = null }, label = { Text("All") }) }
                items(PaymentMethod.entries) { pm ->
                    FilterChip(selected = selectedMethod == pm, onClick = { selectedMethodName = pm.name }, label = { Text(pm.displayName) })
                }
            }

            Text("Transaction Type", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = selectedType == null, onClick = { selectedTypeName = null }, label = { Text("All") }) }
                items(
                    listOf(
                        TransactionType.EXPENSE,
                        TransactionType.ONLINE_PAYMENT,
                        TransactionType.INCOME,
                        TransactionType.INTERNAL_TRANSFER,
                        TransactionType.ATM_WITHDRAWAL,
                        TransactionType.REFUND,
                        TransactionType.INSTALLMENT_PAYMENT,
                        TransactionType.LOAN_GIVEN,
                        TransactionType.CREDIT_CARD_REPAYMENT,
                        TransactionType.RECURRING_BILL_PAYMENT,
                    )
                ) { tt ->
                    FilterChip(selected = selectedType == tt, onClick = { selectedTypeName = tt.name }, label = { Text(tt.displayName) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WalletoraTextField(
                    value = minAmountInput,
                    onValueChange = { minAmountInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = "Min ${state.prefs.currency}",
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1f),
                )
                WalletoraTextField(
                    value = maxAmountInput,
                    onValueChange = { maxAmountInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = "Max ${state.prefs.currency}",
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (showClearAllHistoryDialog && viewModel != null) {
        ClearAllHistoryConfirmationDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = { showClearAllHistoryDialog = false },
            onCleared = { showClearAllHistoryDialog = false },
        )
    }
}

@Composable
fun TransactionDetailScreen(
    txId: String,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
    onDuplicateAsDraft: (String) -> Unit,
) {
    val tx = state.visibleTransactions.find { it.header.id == txId }
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    var showVoidConfirm by rememberSaveable { mutableStateOf(false) }
    var showDeletePermanentlyConfirm by rememberSaveable { mutableStateOf(false) }
    var showEditDialog by rememberSaveable { mutableStateOf(false) }
    var showPostingsAudit by rememberSaveable { mutableStateOf(false) }
    var previewAttachment by remember { mutableStateOf<AttachmentEntity?>(null) }

    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.attachFileToExistingTransaction(txId, uri)
    }

    if (tx == null) {
        Scaffold(topBar = { WalletoraTopBar(title = "Transaction", onBack = onBack) }) { pad ->
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("Transaction not found")
            }
        }
        return
    }

    val h = tx.header
    val cat = h.categoryId?.let { state.categoriesById[it] }
    val attachments = state.attachments.filter { it.transactionId == txId || it.entityId == txId }
    val semantic = WalletoraThemeTokens.semantic
    val isVoided = h.status == TransactionStatus.VOIDED

    val sourceAccount = tx.postings
        .firstOrNull { p -> state.accountsById[p.accountId]?.isSystem == false && p.amountMinor < 0L }
        ?.let { state.accountsById[it.accountId] }
        ?: tx.postings.firstOrNull { state.accountsById[it.accountId]?.isSystem == false }?.let { state.accountsById[it.accountId] }

    val destAccount = tx.postings
        .firstOrNull { p -> state.accountsById[p.accountId]?.isSystem == false && p.amountMinor > 0L && p.accountId != sourceAccount?.id }
        ?.let { state.accountsById[it.accountId] }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Transaction Details",
                subtitle = h.transactionType.displayName,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showDeletePermanentlyConfirm = true }) {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            contentDescription = "Delete transaction permanently",
                            tint = semantic.expense,
                        )
                    }
                    IconButton(
                        onClick = {
                            val summary = buildString {
                                appendLine("Walletora Transaction Summary")
                                appendLine("Type: ${h.transactionType.displayName}")
                                appendLine("Amount: ${Money.format(h.displayAmountMinor, h.currency)}")
                                appendLine("Date: ${formatDateMillis(h.occurredAtMillis, state.prefs.dateFormat, includeTime = true)}")
                                cat?.let { appendLine("Category: ${it.name}") }
                                appendLine("Payment Method: ${h.paymentMethod.displayName}")
                                sourceAccount?.let { appendLine("Account: ${it.nickname}") }
                                h.merchantOrRecipient?.let { appendLine("Merchant/Recipient: $it") }
                                h.referenceNumber?.let { appendLine("Reference: $it") }
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summary)
                            }
                            viewModel.prepareForExternalSystemFlow()
                            context.startActivity(Intent.createChooser(intent, "Share Transaction Summary"))
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share summary")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WalletoraSpacing.md, vertical = WalletoraSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            // Amount Card
            WalletoraCard(containerColor = if (isVoided) semantic.neutralContainer else MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = if (isVoided) "Voided / Reversed" else h.purpose.displayName,
                        containerColor = if (isVoided) semantic.expenseContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isVoided) semantic.expense else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        formatDateMillis(h.occurredAtMillis, state.prefs.dateFormat, includeTime = true),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                BalanceText(
                    minorUnits = h.displayAmountMinor,
                    currency = h.currency,
                    hideAmount = state.prefs.hideBalances,
                    style = WalletoraThemeTokens.numeric.balanceHero,
                )
                h.merchantOrRecipient?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Metadata Breakdown
            WalletoraCard {
                DetailRow("Category", cat?.name ?: h.purpose.displayName)
                DetailRow("Payment Method", h.paymentMethod.displayName)
                sourceAccount?.let { DetailRow("Source Account", "${it.nickname} (${it.bankName})") }
                destAccount?.let { DetailRow("Destination Account", "${it.nickname} (${it.bankName})") }
                h.receiverBankName?.let { DetailRow("Receiver Bank", it + (h.receiverAccountEnding?.let { e -> " •••• $e" } ?: "")) }
                h.referenceNumber?.let { DetailRow("Reference", it) }
                h.notes?.let { DetailRow("Notes", it) }
                h.relatedEntityType?.let { DetailRow("Linked Module", it) }
                DetailRow("Created", formatDateMillis(h.createdAtMillis, state.prefs.dateFormat, includeTime = true))
                DetailRow("Last Updated", formatDateMillis(h.updatedAtMillis, state.prefs.dateFormat, includeTime = true))
            }

            // Encrypted Receipt Attachments
            WalletoraCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Receipts & Attachments (${attachments.size})", style = MaterialTheme.typography.titleSmall)
                    TextButton(
                        onClick = {
                            viewModel.prepareForExternalSystemFlow()
                            attachLauncher.launch(arrayOf("image/*", "application/pdf"))
                        }
                    ) {
                        Text("+ Attach")
                    }
                }
                if (attachments.isEmpty()) {
                    Text(
                        "Attach payment screenshots, bills, or PDFs. Stored encrypted inside app-private storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    attachments.forEach { att ->
                        val fileExists = viewModel.activeAttachmentStore().exists(att)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (att.mimeType == "application/pdf") {
                                        val tmp = viewModel.activeAttachmentStore().writeTempPreviewFile(att)
                                        if (tmp != null) {
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
                                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, "application/pdf")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching {
                                                viewModel.prepareForExternalSystemFlow()
                                                context.startActivity(openIntent)
                                            }.onFailure { viewModel.showMessage("No PDF viewer app installed", isError = true) }
                                        } else {
                                            viewModel.showMessage("Receipt file is missing on device", isError = true)
                                        }
                                    } else {
                                        previewAttachment = att
                                    }
                                }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Icon(
                                    if (att.mimeType == "application/pdf") Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = if (fileExists) MaterialTheme.colorScheme.primary else semantic.expense,
                                )
                                Column {
                                    Text(att.displayFileName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (fileExists) "${att.sizeBytes / 1024} KB • Encrypted" else "Missing file on storage",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (fileExists) MaterialTheme.colorScheme.onSurfaceVariant else semantic.expense,
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.deleteAttachment(att) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove attachment")
                            }
                        }
                    }
                }
            }

            // Double-entry Postings Audit Accordion
            WalletoraCard(onClick = { showPostingsAudit = !showPostingsAudit }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Double-Entry Ledger Postings (${tx.postings.size})", style = MaterialTheme.typography.titleSmall)
                    Icon(if (showPostingsAudit) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                if (showPostingsAudit) {
                    Spacer(Modifier.height(8.dp))
                    tx.postings.forEach { p ->
                        val accLabel = state.accountsById[p.accountId]?.nickname ?: p.accountId
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("$accLabel (${p.postingRole.name})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                Money.format(p.amountMinor, h.currency, showSign = true, hideAmount = state.prefs.hideBalances),
                                style = WalletoraThemeTokens.numeric.balanceSmall,
                            )
                        }
                    }
                }
            }

            // Action Buttons (Edit, Duplicate, Void/Reverse)
            if (!isVoided) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = { onDuplicateAsDraft(txId) },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Duplicate")
                    }
                }
                OutlinedButton(
                    onClick = { showVoidConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                    shape = RoundedCornerShape(WalletoraRadius.input),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Void / Reverse Transaction")
                }
            }
            Button(
                onClick = { showDeletePermanentlyConfirm = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = semantic.expenseContainer,
                    contentColor = semantic.expense,
                ),
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Delete Permanently")
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDeletePermanentlyConfirm) {
        val txTitle = tx.header.merchantOrRecipient?.takeIf { it.isNotBlank() }
            ?: tx.header.transactionType.displayName
        AlertDialog(
            onDismissRequest = { showDeletePermanentlyConfirm = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("Delete transaction permanently?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Permanently delete '$txTitle' (${Money.format(tx.header.displayAmountMinor, state.prefs.currency)}) recorded on ${formatDateMillis(tx.header.occurredAtMillis, state.prefs.dateFormat)}?"
                    )
                    Text(
                        "Both sides of the double-entry journal, any attached receipt, and linked account/loan/KOKO/bill/savings totals will be updated atomically. This cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.lockState.protectionActive) {
                        Text(
                            "Fingerprint verification will be requested after you approve.",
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
                        showDeletePermanentlyConfirm = false
                        viewModel.verifySensitiveAction(
                            activity = activity,
                            title = "Confirm Permanent Delete",
                            subtitle = "Verify fingerprint to permanently delete '$txTitle'",
                            onApproved = {
                                viewModel.deleteTransactionPermanently(
                                    transactionId = txId,
                                    onSuccess = { onBack() },
                                )
                            },
                        )
                    },
                ) { Text("Approve & Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePermanentlyConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showVoidConfirm) {
        AlertDialog(
            onDismissRequest = { showVoidConfirm = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("Reverse this transaction?") },
            text = {
                Text(
                    "Walletora preserves accounting history by creating an offsetting reversal entry and automatically restoring linked account balances, loans, installments, or bill schedules."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = semantic.expense),
                    onClick = {
                        viewModel.voidTransaction(txId, "Voided from detail view") {
                            showVoidConfirm = false
                        }
                    },
                ) { Text("Reverse") }
            },
            dismissButton = { TextButton(onClick = { showVoidConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showEditDialog) {
        var editSaved by rememberSaveable(tx.header.id, "edit_tx_saved_flag") { mutableStateOf(false) }
        EditTransactionDialog(
            tx = tx,
            state = state,
            sourceAccountId = sourceAccount?.id,
            destAccountId = destAccount?.id,
            formSaved = editSaved,
            onDismiss = { showEditDialog = false },
            onSave = { req ->
                viewModel.editTransaction(
                    request = req,
                    onSuccess = {
                        editSaved = true
                        showEditDialog = false
                        onBack()
                    },
                )
            },
        )
    }

    previewAttachment?.let { att ->
        EncryptedReceiptImageDialog(
            attachment = att,
            viewModel = viewModel,
            onDismiss = { previewAttachment = null },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EditTransactionDialog(
    tx: TransactionWithPostings,
    state: WalletoraUiState,
    sourceAccountId: String?,
    destAccountId: String?,
    formSaved: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (EditTransactionRequest) -> Unit,
) {
    val h = tx.header
    val isLinkedDateOnlyEdit = h.transactionType in setOf(
        TransactionType.LOAN_GIVEN,
        TransactionType.LOAN_RECEIVED,
        TransactionType.LOAN_REPAYMENT_PAID,
        TransactionType.LOAN_REPAYMENT_RECEIVED,
        TransactionType.INSTALLMENT_PURCHASE,
        TransactionType.INSTALLMENT_PAYMENT,
        TransactionType.CREDIT_CARD_REPAYMENT,
        TransactionType.EXISTING_DEBT_SETUP,
        TransactionType.EXISTING_INSTALLMENT_SETUP,
        TransactionType.OPENING_BALANCE,
        TransactionType.BALANCE_ADJUSTMENT,
        TransactionType.SAVINGS_DEPOSIT,
        TransactionType.SAVINGS_WITHDRAWAL,
        TransactionType.SAVINGS_EXPENSE,
    ) || h.paymentMethod == PaymentMethod.FRIEND_PAID
    val canEditLinkedCategory = h.paymentMethod == PaymentMethod.FRIEND_PAID ||
        h.transactionType == TransactionType.SAVINGS_EXPENSE
    val initialAmount = remember(h.id) { Money.formatInputValue(h.displayAmountMinor) }
    val initialMerchant = h.merchantOrRecipient ?: ""
    val initialNotes = h.notes ?: ""
    val initialReference = h.referenceNumber ?: ""
    val initialSourceId = sourceAccountId ?: state.activeAccounts.firstOrNull()?.account?.id

    var amountInput by rememberSaveable(h.id) { mutableStateOf(initialAmount) }
    var merchant by rememberSaveable(h.id) { mutableStateOf(initialMerchant) }
    var notes by rememberSaveable(h.id) { mutableStateOf(initialNotes) }
    var reference by rememberSaveable(h.id) { mutableStateOf(initialReference) }
    var selectedCategoryId by rememberSaveable(h.id) { mutableStateOf(h.categoryId) }
    var selectedSourceId by rememberSaveable(h.id) { mutableStateOf(initialSourceId) }
    var occurredAtMillis by rememberSaveable(h.id, "edit_tx_date") { mutableLongStateOf(h.occurredAtMillis) }

    val parsed = Money.parseToMinorUnits(amountInput)
    val hasUnsavedChanges = amountInput != initialAmount ||
        merchant != initialMerchant ||
        notes != initialNotes ||
        reference != initialReference ||
        selectedCategoryId != h.categoryId ||
        selectedSourceId != initialSourceId ||
        occurredAtMillis != h.occurredAtMillis

    val closeOnce = rememberOneShotClose(onDismiss)

    WalletoraFullScreenFormDialog(
        title = if (isLinkedDateOnlyEdit) "Edit Transaction Date & Notes" else "Edit Transaction",
        subtitle = if (isLinkedDateOnlyEdit) {
            "Updates effective date safely without duplicating payments"
        } else {
            "Audited reversal + updated ledger entry"
        },
        primaryActionLabel = "Save Changes",
        primaryActionEnabled = !state.isSaving &&
            (isLinkedDateOnlyEdit || (parsed is Money.ParseResult.Success && selectedSourceId != null)),
        isSaving = state.isSaving,
        hasUnsavedChanges = hasUnsavedChanges,
        formSaved = formSaved,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            val effectiveAmount = if (isLinkedDateOnlyEdit) {
                h.displayAmountMinor
            } else {
                (parsed as Money.ParseResult.Success).minorUnits
            }
            onSave(
                EditTransactionRequest(
                    originalTransactionId = h.id,
                    newAmountMinor = effectiveAmount,
                    newCategoryId = selectedCategoryId,
                    newPaymentMethod = h.paymentMethod,
                    newSourceAccountId = selectedSourceId ?: sourceAccountId.orEmpty(),
                    newDestinationAccountId = destAccountId,
                    newMerchantOrRecipient = merchant.ifBlank { null },
                    newOccurredAtMillis = occurredAtMillis,
                    newReferenceNumber = reference.ifBlank { null },
                    newNotes = notes.ifBlank { null },
                    allowNegativeBalance = true,
                )
            )
        },
    ) {
        WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
                text = if (isLinkedDateOnlyEdit) {
                    "This ${h.transactionType.displayName} is linked to an account or obligation schedule. You can safely update its effective date, reference, and notes here without changing scheduled due dates or deducting money twice."
                } else {
                    "Editing updates the effective date, amount, account, or details through Walletora's audited ledger without duplicating transactions or deducting money twice."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        WalletoraCard {
            DateAndTimePickerRow(
                label = "Transaction Date",
                dateMillis = occurredAtMillis,
                dateFormat = state.prefs.dateFormat,
                onDateTimeChanged = { occurredAtMillis = it },
            )
        }

        if (!isLinkedDateOnlyEdit) {
            AmountInputField(
                value = amountInput,
                onValueChange = { amountInput = it },
                currency = h.currency,
                errorMessage = (parsed as? Money.ParseResult.Error)?.message,
                imeAction = ImeAction.Next,
            )
            AccountPickerDropdown(
                label = "Account",
                accounts = state.activeAccounts,
                selectedAccountId = selectedSourceId,
                onSelect = { selectedSourceId = it.account.id },
                currency = h.currency,
                hideBalances = state.prefs.hideBalances,
            )
        }
        if (!isLinkedDateOnlyEdit || canEditLinkedCategory) {
            val matchingCategories = remember(state.categories, h.transactionType) {
                when (h.transactionType) {
                    TransactionType.INCOME -> state.categories.filter { !it.isArchived && it.categoryType == CategoryType.INCOME }
                    else -> state.categories.filter { !it.isArchived && it.categoryType == CategoryType.EXPENSE }
                }
            }
            if (matchingCategories.isNotEmpty() && selectedCategoryId != null) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matchingCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) },
                        )
                    }
                }
            }
        }
        WalletoraTextField(
            value = merchant,
            onValueChange = { merchant = it },
            label = "Merchant / Description",
            imeAction = ImeAction.Next,
        )
        WalletoraTextField(
            value = reference,
            onValueChange = { reference = it },
            label = "Reference",
            imeAction = ImeAction.Next,
        )
        WalletoraTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes",
            singleLine = false,
            imeAction = ImeAction.Done,
        )
    }
}

@Composable
fun EncryptedReceiptImageDialog(
    attachment: AttachmentEntity,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, attachment.id) {
        value = withContext(Dispatchers.IO) {
            val bytes = viewModel.activeAttachmentStore().readDecryptedBytes(attachment)
            if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(attachment.displayFileName, maxLines = 1) },
        text = {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = attachment.displayFileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Text("Receipt image unavailable or missing from private storage.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
