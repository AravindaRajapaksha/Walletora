package com.example.myapplication.walletora.ui.components

import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.myapplication.walletora.ui.theme.WalletoraRadius
import com.example.myapplication.walletora.ui.theme.WalletoraSpacing
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens
import kotlinx.coroutines.launch

/**
 * Indicates whether Walletora's fingerprint lock overlay is currently active.
 * Full-screen form dialogs observe this to hide their Android Window cleanly without disposing
 * entered form data, then restore immediately upon verified fingerprint unlock.
 */
val LocalWalletoraIsAppLocked = staticCompositionLocalOf { false }

/**
 * Automatically scrolls the focused input field into the visible viewport above the keyboard
 * and sticky action bar whenever it receives focus.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.walletoraBringIntoViewOnFocus(): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    this
        .bringIntoViewRequester(requester)
        .onFocusEvent { focusState ->
            if (focusState.isFocused) {
                scope.launch {
                    requester.bringIntoView()
                }
            }
        }
}

/**
 * Creates a one-shot close callback that executes [onClose] at most once per screen instance,
 * preventing double-popping Navigation backstacks during transitions or rapid taps.
 */
@Composable
fun rememberOneShotClose(onClose: () -> Unit): () -> Unit {
    val currentOnClose by rememberUpdatedState(onClose)
    val closed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    return remember {
        {
            if (closed.compareAndSet(false, true)) {
                currentOnClose()
            }
        }
    }
}

/**
 * Standardized confirmation dialog shown whenever the user intentionally attempts to close
 * a form that contains unsaved changes.
 *
 * "Keep Editing" is the safe default action. Outside taps cannot accidentally discard changes.
 * Pressing Back dismisses the confirmation dialog safely (equivalent to Keep Editing).
 */
@Composable
fun DiscardChangesDialog(
    onKeepEditing: () -> Unit,
    onDiscardChanges: () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    AlertDialog(
        onDismissRequest = onKeepEditing,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
        title = {
            Text(
                text = "Discard changes?",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = "You have unsaved changes. If you leave now, your changes will be lost.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onKeepEditing,
                shape = RoundedCornerShape(WalletoraRadius.input),
            ) {
                Text("Keep Editing")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDiscardChanges,
                colors = ButtonDefaults.textButtonColors(contentColor = semantic.expense),
            ) {
                Text("Discard Changes", fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

/**
 * Reusable full-screen keyboard-aware, scrollable, dismissal-safe form screen scaffold.
 *
 * Features:
 * - Professional TopAppBar with Close/Back action
 * - Sticky bottom Cancel + Primary Save action bar pinned flush above the soft keyboard
 *   using `WindowInsets.navigationBars.union(WindowInsets.ime)` (zero duplicate IME insets!)
 * - Clean save lifecycle: once `formSaved == true`, dirty state is cleared, discard dialog is
 *   suppressed, Save is disabled against duplicate submissions, and close executes at most once
 * - Tapping any non-input area clears focus & hides keyboard without ever closing the form
 * - Pressing Android Back hides the soft keyboard first; when keyboard is hidden, prompts
 *   `DiscardChangesDialog` if `hasUnsavedChanges && !formSaved`; pressing Back while the
 *   confirmation dialog is open closes only the dialog safely.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletoraFormScreenScaffold(
    title: String,
    subtitle: String? = null,
    primaryActionLabel: String,
    primaryActionEnabled: Boolean,
    isSaving: Boolean,
    hasUnsavedChanges: Boolean,
    onCloseConfirmed: () -> Unit,
    onPrimaryAction: () -> Unit,
    formSaved: Boolean = false,
    useCloseIcon: Boolean = false,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    topBarActions: @Composable RowScope.() -> Unit = {},
    bottomBarHeader: (@Composable ColumnScope.() -> Unit)? = null,
    isDestructivePrimary: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    val scrollState = rememberScrollState()
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    val closeOnce = rememberOneShotClose(onCloseConfirmed)
    val effectiveUnsavedChanges = hasUnsavedChanges && !formSaved

    LaunchedEffect(formSaved) {
        if (formSaved) {
            showDiscardDialog = false
        }
    }

    val currentEffectiveUnsaved by rememberUpdatedState(effectiveUnsavedChanges)
    val currentIsSaving by rememberUpdatedState(isSaving)
    val currentFormSaved by rememberUpdatedState(formSaved)
    val currentOnPrimaryAction by rememberUpdatedState(onPrimaryAction)
    val currentOnSecondaryAction by rememberUpdatedState(onSecondaryAction)
    val currentIsImeVisible by rememberUpdatedState(isImeVisible)

    fun requestClose() {
        keyboardController?.hide()
        focusManager.clearFocus()
        if (currentIsSaving) return
        if (currentEffectiveUnsaved && !currentFormSaved) {
            showDiscardDialog = true
        } else {
            showDiscardDialog = false
            closeOnce()
        }
    }

    // Disable scaffold BackHandler while DiscardChangesDialog is open so pressing Back
    // dismisses the AlertDialog cleanly via its own dismissOnBackPress = true handler.
    BackHandler(enabled = !showDiscardDialog) {
        if (currentIsImeVisible) {
            focusManager.clearFocus()
            keyboardController?.hide()
        } else {
            requestClose()
        }
    }

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (useCloseIcon) {
                        IconButton(onClick = { requestClose() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    } else {
                        IconButton(onClick = { requestClose() }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    }
                },
                actions = topBarActions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                ) {
                    HorizontalDivider(color = WalletoraThemeTokens.semantic.cardBorder)
                    if (bottomBarHeader != null) {
                        bottomBarHeader()
                        HorizontalDivider(color = WalletoraThemeTokens.semantic.divider)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WalletoraSpacing.md, vertical = WalletoraSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(WalletoraSpacing.sm),
                    ) {
                        if (secondaryActionLabel != null && onSecondaryAction != null) {
                            OutlinedButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    currentOnSecondaryAction?.invoke()
                                },
                                enabled = !isSaving && !formSaved,
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.height(50.dp),
                            ) {
                                Text(secondaryActionLabel)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { requestClose() },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(WalletoraRadius.input),
                                modifier = Modifier.height(50.dp),
                            ) {
                                Text("Cancel")
                            }
                        }
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                currentOnPrimaryAction()
                            },
                            enabled = primaryActionEnabled && !isSaving && !formSaved,
                            colors = if (isDestructivePrimary) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            shape = RoundedCornerShape(WalletoraRadius.input),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Text(
                                text = when {
                                    isSaving -> "Saving..."
                                    formSaved -> "Saved"
                                    else -> primaryActionLabel
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    )
                }
                .verticalScroll(scrollState)
                .padding(horizontal = WalletoraSpacing.md, vertical = WalletoraSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            content()
            Spacer(Modifier.height(WalletoraSpacing.md))
        }
    }

    if (showDiscardDialog && !formSaved) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscardChanges = {
                showDiscardDialog = false
                closeOnce()
            },
        )
    }
}

/**
 * Full-screen edge-to-edge modal form dialog for secondary creation/editing flows.
 *
 * Replaces cramped AlertDialogs so:
 * - Outside taps NEVER close the form or wipe entered data
 * - Keyboard opens smoothly while keeping the entire form scrollable and the Save button
 *   always reachable above the keyboard
 * - Back press hides the keyboard first, then prompts `DiscardChangesDialog` if dirty
 */
@Composable
fun WalletoraFullScreenFormDialog(
    title: String,
    subtitle: String? = null,
    primaryActionLabel: String,
    primaryActionEnabled: Boolean,
    isSaving: Boolean,
    hasUnsavedChanges: Boolean,
    onDismissConfirmed: () -> Unit,
    onPrimaryAction: () -> Unit,
    formSaved: Boolean = false,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    bottomBarHeader: (@Composable ColumnScope.() -> Unit)? = null,
    isDestructivePrimary: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isAppLocked = LocalWalletoraIsAppLocked.current
    val isDarkTheme = com.example.myapplication.walletora.ui.theme.LocalWalletoraIsDarkTheme.current
    Dialog(
        onDismissRequest = { /* Controlled strictly via BackHandler + TopAppBar/Cancel */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { dialogWindow ->
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                @Suppress("DEPRECATION")
                dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                dialogWindow.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                dialogWindow.decorView.visibility = if (isAppLocked) View.INVISIBLE else View.VISIBLE
                val controller = WindowCompat.getInsetsController(dialogWindow, view)
                controller.isAppearanceLightStatusBars = !isDarkTheme
                controller.isAppearanceLightNavigationBars = !isDarkTheme
            }
        }
        WalletoraFormScreenScaffold(
            title = title,
            subtitle = subtitle,
            primaryActionLabel = primaryActionLabel,
            primaryActionEnabled = primaryActionEnabled,
            isSaving = isSaving,
            hasUnsavedChanges = hasUnsavedChanges,
            onCloseConfirmed = onDismissConfirmed,
            onPrimaryAction = onPrimaryAction,
            formSaved = formSaved,
            useCloseIcon = true,
            secondaryActionLabel = secondaryActionLabel,
            onSecondaryAction = onSecondaryAction,
            bottomBarHeader = bottomBarHeader,
            isDestructivePrimary = isDestructivePrimary,
            content = content,
        )
    }
}

/**
 * Keyboard-aware OutlinedTextField with automatic bring-into-view on focus,
 * standard Next/Done IME actions, and consistent Walletora styling.
 */
@Composable
fun WalletoraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    errorMessage: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    imeAction: ImeAction = ImeAction.Next,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onImeAction: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = when {
            errorMessage != null -> { { Text(errorMessage, color = MaterialTheme.colorScheme.error) } }
            supportingText != null -> { { Text(supportingText) } }
            else -> null
        },
        isError = errorMessage != null,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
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
        modifier = modifier
            .fillMaxWidth()
            .walletoraBringIntoViewOnFocus(),
    )
}
