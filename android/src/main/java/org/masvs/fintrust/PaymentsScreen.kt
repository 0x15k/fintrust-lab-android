package org.masvs.fintrust

import android.content.Intent

/**
 * "Payments & Transfers" hub. Lists the section's payment capabilities and opens
 * each on its own screen. Navigation is in-app and explicit; the capabilities
 * that also accept outside callers declare their own entry points in the
 * manifest.
 */
internal class PaymentsScreen : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Move money", "Review payments and transfers in your practice account.")
        opens(ConfirmPaymentActivity::class.java, "Confirm payment", "Authorize a payment with your biometric.")
        opens(WireTransferActivity::class.java, "High-value transfer", "Authorize a high-value wire transfer.")
        opens(PaymentLinkActivity::class.java, "Payment request link", "Review a request link before approving payment.")
        opens(ServiceBillActivity::class.java, "Open service bill", "Review a service bill shared with the app.")
        opens(ShareTransferActivity::class.java, "Share transfer details", "Publish the latest transfer receipt.")
        opens(CheckoutRedirectActivity::class.java, "Checkout redirect", "Continue to the screen after checkout.")
        opens(PaymentAlertActivity::class.java, "Pending payment alert", "Post a reminder for a pending payment.")
        opens(ImportBatchActivity::class.java, "Import payment batch", "Load multiple payments from a batch file.")
    }

    override fun renderPage(page: String) = renderOverview()

    private fun opens(target: Class<*>, title: String, detail: String) =
        destination(title, detail) { startActivity(Intent(this, target)) }
}
