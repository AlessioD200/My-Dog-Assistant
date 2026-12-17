package app.mydog.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Wordt door AlarmManager aangeroepen op het geplande moment en toont de melding. */
class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_REMIND) return
    val reminder = Reminder.fromIntent(intent) ?: return
    NotificationHelper.showReminder(context, reminder)
  }

  companion object {
    const val ACTION_REMIND = "app.mydog.action.REMIND"
  }
}
