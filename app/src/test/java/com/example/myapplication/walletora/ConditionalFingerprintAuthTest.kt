package com.example.myapplication.walletora

import android.app.Application
import android.content.Context
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.data.local.preferences.AppPreferencesStore
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.AutoLockDuration
import com.example.myapplication.walletora.domain.model.ThemeMode
import com.example.myapplication.walletora.security.AppLockManager
import com.example.myapplication.walletora.security.AppLockState
import com.example.myapplication.walletora.security.FingerprintCapabilityStatus
import com.example.myapplication.walletora.security.LockFeedbackKind
import com.example.myapplication.walletora.security.LockMode
import com.example.myapplication.walletora.ui.components.LocalWalletoraIsAppLocked
import com.example.myapplication.walletora.ui.screens.AddAccountFormScreen
import com.example.myapplication.walletora.ui.screens.FingerprintLockContent
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp", application = Application::class)
class ConditionalFingerprintAuthTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var prefsStore: AppPreferencesStore

    @Before
    fun resetPrefsBetweenTests() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefsStore = AppPreferencesStore(context)
        prefsStore.clearAllPreferencesForReset()
    }

    @Test
    fun unsupportedDevice_opensNormallyWithoutLockOrAutoLock() = runTest {
        var now = 1_000_000L
        val manager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE },
            clockMillis = { now },
        )

        manager.evaluateOnAppStart()
        assertTrue(manager.lockState.value.isEvaluated)
        assertFalse(manager.lockState.value.isLocked)
        assertFalse(manager.lockState.value.protectionActive)
        assertEquals(FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE, manager.lockState.value.capability)

        // Backgrounding and screen lock must never activate authentication on unsupported devices
        manager.onAppBackgrounded()
        now += 10_000L
        manager.onAppForegrounded()
        assertFalse(manager.lockState.value.isLocked)

        manager.onDeviceScreenLocked()
        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun supportedDeviceWithNoEnrolledFingerprint_neverActivated_opensNormally() = runTest {
        val manager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { FingerprintCapabilityStatus.NOT_ENROLLED },
        )

        manager.evaluateOnAppStart()
        assertTrue(manager.lockState.value.isEvaluated)
        assertFalse(manager.lockState.value.isLocked)
        assertFalse(manager.lockState.value.protectionActive)
        assertEquals(FingerprintCapabilityStatus.NOT_ENROLLED, manager.lockState.value.capability)
    }

    @Test
    fun enrolledFingerprint_launchesLocked_andRejectsFailuresCancellationLockoutAndHwErrors() = runTest {
        val capability = FingerprintCapabilityStatus.AVAILABLE
        val manager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { capability },
        )

        manager.evaluateOnAppStart()
        assertTrue(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.protectionActive)
        assertEquals(LockMode.LOCKED_FINGERPRINT_REQUIRED, manager.lockState.value.lockMode)
        assertTrue(prefsStore.getSnapshot().fingerprintProtectionActivated)

        // Incorrect fingerprint cannot bypass lock
        manager.onBiometricAuthenticationFailed()
        assertTrue(manager.lockState.value.isLocked)
        assertEquals(LockFeedbackKind.FAILED_ATTEMPT, manager.lockState.value.feedbackKind)

        // User cancellation cannot bypass lock
        manager.onBiometricAuthenticationError(BiometricPrompt.ERROR_USER_CANCELED, "Cancelled")
        assertTrue(manager.lockState.value.isLocked)
        assertEquals(LockFeedbackKind.CANCELLED, manager.lockState.value.feedbackKind)
        assertTrue(manager.lockState.value.canRetryAuthentication)

        // Negative button ("Cancel") cannot bypass lock
        manager.onBiometricAuthenticationError(BiometricPrompt.ERROR_NEGATIVE_BUTTON, "Cancel")
        assertTrue(manager.lockState.value.isLocked)
        assertEquals(LockFeedbackKind.CANCELLED, manager.lockState.value.feedbackKind)

        // Temporary lockout cannot bypass lock
        manager.onBiometricAuthenticationError(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts")
        assertTrue(manager.lockState.value.isLocked)
        assertEquals(LockFeedbackKind.TEMPORARY_LOCKOUT, manager.lockState.value.feedbackKind)

        // Permanent lockout cannot bypass lock
        manager.onBiometricAuthenticationError(BiometricPrompt.ERROR_LOCKOUT_PERMANENT, "Locked permanently")
        assertTrue(manager.lockState.value.isLocked)
        assertEquals(LockFeedbackKind.PERMANENT_LOCKOUT, manager.lockState.value.feedbackKind)

        // Temporary sensor/hardware error cannot bypass or disable active protection
        manager.onBiometricAuthenticationError(BiometricPrompt.ERROR_HW_UNAVAILABLE, "Sensor busy")
        assertTrue(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.protectionActive)
        assertEquals(LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR, manager.lockState.value.lockMode)

        // Only verified authentication success unlocks Walletora
        manager.onBiometricAuthenticationSucceeded()
        assertFalse(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.protectionActive)
    }

    @Test
    fun removedEnrollmentAfterActivation_neverExposesData_andRecoversOnlyAfterReEnrollmentAndAuth() = runTest {
        var capability = FingerprintCapabilityStatus.AVAILABLE
        val manager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { capability },
        )

        // Activate protection and unlock cleanly
        manager.evaluateOnAppStart()
        manager.onBiometricAuthenticationSucceeded()
        assertFalse(manager.lockState.value.isLocked)

        // Simulate user removing fingerprint in Android Settings while backgrounded
        manager.onAppBackgrounded()
        capability = FingerprintCapabilityStatus.NOT_ENROLLED
        manager.onAppForegrounded()

        assertTrue("Removed fingerprint must NEVER expose protected data", manager.lockState.value.isLocked)
        assertEquals(LockMode.LOCKED_ENROLLMENT_REMOVED, manager.lockState.value.lockMode)
        assertEquals(LockFeedbackKind.ENROLLMENT_REMOVED, manager.lockState.value.feedbackKind)

        // Simulating app/device restart while enrollment is still missing MUST keep Walletora locked
        val restartedManager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { FingerprintCapabilityStatus.NOT_ENROLLED },
        )
        restartedManager.evaluateOnAppStart()
        assertTrue(restartedManager.lockState.value.isLocked)
        assertEquals(LockMode.LOCKED_ENROLLMENT_REMOVED, restartedManager.lockState.value.lockMode)

        // Once user re-enrolls fingerprint, recheck transitions to LOCKED_FINGERPRINT_REQUIRED (still locked!)
        capability = FingerprintCapabilityStatus.AVAILABLE
        assertEquals(FingerprintCapabilityStatus.AVAILABLE, manager.recheckCapabilityWhenLocked())
        assertTrue(manager.lockState.value.isLocked)
        assertEquals(LockMode.LOCKED_FINGERPRINT_REQUIRED, manager.lockState.value.lockMode)

        // Verified fingerprint unlocks cleanly
        manager.onBiometricAuthenticationSucceeded()
        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun autoLockDurations_screenLockOverride_andExternalPickerLoopPrevention() = runTest {
        var now = 10_000_000L
        val manager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { FingerprintCapabilityStatus.AVAILABLE },
            clockMillis = { now },
        )

        // Default auto-lock is Immediately (0 seconds)
        assertEquals(AutoLockDuration.IMMEDIATE, prefsStore.getSnapshot().autoLockDuration)

        manager.evaluateOnAppStart()
        manager.onBiometricAuthenticationSucceeded()
        assertFalse(manager.lockState.value.isLocked)

        // 1. External system picker (photo/file/export) must NOT trigger immediate auth loop
        manager.markExternalPickerLaunched()
        manager.onAppBackgrounded()
        now += 3_000L
        manager.onAppForegrounded()
        assertFalse("Returning from system picker should not trigger lock loop", manager.lockState.value.isLocked)

        // 2. Normal backgrounding with IMMEDIATE default locks right away
        manager.onAppBackgrounded()
        now += 500L
        manager.onAppForegrounded()
        assertTrue(manager.lockState.value.isLocked)
        manager.onBiometricAuthenticationSucceeded()

        // 3. Configure 5-minute timeout: short background stays unlocked, >=5min locks
        prefsStore.setAutoLockDuration(AutoLockDuration.FIVE_MINUTES)
        manager.onAppBackgrounded()
        now += 60_000L // 1 minute < 5 minutes
        manager.onAppForegrounded()
        assertFalse(manager.lockState.value.isLocked)

        manager.onAppBackgrounded()
        now += 300_000L // 5 minutes == threshold
        manager.onAppForegrounded()
        assertTrue(manager.lockState.value.isLocked)
        manager.onBiometricAuthenticationSucceeded()

        // 4. Device screen lock ALWAYS locks immediately even during 5-minute window or active picker
        manager.markExternalPickerLaunched()
        manager.onDeviceScreenLocked()
        assertTrue("Screen lock must always lock immediately", manager.lockState.value.isLocked)
        manager.onBiometricAuthenticationSucceeded()

        // 5. Process / device restart always launches locked
        val restarted = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { FingerprintCapabilityStatus.AVAILABLE },
            clockMillis = { now + 1000L },
        )
        restarted.evaluateOnAppStart()
        assertTrue("Process or device restart must launch locked", restarted.lockState.value.isLocked)
    }

    @Test
    fun lockScreenUi_lightAndDarkModes_showBrandedCopyWithoutPinPatternPasswordOrFaceFallback() {
        val lockedState = AppLockState(
            isEvaluated = true,
            capability = FingerprintCapabilityStatus.AVAILABLE,
            protectionActive = true,
            lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
            lockSessionId = 1L,
            canRetryAuthentication = true,
        )
        var unlockClicks = 0

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                FingerprintLockContent(
                    lockState = lockedState,
                    onUnlockClick = { unlockClicks++ },
                    onOpenSecuritySettings = {},
                    onCheckStatusAgain = {},
                )
            }
        }

        composeRule.onNodeWithText("Walletora").assertIsDisplayed()
        composeRule.onNodeWithText("Your money. Your control.").assertIsDisplayed()
        composeRule.onNodeWithText("Welcome back").assertIsDisplayed()
        composeRule.onNodeWithText("Unlock Walletora with your fingerprint.").assertIsDisplayed()
        composeRule.onNodeWithText("Your financial data stays on your device.").assertIsDisplayed()
        composeRule.onNodeWithText("Unlock Walletora").assertIsDisplayed().performClick()
        assertEquals(1, unlockClicks)

        // Ensure zero PIN / pattern / password / face fallback buttons exist
        composeRule.onNodeWithText("Unlock with PIN", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Pattern", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Password", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Face", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun lockScreenUi_darkModeEnrollmentRemoved_showsRecoveryGuidanceWithoutPinFallback() {
        val removedState = AppLockState(
            isEvaluated = true,
            capability = FingerprintCapabilityStatus.NOT_ENROLLED,
            protectionActive = true,
            lockMode = LockMode.LOCKED_ENROLLMENT_REMOVED,
            lockSessionId = 2L,
            feedbackKind = LockFeedbackKind.ENROLLMENT_REMOVED,
            feedbackMessage = "Fingerprint enrollment was removed after Walletora protection was activated.",
            canRetryAuthentication = false,
        )
        var settingsClicks = 0
        var recheckClicks = 0

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                FingerprintLockContent(
                    lockState = removedState,
                    onUnlockClick = {},
                    onOpenSecuritySettings = { settingsClicks++ },
                    onCheckStatusAgain = { recheckClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Fingerprint enrollment required").assertIsDisplayed()
        composeRule.onNodeWithText("Open Android Settings").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Check Fingerprint Status").assertIsDisplayed().performClick()
        assertEquals(1, settingsClicks)
        assertEquals(1, recheckClicks)
        composeRule.onNodeWithText("PIN", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun lockOverlayDuringActiveForm_preservesUnsavedDataAndSubmitsOnceAfterUnlock() {
        val submitted = mutableListOf<CreateAccountRequest>()
        var lockState by mutableStateOf(
            AppLockState(
                isEvaluated = true,
                capability = FingerprintCapabilityStatus.AVAILABLE,
                protectionActive = true,
                lockMode = LockMode.UNLOCKED,
            )
        )

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(LocalWalletoraIsAppLocked provides lockState.isLocked) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (lockState.isLocked) Modifier.alpha(0f).clearAndSetSemantics {}
                                    else Modifier
                                ),
                        ) {
                            AddAccountFormScreen(
                                initialTypeName = AccountType.SAVINGS.name,
                                currency = "LKR",
                                isSaving = false,
                                onBack = {},
                                onSubmit = { submitted += it },
                            )
                        }
                        if (lockState.isLocked) {
                            FingerprintLockContent(
                                lockState = lockState,
                                onUnlockClick = {
                                    lockState = lockState.copy(lockMode = LockMode.UNLOCKED)
                                },
                                onOpenSecuritySettings = {},
                                onCheckStatusAgain = {},
                            )
                        }
                    }
                }
            }
        }

        // User enters unsaved bank account details
        composeRule.onNodeWithText("Account nickname").performScrollTo().performTextInput("Sampath Savings")
        composeRule.onNodeWithText("Opening balance (optional)").performScrollTo().performTextInput("75000")

        // App locks mid-form (e.g., screen off or background timeout)
        lockState = lockState.copy(lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED, lockSessionId = 1L)
        composeRule.onNodeWithText("Welcome back").assertIsDisplayed()
        composeRule.onNodeWithText("Sampath Savings").assertDoesNotExist() // Hidden from UI & accessibility while locked!

        // Verified fingerprint unlock restores the exact form with all entered text intact
        composeRule.onNodeWithText("Unlock Walletora").performClick()
        composeRule.onNodeWithText("Sampath Savings").assertExists()
        composeRule.onNodeWithText("75000").assertExists()

        // Saving submits exact data with zero duplicates
        composeRule.onNodeWithText("Save Account").performClick()
        assertEquals(1, submitted.size)
        assertEquals("Sampath Savings", submitted.single().nickname)
        assertEquals(75_000_00L, submitted.single().openingBalanceMinor)
    }
}
