package org.masvs.fintrust

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import android.util.JsonReader
import android.util.JsonToken
import android.view.WindowManager
import java.io.StringReader
import java.util.concurrent.Executors

internal object FinTrustSettings {
    private const val preferencesName = "product_settings"
    private const val screenPrivacy = "screen_privacy"
    const val descriptionKey = "showDescriptions"

    private fun preferences(context: Context) =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    fun showDescriptions(context: Context) = preferences(context).getBoolean(descriptionKey, true)

    fun setShowDescriptions(context: Context, enabled: Boolean) =
        preferences(context).edit().putBoolean(descriptionKey, enabled).apply()

    fun screenPrivacyEnabled(context: Context) = preferences(context).getBoolean(screenPrivacy, false)

    fun setScreenPrivacy(context: Context, enabled: Boolean) =
        preferences(context).edit().putBoolean(screenPrivacy, enabled).apply()

    fun applyScreenPrivacy(activity: Activity) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (screenPrivacyEnabled(activity)) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
    }
}

internal class PrivacyScreen : SectorScreen() {
    override val sector = "Privacy & Settings"

    override fun renderOverview() {
        link("Screen privacy", "Screen privacy", "Control screen capture and sharing")
        link("Import settings", "Import settings", "Apply display preferences from a file")
        link("Backup & restore", "Backup & restore", "Export or restore your display preferences")
        link("Support", "Support", "Prepare a message for a support channel")
        link("About", "About", "App version and open-source information")
        link("Diagnostics", "Diagnostics", "Review the installed build and Android version")
    }

    override fun renderPage(page: String) {
        when (page) {
            "Screen privacy" -> renderScreenPrivacy()
            "Import settings" -> renderImport()
            "Backup & restore" -> renderBackup()
            "Support" -> renderSupport()
            "About" -> renderAbout()
            "Diagnostics" -> renderDiagnostics()
            else -> open("")
        }
    }

    private fun renderScreenPrivacy() {
        val enabled = FinTrustSettings.screenPrivacyEnabled(this)
        heading("Protect your screen", "Hide FinTrust windows from screenshots and screen sharing on this device.")
        row("Screen capture", if (enabled) "Blocked" else "Allowed")
        if (enabled) {
            statusBanner("PROTECTED", "Screen capture is blocked on FinTrust windows.", StatusTone.AUTHORIZED)
        } else {
            statusBanner("ALLOWED", "Screen capture is currently allowed on FinTrust windows.", StatusTone.BLOCKED)
        }
        button(if (enabled) "Allow screen capture" else "Block screen capture") {
            FinTrustSettings.setScreenPrivacy(this, !enabled)
            FinTrustSettings.applyScreenPrivacy(this)
            refresh()
        }
    }

    private fun renderImport() {
        heading("Import display settings", "Choose a FinTrust settings export to review.")
        row("Product descriptions", if (FinTrustSettings.showDescriptions(this)) "Shown" else "Hidden")
        button(if (FinTrustSettings.showDescriptions(this)) "Hide descriptions" else "Show descriptions", primary = false) {
            FinTrustSettings.setShowDescriptions(this, !FinTrustSettings.showDescriptions(this))
            refresh()
        }
        if (state.containsKey(pendingDescriptions)) {
            val show = state.getBoolean(pendingDescriptions)
            row("Proposed change", if (show) "Show product descriptions" else "Hide product descriptions")
            button("Apply display settings") {
                FinTrustSettings.setShowDescriptions(this, show)
                state.remove(pendingDescriptions)
                showStatus(importStatus, "Display settings updated.", ok = true)
            }
            button("Discard import", primary = false) {
                state.remove(pendingDescriptions)
                showStatus(importStatus, "Import discarded.", ok = true)
            }
        } else {
            button("Choose settings file") {
                pickDocument(Intent.ACTION_OPEN_DOCUMENT, importRequest, importStatus)
            }
        }
        renderStatusBanner(importStatus)
    }

    private fun renderBackup() {
        heading("Back up display settings", "Save a copy to a location you choose and import it again whenever you need it.")
        val allowsBackup = applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0
        row("Android app backup", if (allowsBackup) "Enabled" else "Disabled")
        if (allowsBackup) {
            statusBanner("BLOCKED", "Android app backup is enabled for this build.", StatusTone.BLOCKED)
        } else {
            statusBanner("PROTECTED", "Android app backup is disabled for this build.", StatusTone.AUTHORIZED)
        }
        row("Included in this export", "Product descriptions")
        button("Export display settings") {
            pickDocument(Intent.ACTION_CREATE_DOCUMENT, exportRequest, exportStatus)
        }
        button("Restore display settings", primary = false) {
            open("Import settings")
            pickDocument(Intent.ACTION_OPEN_DOCUMENT, importRequest, importStatus)
        }
        renderStatusBanner(exportStatus)
    }

    private fun renderSupport() {
        heading("Support message", "Prepare a draft and choose an app to share it with.")
        val message = field("Describe your issue", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        message.minLines = 3
        message.filters = arrayOf(InputFilter.LengthFilter(2000))
        button("Review message") {
            val draft = message.text.toString().trim()
            if (draft.isEmpty()) {
                message.error = "Enter a message."
                message.requestFocus()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Review your support draft")
                    .setMessage(draft)
                    .setNegativeButton("Edit", null)
                    .setPositiveButton("Share draft") { _, _ ->
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "FinTrust support")
                            putExtra(Intent.EXTRA_TEXT, draft)
                        }
                        if (!launch(Intent.createChooser(send, "Share support draft"))) {
                            message.error = "No app is available to share the draft."
                        }
                    }
                    .show()
            }
        }
    }

    private fun renderAbout() {
        heading("FinTrust", "Offline banking preview")
        row("App version", version())
        row("Open-source libraries", "AndroidX Core · Apache License 2.0")
    }

    private fun renderDiagnostics() {
        heading("Build & diagnostics", "Installed application and device information.")
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        row("App version", version())
        row("Build", if (debuggable) "Debuggable" else "Non-debuggable")
        row("Android API level", Build.VERSION.SDK_INT.toString())
        if (debuggable) {
            statusBanner("DEBUG BUILD", "This build is debuggable (FLAG_DEBUGGABLE).", StatusTone.BLOCKED)
        } else {
            statusBanner("RELEASE BUILD", "This build is non-debuggable.", StatusTone.AUTHORIZED)
        }
    }

    @Suppress("DEPRECATION")
    private fun version() = packageManager.getPackageInfo(packageName, 0).versionName ?: "Unavailable"

    @Suppress("DEPRECATION")
    private fun pickDocument(action: String, request: Int, statusKey: String) {
        val intent = Intent(action).apply {
            type = "application/json"
            addCategory(Intent.CATEGORY_OPENABLE)
            if (action == Intent.ACTION_CREATE_DOCUMENT) putExtra(Intent.EXTRA_TITLE, "FinTrust display settings.json")
        }
        try {
            startActivityForResult(intent, request)
        } catch (_: ActivityNotFoundException) {
            showStatus(statusKey, "No document picker is available.", ok = false)
        }
    }

    @Deprecated("Uses the platform Activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            importRequest -> readSettings(uri)
            exportRequest -> writeSettings(uri)
        }
    }

    private fun readSettings(uri: Uri) {
        files.execute {
            val result = runCatching {
                require(uri.scheme == "content")
                requireNotNull(contentResolver.openInputStream(uri)).buffered().use { stream ->
                    val buffer = ByteArray(4097)
                    var size = 0
                    while (size < buffer.size) {
                        val count = stream.read(buffer, size, buffer.size - size)
                        if (count < 0) break
                        size += count
                    }
                    require(size < buffer.size)
                    JsonReader(StringReader(String(buffer, 0, size, Charsets.UTF_8))).use { reader ->
                        reader.beginObject()
                        require(reader.nextName() == FinTrustSettings.descriptionKey)
                        require(reader.peek() == JsonToken.BOOLEAN)
                        val showDescriptions = reader.nextBoolean()
                        reader.endObject()
                        require(reader.peek() == JsonToken.END_DOCUMENT)
                        showDescriptions
                    }
                }
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                result.onSuccess {
                    state.remove(importStatus)
                    state.putBoolean(pendingDescriptions, it)
                    refresh()
                }.onFailure {
                    showStatus(importStatus, "Could not read a FinTrust display settings file.", ok = false)
                }
            }
        }
    }

    private fun writeSettings(uri: Uri) {
        val show = FinTrustSettings.showDescriptions(this)
        files.execute {
            val result = runCatching {
                require(uri.scheme == "content")
                requireNotNull(contentResolver.openOutputStream(uri, "wt")).writer(Charsets.UTF_8).use {
                    it.write("{\"${FinTrustSettings.descriptionKey}\":$show}\n")
                }
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                showStatus(
                    exportStatus,
                    if (result.isSuccess) "Display settings exported." else "Could not save display settings.",
                    ok = result.isSuccess,
                )
            }
        }
    }

    private fun showStatus(key: String, message: String, ok: Boolean) {
        state.putString(key, message)
        state.putBoolean("${key}_ok", ok)
        refresh()
    }

    private fun renderStatusBanner(key: String) {
        val message = state.getString(key) ?: return
        if (state.getBoolean("${key}_ok")) {
            statusBanner("AUTHORIZED", message, StatusTone.AUTHORIZED)
        } else {
            statusBanner("BLOCKED", message, StatusTone.BLOCKED)
        }
    }

    private companion object {
        val files = Executors.newSingleThreadExecutor()
        const val importRequest = 1
        const val exportRequest = 2
        const val pendingDescriptions = "pending_descriptions"
        const val importStatus = "import_status"
        const val exportStatus = "export_status"
    }
}
