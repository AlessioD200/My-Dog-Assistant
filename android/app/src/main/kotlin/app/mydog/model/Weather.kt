package app.mydog.model

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** De plaats waarvoor we het weer ophalen. */
@Serializable data class WeatherPlace(val name: String, val latitude: Double, val longitude: Double)

/** Het weer op één moment, zoals bewaard bij "buiten geweest". */
@Serializable
data class WeatherSnapshot(val tempC: Double, val code: Int) {
  val emoji: String
    get() = WeatherCodes.emoji(code)

  val text: String
    get() = WeatherCodes.text(code)

  /** "🌤️ 12°" */
  val short: String
    get() = "$emoji ${tempC.roundToInt()}°"
}

/** Het weer nu, met wat we nodig hebben voor het advies. */
data class CurrentWeather(
  val tempC: Double,
  val apparentC: Double,
  val code: Int,
  val windKmh: Double,
  val fetchedAt: Long = 0L,
) {
  val snapshot: WeatherSnapshot
    get() = WeatherSnapshot(tempC, code)
}

/** WMO-weercodes (zoals Open-Meteo ze geeft) in het Nederlands. */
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
}
