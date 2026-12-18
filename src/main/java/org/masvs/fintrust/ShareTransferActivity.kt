package org.masvs.fintrust

import android.content.Intent

/**
 * "Share transfer details" — publishes a transfer receipt so another component
 * can pick it up. The hardened control scopes the broadcast to this package and
 * shares only an opaque reference; without it the full receipt is broadcast on
 * an implicit action with no package scope, so any installed app with a matching
 * receiver reads the sensitive details.
 */
internal class ShareTransferActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Share transfer details", "Publish the latest transfer receipt.")
        val seed = if (state.containsKey(SEED)) state.getLong(SEED) else System.nanoTime().also { state.putLong(SEED, it) }
        val reference = "TRX-" + seed.toString(36).uppercase()
        row("Beneficiary", "Practice beneficiary")
        row("Amount", "USD 1,250.00")
        row("Reference", reference)
        button("Share receipt") {
            if (secureModeOn(SecureModeFlags.PLANT_SHARE_IMPLICIT_EXTRA)) {
                sendBroadcast(
                    Intent(ACTION_RECEIPT).setPackage(packageName)
                        .putExtra(EXTRA_REFERENCE, reference),
                )
                statusBanner("SHARED", "Shared a receipt reference within this app only.", StatusTone.AUTHORIZED)
            } else {
                sendBroadcast(
                    Intent(ACTION_RECEIPT)
                        .putExtra(EXTRA_REFERENCE, reference)
                        .putExtra(EXTRA_BENEFICIARY, "Practice beneficiary")
                        .putExtra(EXTRA_AMOUNT, "USD 1,250.00")
                        .putExtra(EXTRA_ACCOUNT, "PRACTICE-ACCT-00042"),
                )
                statusBanner("SHARED", "Transfer receipt published to receivers on this device.", StatusTone.AUTHORIZED)
            }
        }
    }

    override fun renderPage(page: String) = renderOverview()

    private companion object {
        const val ACTION_RECEIPT = "org.masvs.fintrust.action.TRANSFER_RECEIPT"
        const val EXTRA_REFERENCE = "reference"
        const val EXTRA_BENEFICIARY = "beneficiary"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_ACCOUNT = "account"
        const val SEED = "seed"
    }
}
