package app.mydog.network

import app.mydog.model.CurrentWeather
import app.mydog.model.WeatherPlace
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Een gevonden plaats bij het zoeken. */
data class PlaceResult(
  val name: String,
  val admin1: String?,
  val country: String?,
  val latitude: Double,
  val longitude: Double,
) {
  val place: WeatherPlace
    get() = WeatherPlace(name, latitude, longitude)

  val subtitle: String
    get() = listOfNotNull(admin1, country).joinToString(", ")
}

/** Haalt het weer op bij Open-Meteo (gratis, zonder sleutel). */
class WeatherApi(
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .build()
) {
  @Serializable
  private data class SearchItem(
    val name: String,
    val admin1: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
  )

  @Serializable private data class SearchResponse(val results: List<SearchItem>? = null)

  @Serializable
  private data class Current(
    @SerialName("temperature_2m") val temperature: Double,
    @SerialName("apparent_temperature") val apparent: Double,
    @SerialName("weather_code") val code: Int,
    @SerialName("wind_speed_10m") val wind: Double,
  )

  @Serializable private data class ForecastResponse(val current: Current)

  private val json = Json { ignoreUnknownKeys = true }
  private val cache = HashMap<String, CurrentWeather>()

  suspend fun search(query: String): List<PlaceResult> {
    val url =
      "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query, "UTF-8")}" +
        "&count=6&language=nl&format=json"
    val response = json.decodeFromString<SearchResponse>(get(url))
    return response.results.orEmpty().map { PlaceResult(it.name, it.admin1, it.country, it.latitude, it.longitude) }
  }

  /** Het huidige weer; binnen 15 minuten komt het uit het geheugen. */
  suspend fun current(place: WeatherPlace, now: Long = System.currentTimeMillis()): CurrentWeather {
    val key = "${place.latitude},${place.longitude}"
    synchronized(cache) { cache[key] }?.let { if (now - it.fetchedAt < CACHE_MILLIS) return it }
    val url =
      "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
        "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto"
    val current = json.decodeFromString<ForecastResponse>(get(url)).current
    val weather = CurrentWeather(current.temperature, current.apparent, current.code, current.wind, now)
    synchronized(cache) { cache[key] = weather }
    return weather
  }

  private suspend fun get(url: String): String =
    withContext(Dispatchers.IO) {
      client.newCall(Request.Builder().url(url).build()).execute().use { response ->
        if (!response.isSuccessful) throw IOException("Weer ophalen mislukt (${response.code}).")
        response.body?.string() ?: throw IOException("Leeg antwoord van de weerdienst.")
      }
    }

  companion object {
    const val CACHE_MILLIS = 15 * 60_000L
  }
}
