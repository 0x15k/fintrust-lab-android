package org.masvs.fintrust

import android.content.Context

internal object SecureModeFlags {
    const val PLANT_PAYMENT_BIOMETRIC_GATE = "payment-biometric-gate"
    const val PLANT_WIRE_TRANSFER_DEBUG_GATE = "wire-transfer-debug-gate"
    const val PLANT_PAYMENT_LINK_COMMAND = "payment-link-command"
    const val PLANT_SERVICE_BILL_COMMAND = "service-bill-command"
    const val PLANT_SHARE_IMPLICIT_EXTRA = "share-implicit-extra"
    const val PLANT_CHECKOUT_INTENT_FORWARD = "checkout-intent-forward"
    const val PLANT_PAYMENT_ALERT_PENDING_INTENT = "payment-alert-pending-intent"
    const val PLANT_PAYMENT_BATCH_DESERIALIZE = "payment-batch-deserialize"
    const val PLANT_LOGIN_AUTH_SQL_INJECTION = "login-auth-sql-injection"
    const val PLANT_REGISTER_CREDENTIAL_AT_REST = "register-credential-at-rest"
    const val PLANT_FINANCIAL_RECORDS_PROVIDER = "financial-records-provider-read"

    private const val PREFS = "fixture_secure_mode"
    val plants = setOf(
        PLANT_PAYMENT_BIOMETRIC_GATE, PLANT_WIRE_TRANSFER_DEBUG_GATE,
        PLANT_PAYMENT_LINK_COMMAND, PLANT_SERVICE_BILL_COMMAND,
        PLANT_SHARE_IMPLICIT_EXTRA, PLANT_CHECKOUT_INTENT_FORWARD,
        PLANT_PAYMENT_ALERT_PENDING_INTENT, PLANT_PAYMENT_BATCH_DESERIALIZE,
        PLANT_LOGIN_AUTH_SQL_INJECTION, PLANT_REGISTER_CREDENTIAL_AT_REST,
        PLANT_FINANCIAL_RECORDS_PROVIDER,
    )

    fun isSecureModeOn(context: Context, plantKey: String, buildDefaultSecure: Boolean): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(plantKey, buildDefaultSecure)

    fun setSecureModeOn(context: Context, plantKey: String, secureOn: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(plantKey, secureOn).apply()
    }
}
