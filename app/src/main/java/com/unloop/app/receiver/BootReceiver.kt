package com.unloop.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.unloop.app.UnloopApplication

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val app = UnloopApplication.instance
            val settings = app.repository.settings.value
            if (settings.focusModeActive && settings.autoRestoreOnBoot) {
                app.focusEngine.reapplySilenceIfActive()
            }
        }
    }
}
