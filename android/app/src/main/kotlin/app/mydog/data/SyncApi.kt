package app.mydog.data

import app.mydog.model.HouseholdMember
import app.mydog.model.RemoteEvent
import app.mydog.model.SyncEvent
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class SyncException(message: String, val status: Int = 0) : Exception(message) {
  /** De server kent dit account of deze hond niet (meer). */
  val isUnauthorized: Boolean
    get() = status == 401 || status == 404
}

@Serializable
data class DogDto(
  val id: String,
  val profile: JsonObject,
  val version: Int,
  val members: List<HouseholdMember>,
)

@Serializable data class InviteDto(val code: String, val expiresAt: Long, val link: String)

@Serializable
data class EventPage(val events: List<RemoteEvent>, val cursor: Int, val hasMore: Boolean)

/** Praat met het deel-gedeelte van de My DOG-server (map backend/). Zelfde verkeer als SyncAPI.swift. */
class SyncApi(private val baseUrl: String, private val token: String? = null) {
  private val client =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .build()

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
  }

  @Serializable private data class NameBody(val name: String)

  @Serializable private data class UserDto(val userId: String, val token: String)

  @Serializable private data class VersionDto(val version: Int)

  @Serializable private data class CreateDogBody(val id: String, val profile: JsonElement)

  @Serializable private data class ProfileBody(val profile: JsonElement)

  @Serializable private data class JoinBody(val code: String)

  @Serializable private data class EventsBody(val events: List<SyncEvent>)

  @Serializable private data class DeviceBody(val platform: String, val pushToken: String, val environment: String)

  @Serializable private data class ErrorBody(val error: String)

  suspend fun createUser(name: String): Pair<String, String> {
    val dto = call("POST", "/v1/users", json.encodeToString(NameBody.serializer(), NameBody(name)), auth = false)
    val user = json.decodeFromString(UserDto.serializer(), dto)
    return user.userId to user.token
  }

  suspend fun rename(name: String) {
    call("PATCH", "/v1/users/me", json.encodeToString(NameBody.serializer(), NameBody(name)))
  }

  suspend fun createDog(id: String, profile: JsonElement): Int {
    val body = json.encodeToString(CreateDogBody.serializer(), CreateDogBody(id, profile))
    return json.decodeFromString(VersionDto.serializer(), call("POST", "/v1/dogs", body)).version
  }

  suspend fun putProfile(dogId: String, profile: JsonElement): Int {
    val body = json.encodeToString(ProfileBody.serializer(), ProfileBody(profile))
    return json.decodeFromString(VersionDto.serializer(), call("PUT", "/v1/dogs/$dogId", body)).version
  }

  suspend fun dog(id: String): DogDto =
    json.decodeFromString(DogDto.serializer(), call("GET", "/v1/dogs/$id", null))

  suspend fun createInvite(dogId: String): InviteDto =
    json.decodeFromString(InviteDto.serializer(), call("POST", "/v1/dogs/$dogId/invites", "{}"))

  suspend fun join(code: String): DogDto =
    json.decodeFromString(
      DogDto.serializer(),
      call("POST", "/v1/invites/join", json.encodeToString(JoinBody.serializer(), JoinBody(code))),
    )

  suspend fun leave(dogId: String) {
    call("DELETE", "/v1/dogs/$dogId/members/me", null)
  }

  suspend fun removeMember(dogId: String, userId: String) {
    call("DELETE", "/v1/dogs/$dogId/members/$userId", null)
  }

  suspend fun postEvents(dogId: String, events: List<SyncEvent>) {
    val body = json.encodeToString(EventsBody.serializer(), EventsBody(events))
    call("POST", "/v1/dogs/$dogId/events", body)
  }

  suspend fun events(dogId: String, after: Int): EventPage =
    json.decodeFromString(
      EventPage.serializer(),
      call("GET", "/v1/dogs/$dogId/events?after=$after&limit=200", null),
    )

  // Verkeer

  private suspend fun call(method: String, path: String, body: String?, auth: Boolean = true): String =
    withContext(Dispatchers.IO) {
      if (baseUrl.isBlank()) throw SyncException("Er is geen serveradres ingesteld.")
      val builder = Request.Builder().url(baseUrl.trimEnd('/') + path).header("Accept", "application/json")
      if (auth && token != null) builder.header("Authorization", "Bearer $token")
      val requestBody = body?.toRequestBody("application/json; charset=utf-8".toMediaType())
      builder.method(method, requestBody ?: if (method == "GET" || method == "DELETE") null else "".toRequestBody())
      try {
        client.newCall(builder.build()).execute().use { response ->
          val text = response.body.string()
          if (!response.isSuccessful) {
            val message = runCatching { json.decodeFromString(ErrorBody.serializer(), text).error }.getOrNull()
            throw SyncException(message ?: "De server gaf een fout (${response.code}).", response.code)
          }
          text
        }
      } catch (e: IOException) {
        throw SyncException("Geen verbinding met de server. Controleer je internet.")
      }
    }

  companion object {
    /** Maakt een URL met https:// ervoor en zonder slash aan het einde. */
    fun normalized(raw: String): String {
      var text = raw.trim().trimEnd('/')
      if (text.isNotEmpty() && !text.contains("://")) text = "https://$text"
      return text
    }
  }
}
