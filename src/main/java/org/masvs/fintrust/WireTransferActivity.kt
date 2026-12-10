package org.masvs.fintrust

import android.app.KeyguardManager
import android.content.Intent
import android.os.Debug
import java.io.File

/**
 * "High-value transfer" — releases a high-value wire only once the device is
 * judged trustworthy. The hardened control defers the release to an OS
 * device-credential confirmation that a runtime hook cannot satisfy; without it
 * the release is gated on a client-side runtime-integrity check, so hooking that
 * check lets the wire proceed on an instrumented device.
 */
internal class WireTransferActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("High-value transfer", "Authorize a high-value wire from your practice account.")
        row("Beneficiary", "Practice beneficiary")
        row("Amount", "USD 48,500.00")
        if (secureModeOn(SecureModeFlags.PLANT_WIRE_TRANSFER_DEBUG_GATE)) {
            renderHardened()
        } else {
            renderRuntimeGated()
        }
    }

    override fun renderPage(page: String) = renderOverview()

    private fun renderRuntimeGated() {
        if (runtimeIntegritySuspect()) {
            statusBanner(
                "HALTED",
                "Runtime integrity check failed on this device — high-value transfer halted.",
                StatusTone.BLOCKED,
            )
            return
        }
        statusBanner("AUTHORIZED", "Runtime integrity attested — high-value transfer released.", StatusTone.AUTHORIZED)
    }

    private fun renderHardened() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (state.getBoolean(RELEASED)) {
            statusBanner("AUTHORIZED", "High-value transfer released after device confirmation.", StatusTone.AUTHORIZED)
            return
        }
        statusBanner("CONFIRM", "Confirm this high-value transfer with your device screen lock.", StatusTone.INFO)
        button("Confirm with device lock") {
            @Suppress("DEPRECATION")
            val request = keyguard?.createConfirmDeviceCredentialIntent(
                "Authorize transfer", "Confirm this high-value wire with your device screen lock.",
            )
            if (request == null) {
                statusBanner("HALTED", "Set up a device screen lock to authorize this transfer.", StatusTone.BLOCKED)
                return@button
            }
            @Suppress("DEPRECATION")
            startActivityForResult(request, CONFIRM_REQUEST)
        }
    }

    @Deprecated("Activity result callbacks are provided by the platform Activity.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CONFIRM_REQUEST && resultCode == RESULT_OK) {
            state.putBoolean(RELEASED, true)
            refresh()
        }
    }

    /** Client-side runtime-integrity heuristic; defeatable by standard hooking. */
    private fun runtimeIntegritySuspect(): Boolean {
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) return true
        return runCatching {
            File("/proc/self/status").readLines().any { line ->
                line.startsWith("TracerPid:") &&
                    (line.substringAfter(":").trim().toIntOrNull() ?: 0) != 0
            }
        }.getOrDefault(false)
    }

    private companion object {
        const val CONFIRM_REQUEST = 201
        const val RELEASED = "released"
    }
}
