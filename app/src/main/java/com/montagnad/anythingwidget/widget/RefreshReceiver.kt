package com.montagnad.anythingwidget.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.montagnad.anythingwidget.data.ConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Recarregado pelo script scripts/push-widget.ps1 depois de enviar um novo
 * config.json via adb:
 *
 *   adb shell am broadcast -n com.montagnad.anythingwidget/.widget.RefreshReceiver \
 *       -a com.montagnad.anythingwidget.ACTION_REFRESH
 *
 * Opcionalmente vincula um widget a um perfil antes de recarregar:
 *
 *   adb shell am broadcast -n com.montagnad.anythingwidget/.widget.RefreshReceiver \
 *       -a com.montagnad.anythingwidget.ACTION_REFRESH --ei widget_id 129 --es profile praia
 */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val repo = ConfigRepository(appContext)
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                val profile = intent.getStringExtra(EXTRA_PROFILE)?.trim().orEmpty()
                if (widgetId >= 0 && profile.isNotEmpty()) {
                    repo.setBinding(widgetId, profile)
                }
                refreshAllWidgets(appContext)
            } catch (e: Exception) {
                Log.w(TAG, "Falha no refresh via broadcast", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "RefreshReceiver"
        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_PROFILE = "profile"
    }
}
