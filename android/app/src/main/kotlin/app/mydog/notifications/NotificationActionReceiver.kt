package app.mydog.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mydog.MyDogApp
import app.mydog.model.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Verwerkt een tik op "Gegeten", "Een deel" of "Niet" in de melding. */
class NotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_RECORD) return
    val reminder = Reminder.fromIntent(intent) ?: return
    val outcome = Outcome.valueOf(intent.getStringExtra(EXTRA_OUTCOME) ?: return)
    val app = context.applicationContext as MyDogApp

    val pending = goAsync()
    scope.launch {
      try {
        val decision =
          app.repository.recordOutcome(
            reminder.scheduleItemId,
            reminder.plannedAt,
            outcome,
            reminder.attempt,
          )
        val title =
          when (outcome) {
            Outcome.EATEN -> "Genoteerd"
            Outcome.PARTIAL -> "Deels gegeten"
            Outcome.REFUSED -> "Niet gelukt"
          }
        NotificationHelper.showResult(
          context,
          reminder.notificationId,
          title,
          decision?.message ?: "Genoteerd.",
        )
      } finally {
        pending.finish()
      }
    }
  }

  companion object {
    const val ACTION_RECORD = "app.mydog.action.RECORD"
    const val EXTRA_OUTCOME = "outcome"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  }
}
