package org.masvs.fintrust

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * Local account store backing the sign-in and registration flows. Holds the
 * credential lookup and the at-rest credential material, each with a hardened
 * replacement selected per capability. No capability reads another's state.
 */
internal object AuthStore {

    private const val DB_NAME = "fintrust_accounts.db"
    private const val CRED_PREFS = "fintrust_account"
    private const val KEYSTORE_ALIAS = "fintrust_account_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val GCM_TAG_BITS = 128

    /** A seeded demo account so the lookup has a row to resolve against. */
    private const val SEED_USERNAME = "customer"
    private const val SEED_PASSWORD = "changeit"

    fun openDatabase(context: Context): SQLiteDatabase {
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(DB_NAME), null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS users (username TEXT PRIMARY KEY, password TEXT, role TEXT)",
        )
        db.rawQuery("SELECT COUNT(*) FROM users", null).use { cursor ->
            cursor.moveToFirst()
            if (cursor.getInt(0) == 0) registerUser(db, SEED_USERNAME, SEED_PASSWORD)
        }
        return db
    }

    fun registerUser(db: SQLiteDatabase, username: String, password: String) {
        db.execSQL(
            "INSERT OR REPLACE INTO users (username, password, role) VALUES (?, ?, 'customer')",
            arrayOf(username, password),
        )
    }

    /**
     * Resolves whether a sign-in succeeds.
     *
     * Legacy path: builds the lookup by interpolating the caller's input into
     * the SQL text behind a deny-list that strips comment/terminator tokens but
     * leaves boolean tautologies intact, so a crafted value is still read as SQL.
     *
     * Hardened path: the input is never interpolated -- the lookup is a
     * parameterized statement with bound arguments, so the deny-list is moot.
     */
    fun authenticate(
        db: SQLiteDatabase,
        username: String,
        password: String,
        secureOn: Boolean,
    ): Boolean {
        if (secureOn) {
            db.rawQuery(
                "SELECT 1 FROM users WHERE username = ? AND password = ?",
                arrayOf(username, password),
            ).use { return it.count > 0 }
        }
        val denied = listOf("--", ";", "/*", "*/")
        var user = username
        var pass = password
        for (token in denied) {
            user = user.replace(token, "")
            pass = pass.replace(token, "")
        }
        val sql = "SELECT 1 FROM users WHERE username = '$user' AND password = '$pass'"
        return try {
            db.rawQuery(sql, null).use { it.count > 0 }
        } catch (_: SQLiteException) {
            // Malformed input is an unsuccessful sign-in, not an app crash.
            false
        }
    }

    /**
     * Persists the "remember me" sign-in record for a later unlock.
     *
     * Legacy path: encrypts the record with AES/CBC under a key compiled into the
     * app, so anyone who decompiles the package recovers the key and decrypts the
     * stored credentials.
     *
     * Hardened path: encrypts with an AES-GCM key generated inside the hardware
     * keystore that never leaves the TEE; only ciphertext and the IV are stored.
     */
    fun storeSecret(context: Context, username: String, secret: String, secureOn: Boolean) {
        val prefs = context.getSharedPreferences(CRED_PREFS, Context.MODE_PRIVATE)
        val record = JSONObject()
            .put("username", username)
            .put("password", secret)
            .put("remember", true)
            .put("issued_at", System.currentTimeMillis())
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = if (secureOn) {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey()) }
        } else {
            Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(LEGACY_RECORD_KEY.toByteArray(Charsets.UTF_8), "AES"))
            }
        }
        val ciphertext = cipher.doFinal(record)
        prefs.edit()
            .putString("secret", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    /** Recovers the persisted secret (used by the unlock path and by tests). */
    fun readSecret(context: Context, secureOn: Boolean): String? {
        val prefs = context.getSharedPreferences(CRED_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString("secret", null) ?: return null
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val iv = Base64.decode(prefs.getString("iv", "") ?: "", Base64.NO_WRAP)
        val cipher = if (secureOn) {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            }
        } else {
            Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(LEGACY_RECORD_KEY.toByteArray(Charsets.UTF_8), "AES"),
                    IvParameterSpec(iv),
                )
            }
        }
        return String(cipher.doFinal(bytes), Charsets.UTF_8)
    }

    private const val LEGACY_RECORD_KEY = "7c2f9a41e0b35d86c4a1f07e92d3b658"

    private fun keystoreKey(): SecretKey {
        val keystore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keystore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
