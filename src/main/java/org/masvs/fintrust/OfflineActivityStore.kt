package org.masvs.fintrust

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal class OfflineActivityStore(context: Context) {
    private val preferences = context.getSharedPreferences("offline_activity", Context.MODE_PRIVATE)

    fun load(initialActivity: () -> String): String {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val cached = preferences.getString(RECORD, null)
        if (cached != null) {
            val key = keys.getKey(KEY_ALIAS, null) as? SecretKey
                ?: error("The offline activity key is unavailable")
            return decrypt(cached, key)
        }

        val key = keys.getKey(KEY_ALIAS, null) as? SecretKey ?: generateKey()
        val encoded = encrypt(initialActivity(), key)
        check(preferences.edit().putString(RECORD, encoded).commit()) {
            "Could not save offline activity"
        }
        return decrypt(encoded, key)
    }

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }

    private fun encrypt(value: String, key: SecretKey): String {
        val cipher = Cipher.getInstance(CIPHER).apply {
            init(Cipher.ENCRYPT_MODE, key)
            updateAAD(CONTEXT)
        }
        return JSONObject()
            .put("version", 1)
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(cipher.doFinal(value.toByteArray()), Base64.NO_WRAP))
            .toString()
    }

    private fun decrypt(encoded: String, key: SecretKey): String {
        val envelope = JSONObject(encoded)
        check(envelope.getInt("version") == 1) { "Unsupported offline activity format" }
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
        return Cipher.getInstance(CIPHER).run {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            updateAAD(CONTEXT)
            doFinal(ciphertext).decodeToString()
        }
    }

    private companion object {
        const val CIPHER = "AES/GCM/NoPadding"
        const val KEY_ALIAS = "fintrust_offline_activity"
        const val RECORD = "activity"
        val CONTEXT = "org.masvs.fintrust/offline-activity/v1".encodeToByteArray()
    }
}
