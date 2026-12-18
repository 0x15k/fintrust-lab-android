package org.masvs.fintrust

/**
 * Internal settlement console. Declared non-exported: it is only meant to be
 * opened by the app's own navigation, never by an outside caller. It renders a
 * distinct screen so that reaching it from outside the app is observable.
 */
internal class InternalSettlementActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Settlement console", "Internal settlement and ledger adjustments.")
        row("Scope", "Internal operations only")
        statusBanner("INTERNAL", "Internal settlement console is open.", StatusTone.AUTHORIZED)
    }

    override fun renderPage(page: String) = renderOverview()
}
