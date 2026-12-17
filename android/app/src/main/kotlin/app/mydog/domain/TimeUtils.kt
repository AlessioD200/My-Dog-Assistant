package app.mydog.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun LocalDateTime.toEpochMillis(zone: ZoneId): Long = atZone(zone).toInstant().toEpochMilli()

fun Long.toLocalDateTime(zone: ZoneId): LocalDateTime =
  LocalDateTime.ofInstant(Instant.ofEpochMilli(this), zone)

fun LocalDateTime.clock(): String = format(clockFormat)

fun LocalDate.iso(): String = toString()

/** Rondt naar boven af op een veelvoud van [step] minuten, seconden vallen weg. */
fun LocalDateTime.roundUpToMinutes(step: Int = 5): LocalDateTime {
  val base = withSecond(0).withNano(0)
  val extra = (step - base.minute % step) % step
  val needsBump = extra == 0 && (second > 0 || nano > 0)
  return base.plusMinutes((if (needsBump) step else extra).toLong())
}

/** "28" in plaats van "28.0", en "4,5" met een komma. */
fun Double.plain(): String =
  if (this == kotlin.math.floor(this)) toLong().toString() else toString().replace('.', ',')
