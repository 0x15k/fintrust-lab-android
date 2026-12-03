package org.masvs.fintrust

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.TimeUnit

class ReceiptFileProvider : FileProvider()

internal object ReceiptExport {
    fun createShareIntent(context: Context, reference: String, name: String, date: String, amount: String): Intent {
        val directory = File(context.cacheDir, "receipt_exports")
        directory.mkdirs()
        check(directory.isDirectory) { "Could not prepare receipt exports" }
        val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
        directory.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }

        val file = File.createTempFile("FinTrust-receipt-", ".pdf", directory)
        try {
            writePdf(file, reference, name, date, amount)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.receipts", file)
            return Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("FinTrust receipt", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    private fun writePdf(file: File, reference: String, name: String, date: String, amount: String) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            try {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = 24f
                }
                page.canvas.drawText("FinTrust receipt", 48f, 64f, paint)
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 14f
                page.canvas.drawText(reference, 48f, 102f, paint)
                page.canvas.drawText(name, 48f, 136f, paint)
                page.canvas.drawText(date, 48f, 158f, paint)
                page.canvas.drawText(amount, 48f, 180f, paint)
            } finally {
                document.finishPage(page)
            }
            file.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }
}
