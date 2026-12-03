package org.masvs.fintrust

import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.math.roundToInt

internal class CardsScreen : SectorScreen() {
    override val sector = "Cards & Crypto"
    private var creatingToken = false

    override fun renderOverview() {
        heading("Manage cards and custody", "View your card, create a local token, or check device readiness for custody.")
        link(MY_CARD, "My card", "View your masked digital card")
        link(CARD_TOKEN, "Card token", "Create a token preview on this device")
        link(CUSTODY, "Custody vault", "Check your device screen lock")
    }

    override fun renderPage(page: String) {
        when (page) {
            MY_CARD -> renderCard()
            CARD_TOKEN -> renderToken()
            CUSTODY -> renderCustody()
        }
    }

    private fun renderCard() {
        copy("Digital card preview")
        val suffix = cardSuffix()
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(cardDp(18), cardDp(20), cardDp(18), cardDp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(38, 44, 52), Color.rgb(18, 21, 26)),
            ).apply { cornerRadius = cardDp(16).toFloat() }
            addView(TextView(context).apply {
                text = "FinTrust"
                textSize = 16f
                setTextColor(Color.rgb(245, 204, 67))
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(View(context).apply {
                background = GradientDrawable().apply {
                    setColor(Color.rgb(245, 204, 67))
                    cornerRadius = cardDp(4).toFloat()
                }
            }, LinearLayout.LayoutParams(cardDp(34), cardDp(24)).apply {
                topMargin = cardDp(14)
            })
            addView(TextView(context).apply {
                text = "••••  ••••  ••••  $suffix"
                contentDescription = "Digital card ending in $suffix"
                textSize = 22f
                typeface = Typeface.MONOSPACE
                setPadding(0, cardDp(16), 0, 0)
                setTextColor(Color.WHITE)
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = cardDp(16) })
        statusBanner(
            "PROTECTED",
            "Preview displays only the last four digits of a generated card reference.",
            StatusTone.AUTHORIZED,
        )
        button("Create card token") { open(CARD_TOKEN) }
    }

    private fun renderToken() {
        heading("Tokenize card", "Create a local token for your digital card preview.")
        row("Selected card", "Digital card ending in ${cardSuffix()}")
        state.getString(TOKEN_REFERENCE)?.let { row("Token reference", it) }
        state.getString(TOKEN_STATUS)?.let { message ->
            if (state.getBoolean(TOKEN_OK)) {
                statusBanner("AUTHORIZED", message, StatusTone.AUTHORIZED)
            } else {
                statusBanner("BLOCKED", message, StatusTone.BLOCKED)
            }
        }
        if (creatingToken) {
            copy("Creating card token…")
        } else {
            button(if (state.containsKey(TOKEN_REFERENCE)) "Create another token" else "Create token") {
                createToken()
            }
        }
    }

    private fun createToken() {
        val suffix = cardSuffix()
        creatingToken = true
        state.remove(TOKEN_STATUS)
        refresh()
        tokenExecutor.execute {
            val result = runCatching { sealToken(suffix) }
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    creatingToken = false
                    result.fold(
                        onSuccess = {
                            state.putString(TOKEN_REFERENCE, it)
                            state.putBoolean(TOKEN_OK, true)
                            state.putString(TOKEN_STATUS, "Local preview created with Android Keystore.")
                        },
                        onFailure = {
                            state.putBoolean(TOKEN_OK, false)
                            state.putString(TOKEN_STATUS, "Card token could not be created. Try again.")
                        },
                    )
                    refresh()
                }
            }
        }
    }

    private fun renderCustody() {
        heading("Check custody readiness", "Review the screen lock on this device.")
        val keyguard = getSystemService(KeyguardManager::class.java)
        when (keyguard?.isDeviceSecure) {
            true -> {
                row("Device screen lock", "Configured")
                statusBanner(
                    "AUTHORIZED",
                    "Device screen lock configured — custody access ready.",
                    StatusTone.AUTHORIZED,
                )
            }
            false -> {
                row("Device screen lock", "Required for custody access")
                statusBanner(
                    "BLOCKED",
                    "Device screen lock required — custody access blocked.",
                    StatusTone.BLOCKED,
                )
                button("Open device security settings", primary = false) {
                    if (!launch(Intent(Settings.ACTION_SECURITY_SETTINGS))) {
                        state.putString(CUSTODY_ERROR, "Could not open device security settings.")
                        refresh()
                    }
                }
            }
            null -> statusBanner("BLOCKED", "Device screen lock status is unavailable.", StatusTone.BLOCKED)
        }
        state.getString(CUSTODY_ERROR)?.let { statusBanner("BLOCKED", it, StatusTone.BLOCKED) }
        button("Re-check screen lock") {
            state.remove(CUSTODY_ERROR)
            refresh()
        }
    }

    private fun cardSuffix(): String = state.getString(CARD_SUFFIX) ?: String.format(
        Locale.ROOT, "%04d", SecureRandom().nextInt(10_000),
    ).also { state.putString(CARD_SUFFIX, it) }

    private fun cardDp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val MY_CARD = "My card"
        const val CARD_TOKEN = "Card token"
        const val CUSTODY = "Custody vault"
        const val CARD_SUFFIX = "card_suffix"
        const val TOKEN_REFERENCE = "token_reference"
        const val TOKEN_STATUS = "token_status"
        const val TOKEN_OK = "token_ok"
        const val CUSTODY_ERROR = "custody_error"
        const val KEY_PROVIDER = "AndroidKeyStore"
        const val TOKEN_KEY = "fintrust_local_card_token"
        val tokenExecutor = Executors.newSingleThreadExecutor()

        fun sealToken(suffix: String): String {
            val keyStore = KeyStore.getInstance(KEY_PROVIDER).apply { load(null) }
            val key = keyStore.getKey(TOKEN_KEY, null) as? SecretKey
                ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_PROVIDER).run {
                    init(
                        KeyGenParameterSpec.Builder(TOKEN_KEY, KeyProperties.PURPOSE_ENCRYPT)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .setKeySize(256)
                            .build(),
                    )
                    generateKey()
                }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
            val token = cipher.doFinal(suffix.encodeToByteArray())
            val digest = MessageDigest.getInstance("SHA-256").digest(cipher.iv + token)
            return digest.take(6).joinToString("") { String.format(Locale.ROOT, "%02X", it) }
        }
    }
}
