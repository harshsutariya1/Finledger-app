package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

sealed interface DeviceLockCapability {
    data object Available : DeviceLockCapability
    data class Unavailable(val reason: String) : DeviceLockCapability
}

object AppLockManager {

    private const val API30_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun checkCapability(context: Context): DeviceLockCapability {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = BiometricManager.from(context)
            when (manager.canAuthenticate(API30_AUTHENTICATORS)) {
                BiometricManager.BIOMETRIC_SUCCESS -> DeviceLockCapability.Available
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                    DeviceLockCapability.Unavailable("Set up a fingerprint or screen lock PIN/pattern in Android Settings first.")
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                    DeviceLockCapability.Unavailable("No biometric or device lock hardware is available.")
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                    DeviceLockCapability.Unavailable("Security hardware is temporarily unavailable. Try again.")
                BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
                    DeviceLockCapability.Unavailable("A security update is required to use device lock.")
                else ->
                    DeviceLockCapability.Unavailable("Set up a screen lock PIN, pattern, or fingerprint in Android Settings.")
            }
        } else {
            val km = context.getSystemService(KeyguardManager::class.java)
            if (km != null && km.isDeviceSecure) {
                DeviceLockCapability.Available
            } else {
                DeviceLockCapability.Unavailable("Set up a screen lock PIN, pattern, or fingerprint in Android Settings first.")
            }
        }
    }

    /**
     * Triggers biometric / device PIN authentication.
     * On API 24-29 where DEVICE_CREDENTIAL cannot be combined with BiometricPrompt reliably,
     * invokes [onLaunchLegacyCredentialIntent] with a KeyguardManager confirmation Intent.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock FinLedger",
        subtitle: String = "Use your fingerprint, face, or device PIN",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit,
        onLaunchLegacyCredentialIntent: (Intent) -> Unit
    ) {
        val capability = checkCapability(activity)
        if (capability is DeviceLockCapability.Unavailable) {
            onError(capability.reason)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_CANCELED
                        ) {
                            onCancelled()
                        } else {
                            onError(errString.toString().ifBlank { "Authentication failed. Please try again." })
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        // Prompt remains open; user can retry fingerprint/PIN
                    }
                }
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(API30_AUTHENTICATORS)
                .build()
            prompt.authenticate(info)
        } else {
            val km = activity.getSystemService(KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val intent = km?.createConfirmDeviceCredentialIntent(title, subtitle)
            if (intent != null) {
                onLaunchLegacyCredentialIntent(intent)
            } else {
                onError("Screen lock is not available on this device.")
            }
        }
    }
}
