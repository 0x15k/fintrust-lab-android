package org.masvs.fintrust

import android.text.InputType

/**
 * Account registration screen. Creates the local account and persists an unlock
 * secret through [AuthStore]; without the hardened control that secret is wrapped
 * with a build-embedded key and left in shared preferences, recoverable by anyone
 * who reverses the scheme. The hardened control binds it to the hardware keystore.
 */
internal class RegisterActivity : SectorScreen() {
    override val sector = "Create account"

    override fun renderOverview() {
        heading("Create account", "Register a new FinTrust account.")
        val username = field("Username")
        val password = field(
            "Password",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        button("Create account") {
            val user = username.text.toString()
            val secret = password.text.toString()
            if (user.isEmpty() || secret.isEmpty()) {
                statusBanner("BLOCKED", "Enter a username and password.", StatusTone.BLOCKED)
                return@button
            }
            val db = AuthStore.openDatabase(this)
            try {
                AuthStore.registerUser(db, user, secret)
            } finally {
                db.close()
            }
            AuthStore.storeSecret(
                this,
                user,
                secret,
                secureModeOn(SecureModeFlags.PLANT_REGISTER_CREDENTIAL_AT_REST),
            )
            statusBanner("AUTHORIZED", "Account created. You can sign in now.", StatusTone.AUTHORIZED)
        }
    }

    override fun renderPage(page: String) = renderOverview()
}
