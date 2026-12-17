package app.mydog.model

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** De plaats waarvoor dit toestel het weer toont. */
@Serializable data class WeatherPlace(val name: String, val lat: Double, val lon: Double)

/** Het weer op het moment dat de hond buiten was. */
@Serializable data class WeatherSnapshot(val tempC: Double, val code: Int) {
  /** "🌤️ 12°" */
  val shortText: String
    get() = "${WeatherCodes.emoji(code)} ${tempC.roundToInt()}°"
}

/** Het huidige weer van Open-Meteo, met de verwachte min en max van vandaag. */
data class CurrentWeather(
  val tempC: Double,
  val apparentC: Double,
  val code: Int,
  val windKmh: Double,
  val maxC: Double? = null,
  val minC: Double? = null,
  val fetchedAt: Long = 0L,
) {
  val snapshot: WeatherSnapshot
    get() = WeatherSnapshot(tempC, code)
}

/** WMO-weercodes vertaald naar Nederlandse tekst en een emoji. */
object WeatherCodes {
  fun text(code: Int): String =
    when (code) {
      0 -> "Helder"
      1 -> "Overwegend helder"
      2 -> "Half bewolkt"
      3 -> "Bewolkt"
      45, 48 -> "Mist"
      in 51..57 -> "Motregen"
      in 61..67 -> "Regen"
      in 71..77 -> "Sneeuw"
      in 80..82 -> "Regenbuien"
      85, 86 -> "Sneeuwbuien"
      in 95..99 -> "Onweer"
      else -> "Wisselend"
    }

  fun emoji(code: Int): String =
    when (code) {
      0 -> "☀️"
      1 -> "🌤️"
      2 -> "⛅"
      3 -> "☁️"
      45, 48 -> "🌫️"
      in 51..57 -> "🌦️"
      in 61..67 -> "🌧️"
      in 71..77 -> "🌨️"
      in 80..82 -> "🌧️"
      85, 86 -> "🌨️"
      in 95..99 -> "⛈️"
      else -> "🌡️"
    }

  fun isRain(code: Int): Boolean = code in 51..67 || code in 80..82

  fun isSnow(code: Int): Boolean = code in 71..77 || code == 85 || code == 86

  fun isThunder(code: Int): Boolean = code in 95..99
}
