package app.mydog.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.mydog.domain.SchedulePlanner
import app.mydog.domain.toEpochMillis
import app.mydog.model.AppState
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Plant lokale meldingen met AlarmManager. Er is geen pushserver nodig: alles gebeurt op het
 * toestel. We plannen telkens drie dagen vooruit en plannen opnieuw na elke wijziging, bij het
 * openen van de app en na een herstart van het toestel.
 */
object ReminderScheduler {
  private const val PREFS = "reminder_scheduler"
  private const val KEY_CODES = "codes"
  private const val DAYS_AHEAD = 3
  private const val MAX_ALARMS = 60

  fun reschedule(context: Context, state: AppState) {
    val alarmManager = context.getSystemService(AlarmManager::class.java)
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    prefs.getStringSet(KEY_CODES, emptySet()).orEmpty().forEach { code ->
      pendingIntent(context, code.toInt(), null)?.let { alarmManager.cancel(it) }
    }

    val dog =
      state.dog
        ?: run {
          prefs.edit().putStringSet(KEY_CODES, emptySet()).apply()
          return
        }

    val zone = ZoneId.systemDefault()
    val occurrences =
      SchedulePlanner.upcoming(state, LocalDateTime.now(zone), DAYS_AHEAD, zone).take(MAX_ALARMS)

    val codes = mutableSetOf<String>()
    occurrences.forEach { occurrence ->
      val reminder = Reminder.from(occurrence, dog.name, zone)
      val requestCode = (reminder.notificationId + occurrence.attempt) and 0x0FFFFFFF
      val intent = pendingIntent(context, requestCode, reminder) ?: return@forEach
      val triggerAt = occurrence.at.toEpochMillis(zone)
      if (alarmManager.canScheduleExactAlarms()) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, intent)
      } else {
        // Zonder toestemming voor exacte alarmen kan de melding enkele minuten later komen.
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, intent)
      }
      codes += requestCode.toString()
    }
    prefs.edit().putStringSet(KEY_CODES, codes).apply()
  }

  private fun pendingIntent(
    context: Context,
    requestCode: Int,
    reminder: Reminder?,
  ): PendingIntent? {
    val intent =
      Intent(context, ReminderReceiver::class.java).apply {
        action = ReminderReceiver.ACTION_REMIND
      }
    reminder?.writeTo(intent)
    val flags =
      if (reminder == null) {
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
      } else {
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
      }
    return PendingIntent.getBroadcast(context, requestCode, intent, flags)
  }
}
