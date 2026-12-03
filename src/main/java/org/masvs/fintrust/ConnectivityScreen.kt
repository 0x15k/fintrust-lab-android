package org.masvs.fintrust

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.widget.EditText
import java.io.File
import java.math.BigDecimal
import java.security.MessageDigest
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Device connectivity, offline rate estimates, and service information. */
internal class ConnectivityScreen : SectorScreen() {
    override val sector = "Connectivity & IPC"

    private val preferences by lazy { getPreferences(Context.MODE_PRIVATE) }
    private var scanInProgress = false
    private var displayingScan = false

    override fun renderOverview() {
        displayingScan = false
        copy("Check your connection, review service updates, and verify this installation.")
        link(RATES, "Rates", "Estimate a conversion using a quoted exchange rate")
        link(BRANCH, "Branch link", "Check your device connection before contacting a branch")
        link(SYNC, "Background sync", "Manage automatic status checks")
        link(PORTAL, "Service portal", "Review account service notices")
        link(SCAN, "Fraud scan", "Create a support checksum for this installation")
    }

    override fun renderPage(page: String) {
        displayingScan = page == SCAN
        when (page) {
            RATES -> renderRates()
            BRANCH -> renderBranch()
            SYNC -> renderSync()
            PORTAL -> renderPortal()
            SCAN -> renderScan()
        }
    }

    override fun onResume() {
        super.onResume()
        if (preferences.getBoolean(AUTOMATIC_CHECK, false)) {
            recordConnection()
            refresh()
        }
    }

    private fun renderRates() {
        heading("Estimate a conversion", "Calculate the US dollar value of a euro amount using a rate you provide.")
        row("Currency pair", "EUR / USD")
        val amount = rateInput("Amount in EUR", RATE_AMOUNT)
        val rate = rateInput("USD per euro", RATE_VALUE)
        state.getString(RATE_RESULT)?.let {
            row("Estimated value", it)
            statusBanner("CALCULATED", "Estimated value: $it", StatusTone.AUTHORIZED)
        }
        if (state.getBoolean(RATE_INVALID)) {
            statusBanner(
                "BLOCKED",
                "Enter a positive amount and exchange rate with up to eight decimal places.",
                StatusTone.BLOCKED,
            )
        }
        button("Calculate estimate") {
            val euroAmount = positiveDecimal(amount.text.toString().trim())
            val dollarsPerEuro = positiveDecimal(rate.text.toString().trim())
            val estimate = if (euroAmount != null && dollarsPerEuro != null) {
                NumberFormat.getCurrencyInstance(Locale.US).apply {
                    currency = Currency.getInstance("USD")
                }.format(euroAmount.multiply(dollarsPerEuro))
            } else null
            state.putString(RATE_RESULT, estimate)
            state.putBoolean(RATE_INVALID, estimate == null)
            refresh()
        }
    }

    private fun rateInput(label: String, draftKey: String): EditText =
        field(label, state.getString(draftKey).orEmpty(), DECIMAL).apply {
            filters = arrayOf(InputFilter.LengthFilter(RATE_INPUT_LIMIT))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(text: Editable?) {
                    state.putString(draftKey, text?.toString().orEmpty())
                }
            })
        }

    private fun renderBranch() {
        heading("Check your connection", "Check whether this device can reach the internet before contacting a branch.")
        row("Branch service", "Available through your bank’s support channels")
        renderConnectionStatus()
        button("Check connection") {
            recordConnection()
            refresh()
        }
    }

    private fun renderSync() {
        heading("Manage status checks", "Choose whether FinTrust checks connectivity when you return to the app.")
        val automatic = preferences.getBoolean(AUTOMATIC_CHECK, false)
        row("Automatic status checks", if (automatic) "On" else "Off")
        renderConnectionStatus()
        button(if (automatic) "Turn automatic checks off" else "Turn automatic checks on") {
            preferences.edit().putBoolean(AUTOMATIC_CHECK, !automatic).apply()
            if (!automatic) recordConnection()
            refresh()
        }
        button("Check now", primary = false) {
            recordConnection()
            refresh()
        }
    }

    private fun renderPortal() {
        heading("Service notices", "Keep track of the service information available on this device.")
        row("Account records", "Open saved activity and receipts from Activity.")
        row("Connection status", state.getString(CONNECTION_STATUS) ?: "Check required")
        val reviewed = state.getBoolean(PORTAL_REVIEWED)
        if (reviewed) {
            statusBanner("REVIEWED", "Service information reviewed.", StatusTone.AUTHORIZED)
        } else {
            button("Mark as reviewed") {
                state.putBoolean(PORTAL_REVIEWED, true)
                refresh()
            }
        }
    }

    private fun renderScan() {
        heading("Device installation check", "Create a checksum of this installation for a support review.")
        row("Scope", "Installed base application")
        val digest = state.getString(SCAN_DIGEST)
        val resultText = state.getString(SCAN_RESULT)
        if (resultText != null) {
            row("Scan result", resultText)
            digest?.let { row("SHA-256", it) }
            if (digest != null) {
                statusBanner("VERIFIED", resultText, StatusTone.AUTHORIZED)
            } else {
                statusBanner("BLOCKED", resultText, StatusTone.BLOCKED)
            }
        }
        if (scanInProgress) {
            notice("Reading the installed application…")
            return
        }
        button("Run installation check") {
            scanInProgress = true
            state.remove(SCAN_RESULT)
            state.remove(SCAN_DIGEST)
            refresh()
            val apk = File(applicationInfo.sourceDir)
            scanExecutor.execute {
                val result = runCatching { checksum(apk) }
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    scanInProgress = false
                    result.getOrNull()?.let { state.putString(SCAN_DIGEST, it) }
                    state.putString(
                        SCAN_RESULT,
                        if (result.isSuccess) "Checksum created for support review."
                        else "The installed application could not be read.",
                    )
                    if (displayingScan) refresh()
                }
            }
        }
    }

    private fun renderConnectionStatus() {
        val status = state.getString(CONNECTION_STATUS)
        row("Device connection", status ?: "Ready to check")
        val lastCheck = state.getLong(CONNECTION_CHECK)
        if (lastCheck != 0L) {
            row("Last checked", DateFormat.getDateTimeInstance().format(Date(lastCheck)))
        }
        when (status) {
            null -> Unit
            "Internet access validated by Android" -> statusBanner("CONNECTED", status, StatusTone.AUTHORIZED)
            "Network connected · Internet access unverified" -> statusBanner("UNVERIFIED", status, StatusTone.INFO)
            else -> statusBanner("BLOCKED", status, StatusTone.BLOCKED)
        }
    }

    private fun recordConnection() {
        val manager = getSystemService(ConnectivityManager::class.java)
        val capabilities = manager?.let { connectivity ->
            connectivity.activeNetwork?.let(connectivity::getNetworkCapabilities)
        }
        val status = when {
            manager == null -> "Connection status unavailable"
            capabilities == null -> "No active network"
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) ->
                "Network sign-in required"
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ->
                "Internet access validated by Android"
            else -> "Network connected · Internet access unverified"
        }
        state.putString(CONNECTION_STATUS, status)
        state.putLong(CONNECTION_CHECK, System.currentTimeMillis())
    }

    private fun positiveDecimal(text: String): BigDecimal? {
        if (!decimalPattern.matches(text)) return null
        return text.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    }

    private fun checksum(apk: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        apk.inputStream().buffered().use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = stream.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val RATES = "Rates"
        const val BRANCH = "Branch link"
        const val SYNC = "Background sync"
        const val PORTAL = "Service portal"
        const val SCAN = "Fraud scan"
        const val AUTOMATIC_CHECK = "automatic_check"
        const val CONNECTION_STATUS = "connection_status"
        const val CONNECTION_CHECK = "connection_check"
        const val PORTAL_REVIEWED = "portal_reviewed"
        const val RATE_AMOUNT = "rate_amount"
        const val RATE_VALUE = "rate_value"
        const val RATE_RESULT = "rate_result"
        const val RATE_INVALID = "rate_invalid"
        const val RATE_INPUT_LIMIT = 21
        const val SCAN_RESULT = "scan_result"
        const val SCAN_DIGEST = "scan_digest"
        const val DECIMAL = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val decimalPattern = Regex("[0-9]{1,12}([.,][0-9]{1,8})?")
        val scanExecutor = Executors.newSingleThreadExecutor()
    }
}
