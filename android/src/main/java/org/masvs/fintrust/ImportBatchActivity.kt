package org.masvs.fintrust

import android.content.Intent
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.math.BigDecimal
import kotlin.concurrent.thread

/**
 * "Import payment batch" — loads a batch of payments from a chosen file. The
 * hardened control reads the file as bounded comma-separated text; without it
 * the file is restored with Java object deserialization, so a crafted file drives
 * object construction inside the app during the read.
 */
internal class ImportBatchActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Import payment batch", "Load multiple payments from a batch file.")
        state.getString(SUMMARY)?.let { row("Imported", it) }
        state.getString(MESSAGE)?.let { statusBanner("BATCH", it, StatusTone.AUTHORIZED) }
        state.getString(ERROR)?.let { statusBanner("REJECTED", it, StatusTone.BLOCKED) }
        button("Choose payment file") {
            val request = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            if (!tryStartForResult(request)) {
                fail("A document picker is unavailable.")
            }
        }
    }

    override fun renderPage(page: String) = renderOverview()

    private fun tryStartForResult(request: Intent): Boolean = runCatching {
        @Suppress("DEPRECATION")
        startActivityForResult(request, BATCH_REQUEST)
        true
    }.getOrDefault(false)

    @Deprecated("Activity result callbacks are provided by the platform Activity.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == BATCH_REQUEST && resultCode == RESULT_OK) {
            data?.data?.let(::readBatch)
        }
    }

    private fun readBatch(uri: Uri) {
        thread(name = "payment-batch-import") {
            val bytes = runCatching { readBounded(uri) }.getOrNull()
            val secure = secureModeOn(SecureModeFlags.PLANT_PAYMENT_BATCH_DESERIALIZE)
            val result = if (bytes == null) {
                null
            } else if (secure) {
                parseCsv(bytes)
            } else {
                restoreObject(bytes)
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                if (result == null) {
                    fail("Choose a valid batch file of up to $MAX_BYTES bytes.")
                } else {
                    state.remove(ERROR)
                    state.putString(SUMMARY, result.first)
                    state.putString(MESSAGE, result.second)
                    refresh()
                }
            }
        }
    }

    private fun readBounded(uri: Uri): ByteArray =
        requireNotNull(contentResolver.openInputStream(uri)).use { stream ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(2048)
            while (true) {
                val size = stream.read(chunk)
                if (size < 0) break
                require(buffer.size() + size <= MAX_BYTES)
                buffer.write(chunk, 0, size)
            }
            buffer.toByteArray()
        }

    /** Bounded comma-separated parse: the file is only ever read as text. */
    private fun parseCsv(bytes: ByteArray): Pair<String, String>? {
        val lines = bytes.toString(Charsets.UTF_8).lineSequence()
            .map(String::trim).filter(String::isNotEmpty).toList()
        if (lines.isEmpty() || lines.size > MAX_ROWS) return null
        var total = BigDecimal.ZERO
        for (line in lines) {
            val parts = line.split(',', limit = 2)
            if (parts.size != 2) return null
            val amount = parts[1].trim().toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: return null
            total = total.add(amount)
        }
        return "${lines.size} payments" to "Imported ${lines.size} payments totaling ${total.toPlainString()} USD."
    }

    /** Legacy restore path: reconstructs the batch via Java object deserialization. */
    private fun restoreObject(bytes: ByteArray): Pair<String, String>? = runCatching {
        ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() }
    }.getOrNull()?.let { restored ->
        "${restored.javaClass.simpleName} batch" to "Imported a ${restored.javaClass.name} payment batch."
    }

    private fun fail(message: String) {
        state.remove(SUMMARY)
        state.remove(MESSAGE)
        state.putString(ERROR, message)
        refresh()
    }

    private companion object {
        const val BATCH_REQUEST = 301
        const val MAX_BYTES = 65536
        const val MAX_ROWS = 200
        const val SUMMARY = "summary"
        const val MESSAGE = "message"
        const val ERROR = "error"
    }
}
