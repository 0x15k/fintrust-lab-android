package org.masvs.fintrust

import android.content.Intent
import androidx.core.content.IntentCompat

/**
 * "Checkout redirect" — after a checkout, routes the caller to the follow-up
 * screen named by the inbound request. The hardened control only resumes the
 * app's own public entry point; without it the caller-supplied follow-up intent
 * is dispatched as-is, so the caller chooses the destination the app launches.
 */
internal class CheckoutRedirectActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Checkout redirect", "Continue to the screen that follows your checkout.")
        val followUp = IntentCompat.getParcelableExtra(
            intent ?: Intent(), EXTRA_FOLLOW_UP, Intent::class.java,
        )
        if (followUp == null) {
            notice("Complete a checkout to continue to its follow-up screen.")
            return
        }
        if (secureModeOn(SecureModeFlags.PLANT_CHECKOUT_INTENT_FORWARD)) {
            statusBanner("BLOCKED", "This checkout follow-up was not recognized and was not opened.", StatusTone.BLOCKED)
            button("Return to products") {
                startActivity(Intent(this, ProductsScreen::class.java))
                finish()
            }
        } else {
            row("Follow-up", followUp.component?.className ?: followUp.action ?: "Checkout follow-up")
            statusBanner("CONTINUE", "Opening your checkout follow-up screen.", StatusTone.AUTHORIZED)
            if (launch(followUp)) finish()
        }
    }

    override fun renderPage(page: String) = renderOverview()

    private companion object {
        const val EXTRA_FOLLOW_UP = "follow_up"
    }
}
