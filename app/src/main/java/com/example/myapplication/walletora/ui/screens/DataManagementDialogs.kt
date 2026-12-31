package com.example.myapplication.walletora.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.backup.DataResetSummary
import com.example.myapplication.walletora.domain.model.WorkspaceMode
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.*
import com.example.myapplication.walletora.ui.theme.*
import java.time.LocalDate

/**
 * Full-screen scrollable confirmation workflow for selective Reset Financial Data:
 * - Shows exact record counts across Personal financial tables & encrypted receipts.
 * - Offers optional pre-reset encrypted backup; if requested and fails, blocks reset until resolved.
 * - Requires exact typed `RESET` confirmation + explicit dialog + fresh fingerprint auth when active.
 * - Preserves preferences, theme, profile, security policy, custom categories, and repaired templates.
 */
@Composable
fun ResetFinancialDataDialog(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onResetComplete: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val activity = LocalContext.current.findFragmentActivity()

    var summary by remember { mutableStateOf<DataResetSummary?>(null) }
    var confirmText by rememberSaveable("reset_fin_confirm") { mutableStateOf("") }
    var showFinalConfirm by rememberSaveable("reset_fin_final") { mutableStateOf(false) }
    var formSaved by rememberSaveable("reset_fin_saved") { mutableStateOf(false) }

    // Pre-reset backup opportunity state — if requested and failed, blocks reset until resolved!
    var pendingBackupUriString by rememberSaveable("reset_fin_bk_uri") { mutableStateOf<String?>(null) }
    var backupSucceeded by rememberSaveable("reset_fin_bk_ok") { mutableStateOf(false) }
    var backupError by rememberSaveable("reset_fin_bk_err") { mutableStateOf<String?>(null) }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            pendingBackupUriString = uri.toString()
            backupError = null
        }
    }

    LaunchedEffect(Unit) {
        summary = viewModel.inspectPersonalResetSummary()
    }

    val closeOnce = rememberOneShotClose(onDismiss)
    val doneOnce = rememberOneShotClose(onResetComplete)
    val typedValid = confirmText.trim() == "RESET"
    val backupBlocked = backupError != null

    WalletoraFullScreenFormDialog(
        title = "Reset Financial Data",
        subtitle = "Clears records while keeping preferences & security",
        primaryActionLabel = "Reset Financial Data",
        primaryActionEnabled = typedValid && !backupBlocked && !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = confirmText.isNotEmpty(),
        formSaved = formSaved,
        isDestructivePrimary = true,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            if (typedValid && !backupBlocked) {
                showFinalConfirm = true
            }
        },
    ) {
        WalletoraCard(
            containerColor = semantic.expenseContainer,
            borderColor = semantic.expense.copy(alpha = 0.4f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = semantic.expense)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "This action permanently removes your financial records while keeping your Walletora preferences and security settings.",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.expense,
                    )
                    Text(
                        "Your default Cash Wallet will be reinitialized to 0.00. Separately exported backup files will not be deleted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense,
                    )
                }
            }
        }

        // Affected records summary
        WalletoraCard {
            Text("Personal Financial Records to be Removed", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            val s = summary
            if (s == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                ImpactRow("Accounts (bank, wallet, credit)", "${s.userAccountCount}")
                ImpactRow("Posted Transactions", "${s.postedTransactionCount}")
                ImpactRow("Linked Cards", "${s.cardCount}")
                ImpactRow("Loans", "${s.loanCount}")
                ImpactRow("KOKO & Installment Plans", "${s.installmentPlanCount}")
                ImpactRow("Recurring Bills & Schedules", "${s.recurringBillCount}")
                ImpactRow("Budgets", "${s.budgetCount}")
                ImpactRow("Savings Goals", "${s.savingsGoalCount}")
                ImpactRow("Saved Recipients", "${s.recipientCount}")
                ImpactRow("Encrypted Receipt Attachments", "${s.attachmentCount}")
            }
        }

        // Preserved items clarity
        WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Text("What Stays Safely Preserved", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "• Electric Indigo Light/Dark/System theme & display preferences\n• Display name, currency, and date format\n• Fingerprint protection & security settings\n• Custom categories and independent expense templates (stale account links cleared)\n• External encrypted backup files",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Optional encrypted backup before reset
        WalletoraCard {
            Text("Recommended: Save an Encrypted Backup First", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Create a password-protected `.walletora` backup before clearing your financial records.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    viewModel.prepareForExternalSystemFlow()
                    backupLauncher.launch("walletora_pre_reset_${LocalDate.now()}.walletora")
                },
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (backupSucceeded) "Backup Saved — Create Another" else "Create Encrypted Backup")
            }
            if (backupSucceeded) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Pre-reset encrypted backup saved successfully.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.income,
                    fontWeight = FontWeight.Medium,
                )
            }
            backupError?.let { err ->
                Spacer(Modifier.height(6.dp))
                Text(
                    "Backup failed: $err. Resolve or retry backup before proceeding with reset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.expense,
                )
                TextButton(onClick = { backupError = null }) {
                    Text("Dismiss backup error & continue without backup")
                }
            }
        }

        // Typed RESET confirmation
        WalletoraCard {
            Text(
                "Type RESET in capital letters to continue.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(8.dp))
            WalletoraTextField(
                value = confirmText,
                onValueChange = { confirmText = it },
                label = "Type RESET to confirm",
                capitalization = KeyboardCapitalization.Characters,
                errorMessage = if (confirmText.isNotBlank() && !typedValid) "Enter exact word RESET in uppercase" else null,
                imeAction = ImeAction.Done,
            )
            if (state.lockState.protectionActive) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Fresh fingerprint authentication will be required before erasing your financial data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    // Pre-reset backup password modal
    pendingBackupUriString?.let { uriStr ->
        PreResetBackupPasswordDialog(
            uri = Uri.parse(uriStr),
            state = state,
            viewModel = viewModel,
            onDismiss = { pendingBackupUriString = null },
            onBackupSuccess = {
                pendingBackupUriString = null
                backupSucceeded = true
                backupError = null
            },
            onBackupFailure = { err ->
                pendingBackupUriString = null
                backupError = err
            },
        )
    }

    if (showFinalConfirm) {
        AlertDialog(
            onDismissRequest = { showFinalConfirm = false },
            title = { Text("Confirm Financial Data Reset") },
            text = {
                Text(
                    "All Personal financial accounts, transactions, loans, KOKO plans, bills, budgets, goals, and encrypted receipts will be permanently removed, and your Cash Wallet will be reset to 0.00. Preferences and security settings will be preserved."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        showFinalConfirm = false
                        viewModel.verifySensitiveAction(
                            activity = activity,
                            title = "Confirm Financial Data Reset",
                            subtitle = "Verify fingerprint to clear all Personal financial records",
                            onApproved = {
                                viewModel.resetFinancialDataOnly(
                                    onDone = {
                                        formSaved = true
                                        doneOnce()
                                    },
                                )
                            },
                        )
                    },
                ) { Text("Confirm Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showFinalConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Full-screen Factory Reset workflow:
 * - Removes ALL financial records, private receipts, custom categories/presets, user profile,
 *   preferences, onboarding state, AND Practice Mode data.
 * - Offers explicit backup opportunity (aborts if backup fails until resolved).
 * - Requires typing exact `RESET WALLETORA` + Final Confirmation dialog + fresh fingerprint auth.
 * - Reopens cleanly into Onboarding with default Electric Indigo theme & healthy Keystore DB key.
 */
@Composable
fun FactoryResetDialog(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onFactoryResetComplete: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val activity = LocalContext.current.findFragmentActivity()

    var personalSummary by remember { mutableStateOf<DataResetSummary?>(null) }
    var practiceSummary by remember { mutableStateOf<DataResetSummary?>(null) }
    var confirmText by rememberSaveable("factory_confirm") { mutableStateOf("") }
    var showFinalConfirm by rememberSaveable("factory_final") { mutableStateOf(false) }
    var formSaved by rememberSaveable("factory_saved") { mutableStateOf(false) }

    var pendingBackupUriString by rememberSaveable("factory_bk_uri") { mutableStateOf<String?>(null) }
    var backupSucceeded by rememberSaveable("factory_bk_ok") { mutableStateOf(false) }
    var backupError by rememberSaveable("factory_bk_err") { mutableStateOf<String?>(null) }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            pendingBackupUriString = uri.toString()
            backupError = null
        }
    }

    LaunchedEffect(Unit) {
        personalSummary = viewModel.inspectPersonalResetSummary()
        practiceSummary = viewModel.inspectPracticeResetSummary()
    }

    val closeOnce = rememberOneShotClose(onDismiss)
    val doneOnce = rememberOneShotClose(onFactoryResetComplete)
    val typedValid = confirmText.trim() == "RESET WALLETORA"
    val backupBlocked = backupError != null

    WalletoraFullScreenFormDialog(
        title = "Factory Reset Walletora",
        subtitle = "Restore initial installation-like state",
        primaryActionLabel = "Continue to Final Confirmation",
        primaryActionEnabled = typedValid && !backupBlocked && !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = confirmText.isNotEmpty(),
        formSaved = formSaved,
        isDestructivePrimary = true,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            if (typedValid && !backupBlocked) {
                showFinalConfirm = true
            }
        },
    ) {
        WalletoraCard(
            containerColor = semantic.expenseContainer,
            borderColor = semantic.expense.copy(alpha = 0.45f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = semantic.expense)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Factory Reset removes ALL local Walletora data and returns to onboarding.",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.expense,
                    )
                    Text(
                        "Removes: all Personal financial records, encrypted receipts, custom categories & presets, user profile, theme & app preferences, onboarding completion, and Practice Mode data.\n\nPreserves: Walletora installation and separately exported external backup files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense,
                    )
                }
            }
        }

        WalletoraCard {
            Text("Local Data Scope", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            personalSummary?.let { p ->
                ImpactRow("Personal Accounts / Transactions", "${p.userAccountCount} / ${p.postedTransactionCount}")
                ImpactRow("Personal Receipts", "${p.attachmentCount}")
            }
            practiceSummary?.let { pr ->
                ImpactRow("Practice Mode Accounts / Transactions", "${pr.userAccountCount} / ${pr.postedTransactionCount}")
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Storage note: A standard application reset clears Walletora's local databases and private files, but cannot guarantee physical flash-storage erasure of historical device blocks.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        WalletoraCard {
            Text("Explicit Backup Opportunity", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Save an encrypted external backup of your Personal Workspace before factory resetting Walletora.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    viewModel.prepareForExternalSystemFlow()
                    backupLauncher.launch("walletora_factory_backup_${LocalDate.now()}.walletora")
                },
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (backupSucceeded) "Backup Saved — Create Another" else "Create Encrypted Backup")
            }
            if (backupSucceeded) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Encrypted backup saved successfully.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.income,
                    fontWeight = FontWeight.Medium,
                )
            }
            backupError?.let { err ->
                Spacer(Modifier.height(6.dp))
                Text(
                    "Backup failed: $err. Resolve before factory resetting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.expense,
                )
                TextButton(onClick = { backupError = null }) {
                    Text("Dismiss backup error & continue without backup")
                }
            }
        }

        WalletoraCard {
            Text(
                "Type RESET WALLETORA in capital letters below.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(8.dp))
            WalletoraTextField(
                value = confirmText,
                onValueChange = { confirmText = it },
                label = "Type RESET WALLETORA",
                capitalization = KeyboardCapitalization.Characters,
                errorMessage = if (confirmText.isNotBlank() && !typedValid) "Enter exact phrase RESET WALLETORA in uppercase" else null,
                imeAction = ImeAction.Done,
            )
            if (state.lockState.protectionActive) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Fresh fingerprint verification will be required on final confirmation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    pendingBackupUriString?.let { uriStr ->
        PreResetBackupPasswordDialog(
            uri = Uri.parse(uriStr),
            state = state,
            viewModel = viewModel,
            onDismiss = { pendingBackupUriString = null },
            onBackupSuccess = {
                pendingBackupUriString = null
                backupSucceeded = true
                backupError = null
            },
            onBackupFailure = { err ->
                pendingBackupUriString = null
                backupError = err
            },
        )
    }

    if (showFinalConfirm) {
        AlertDialog(
            onDismissRequest = { showFinalConfirm = false },
            title = { Text("Final Confirmation: Factory Reset?") },
            text = {
                Text(
                    "This permanently erases all local Personal and Practice data, custom categories, profile, and settings, then reopens Walletora onboarding with default Electric Indigo settings. This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        showFinalConfirm = false
                        viewModel.verifySensitiveAction(
                            activity = activity,
                            title = "Confirm Factory Reset",
                            subtitle = "Verify fingerprint to factory reset Walletora",
                            onApproved = {
                                viewModel.factoryResetWalletora(
                                    onDone = {
                                        formSaved = true
                                        doneOnce()
                                    },
                                )
                            },
                        )
                    },
                ) { Text("Factory Reset Now") }
            },
            dismissButton = {
                TextButton(onClick = { showFinalConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Isolated Practice Mode management screen allowing users to safely test every Walletora
 * workflow in a physically separate encrypted SQLCipher database and attachment directory.
 */
@Composable
fun PracticeModeManagementDialog(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onWorkspaceSwitched: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    var practiceSummary by remember { mutableStateOf<DataResetSummary?>(null) }
    var showClearConfirm by rememberSaveable("practice_clear_confirm") { mutableStateOf(false) }

    LaunchedEffect(state.workspaceMode, state.accounts.size, state.postedTransactions.size) {
        practiceSummary = viewModel.inspectPracticeResetSummary()
    }

    val closeOnce = rememberOneShotClose(onDismiss)

    WalletoraFullScreenFormDialog(
        title = "Practice Mode",
        subtitle = "Physically isolated test environment",
        primaryActionLabel = if (state.isPracticeMode) "Exit Practice Mode" else "Enable Practice Mode",
        primaryActionEnabled = !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = false,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            if (state.isPracticeMode) {
                viewModel.exitPracticeMode {
                    closeOnce()
                    onWorkspaceSwitched()
                }
            } else {
                viewModel.enterPracticeMode(loadSampleIfEmpty = false) {
                    closeOnce()
                    onWorkspaceSwitched()
                }
            }
        },
    ) {
        WalletoraCard(
            containerColor = if (state.isPracticeMode) semantic.warningContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isPracticeMode) "Currently in Practice Mode" else "Currently in Personal Workspace",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.isPracticeMode) semantic.warning else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (state.isPracticeMode) {
                            "Your real financial records are completely untouched in your Personal Workspace."
                        } else {
                            "Switch to Practice Mode to test accounts, expenses, KOKO plans, loans, adjustments, and deletions safely."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isPracticeMode) semantic.warning else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                StatusPill(
                    text = if (state.isPracticeMode) "PRACTICE" else "PERSONAL",
                    containerColor = if (state.isPracticeMode) semantic.warning else MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }

        WalletoraCard {
            Text("Strict Workspace Isolation", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "• Physically separate encrypted SQLCipher database (`walletora_practice_ledger.db`)\n• Isolated encrypted receipt storage (`attachments_practice/`)\n• Sample data is ONLY generated inside Practice Mode — never in your Personal Workspace\n• Personal encrypted backups exclude Practice Mode records automatically\n• Background payment reminders only monitor your Personal Workspace",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        WalletoraCard {
            Text("Practice Workspace Data", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            practiceSummary?.let { pr ->
                ImpactRow("Practice Accounts", "${pr.userAccountCount}")
                ImpactRow("Practice Transactions", "${pr.postedTransactionCount}")
                ImpactRow("Practice KOKO / Loans / Bills", "${pr.installmentPlanCount} / ${pr.loanCount} / ${pr.recurringBillCount}")
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    viewModel.loadPracticeSampleData {
                        closeOnce()
                        onWorkspaceSwitched()
                    }
                },
                enabled = !state.isSaving,
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Load Sample Data (Practice Only)")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showClearConfirm = true },
                enabled = !state.isSaving,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                shape = RoundedCornerShape(WalletoraRadius.input),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear Practice Data")
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Practice Mode data?") },
            text = {
                Text(
                    "All demo accounts, sample transactions, loans, KOKO plans, bills, budgets, goals, and receipts in Practice Mode will be removed. Your Personal Workspace financial records will NOT be affected."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearPracticeData()
                    },
                ) { Text("Clear Practice Data") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Full-screen confirmation workflow to permanently delete ALL transaction history in the active
 * workspace while preserving every user Account (reset to LKR 0.00), Cards, Categories, Theme,
 * Preferences, and Security settings.
 * Requires typed `DELETE` + final user approval + fresh fingerprint verification when active.
 */
@Composable
fun ClearAllHistoryConfirmationDialog(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onCleared: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val activity = LocalContext.current.findFragmentActivity()
    val txCount = state.visibleTransactions.size
    val accountCount = state.accounts.size
    val receiptCount = state.attachments.size

    var confirmText by rememberSaveable("clear_all_hist_confirm") { mutableStateOf("") }
    var showFinalApprove by rememberSaveable("clear_all_hist_final") { mutableStateOf(false) }
    var formSaved by rememberSaveable("clear_all_hist_saved") { mutableStateOf(false) }

    val closeOnce = rememberOneShotClose(onDismiss)
    val clearedOnce = rememberOneShotClose(onCleared)
    val typedValid = confirmText.trim() == "DELETE"

    WalletoraFullScreenFormDialog(
        title = "Clear All History?",
        subtitle = if (state.isPracticeMode) "Practice Mode workspace only" else "All transactions in active workspace",
        primaryActionLabel = "Clear All History",
        primaryActionEnabled = typedValid && !state.isSaving,
        isSaving = state.isSaving,
        hasUnsavedChanges = confirmText.isNotEmpty(),
        formSaved = formSaved,
        isDestructivePrimary = true,
        onDismissConfirmed = closeOnce,
        onPrimaryAction = {
            if (typedValid) {
                showFinalApprove = true
            }
        },
    ) {
        WalletoraCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = semantic.expenseContainer,
            borderColor = semantic.expense.copy(alpha = 0.4f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = semantic.expense)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "This permanently deletes every recorded transaction and receipt in this workspace.",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.expense,
                    )
                    Text(
                        "Your bank accounts, Cash Wallet, linked cards, categories, theme, and security settings stay intact — all account balances reset to ${com.example.myapplication.walletora.domain.model.Money.format(0L, state.prefs.currency)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense,
                    )
                }
            }
        }

        WalletoraCard(modifier = Modifier.fillMaxWidth()) {
            Text("Impact Summary", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            ImpactRow("Transactions to Delete", "$txCount", valueColor = semantic.expense, bold = true)
            ImpactRow("Accounts Reset to 0.00", "$accountCount")
            ImpactRow("Encrypted Receipts to Delete", "$receiptCount")
        }

        WalletoraCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Type DELETE in capital letters below to approve clearing transaction history.",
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

    if (showFinalApprove) {
        AlertDialog(
            onDismissRequest = { showFinalApprove = false },
            title = { Text("Approve Clear All History?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Permanently delete $txCount transaction(s) and reset all $accountCount account(s) to ${com.example.myapplication.walletora.domain.model.Money.format(0L, state.prefs.currency)}? This cannot be undone."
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
                            title = "Confirm Clear Transaction History",
                            subtitle = "Verify fingerprint to permanently clear all transaction history",
                            onApproved = {
                                viewModel.clearAllTransactionHistory(
                                    onSuccess = {
                                        formSaved = true
                                        clearedOnce()
                                    },
                                )
                            },
                        )
                    },
                ) { Text("Approve & Clear History") }
            },
            dismissButton = {
                TextButton(onClick = { showFinalApprove = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PreResetBackupPasswordDialog(
    uri: Uri,
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onDismiss: () -> Unit,
    onBackupSuccess: () -> Unit,
    onBackupFailure: (String) -> Unit,
) {
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    WalletoraFullScreenFormDialog(
        title = "Encrypt Personal Backup",
        subtitle = "Save before resetting",
        primaryActionLabel = "Encrypt & Save Backup",
        primaryActionEnabled = !state.isSaving && pw1.isNotEmpty() && pw2.isNotEmpty(),
        isSaving = state.isSaving,
        hasUnsavedChanges = pw1.isNotEmpty() || pw2.isNotEmpty(),
        onDismissConfirmed = onDismiss,
        onPrimaryAction = {
            if (pw1.length < 6) {
                err = "Use at least 6 characters"
                return@WalletoraFullScreenFormDialog
            }
            if (pw1 != pw2) {
                err = "Passwords do not match"
                return@WalletoraFullScreenFormDialog
            }
            viewModel.exportEncryptedBackup(
                uri = uri,
                password = pw1,
                targetMode = WorkspaceMode.PERSONAL,
                onDone = onBackupSuccess,
                onError = onBackupFailure,
            )
        },
    ) {
        Text(
            "This backup encrypts your Personal Workspace using AES-256-GCM + PBKDF2-HMAC-SHA256 (excluding Practice Mode records). Remember your password safely.",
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
            label = "Confirm backup password",
            keyboardType = KeyboardType.Password,
            capitalization = KeyboardCapitalization.None,
            visualTransformation = PasswordVisualTransformation(),
            errorMessage = err,
            imeAction = ImeAction.Done,
        )
    }
}
