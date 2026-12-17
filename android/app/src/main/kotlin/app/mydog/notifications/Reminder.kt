package app.mydog.notifications

import android.content.Intent
import app.mydog.domain.Occurrence
import app.mydog.domain.toEpochMillis
import app.mydog.model.MealType
import java.time.ZoneId

/** Alle gegevens die een melding nodig heeft, doorgegeven via Intent-extra's. */
data class Reminder(
  val scheduleItemId: String,
  val plannedAt: Long,
  val attempt: Int,
  val type: MealType,
  val label: String,
  val amount: String,
  val dogName: String,
) {
  /** Stabiel per maaltijd, zodat een nieuwe poging de oude melding vervangt. */
  val notificationId: Int
    get() = (scheduleItemId + plannedAt).hashCode() and 0x0FFFFFFF

  fun writeTo(intent: Intent) {
    intent.putExtra(EXTRA_ITEM, scheduleItemId)
    intent.putExtra(EXTRA_PLANNED, plannedAt)
    intent.putExtra(EXTRA_ATTEMPT, attempt)
    intent.putExtra(EXTRA_TYPE, type.name)
    intent.putExtra(EXTRA_LABEL, label)
    intent.putExtra(EXTRA_AMOUNT, amount)
    intent.putExtra(EXTRA_DOG, dogName)
  }

  companion object {
    private const val EXTRA_ITEM = "item"
    private const val EXTRA_PLANNED = "planned"
    private const val EXTRA_ATTEMPT = "attempt"
    private const val EXTRA_TYPE = "type"
    private const val EXTRA_LABEL = "label"
    private const val EXTRA_AMOUNT = "amount"
    private const val EXTRA_DOG = "dog"

    fun from(occurrence: Occurrence, dogName: String, zone: ZoneId): Reminder =
      Reminder(
        scheduleItemId = occurrence.item.id,
        plannedAt = occurrence.retry?.originalPlannedAt ?: occurrence.at.toEpochMillis(zone),
        attempt = occurrence.attempt,
        type = occurrence.item.type,
        label = occurrence.item.label,
        amount = occurrence.item.amount,
        dogName = dogName,
      )

    fun fromIntent(intent: Intent): Reminder? {
      val item = intent.getStringExtra(EXTRA_ITEM) ?: return null
      return Reminder(
        scheduleItemId = item,
        plannedAt = intent.getLongExtra(EXTRA_PLANNED, 0L),
        attempt = intent.getIntExtra(EXTRA_ATTEMPT, 1),
        type = MealType.valueOf(intent.getStringExtra(EXTRA_TYPE) ?: MealType.FOOD.name),
        label = intent.getStringExtra(EXTRA_LABEL).orEmpty(),
        amount = intent.getStringExtra(EXTRA_AMOUNT).orEmpty(),
        dogName = intent.getStringExtra(EXTRA_DOG) ?: "je hond",
      )
    }
  }
}
