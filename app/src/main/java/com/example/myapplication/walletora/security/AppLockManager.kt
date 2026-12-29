package com.example.myapplication.walletora.security

import android.content.Context
import android.content.pm.PackageManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.myapplication.walletora.data.local.preferences.AppPreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Result of checking official Android fingerprint hardware feature and strong biometric
 * authentication capability.
 */
enum class FingerprintCapabilityStatus {
    /** Device lacks fingerprint hardware or strong biometric authentication is unsupported. */
    HARDWARE_UNAVAILABLE,

    /** Device has fingerprint hardware, but the sensor is temporarily unavailable. */
    HARDWARE_TEMPORARILY_UNAVAILABLE,

    /** Device has fingerprint hardware, but no eligible strong biometric is currently enrolled. */
    NOT_ENROLLED,

    /** Device has fingerprint hardware and an eligible strong biometric is enrolled and ready. */
    AVAILABLE,
}

fun interface FingerprintCapabilityProvider {
    fun inspect(): FingerprintCapabilityStatus
}

sealed class SensitiveAuthResult {
    data object Approved : SensitiveAuthResult()
    data class Denied(val message: String, val cancelled: Boolean = false) : SensitiveAuthResult()
}

fun interface SensitiveBiometricVerifier {
    fun verify(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onResult: (SensitiveAuthResult) -> Unit,
    )
}

/**
 * Default official Android BiometricPrompt verifier for high-risk actions
 * (account deletion, significant balance corrections, financial reset, factory reset).
 * Enforces BIOMETRIC_STRONG strictly with zero PIN/pattern/password/face fallback.
 */
class AndroidSensitiveBiometricVerifier : SensitiveBiometricVerifier {
    override fun verify(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onResult: (SensitiveAuthResult) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val delivered = AtomicBoolean(false)
        fun deliverOnce(result: SensitiveAuthResult) {
            if (delivered.compareAndSet(false, true)) {
                onResult(result)
            }
        }
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    deliverOnce(SensitiveAuthResult.Approved)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val isCancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    val message = when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED ->
                            "Fingerprint verification cancelled. No changes were made."
                        BiometricPrompt.ERROR_LOCKOUT ->
                            "Too many failed fingerprint attempts. Wait about 30 seconds before trying again."
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT ->
                            "Fingerprint authentication is temporarily locked by Android. Unlock your phone and try again."
                        BiometricPrompt.ERROR_NO_BIOMETRICS ->
                            "No eligible fingerprint is enrolled. This protected action cannot proceed."
                        BiometricPrompt.ERROR_HW_UNAVAILABLE,
                        BiometricPrompt.ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.ERROR_TIMEOUT ->
                            "Fingerprint sensor is temporarily unavailable. This protected action cannot proceed."
                        else ->
                            errString.toString().ifBlank { "Fingerprint verification did not succeed. No changes were made." }
                    }
                    deliverOnce(SensitiveAuthResult.Denied(message, cancelled = isCancelled))
                }

                override fun onAuthenticationFailed() {
                    // Android keeps the BiometricPrompt dialog open for retry until success or error.
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Cancel")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        try {
            prompt.authenticate(promptInfo)
        } catch (_: Exception) {
            deliverOnce(
                SensitiveAuthResult.Denied(
                    "Unable to start fingerprint verification right now. No changes were made.",
                )
            )
        }
    }
}

/**
 * Official Android API implementation combining:
 * 1. `PackageManager.FEATURE_FINGERPRINT` to verify physical fingerprint hardware presence
 *    (so face-only devices without fingerprint hardware are never treated as fingerprint-capable).
 * 2. `BiometricManager.canAuthenticate(BIOMETRIC_STRONG)` ONLY — intentionally excluding
 *    `DEVICE_CREDENTIAL` (no pattern/PIN/password fallback) and `BIOMETRIC_WEAK` (excludes
 *    Class 2 2D camera face unlock).
 *
 * Platform limitation note:
 * On rare Android devices that have BOTH fingerprint hardware AND a Class 3 (BIOMETRIC_STRONG)
 * 3D face sensor, Android's BiometricPrompt API does not expose a guaranteed fingerprint-only
 * filter across all OEMs. Walletora relies on official Android BiometricPrompt callbacks and
 * never implements custom or insecure biometric verification.
 */
class AndroidFingerprintCapabilityProvider(
    private val context: Context,
) : FingerprintCapabilityProvider {
    override fun inspect(): FingerprintCapabilityStatus {
        val hasFingerprintFeature = context.packageManager
            .hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        if (!hasFingerprintFeature) {
            return FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE
        }
        val biometricManager = BiometricManager.from(context)
        return when (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> FingerprintCapabilityStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> FingerprintCapabilityStatus.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED,
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE
            else -> FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE
        }
    }
}

enum class LockMode {
    UNLOCKED,
    LOCKED_FINGERPRINT_REQUIRED,
    LOCKED_TEMPORARY_HARDWARE_ERROR,
    LOCKED_ENROLLMENT_REMOVED,
}

enum class LockFeedbackKind {
    NONE,
    FAILED_ATTEMPT,
    CANCELLED,
    TEMPORARY_LOCKOUT,
    PERMANENT_LOCKOUT,
    HARDWARE_UNAVAILABLE,
    ENROLLMENT_REMOVED,
}

data class AppLockState(
    val isEvaluated: Boolean = false,
    val capability: FingerprintCapabilityStatus = FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE,
    val protectionActive: Boolean = false,
    val lockMode: LockMode = LockMode.UNLOCKED,
    val lockSessionId: Long = 0L,
    val feedbackKind: LockFeedbackKind = LockFeedbackKind.NONE,
    val feedbackMessage: String? = null,
    val canRetryAuthentication: Boolean = false,
) {
    val isLocked: Boolean
        get() = lockMode != LockMode.UNLOCKED
}

/**
 * Manages Walletora's conditional fingerprint-only authentication lifecycle:
 * - Devices without fingerprint hardware operate normally with zero lock screens or warnings.
 * - Supported devices without enrolled fingerprint operate normally until fingerprint protection
 *   has been activated.
 * - Supported devices with an eligible enrolled fingerprint activate protection automatically,
 *   launch locked, lock on screen-off, lock after configured background auto-lock timeout
 *   (default: Immediately), and never allow failure, cancellation, temporary sensor errors,
 *   lockout, or removed enrollment to bypass active protection.
 * - Supports one-shot external system picker suppression so photo/document pickers and SAF
 *   export/backup flows never trigger authentication loops.
 */
class AppLockManager(
    private val preferencesStore: AppPreferencesStore,
    private val capabilityProvider: FingerprintCapabilityProvider,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val sensitiveVerifier: SensitiveBiometricVerifier = AndroidSensitiveBiometricVerifier(),
) {
    companion object {
        private const val EXTERNAL_PICKER_GRACE_WINDOW_MILLIS = 5 * 60 * 1000L
        private const val USER_PROMPT_DEBOUNCE_MILLIS = 500L
    }

    private val _lockState = MutableStateFlow(AppLockState())
    val lockState: StateFlow<AppLockState> = _lockState.asStateFlow()

    private val sessionCounter = AtomicLong(0L)
    private val promptInFlight = AtomicBoolean(false)
    private val sensitivePromptInFlight = AtomicBoolean(false)

    @Volatile
    private var lastPromptLaunchAtMillis: Long = 0L

    @Volatile
    private var lastBackgroundedAtMillis: Long? = null

    @Volatile
    private var externalPickerLaunchedAtMillis: Long? = null

    suspend fun evaluateOnAppStart() {
        preferencesStore.migrateLegacyAuthPreferencesIfNeeded()
        val prefs = preferencesStore.getSnapshot()
        val capability = capabilityProvider.inspect()

        when (capability) {
            FingerprintCapabilityStatus.AVAILABLE -> {
                if (!prefs.fingerprintProtectionActivated) {
                    preferencesStore.setFingerprintProtectionActivated(true)
                }
                transitionToLocked(
                    capability = capability,
                    mode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                    feedbackKind = LockFeedbackKind.NONE,
                    feedbackMessage = null,
                    canRetry = true,
                )
            }

            FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE -> {
                if (prefs.fingerprintProtectionActivated) {
                    transitionToLocked(
                        capability = capability,
                        mode = LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR,
                        feedbackKind = LockFeedbackKind.HARDWARE_UNAVAILABLE,
                        feedbackMessage = "Fingerprint sensor is temporarily unavailable. Walletora stays locked to protect your data.",
                        canRetry = true,
                    )
                } else {
                    transitionToUnlocked(capability = capability)
                }
            }

            FingerprintCapabilityStatus.NOT_ENROLLED -> {
                if (prefs.fingerprintProtectionActivated) {
                    transitionToLocked(
                        capability = capability,
                        mode = LockMode.LOCKED_ENROLLMENT_REMOVED,
                        feedbackKind = LockFeedbackKind.ENROLLMENT_REMOVED,
                        feedbackMessage = "Fingerprint enrollment was removed after Walletora protection was activated. Re-enroll your fingerprint in Android Settings to regain access. Your local financial records remain safely intact.",
                        canRetry = false,
                    )
                } else {
                    transitionToUnlocked(capability = capability)
                }
            }

            FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE -> {
                // Unsupported device: allow normal Walletora operation without forcing auth
                if (prefs.fingerprintProtectionActivated) {
                    preferencesStore.setFingerprintProtectionActivated(false)
                }
                transitionToUnlocked(capability = capability)
            }
        }
    }

    /**
     * Marks that Walletora is launching an external Android system activity (photo picker,
     * document picker, SAF export/backup, or permission dialog) so returning from that flow
     * does not trigger a spurious immediate-lock authentication loop.
     *
     * Cleared immediately if the device screen locks (`onDeviceScreenLocked`).
     */
    fun markExternalPickerLaunched() {
        externalPickerLaunchedAtMillis = clockMillis()
    }

    fun onAppBackgrounded() {
        // Android automatically dismisses any in-flight BiometricPrompt when an Activity stops,
        // and some OEM implementations drop the AuthenticationCallback after backgrounding.
        // Clearing promptInFlight ensures retry/re-prompt always works on return.
        promptInFlight.set(false)
        lastBackgroundedAtMillis = clockMillis()
    }

    /**
     * Triggered when Android broadcasts `ACTION_SCREEN_OFF`.
     * Always cancels external-picker grace and locks immediately if protection is active.
     */
    suspend fun onDeviceScreenLocked() {
        externalPickerLaunchedAtMillis = null
        lastBackgroundedAtMillis = clockMillis()
        val prefs = preferencesStore.getSnapshot()
        val capability = capabilityProvider.inspect()

        if (capability == FingerprintCapabilityStatus.AVAILABLE) {
            if (!prefs.fingerprintProtectionActivated) {
                preferencesStore.setFingerprintProtectionActivated(true)
            }
            lockWithCapability(capability)
        } else if (prefs.fingerprintProtectionActivated && capability != FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE) {
            lockWithCapability(capability)
        }
    }

    suspend fun onAppForegrounded() {
        val prefs = preferencesStore.getSnapshot()
        val capability = capabilityProvider.inspect()
        val current = _lockState.value

        if (!current.isEvaluated) {
            evaluateOnAppStart()
            return
        }

        // If already locked, refresh capability without EVER bypassing the lock!
        if (current.isLocked) {
            refreshLockedStateForCapability(capability)
            return
        }

        // Currently UNLOCKED: check whether protection just became available or was revoked
        when (capability) {
            FingerprintCapabilityStatus.AVAILABLE -> {
                if (!prefs.fingerprintProtectionActivated) {
                    // User enrolled a fingerprint on a previously unenrolled supported device -> activate & lock
                    preferencesStore.setFingerprintProtectionActivated(true)
                    externalPickerLaunchedAtMillis = null
                    lastBackgroundedAtMillis = null
                    lockWithCapability(capability)
                    return
                }
            }

            FingerprintCapabilityStatus.NOT_ENROLLED -> {
                if (prefs.fingerprintProtectionActivated) {
                    externalPickerLaunchedAtMillis = null
                    lastBackgroundedAtMillis = null
                    lockWithCapability(capability)
                    return
                }
                transitionToUnlocked(capability = capability)
                return
            }

            FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE -> {
                if (!prefs.fingerprintProtectionActivated) {
                    transitionToUnlocked(capability = capability)
                    return
                }
            }

            FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE -> {
                if (prefs.fingerprintProtectionActivated) {
                    preferencesStore.setFingerprintProtectionActivated(false)
                }
                transitionToUnlocked(capability = capability)
                return
            }
        }

        // Protection is active and app is currently UNLOCKED: evaluate background auto-lock
        val bgAt = lastBackgroundedAtMillis ?: return
        lastBackgroundedAtMillis = null

        val pickerAt = externalPickerLaunchedAtMillis
        if (pickerAt != null) {
            externalPickerLaunchedAtMillis = null
            val pickerElapsed = (clockMillis() - pickerAt).coerceAtLeast(0L)
            if (pickerElapsed <= EXTERNAL_PICKER_GRACE_WINDOW_MILLIS) {
                // Returning cleanly from a system document/photo/export picker without screen lock
                _lockState.update { it.copy(capability = capability, protectionActive = true) }
                return
            }
        }

        val elapsedMillis = (clockMillis() - bgAt).coerceAtLeast(0L)
        val thresholdMillis = prefs.autoLockDuration.seconds * 1000L
        if (elapsedMillis >= thresholdMillis) {
            lockWithCapability(capability)
        } else {
            _lockState.update { it.copy(capability = capability, protectionActive = true) }
        }
    }

    /**
     * Explicit Lock Now action from Security settings (available only when protection is active).
     */
    suspend fun lockNow() {
        val prefs = preferencesStore.getSnapshot()
        val capability = capabilityProvider.inspect()
        if (capability == FingerprintCapabilityStatus.AVAILABLE) {
            if (!prefs.fingerprintProtectionActivated) {
                preferencesStore.setFingerprintProtectionActivated(true)
            }
            lockWithCapability(capability)
        } else if (prefs.fingerprintProtectionActivated && capability != FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE) {
            lockWithCapability(capability)
        }
    }

    /**
     * Re-checks fingerprint capability while locked (e.g., after user returns from Android
     * Security Settings after re-enrolling a fingerprint, or after sensor recovery).
     * Never unlocks without verified biometric authentication.
     */
    fun recheckCapabilityWhenLocked(): FingerprintCapabilityStatus {
        val capability = capabilityProvider.inspect()
        refreshLockedStateForCapability(capability)
        return capability
    }

    /**
     * Re-evaluates supported and enrolled fingerprint capability right after a Factory Reset.
     * Re-activates fingerprint protection automatically when the device has an eligible enrolled
     * fingerprint while keeping the current active onboarding session unlocked (since the user
     * just passed fresh fingerprint verification for Factory Reset); subsequent cold launches,
     * screen locks, and background timeouts enforce the fingerprint lock normally.
     */
    suspend fun reevaluateAfterFactoryReset() {
        promptInFlight.set(false)
        sensitivePromptInFlight.set(false)
        lastBackgroundedAtMillis = null
        externalPickerLaunchedAtMillis = null
        val capability = capabilityProvider.inspect()
        if (capability == FingerprintCapabilityStatus.AVAILABLE) {
            preferencesStore.setFingerprintProtectionActivated(true)
            _lockState.value = AppLockState(
                isEvaluated = true,
                capability = capability,
                protectionActive = true,
                lockMode = LockMode.UNLOCKED,
                lockSessionId = sessionCounter.incrementAndGet(),
                feedbackKind = LockFeedbackKind.NONE,
                feedbackMessage = null,
                canRetryAuthentication = false,
            )
        } else {
            preferencesStore.setFingerprintProtectionActivated(false)
            transitionToUnlocked(capability = capability)
        }
    }

    /**
     * Enforces fresh fingerprint verification before executing a high-risk destructive or
     * balance-changing action (permanent account deletion, significant balance correction,
     * financial reset, or factory reset):
     * - When fingerprint protection is active AND sensor is ready: requires fresh BIOMETRIC_STRONG
     *   authentication via Android's BiometricPrompt. Cancellation, failure, or lockout ALWAYS
     *   denies the action.
     * - When fingerprint protection is active AND enrollment was removed or sensor is temporarily
     *   unavailable: NEVER bypasses protection; returns Denied with an actionable explanation.
     * - When the device lacks fingerprint hardware or never activated fingerprint protection
     *   (no enrolled fingerprint): follows Walletora's approved conditional policy and approves
     *   without introducing PIN/pattern/password/face fallback.
     */
    fun authenticateSensitiveAction(
        activity: FragmentActivity?,
        title: String,
        subtitle: String,
        onResult: (SensitiveAuthResult) -> Unit,
    ) {
        val current = _lockState.value
        val liveCapability = capabilityProvider.inspect()
        val protectionRequired = current.protectionActive || liveCapability == FingerprintCapabilityStatus.AVAILABLE

        if (!protectionRequired) {
            onResult(SensitiveAuthResult.Approved)
            return
        }

        when (liveCapability) {
            FingerprintCapabilityStatus.AVAILABLE -> {
                if (activity == null) {
                    onResult(
                        SensitiveAuthResult.Denied(
                            "Fingerprint verification requires an active screen. No changes were made."
                        )
                    )
                    return
                }
                if (!sensitivePromptInFlight.compareAndSet(false, true)) {
                    // Guard against duplicate prompts caused by repeated taps
                    return
                }
                sensitiveVerifier.verify(activity, title, subtitle) { res ->
                    sensitivePromptInFlight.set(false)
                    onResult(res)
                }
            }

            FingerprintCapabilityStatus.NOT_ENROLLED -> {
                onResult(
                    SensitiveAuthResult.Denied(
                        "Fingerprint enrollment was removed while protection is active. Re-enroll your fingerprint in Android Settings before performing this protected action."
                    )
                )
            }

            FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE,
            FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE -> {
                onResult(
                    SensitiveAuthResult.Denied(
                        "Fingerprint sensor is temporarily unavailable. Protected actions cannot bypass active fingerprint security."
                    )
                )
            }
        }
    }

    /**
     * Launches Android's native `BiometricPrompt` configured strictly with `BIOMETRIC_STRONG`
     * (no Device Credential PIN/Pattern/Password fallback, no BIOMETRIC_WEAK face fallback).
     * Guarded against concurrent duplicate prompts caused by Compose recomposition.
     */
    fun promptFingerprintAuthentication(
        activity: FragmentActivity,
        userInitiated: Boolean = false,
    ) {
        val current = _lockState.value
        if (!current.isLocked) return

        val liveCapability = capabilityProvider.inspect()
        if (liveCapability != FingerprintCapabilityStatus.AVAILABLE) {
            refreshLockedStateForCapability(liveCapability)
            return
        }

        val now = clockMillis()
        if (userInitiated) {
            if (now - lastPromptLaunchAtMillis < USER_PROMPT_DEBOUNCE_MILLIS) return
            promptInFlight.set(true)
        } else {
            if (!promptInFlight.compareAndSet(false, true)) return
        }
        lastPromptLaunchAtMillis = now

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onBiometricAuthenticationSucceeded()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onBiometricAuthenticationError(errorCode, errString)
                }

                override fun onAuthenticationFailed() {
                    onBiometricAuthenticationFailed()
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Walletora")
            .setSubtitle("Touch the fingerprint sensor to continue")
            .setNegativeButtonText("Cancel")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        try {
            prompt.authenticate(promptInfo)
        } catch (_: Exception) {
            promptInFlight.set(false)
            onBiometricAuthenticationError(
                BiometricPrompt.ERROR_HW_UNAVAILABLE,
                "Unable to start fingerprint authentication right now.",
            )
        }
    }

    internal fun onBiometricAuthenticationSucceeded() {
        promptInFlight.set(false)
        lastBackgroundedAtMillis = null
        externalPickerLaunchedAtMillis = null
        _lockState.update {
            it.copy(
                isEvaluated = true,
                capability = FingerprintCapabilityStatus.AVAILABLE,
                protectionActive = true,
                lockMode = LockMode.UNLOCKED,
                feedbackKind = LockFeedbackKind.NONE,
                feedbackMessage = null,
                canRetryAuthentication = false,
            )
        }
    }

    internal fun onBiometricAuthenticationFailed() {
        // Prompt stays active for additional touches until Android returns an error or success
        _lockState.update { current ->
            if (!current.isLocked) current
            else current.copy(
                feedbackKind = LockFeedbackKind.FAILED_ATTEMPT,
                feedbackMessage = "Fingerprint not recognized. Please try again.",
                canRetryAuthentication = true,
            )
        }
    }

    internal fun onBiometricAuthenticationError(errorCode: Int, errString: CharSequence?) {
        promptInFlight.set(false)
        when (errorCode) {
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_CANCELED -> {
                _lockState.update { current ->
                    if (!current.isLocked) current
                    else current.copy(
                        lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                        feedbackKind = LockFeedbackKind.CANCELLED,
                        feedbackMessage = "Authentication cancelled. Tap Unlock Walletora to try again.",
                        canRetryAuthentication = true,
                    )
                }
            }

            BiometricPrompt.ERROR_LOCKOUT -> {
                _lockState.update { current ->
                    if (!current.isLocked) current
                    else current.copy(
                        lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                        feedbackKind = LockFeedbackKind.TEMPORARY_LOCKOUT,
                        feedbackMessage = "Too many failed fingerprint attempts. Wait about 30 seconds, then tap Unlock Walletora.",
                        canRetryAuthentication = true,
                    )
                }
            }

            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> {
                _lockState.update { current ->
                    if (!current.isLocked) current
                    else current.copy(
                        lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                        feedbackKind = LockFeedbackKind.PERMANENT_LOCKOUT,
                        feedbackMessage = "Fingerprint authentication is locked by Android after repeated failed attempts. Lock and unlock your device screen once using your Android screen lock, then return and tap Unlock Walletora.",
                        canRetryAuthentication = true,
                    )
                }
            }

            BiometricPrompt.ERROR_NO_BIOMETRICS -> {
                _lockState.update { current ->
                    current.copy(
                        isEvaluated = true,
                        capability = FingerprintCapabilityStatus.NOT_ENROLLED,
                        protectionActive = true,
                        lockMode = LockMode.LOCKED_ENROLLMENT_REMOVED,
                        feedbackKind = LockFeedbackKind.ENROLLMENT_REMOVED,
                        feedbackMessage = "Fingerprint enrollment was removed after Walletora protection was activated. Re-enroll your fingerprint in Android Settings to regain access. Your local financial records remain safely intact.",
                        canRetryAuthentication = false,
                    )
                }
            }

            BiometricPrompt.ERROR_HW_UNAVAILABLE,
            BiometricPrompt.ERROR_HW_NOT_PRESENT,
            BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
            BiometricPrompt.ERROR_TIMEOUT -> {
                _lockState.update { current ->
                    if (!current.isLocked) current
                    else current.copy(
                        lockMode = LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR,
                        feedbackKind = LockFeedbackKind.HARDWARE_UNAVAILABLE,
                        feedbackMessage = "Fingerprint sensor is temporarily unavailable. Keep Walletora locked and try again in a moment.",
                        canRetryAuthentication = true,
                    )
                }
            }

            else -> {
                val cleanMsg = errString?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Fingerprint authentication could not be completed. Tap Unlock Walletora to try again."
                _lockState.update { current ->
                    if (!current.isLocked) current
                    else current.copy(
                        lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                        feedbackKind = LockFeedbackKind.HARDWARE_UNAVAILABLE,
                        feedbackMessage = cleanMsg,
                        canRetryAuthentication = true,
                    )
                }
            }
        }
    }

    private fun lockWithCapability(capability: FingerprintCapabilityStatus) {
        when (capability) {
            FingerprintCapabilityStatus.AVAILABLE -> transitionToLocked(
                capability = capability,
                mode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                feedbackKind = LockFeedbackKind.NONE,
                feedbackMessage = null,
                canRetry = true,
            )

            FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE -> transitionToLocked(
                capability = capability,
                mode = LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR,
                feedbackKind = LockFeedbackKind.HARDWARE_UNAVAILABLE,
                feedbackMessage = "Fingerprint sensor is temporarily unavailable. Walletora stays locked to protect your data.",
                canRetry = true,
            )

            FingerprintCapabilityStatus.NOT_ENROLLED -> transitionToLocked(
                capability = capability,
                mode = LockMode.LOCKED_ENROLLMENT_REMOVED,
                feedbackKind = LockFeedbackKind.ENROLLMENT_REMOVED,
                feedbackMessage = "Fingerprint enrollment was removed after Walletora protection was activated. Re-enroll your fingerprint in Android Settings to regain access. Your local financial records remain safely intact.",
                canRetry = false,
            )

            FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE -> {
                transitionToUnlocked(capability = capability)
            }
        }
    }

    private fun refreshLockedStateForCapability(capability: FingerprintCapabilityStatus) {
        when (capability) {
            FingerprintCapabilityStatus.AVAILABLE -> {
                _lockState.update { current ->
                    val recoveredFromNonReady = current.lockMode != LockMode.LOCKED_FINGERPRINT_REQUIRED
                    current.copy(
                        isEvaluated = true,
                        capability = capability,
                        protectionActive = true,
                        lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                        lockSessionId = if (recoveredFromNonReady) sessionCounter.incrementAndGet() else current.lockSessionId,
                        feedbackKind = if (recoveredFromNonReady) LockFeedbackKind.NONE else current.feedbackKind,
                        feedbackMessage = if (recoveredFromNonReady) null else current.feedbackMessage,
                        canRetryAuthentication = true,
                    )
                }
            }

            FingerprintCapabilityStatus.NOT_ENROLLED -> {
                _lockState.update { current ->
                    current.copy(
                        isEvaluated = true,
                        capability = capability,
                        protectionActive = true,
                        lockMode = LockMode.LOCKED_ENROLLMENT_REMOVED,
                        feedbackKind = LockFeedbackKind.ENROLLMENT_REMOVED,
                        feedbackMessage = "Fingerprint enrollment was removed after Walletora protection was activated. Re-enroll your fingerprint in Android Settings to regain access. Your local financial records remain safely intact.",
                        canRetryAuthentication = false,
                    )
                }
            }

            FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE -> {
                _lockState.update { current ->
                    current.copy(
                        isEvaluated = true,
                        capability = capability,
                        protectionActive = true,
                        lockMode = LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR,
                        feedbackKind = LockFeedbackKind.HARDWARE_UNAVAILABLE,
                        feedbackMessage = "Fingerprint sensor is temporarily unavailable. Walletora stays locked to protect your data.",
                        canRetryAuthentication = true,
                    )
                }
            }

            FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE -> {
                // Keep locked if hardware momentarily reports error while already locked; never auto-bypass
                _lockState.update { current ->
                    current.copy(
                        isEvaluated = true,
                        capability = capability,
                        protectionActive = true,
                        lockMode = LockMode.LOCKED_TEMPORARY_HARDWARE_ERROR,
                        feedbackKind = LockFeedbackKind.HARDWARE_UNAVAILABLE,
                        feedbackMessage = "Fingerprint hardware is currently unavailable. Restart your device or verify Android fingerprint settings before retrying.",
                        canRetryAuthentication = true,
                    )
                }
            }
        }
    }

    private fun transitionToLocked(
        capability: FingerprintCapabilityStatus,
        mode: LockMode,
        feedbackKind: LockFeedbackKind,
        feedbackMessage: String?,
        canRetry: Boolean,
    ) {
        promptInFlight.set(false)
        _lockState.value = AppLockState(
            isEvaluated = true,
            capability = capability,
            protectionActive = true,
            lockMode = mode,
            lockSessionId = sessionCounter.incrementAndGet(),
            feedbackKind = feedbackKind,
            feedbackMessage = feedbackMessage,
            canRetryAuthentication = canRetry,
        )
    }

    private fun transitionToUnlocked(
        capability: FingerprintCapabilityStatus,
    ) {
        promptInFlight.set(false)
        _lockState.value = AppLockState(
            isEvaluated = true,
            capability = capability,
            protectionActive = false,
            lockMode = LockMode.UNLOCKED,
            lockSessionId = _lockState.value.lockSessionId,
            feedbackKind = LockFeedbackKind.NONE,
            feedbackMessage = null,
            canRetryAuthentication = false,
        )
    }
}
