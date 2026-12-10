package org.masvs.fintrust

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

internal class SecureModeControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val plant = intent?.getStringExtra("plant")
        val enabled = intent?.extras?.get("on")
        if (intent?.action != ACTION || plant !in SecureModeFlags.plants || enabled !is Boolean) {
            resultCode = 1
            return
        }
        SecureModeFlags.setSecureModeOn(context, requireNotNull(plant), enabled)
        resultCode = 0
    }

    companion object { const val ACTION = "org.masvs.fixture.SET_SECURE_MODE" }
}
