package app.mydog.network

import app.mydog.AppConfig
import app.mydog.model.AgeGroup
import app.mydog.model.Dog
import app.mydog.model.FoodResult
import app.mydog.model.ResultSource
import app.mydog.model.Settings
import app.mydog.model.Verdict
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class FoodCheckException(message: String) : Exception(message)

/** Praat met de My DOG-server (map backend/), die de vraag of foto door Claude laat beoordelen. */
class FoodCheckApi {
  private val client =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .build()

  private val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
  }

  @Serializable private data class DogInfo(val weightKg: Double, val ageGroup: AgeGroup)

  @Serializable
  private data class CheckBody(
    val question: String? = null,
    val imageBase64: String? = null,
    val mediaType: String? = null,
    val dog: DogInfo? = null,
  )

  @Serializable
  private data class ScoreBody(
    val name: String,
    val ingredients: List<String>,
    val dog: DogInfo? = null,
  )

  @Serializable
  private data class Assessment(
    val recognized: Boolean,
    val foodName: String,
    val verdict: Verdict,
    val safetyScore: Int,
    val qualityScore: Int,
    val summary: String,
    val reasons: List<String>,
    val portionAdvice: String,
    val seeVet: Boolean,
  )

  @Serializable private data class ErrorBody(val error: String)

  suspend fun check(
    settings: Settings,
    dog: Dog?,
    question: String?,
    jpegBase64: String?,
  ): FoodResult {
    val body =
      CheckBody(
        question = question?.takeIf { it.isNotBlank() },
        imageBase64 = jpegBase64,
        mediaType = jpegBase64?.let { "image/jpeg" },
        dog = dog?.toInfo(),
      )
    return post(settings, "/v1/food-check", json.encodeToString(CheckBody.serializer(), body))
  }

  suspend fun score(
    settings: Settings,
    dog: Dog?,
    name: String,
    ingredients: List<String>,
  ): FoodResult {
    val body = ScoreBody(name, ingredients, dog?.toInfo())
    return post(settings, "/v1/food-score", json.encodeToString(ScoreBody.serializer(), body))
  }

  private suspend fun post(settings: Settings, path: String, payload: String): FoodResult =
    withContext(Dispatchers.IO) {
      val base = settings.backendUrl.ifBlank { AppConfig.SERVER_URL }
      val request =
        Request.Builder()
          .url(base.trimEnd('/') + path)
          .header("X-App-Token", settings.appToken)
          .post(payload.toRequestBody("application/json".toMediaType()))
          .build()
      try {
        client.newCall(request).execute().use { response ->
          val text = response.body.string()
          if (!response.isSuccessful) {
            val message = runCatching {
              json.decodeFromString(ErrorBody.serializer(), text).error
            }.getOrNull()
            throw FoodCheckException(message ?: "De server gaf een fout (${response.code}).")
          }
          json.decodeFromString(Assessment.serializer(), text).toResult()
        }
      } catch (e: IOException) {
        throw FoodCheckException("Geen verbinding met de server. Controleer je internet.")
      }
    }

  private fun Dog.toInfo() = DogInfo(weightKg, ageGroup)

  private fun Assessment.toResult() =
    FoodResult(
      name = if (recognized) foodName else "Niet herkend",
      verdict = if (recognized) verdict else Verdict.UNKNOWN,
      safetyScore = safetyScore,
      qualityScore = qualityScore,
      summary = summary,
      reasons = reasons,
      portionAdvice = portionAdvice,
      seeVet = seeVet,
      source = ResultSource.AI,
    )
}
