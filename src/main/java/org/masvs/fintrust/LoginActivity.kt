package org.masvs.fintrust

import android.content.Intent
import android.text.InputType

/**
 * Entry sign-in screen. Resolves the credential lookup through [AuthStore];
 * without the hardened control the caller's input reaches the SQL text, so a
 * crafted value is interpreted as part of the query and signs in without valid
 * credentials. On success the account home opens.
 */
internal class LoginActivity : SectorScreen() {
    override val sector = "Sign in"

    override fun renderOverview() {
        heading("Sign in", "Access your FinTrust account.")
        val username = field("Username")
        val password = field(
            "Password",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        button("Sign in") {
            val db = AuthStore.openDatabase(this)
            val authenticated = try {
                AuthStore.authenticate(
                    db,
                    username.text.toString(),
                    password.text.toString(),
                    secureModeOn(SecureModeFlags.PLANT_LOGIN_AUTH_SQL_INJECTION),
                )
            } finally {
                db.close()
            }
            if (authenticated) {
                startActivity(Intent(this, ActivityScreen::class.java))
                finish()
            } else {
                statusBanner("BLOCKED", "Invalid credentials.", StatusTone.BLOCKED)
            }
        }
        destination("Create account", "Register a new FinTrust account") {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    override fun renderPage(page: String) = renderOverview()
}
