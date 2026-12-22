package dev.agentrelay.app.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * A fingerprint, face or screen-lock check before an approval. Approving starts real work and can spend
 * money, so it gets the same check as a payment. Phones with no lock at all approve without a prompt.
 */
fun confirmWithDevice(activity: FragmentActivity, title: String, subtitle: String, onOk: () -> Unit) {
    val allowed = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    if (BiometricManager.from(activity).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
        onOk(); return
    }
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
    })
    prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
        .setTitle(title).setSubtitle(subtitle).setAllowedAuthenticators(allowed).build())
}
