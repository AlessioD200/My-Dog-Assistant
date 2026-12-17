package app.mydog.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.mydog.MainActivity
import app.mydog.R
import app.mydog.model.MealType
import app.mydog.model.Outcome

object NotificationHelper {
  const val CHANNEL_MEALS = "meals"

  fun createChannels(context: Context) {
    val channel =
      NotificationChannel(
          CHANNEL_MEALS,
          context.getString(R.string.channel_meals_name),
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply { description = context.getString(R.string.channel_meals_description) }
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
  }

  fun canNotify(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

  /** Melding met knoppen zodat de eigenaar meteen kan antwoorden zonder de app te openen. */
  fun showReminder(context: Context, reminder: Reminder) {
    if (!canNotify(context)) return

    val title =
      if (reminder.attempt > 1) {
        "Nieuwe poging: ${reminder.label.lowercase()}"
      } else {
        "Tijd voor ${reminder.label.lowercase()}"
      }
    val text = buildString {
      append(
        if (reminder.type == MealType.FOOD) "Heeft ${reminder.dogName} gegeten?"
        else "Heeft ${reminder.dogName} gedronken?"
      )
      if (reminder.amount.isNotBlank()) append(" (${reminder.amount})")
    }

    val builder =
      NotificationCompat.Builder(context, CHANNEL_MEALS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(text)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(openAppIntent(context))

    val eatenLabel = if (reminder.type == MealType.FOOD) "Gegeten" else "Gedronken"
    builder.addAction(0, eatenLabel, actionIntent(context, reminder, Outcome.EATEN))
    if (reminder.type == MealType.FOOD) {
      builder.addAction(0, "Een deel", actionIntent(context, reminder, Outcome.PARTIAL))
    }
    builder.addAction(0, "Niet", actionIntent(context, reminder, Outcome.REFUSED))

    @Suppress("MissingPermission") // gecontroleerd in canNotify
    NotificationManagerCompat.from(context).notify(reminder.notificationId, builder.build())
  }

  /** Vervangt de melding door het resultaat, bv. "Nieuwe poging om 08:15". */
  fun showResult(context: Context, notificationId: Int, title: String, message: String) {
    if (!canNotify(context)) return
    val notification =
      NotificationCompat.Builder(context, CHANNEL_MEALS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(message)
        .setStyle(NotificationCompat.BigTextStyle().bigText(message))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setTimeoutAfter(10 * 60 * 1000L)
        .setContentIntent(openAppIntent(context))
        .build()
    @Suppress("MissingPermission")
    NotificationManagerCompat.from(context).notify(notificationId, notification)
  }

  private fun openAppIntent(context: Context): PendingIntent =
    PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

  private fun actionIntent(context: Context, reminder: Reminder, outcome: Outcome): PendingIntent {
    val intent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = NotificationActionReceiver.ACTION_RECORD
        reminder.writeTo(this)
        putExtra(NotificationActionReceiver.EXTRA_OUTCOME, outcome.name)
      }
    return PendingIntent.getBroadcast(
      context,
      reminder.notificationId * 4 + outcome.ordinal,
      intent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
  }
}
