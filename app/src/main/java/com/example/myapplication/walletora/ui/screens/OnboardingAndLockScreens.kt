package com.example.myapplication.walletora.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.myapplication.R
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.security.AppLockState
import com.example.myapplication.walletora.security.LockFeedbackKind
import com.example.myapplication.walletora.security.LockMode
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.AmountInputField
import com.example.myapplication.walletora.ui.components.LocalDatePickerButton
import com.example.myapplication.walletora.ui.components.WalletoraCard
import com.example.myapplication.walletora.ui.components.WalletoraTextField
import java.time.LocalDate
import com.example.myapplication.walletora.ui.theme.WalletoraBrandColors
import com.example.myapplication.walletora.ui.theme.WalletoraRadius
import com.example.myapplication.walletora.ui.theme.WalletoraSpacing
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens

@Composable
fun OnboardingScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onFinished: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var selectedThemeName by rememberSaveable { mutableStateOf(state.prefs.themeMode.name) }
    val todayEpochDay = remember { LocalDate.now().toEpochDay() }
    var cashBalanceInput by rememberSaveable { mutableStateOf("") }
    var cashOpeningEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var addFirstBank by rememberSaveable { mutableStateOf(false) }
    var selectedBankCode by rememberSaveable { mutableStateOf(WalletoraPresets.sriLankanBanks.first().shortCode) }
    var customBankName by rememberSaveable { mutableStateOf("") }
    var bankNickname by rememberSaveable { mutableStateOf("Primary Savings") }
    var bankAccountTypeName by rememberSaveable { mutableStateOf(AccountType.SAVINGS.name) }
    var bankBalanceInput by rememberSaveable { mutableStateOf("") }
    var bankOpeningEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var bankLastFour by rememberSaveable { mutableStateOf("") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val cashOpeningDate = remember(cashOpeningEpochDay) { LocalDate.ofEpochDay(cashOpeningEpochDay) }
    val bankOpeningDate = remember(bankOpeningEpochDay) { LocalDate.ofEpochDay(bankOpeningEpochDay) }

    val selectedTheme = runCatching { ThemeMode.valueOf(selectedThemeName) }.getOrDefault(state.prefs.themeMode)
    val selectedBankPreset = WalletoraPresets.sriLankanBanks.find { it.shortCode == selectedBankCode }
        ?: WalletoraPresets.sriLankanBanks.first()
    val bankAccountType = runCatching { AccountType.valueOf(bankAccountTypeName) }.getOrDefault(AccountType.SAVINGS)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars.union(WindowInsets.navigationBars).union(WindowInsets.ime),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    })
                }
                .padding(horizontal = WalletoraSpacing.lg, vertical = WalletoraSpacing.md),
        ) {
            // Top bar with progress indicators and Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { idx ->
                        val active = idx <= step
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (idx == step) 28.dp else 10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                        )
                    }
                }
                TextButton(
                    onClick = { viewModel.skipOnboarding(onFinished) },
                    enabled = !state.isSaving,
                ) {
                    Text("Skip")
                }
            }

            Spacer(Modifier.height(WalletoraSpacing.md))

            if (step < 3) {
                val slide = when (step) {
                    0 -> OnboardingSlide(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        badge = "WALLETORA",
                        title = "Your money.\nYour control.",
                        body = "Track bank accounts, physical cash, expenses, loans, KOKO installments, and recurring bills through one accurate financial ledger.",
                        highlights = listOf(
                            "Designed around Sri Lankan Rupees (LKR) and local banks",
                            "Starts cleanly at zero — never fabricated demo balances",
                            "Balances reflect your manually recorded ledger",
                        ),
                    )
                    1 -> OnboardingSlide(
                        icon = Icons.Rounded.Insights,
                        badge = "ONE UNIFIED LEDGER",
                        title = "Know what is truly\nsafe to spend",
                        body = "Every ATM withdrawal, debit card payment, online transfer, loan, and KOKO installment updates your complete financial picture accurately.",
                        highlights = listOf(
                            "ATM withdrawals & internal transfers never inflate expenses",
                            "Credit card limits and receivables stay separate from cash",
                            "Instant safe-to-spend estimates after upcoming bills",
                        ),
                    )
                    else -> OnboardingSlide(
                        icon = Icons.Rounded.VerifiedUser,
                        badge = "PRIVATE & OFFLINE-FIRST",
                        title = "100% local storage.\nZero tracking.",
                        body = "Walletora works completely offline with no sign-up, no ads, no analytics, and no banking passwords required.",
                        highlights = listOf(
                            "Encrypted local database backed by Android Keystore",
                            "Password-protected portable encrypted backups",
                            "Automatic fingerprint protection on supported devices & screenshot privacy",
                        ),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(WalletoraBrandColors.ElectricIndigo),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = slide.icon,
                            contentDescription = null,
                            tint = WalletoraBrandColors.IndigoAccent,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Spacer(Modifier.height(WalletoraSpacing.lg))
                    Text(
                        text = slide.badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(WalletoraSpacing.xs))
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(WalletoraSpacing.sm))
                    Text(
                        text = slide.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(WalletoraSpacing.lg))
                    WalletoraCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            slide.highlights.forEach { bullet ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = bullet,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WalletoraSpacing.sm),
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step-- },
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier.height(52.dp),
                        ) {
                            Text("Back")
                        }
                    }
                    Button(
                        onClick = { step++ },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) {
                        Text(if (step == 2) "Set Up Walletora" else "Continue")
                    }
                }
            } else {
                // Step 3: Initial Personal Setup
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
                ) {
                    Text(
                        text = "Personalize your ledger",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Everything below is optional and stored only on this device. Your Cash Wallet starts at LKR 0.00 unless you enter an opening balance.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    WalletoraTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = "Display name (optional)",
                        placeholder = "e.g., Shehan",
                        imeAction = ImeAction.Next,
                    )

                    // Theme selection
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = selectedTheme == mode,
                                    onClick = {
                                        selectedThemeName = mode.name
                                        viewModel.updateThemeMode(mode)
                                    },
                                    label = { Text(mode.displayName) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Initial Physical Cash Wallet
                    WalletoraCard {
                        Text("Physical Cash Wallet (LKR)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Leave blank to start at LKR 0.00.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        AmountInputField(
                            value = cashBalanceInput,
                            onValueChange = {
                                cashBalanceInput = it
                                validationError = null
                            },
                            label = "Opening physical cash (optional)",
                        )
                        if (cashBalanceInput.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            LocalDatePickerButton(
                                label = "Cash Opening Balance Date",
                                selectedDate = cashOpeningDate,
                                dateFormat = state.prefs.dateFormat,
                                allowFutureDates = false,
                                showQuickChips = true,
                                onDateSelected = { cashOpeningEpochDay = it.toEpochDay() },
                            )
                        }
                    }

                    // Optional First Bank Account
                    WalletoraCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Add your first bank account", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "You can add unlimited accounts anytime later.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = addFirstBank, onCheckedChange = { addFirstBank = it })
                        }

                        if (addFirstBank) {
                            Spacer(Modifier.height(12.dp))
                            var bankExpanded by remember { mutableStateOf(false) }
                            @OptIn(ExperimentalMaterial3Api::class)
                            ExposedDropdownMenuBox(
                                expanded = bankExpanded,
                                onExpandedChange = { bankExpanded = !bankExpanded },
                            ) {
                                OutlinedTextField(
                                    value = selectedBankPreset.name,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Bank") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankExpanded) },
                                    shape = RoundedCornerShape(WalletoraRadius.input),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(
                                    expanded = bankExpanded,
                                    onDismissRequest = { bankExpanded = false },
                                ) {
                                    WalletoraPresets.sriLankanBanks.forEach { preset ->
                                        DropdownMenuItem(
                                            text = { Text(preset.name) },
                                            onClick = {
                                                selectedBankCode = preset.shortCode
                                                bankExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                            if (selectedBankPreset.shortCode == "BANK") {
                                Spacer(Modifier.height(8.dp))
                                WalletoraTextField(
                                    value = customBankName,
                                    onValueChange = { customBankName = it },
                                    label = "Custom bank name",
                                    imeAction = ImeAction.Next,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            WalletoraTextField(
                                value = bankNickname,
                                onValueChange = { bankNickname = it },
                                label = "Account nickname",
                                imeAction = ImeAction.Next,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(AccountType.SAVINGS, AccountType.CURRENT, AccountType.DIGITAL_WALLET).forEach { t ->
                                    FilterChip(
                                        selected = bankAccountType == t,
                                        onClick = { bankAccountTypeName = t.name },
                                        label = { Text(t.displayName.removeSuffix(" Account")) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            AmountInputField(
                                value = bankBalanceInput,
                                onValueChange = {
                                    bankBalanceInput = it
                                    validationError = null
                                },
                                label = "Opening balance (optional)",
                                imeAction = ImeAction.Next,
                            )
                            Spacer(Modifier.height(10.dp))
                            LocalDatePickerButton(
                                label = "Opening Balance Date",
                                selectedDate = bankOpeningDate,
                                dateFormat = state.prefs.dateFormat,
                                allowFutureDates = false,
                                showQuickChips = true,
                                onDateSelected = { bankOpeningEpochDay = it.toEpochDay() },
                            )
                            Spacer(Modifier.height(8.dp))
                            WalletoraTextField(
                                value = bankLastFour,
                                onValueChange = { bankLastFour = it.filter(Char::isDigit).take(4) },
                                label = "Last 4 digits (optional — never full number)",
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            )
                        }
                    }

                    if (validationError != null) {
                        Text(
                            text = validationError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                }

                Spacer(Modifier.height(WalletoraSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WalletoraSpacing.sm),
                ) {
                    OutlinedButton(
                        onClick = { step-- },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Text("Back")
                    }
                    Button(
                        enabled = !state.isSaving,
                        onClick = {
                            val cashMinor = if (cashBalanceInput.isBlank()) {
                                0L
                            } else {
                                when (val p = Money.parseToMinorUnits(cashBalanceInput, allowZero = true)) {
                                    is Money.ParseResult.Success -> p.minorUnits
                                    is Money.ParseResult.Error -> {
                                        validationError = "Cash Wallet: ${p.message}"
                                        return@Button
                                    }
                                }
                            }

                            var bankReq: CreateAccountRequest? = null
                            if (addFirstBank) {
                                val resolvedBank = if (selectedBankPreset.shortCode == "BANK") {
                                    customBankName.trim()
                                } else {
                                    selectedBankPreset.name
                                }
                                if (resolvedBank.isBlank() || bankNickname.isBlank()) {
                                    validationError = "Enter bank name and account nickname."
                                    return@Button
                                }
                                val bankMinor = if (bankBalanceInput.isBlank()) {
                                    0L
                                } else {
                                    when (val p = Money.parseToMinorUnits(bankBalanceInput, allowZero = true)) {
                                        is Money.ParseResult.Success -> p.minorUnits
                                        is Money.ParseResult.Error -> {
                                            validationError = "Bank balance: ${p.message}"
                                            return@Button
                                        }
                                    }
                                }
                                bankReq = CreateAccountRequest(
                                    bankName = resolvedBank,
                                    nickname = bankNickname.trim(),
                                    accountType = bankAccountType,
                                    openingBalanceMinor = bankMinor,
                                    openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(bankOpeningDate),
                                    currency = Money.DEFAULT_CURRENCY,
                                    maskedAccountEnding = bankLastFour.ifBlank { null },
                                    colorHex = selectedBankPreset.defaultColorHex,
                                )
                            }

                            viewModel.completeOnboarding(
                                displayName = displayName,
                                currency = Money.DEFAULT_CURRENCY,
                                themeMode = selectedTheme,
                                initialCashBalanceMinor = cashMinor,
                                firstBankRequest = bankReq,
                                initialCashOpeningDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(cashOpeningDate),
                                onComplete = onFinished,
                            )
                        },
                        shape = RoundedCornerShape(WalletoraRadius.input),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) {
                        Text(if (state.isSaving) "Preparing..." else "Start Using Walletora")
                    }
                }
            }
        }
    }
}

private data class OnboardingSlide(
    val icon: ImageVector,
    val badge: String,
    val title: String,
    val body: String,
    val highlights: List<String>,
)

/**
 * Branded Walletora conditional fingerprint lock screen.
 *
 * - Never displays financial balances or ledger data before verified biometric success.
 * - Never offers PIN, pattern, password, or face recognition fallback buttons.
 * - Triggers native Android BiometricPrompt once per lock session (never loops on recomposition).
 * - Preserves active forms and navigation destination underneath via non-destructive overlay.
 */
@Composable
fun FingerprintLockScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lockState = state.lockState

    // Move task to background on Back press — never allow Back to bypass active fingerprint lock
    BackHandler(enabled = true) {
        activity?.moveTaskToBack(true)
    }

    // Automatically request native fingerprint authentication once per distinct lock session
    LaunchedEffect(lockState.lockSessionId, lockState.lockMode) {
        if (
            activity != null &&
            lockState.lockMode == LockMode.LOCKED_FINGERPRINT_REQUIRED &&
            lockState.feedbackKind == LockFeedbackKind.NONE
        ) {
            viewModel.container.appLockManager.promptFingerprintAuthentication(activity)
        }
    }

    FingerprintLockContent(
        lockState = lockState,
        onUnlockClick = {
            if (activity != null) {
                viewModel.container.appLockManager.promptFingerprintAuthentication(activity, userInitiated = true)
            }
        },
        onOpenSecuritySettings = {
            val enrollIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                    putExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.BIOMETRIC_STRONG,
                    )
                }
            } else {
                Intent(Settings.ACTION_SECURITY_SETTINGS)
            }
            runCatching { context.startActivity(enrollIntent) }
                .onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                }
        },
        onCheckStatusAgain = {
            val cap = viewModel.recheckFingerprintStatus()
            if (cap == com.example.myapplication.walletora.security.FingerprintCapabilityStatus.AVAILABLE && activity != null) {
                viewModel.container.appLockManager.promptFingerprintAuthentication(activity, userInitiated = true)
            }
        },
    )
}

@Composable
fun FingerprintLockContent(
    lockState: AppLockState,
    onUnlockClick: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onCheckStatusAgain: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val isEnrollmentRemoved = lockState.lockMode == LockMode.LOCKED_ENROLLMENT_REMOVED
    val isHardwareError = lockState.lockMode == LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR
    val isWarningFeedback = lockState.feedbackKind in setOf(
        LockFeedbackKind.FAILED_ATTEMPT,
        LockFeedbackKind.TEMPORARY_LOCKOUT,
        LockFeedbackKind.PERMANENT_LOCKOUT,
        LockFeedbackKind.HARDWARE_UNAVAILABLE,
        LockFeedbackKind.ENROLLMENT_REMOVED,
    )

    // Consume all pointer interactions so nothing underneath the lock overlay can ever be clicked
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WalletoraSpacing.lg, vertical = WalletoraSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Brand Header: Original Walletora Logo + App Name + Tagline
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = WalletoraSpacing.lg),
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(WalletoraBrandColors.ElectricIndigo)
                        .border(
                            width = 1.dp,
                            color = WalletoraBrandColors.IndigoAccent.copy(alpha = 0.40f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_walletora_splash),
                        contentDescription = "Walletora logo",
                        modifier = Modifier.size(56.dp),
                    )
                }
                Spacer(Modifier.height(WalletoraSpacing.md))
                Text(
                    text = "Walletora",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Your money. Your control.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Center Authentication Card
            WalletoraCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = WalletoraSpacing.lg),
                contentPadding = PaddingValues(WalletoraSpacing.lg),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val iconContainerColor = when {
                        isEnrollmentRemoved -> semantic.expenseContainer
                        isHardwareError -> semantic.warningContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                    val iconTintColor = when {
                        isEnrollmentRemoved -> semantic.expense
                        isHardwareError -> semantic.warning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val centerIcon = when {
                        isEnrollmentRemoved -> Icons.Rounded.GppMaybe
                        isHardwareError -> Icons.Rounded.SensorsOff
                        else -> Icons.Rounded.Fingerprint
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(iconContainerColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = centerIcon,
                            contentDescription = if (isEnrollmentRemoved) "Fingerprint enrollment required" else "Fingerprint sensor",
                            tint = iconTintColor,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    Spacer(Modifier.height(WalletoraSpacing.md))

                    Text(
                        text = if (isEnrollmentRemoved) "Fingerprint enrollment required" else "Welcome back",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = when {
                            isEnrollmentRemoved ->
                                "Fingerprint protection was previously activated, but no eligible fingerprint is currently enrolled on this device. Re-enroll a fingerprint in Android Settings to unlock Walletora."
                            isHardwareError ->
                                "The fingerprint sensor is temporarily unavailable. Walletora remains locked until fingerprint authentication can be completed."
                            else ->
                                "Unlock Walletora with your fingerprint."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    if (!lockState.feedbackMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(WalletoraSpacing.md))
                        Surface(
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            color = if (isWarningFeedback) semantic.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = lockState.feedbackMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isWarningFeedback) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(WalletoraSpacing.lg))

                    if (isEnrollmentRemoved) {
                        Button(
                            onClick = onOpenSecuritySettings,
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open Android Settings", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(WalletoraSpacing.sm))
                        OutlinedButton(
                            onClick = onCheckStatusAgain,
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("Check Fingerprint Status")
                        }
                    } else {
                        Button(
                            onClick = onUnlockClick,
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock Walletora", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Footer Privacy Statement
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = WalletoraSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Your financial data stays on your device.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
