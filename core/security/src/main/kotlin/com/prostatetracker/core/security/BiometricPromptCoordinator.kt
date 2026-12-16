package com.prostatetracker.core.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Disponibilidade de autenticação forte / credencial do dispositivo.
 */
enum class BiometricCapability {
    AVAILABLE,
    NO_HARDWARE,
    NONE_ENROLLED,
    UNAVAILABLE,
}

/**
 * Wrapper AndroidX Biometric (`minSdk = 28`):
 * - API 30+ (Android 11+): utiliza `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` com suporte a `CryptoObject`.
 * - API 28–29 (Android 9–10): utiliza `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` (sem `CryptoObject`,
 *   conforme limitação oficial do AndroidX Biometric anterior à API 30).
 * - Nunca coleta, acessa ou armazena templates biométricos.
 */
@Singleton
class BiometricPromptCoordinator @Inject constructor() {

    fun checkCapability(context: Context): BiometricCapability {
        val manager = BiometricManager.from(context)
        val authenticators = resolvedAuthenticators()
        return when (manager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricCapability.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NONE_ENROLLED
            else -> BiometricCapability.UNAVAILABLE
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String? = null,
        cryptoObject: BiometricPrompt.CryptoObject? = null,
        onSuccess: (BiometricPrompt.AuthenticationResult) -> Unit,
        onCancelled: () -> Unit,
        onError: (errorCode: Int, errorMessage: CharSequence) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess(result)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                ) {
                    onCancelled()
                } else {
                    onError(errorCode, errString)
                }
            }
        }

        val authenticators = resolvedAuthenticators()
        val effectiveCryptoObject = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cryptoObject
        } else {
            null
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply {
                if (!subtitle.isNullOrBlank()) {
                    setSubtitle(subtitle)
                }
            }
            .setAllowedAuthenticators(authenticators)
            .build()

        val biometricPrompt = BiometricPrompt(activity, executor, callback)
        if (effectiveCryptoObject != null) {
            biometricPrompt.authenticate(promptInfo, effectiveCryptoObject)
        } else {
            biometricPrompt.authenticate(promptInfo)
        }
    }

    companion object {
        const val ALLOWED_AUTHENTICATORS: Int =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        const val ALLOWED_AUTHENTICATORS_API_28_29: Int =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        fun resolvedAuthenticators(sdkInt: Int = Build.VERSION.SDK_INT): Int =
            if (sdkInt >= Build.VERSION_CODES.R) {
                ALLOWED_AUTHENTICATORS
            } else {
                ALLOWED_AUTHENTICATORS_API_28_29
            }
    }
}
