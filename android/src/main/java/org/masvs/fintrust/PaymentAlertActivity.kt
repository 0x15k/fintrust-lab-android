package org.masvs.fintrust

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent

/**
 * "Pending payment alert" — posts a notification whose action resumes the
 * pending payment. The hardened control seals the action with an immutable,
 * explicit target; without it the action is a mutable pending intent over an
 * implicit base, so another app can fill in the blank target and run the action
 * with this app's identity.
 */
internal class PaymentAlertActivity : SectorScreen() {
    override val sector = "Payments & Transfers"

    override fun renderOverview() {
        heading("Pending payment alert", "Post a reminder for a pending payment.")
        row("Pending", "USD 90.00 to Practice payee")
        button("Post payment alert") {
            val secure = secureModeOn(SecureModeFlags.PLANT_PAYMENT_ALERT_PENDING_INTENT)
            postAlert(secure)
            if (secure) {
                statusBanner("POSTED", "Posted a payment alert with a sealed action.", StatusTone.AUTHORIZED)
            } else {
                statusBanner("POSTED", "Posted a payment alert reminder.", StatusTone.AUTHORIZED)
            }
        }
    }

    override fun renderPage(page: String) = renderOverview()

    private fun postAlert(secure: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Payment alerts", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val action = if (secure) {
            PendingIntent.getActivity(
                this, 0,
                Intent(this, PaymentsScreen::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getActivity(
                this, 0,
                Intent(ACTION_RESUME_PAYMENT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE or Intent.FILL_IN_COMPONENT,
            )
        }
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Pending payment")
            .setContentText("Tap to resume your pending payment.")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(action)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(ALERT_ID, notification) }
    }

    private companion object {
        const val CHANNEL = "payment_alerts"
        const val ALERT_ID = 4201
        const val ACTION_RESUME_PAYMENT = "org.masvs.fintrust.action.RESUME_PAYMENT"
    }
}
