package org.masvs.fintrust

import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * "Confirm payment" — authorizes a payment behind a biometric prompt. The
 * hardened control binds the authorization to a key-store key that is released
 * only by a successful biometric, so the payment proceeds only when the key
 * operation succeeds; without it the authorization rests on the prompt's success
 * callback alone, which carries no cryptographic proof that a biometric ran.
 */
internal class ConfirmPaymentActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Confirm payment", "Authorize this payment with your biometric.")
        row("Payee", "Practice payee")
        row("Amount", "USD 320.00")
        if (state.getBoolean(AUTHORIZED)) {
            statusBanner("AUTHORIZED", "Payment authorized.", StatusTone.AUTHORIZED)
            return
        }
        state.getString(DECLINED)?.let { statusBanner("DECLINED", it, StatusTone.BLOCKED) }
        button("Authorize with biometrics") {
            if (secureModeOn(SecureModeFlags.PLANT_PAYMENT_BIOMETRIC_GATE)) authorizeKeyBound() else authorizeResultOnly()
        }
    }

    override fun renderPage(page: String) = renderOverview()

    /** Authorization rests on the success callback only — no cryptographic binding. */
    private fun authorizeResultOnly() {
        prompt().authenticate(
            CancellationSignal(), mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    state.putBoolean(AUTHORIZED, true)
                    state.remove(DECLINED)
                    refresh()
                }
            },
        )
    }

    /** Authorization requires a key-store key released only by a real biometric. */
    private fun authorizeKeyBound() {
        val cipher = runCatching { initCipher() }.getOrNull()
        if (cipher == null) {
            decline("Set up a device biometric to authorize this payment.")
            return
        }
        prompt().authenticate(
            BiometricPrompt.CryptoObject(cipher), CancellationSignal(), mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val sealed = runCatching {
                        result.cryptoObject?.cipher?.doFinal(CONFIRMATION_TOKEN.toByteArray())
                    }.getOrNull()
                    if (sealed != null) {
                        state.putBoolean(AUTHORIZED, true)
                        state.remove(DECLINED)
                    } else {
                        state.putString(DECLINED, "Biometric key release failed — payment not authorized.")
                    }
                    refresh()
                }
            },
        )
    }

    private fun prompt(): BiometricPrompt = BiometricPrompt.Builder(this)
        .setTitle("Confirm payment")
        .setSubtitle("Authorize this practice payment")
        .setNegativeButton("Cancel", mainExecutor) { _, _ -> decline("Payment authorization canceled.") }
        .build()

    private fun decline(message: String) {
        state.putString(DECLINED, message)
        refresh()
    }

    private fun initCipher(): Cipher {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = (store.getKey(KEY_ALIAS, null) as? SecretKey) ?: generateKey()
        return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "payment_confirmation_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val CONFIRMATION_TOKEN = "payment-confirmation"
        const val AUTHORIZED = "authorized"
        const val DECLINED = "declined"
    }
}
