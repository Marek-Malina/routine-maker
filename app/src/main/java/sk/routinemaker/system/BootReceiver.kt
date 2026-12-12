package sk.routinemaker.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.routinemaker.RoutineMakerApp

/** 3.2: po reštarte alebo aktualizácii znova zaregistruje zóny. `catchUp()` pribudne v kroku 6. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val container = (context.applicationContext as RoutineMakerApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                container.placeRepository.reRegisterAll()
            } catch (e: Exception) {
                Log.w("BootReceiver", "reRegisterAll failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
