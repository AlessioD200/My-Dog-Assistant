package app.mydog.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mydog.MyDogApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Na een herstart, tijdzonewijziging of update gaan geplande alarmen verloren: plan ze opnieuw. */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val app = context.applicationContext as MyDogApp
    val pending = goAsync()
    scope.launch {
      try {
        app.repository.rescheduleAll()
      } finally {
        pending.finish()
      }
    }
  }

  private companion object {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  }
}
