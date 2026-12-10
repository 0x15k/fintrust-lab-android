package org.masvs.fintrust

/**
 * "Open service bill" — opens a service bill handed over by another component
 * through an intent extra and renders its reference. The hardened control keeps
 * the reference opaque; without it the reference is expanded through the local
 * formatter, so a caller-supplied extra reaches the interpreter.
 */
internal class ServiceBillActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Open service bill", "Review a service bill shared with the app.")
        val reference = intent?.getStringExtra("reference")
        if (reference.isNullOrEmpty()) {
            notice("Open a service bill from another app to review it here.")
            return
        }
        if (secureModeOn(SecureModeFlags.PLANT_SERVICE_BILL_COMMAND)) {
            val safe = ScenarioSupport.sanitizedReference(reference)
            if (safe == null) {
                statusBanner("BLOCKED", "This service bill reference was rejected as untrusted.", StatusTone.BLOCKED)
                return
            }
            row("Bill reference", safe)
            statusBanner("REVIEW", "Review this bill before paying it.", StatusTone.INFO)
        } else {
            val rendered = ScenarioSupport.formatReference(reference)
            row("Bill reference", rendered)
            statusBanner("READY", "Service bill opened.", StatusTone.AUTHORIZED)
        }
    }

    override fun renderPage(page: String) = renderOverview()
}
