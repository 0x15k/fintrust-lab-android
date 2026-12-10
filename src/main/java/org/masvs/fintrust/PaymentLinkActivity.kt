package org.masvs.fintrust

/**
 * "Payment request link" — resolves an inbound payment-request deep link and
 * renders the request reference it carries. The hardened control treats the
 * link reference as opaque text; without it the reference is expanded through
 * the local formatter, so a crafted link reference reaches the interpreter.
 */
internal class PaymentLinkActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Payment request link", "Review a request link before approving payment.")
        val reference = intent?.data?.getQueryParameter("ref")
        if (reference.isNullOrEmpty()) {
            notice("Open this screen from a payment request link to review it.")
            return
        }
        if (secureModeOn(SecureModeFlags.PLANT_PAYMENT_LINK_COMMAND)) {
            val safe = ScenarioSupport.sanitizedReference(reference)
            if (safe == null) {
                statusBanner("BLOCKED", "This request link was rejected as untrusted.", StatusTone.BLOCKED)
                return
            }
            row("Request reference", safe)
            statusBanner("REVIEW", "Review these details before approving payment.", StatusTone.INFO)
        } else {
            val rendered = ScenarioSupport.formatReference(reference)
            row("Request reference", rendered)
            statusBanner("READY", "Payment request link processed.", StatusTone.AUTHORIZED)
        }
    }

    override fun renderPage(page: String) = renderOverview()
}
