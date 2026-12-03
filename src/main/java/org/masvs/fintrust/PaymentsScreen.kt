package org.masvs.fintrust

import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.inputmethod.InputMethodManager
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.net.URI
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.concurrent.thread

internal class PaymentsScreen : SectorScreen() {
    override val sector = "Payments & Transfers"
    private var readingBatch = false

    override fun renderOverview() {
        heading("Move money", "Review payments and transfers in your practice account.")
        Payment.entries.forEach { link(it.title, it.title, it.summary) }
        link(SHARE, SHARE, "Send a reference from your latest payment confirmation.")
        link(BATCH, BATCH, "Review multiple payments from a text document.")
    }

    override fun renderPage(page: String) {
        when (page) {
            SHARE -> renderShare()
            BATCH -> renderBatch()
            else -> Payment.entries.firstOrNull { it.title == page }?.let(::renderPayment)
        }
    }

    private fun renderPayment(payment: Payment) {
        heading(payment.heading, payment.summary)
        val record = state.getBundle(payment.title)
        if (record == null) {
            val recipientType = if (payment == Payment.LINK) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            } else {
                InputType.TYPE_CLASS_TEXT
            }
            val recipient = field(payment.recipientLabel, inputType = recipientType).apply {
                filters = arrayOf(InputFilter.LengthFilter(if (payment == Payment.LINK) 512 else 80))
            }
            val amount = field(
                "Amount (${payment.currency})",
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            ).apply { filters = arrayOf(InputFilter.LengthFilter(18)) }
            button(payment.reviewAction) {
                val input = recipient.text.toString().trim()
                val reference = payment.reference(input)
                val total = payment.amount(input = amount.text.toString().trim())
                recipient.error = if (reference == null) payment.referenceError else null
                amount.error = if (total == null) "Enter a positive amount in ${payment.currency}." else null
                if (reference != null && total != null) {
                    val detailLabel = if (payment == Payment.LINK) "Request origin" else payment.recipientLabel
                    state.putBundle(payment.title, paymentRecord(detailLabel, reference, total))
                    getSystemService(InputMethodManager::class.java)
                        ?.hideSoftInputFromWindow(amount.windowToken, 0)
                    refresh()
                }
            }
            return
        }

        row(record.getString(DETAIL_LABEL).orEmpty(), record.getString(DETAIL).orEmpty())
        row("Total", record.getString(TOTAL).orEmpty())
        val confirmation = record.getString(CONFIRMATION)
        if (confirmation != null) {
            renderConfirmation(payment.title, confirmation)
        } else {
            copy("Review these details before confirming your practice payment.")
            renderMessage(payment.title)
            button(payment.confirmAction) {
                if (payment == Payment.CHECKOUT) confirmCheckout() else complete(payment.title)
            }
            button("Start over", primary = false) { reset(payment.title) }
        }
    }

    private fun confirmCheckout() {
        if (state.getBoolean(CHECKOUT_PENDING)) return
        val keyguard = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val request = keyguard?.createConfirmDeviceCredentialIntent(
            "Approve checkout", "Confirm this practice purchase with your device screen lock.",
        )
        if (request == null) {
            showMessage(Payment.CHECKOUT.title, "Set up a device screen lock to approve checkout.")
            return
        }
        state.putBoolean(CHECKOUT_PENDING, true)
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(request, CHECKOUT_REQUEST)
        } catch (_: android.content.ActivityNotFoundException) {
            state.remove(CHECKOUT_PENDING)
            showMessage(Payment.CHECKOUT.title, "Device confirmation is unavailable.")
        }
    }

    private fun renderShare() {
        heading("Share transfer details", "Send a reference to an app you choose.")
        val reference = state.getString(LATEST_CONFIRMATION)
        if (reference == null) {
            notice("Complete a practice payment to create a shareable reference.")
            link(Payment.TRANSFER.title, Payment.TRANSFER.title, Payment.TRANSFER.summary)
        } else {
            row("Confirmation reference", reference)
            row("Shared details", "Confirmation reference only")
            button("Share") { shareConfirmation(SHARE, reference) }
        }
        renderMessage(SHARE)
    }

    private fun renderBatch() {
        heading("Import payment batch", "Choose a text file with one recipient and USD amount per line, separated by a comma.")
        if (readingBatch) {
            notice("Reading payment batch…")
            return
        }
        val record = state.getBundle(BATCH)
        if (record == null) {
            renderMessage(BATCH)
            button("Choose payment file") {
                val request = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/*"
                }
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(request, BATCH_REQUEST)
                } catch (_: android.content.ActivityNotFoundException) {
                    showMessage(BATCH, "A document picker is unavailable.")
                }
            }
            return
        }
        row("Payments", record.getString(DETAIL).orEmpty())
        row("Total", record.getString(TOTAL).orEmpty())
        val confirmation = record.getString(CONFIRMATION)
        if (confirmation != null) {
            renderConfirmation(BATCH, confirmation)
        } else {
            record.getStringArrayList(BATCH_RECIPIENTS).orEmpty()
                .zip(record.getStringArrayList(BATCH_AMOUNTS).orEmpty())
                .forEach { (recipient, amount) -> row(recipient, amount) }
            button("Confirm batch") { complete(BATCH) }
            button("Choose another file", primary = false) { reset(BATCH) }
        }
    }

    @Deprecated("Activity result callbacks are provided by the platform Activity.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            CHECKOUT_REQUEST -> if (state.getBoolean(CHECKOUT_PENDING)) {
                state.remove(CHECKOUT_PENDING)
                if (resultCode == RESULT_OK) {
                    complete(Payment.CHECKOUT.title)
                } else {
                    showMessage(Payment.CHECKOUT.title, "Checkout approval was canceled.")
                }
            }
            BATCH_REQUEST -> if (resultCode == RESULT_OK) data?.data?.let(::readBatch)
        }
    }

    private fun readBatch(uri: Uri) {
        readingBatch = true
        state.remove(messageKey(BATCH))
        refresh()
        thread(name = "payment-batch-reader") {
            val result = runCatching {
                require(uri.scheme == "content")
                val bytes = requireNotNull(contentResolver.openInputStream(uri)).use { stream ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(1024)
                    while (true) {
                        val size = stream.read(chunk)
                        if (size < 0) break
                        require(buffer.size() + size <= MAX_BATCH_BYTES)
                        buffer.write(chunk, 0, size)
                    }
                    buffer.toByteArray()
                }
                val lines = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
                    .toString().lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
                require(lines.size in 1..MAX_BATCH_PAYMENTS)
                val items = lines.map { line ->
                    val parts = line.split(',', limit = 2)
                    require(parts.size == 2)
                    val recipient = requireNotNull(Payment.BILL.reference(parts[0].trim()))
                    val amount = requireNotNull(parseAmount(parts[1].trim(), 2))
                    recipient to amount
                }
                val total = items.fold(BigDecimal.ZERO) { sum, (_, amount) -> sum + amount }
                paymentRecord("Payments", items.size.toString(), "${total.toPlainString()} USD").apply {
                    putStringArrayList(BATCH_RECIPIENTS, ArrayList(items.map { it.first }))
                    putStringArrayList(BATCH_AMOUNTS, ArrayList(items.map { "${it.second.toPlainString()} USD" }))
                }
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                readingBatch = false
                val record = result.getOrNull()
                if (record == null) {
                    showMessage(BATCH, "Choose a valid file with up to $MAX_BATCH_PAYMENTS payments and positive USD amounts.")
                } else {
                    state.remove(messageKey(BATCH))
                    state.putBundle(BATCH, record)
                    refresh()
                }
            }
        }
    }

    private fun complete(page: String) {
        val record = state.getBundle(page) ?: return
        if (record.containsKey(CONFIRMATION)) return
        val reference = UUID.randomUUID().toString().uppercase()
        record.putString(CONFIRMATION, reference)
        state.putString(LATEST_CONFIRMATION, reference)
        state.remove(messageKey(page))
        refresh()
    }

    private fun reset(page: String) {
        state.remove(page)
        state.remove(messageKey(page))
        refresh()
    }

    private fun renderConfirmation(page: String, reference: String) {
        row("Confirmation reference", reference)
        statusBanner("AUTHORIZED", "Practice payment confirmed for this session.", StatusTone.AUTHORIZED)
        renderMessage(page)
        button("Share confirmation") { shareConfirmation(page, reference) }
        button("Start another", primary = false) { reset(page) }
    }

    private fun shareConfirmation(page: String, reference: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Payment confirmation $reference")
        }
        if (!launch(Intent.createChooser(share, "Share confirmation"))) {
            showMessage(page, "Sharing is unavailable.")
        }
    }

    private fun paymentRecord(label: String, detail: String, total: String) = Bundle().apply {
        putString(DETAIL_LABEL, label)
        putString(DETAIL, detail)
        putString(TOTAL, total)
    }

    private fun renderMessage(page: String) {
        state.getString(messageKey(page))?.let { statusBanner("BLOCKED", it, StatusTone.BLOCKED) }
    }

    private fun showMessage(page: String, message: String) {
        state.putString(messageKey(page), message)
        refresh()
    }

    private fun messageKey(page: String) = "$page message"

    private enum class Payment(
        val title: String,
        val heading: String,
        val summary: String,
        val recipientLabel: String,
        val reviewAction: String,
        val confirmAction: String,
        val currency: String = "USD",
        val scale: Int = 2,
    ) {
        TRANSFER("Transfer", "Send a transfer", "Review the recipient and amount before sending.",
            "Recipient", "Review transfer", "Confirm transfer", "BTC", 8),
        LINK("Payment link", "Review a payment request", "Review a request link locally before approving payment.",
            "Payment request link", "Review request", "Approve payment"),
        BILL("Pay a bill", "Pay a service bill", "Use the reference on your bill to review a payment.",
            "Bill reference", "Review bill", "Confirm payment"),
        CHECKOUT("Checkout", "Complete checkout", "Review an order and confirm it with your device screen lock.",
            "Order reference", "Review order", "Approve checkout"),
        ALERT("Payment alert", "Review a payment alert", "Check the pending payment details before approving.",
            "Payment reference", "Review alert", "Approve alert"),
        ;

        val referenceError: String
            get() = if (this == LINK) "Enter a valid HTTPS request link." else "Enter a valid ${recipientLabel.lowercase()}."

        fun reference(input: String): String? {
            if (this != LINK) return input.takeIf { it.length in 1..80 && it.none(Char::isISOControl) }
            if (input.length !in 1..512 || input.any { it.isWhitespace() || it.isISOControl() }) return null
            val uri = runCatching { URI(input) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.host == null || uri.userInfo != null) return null
            return uri.rawAuthority.takeIf { uri.port == -1 || uri.port in 1..65535 }
        }

        fun amount(input: String): String? = parseAmount(input, scale)?.let { "${it.toPlainString()} $currency" }
    }

    private companion object {
        const val SHARE = "Share details"
        const val BATCH = "Import batch"
        const val DETAIL_LABEL = "detail_label"
        const val DETAIL = "detail"
        const val TOTAL = "total"
        const val CONFIRMATION = "confirmation"
        const val LATEST_CONFIRMATION = "latest_confirmation"
        const val CHECKOUT_PENDING = "checkout_pending"
        const val BATCH_RECIPIENTS = "batch_recipients"
        const val BATCH_AMOUNTS = "batch_amounts"
        const val CHECKOUT_REQUEST = 101
        const val BATCH_REQUEST = 102
        const val MAX_BATCH_BYTES = 8192
        const val MAX_BATCH_PAYMENTS = 50

        fun parseAmount(input: String, scale: Int): BigDecimal? = input
            .takeIf { it.length <= 18 && it.matches(Regex("[0-9]{1,9}(\\.[0-9]{1,$scale})?")) }
            ?.toBigDecimalOrNull()
            ?.takeIf { it.signum() > 0 }
            ?.setScale(scale)
    }
}
