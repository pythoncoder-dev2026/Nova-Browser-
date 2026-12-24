package com.python.Nova.browser

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.python.Nova.security.CryptoHelper

/**
 * Biometric unlock bound to an Android Keystore CryptoObject (BIOMETRIC_STRONG) whenever available.
 * Cryptographically verifies the unlocked Cipher inside onAuthenticationSucceeded before granting access.
 * Gracefully falls back to device credential / weak biometric only if Strong biometric is not enrolled.
 */
object BiometricHelper {

    fun canAuthenticateStrong(activity: FragmentActivity): Boolean {
        val mgr = BiometricManager.from(activity)
        return mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun canAuthenticate(activity: FragmentActivity): Boolean {
        val mgr = BiometricManager.from(activity)
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return mgr.canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!canAuthenticate(activity)) {
            onError("Set up a fingerprint, face unlock, or screen lock in Android Settings to use biometric protection.")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val useStrongCrypto = canAuthenticateStrong(activity)
        val unlockCipher = if (useStrongCrypto) CryptoHelper.createBiometricUnlockCipher() else null

        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    if (unlockCipher != null) {
                        val verified = runCatching {
                            val cipher = result.cryptoObject?.cipher ?: error("Missing CryptoObject cipher")
                            cipher.doFinal(byteArrayOf(0x4E, 0x4F, 0x56, 0x41)).isNotEmpty()
                        }.getOrDefault(false)
                        if (!verified) {
                            CryptoHelper.resetBiometricUnlockKey()
                            onError("Hardware biometric verification failed. Please try again.")
                            return
                        }
                    }
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            }
        )

        if (unlockCipher != null) {
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText("Cancel")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .build()
            prompt.authenticate(info, BiometricPrompt.CryptoObject(unlockCipher))
        } else {
            val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(allowed)
                .build()
            prompt.authenticate(info)
        }
    }
}
