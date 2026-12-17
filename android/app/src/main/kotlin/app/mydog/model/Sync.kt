package app.mydog.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Wat de hond buiten deed. Ze kunnen samen voorkomen (klein en groot toilet, tijdens een wandeling). */
@Serializable
enum class OutsideActivity(val label: String) {
  @SerialName("walk") WALK("Wandeling"),
  @SerialName("pee") PEE("Klein toilet"),
  @SerialName("poop") POOP("Groot toilet"),
  @SerialName("other") OTHER("Even buiten");

  val wire: String
    get() = name.lowercase()

  companion object {
    /** Oudere versies kenden één waarde, ook "pee_poop". */
    fun fromLegacy(value: String): List<OutsideActivity> =
      when (value) {
        "pee_poop" -> listOf(PEE, POOP)
        else -> listOf(entries.firstOrNull { it.wire == value } ?: OTHER)
      }

    fun fromWire(value: String): OutsideActivity? = entries.firstOrNull { it.wire == value }

    /** "Wandeling, klein en groot toilet"; klein en groot toilet staan samen. */
    fun summary(activities: Collection<OutsideActivity>): String {
      val set = activities.toSet()
      val parts = mutableListOf<String>()
      if (WALK in set) parts += "wandeling"
      when {
        PEE in set && POOP in set -> parts += "klein en groot toilet"
        PEE in set -> parts += "klein toilet"
        POOP in set -> parts += "groot toilet"
      }
      if (parts.isEmpty()) return "Even buiten"
      // "klein en groot toilet" is al een samenstelling, dan lees je een komma het prettigst.
      val combined = PEE in set && POOP in set
      val text = if (parts.size > 1) parts.joinToString(if (combined) ", " else " en ") else parts.first()
      return text.replaceFirstChar { it.uppercase() }
    }

    /** De waarde voor oudere servers en apps die maar één soort kennen. */
    fun legacyValue(activities: Collection<OutsideActivity>): String {
      val set = activities.toSet()
      return when {
        WALK in set -> "walk"
        PEE in set && POOP in set -> "pee_poop"
        PEE in set -> "pee"
        POOP in set -> "poop"
        else -> "other"
      }
    }
  }
}

/** Een keer buiten geweest: wandeling, klein en/of groot toilet, ook samen. */
@Serializable
data class OutsideLog(
  val id: String,
  val at: Long,
  val activities: List<OutsideActivity>,
  val byName: String? = null,
  val byUserId: String? = null,
  val weather: WeatherSnapshot? = null,
) {
  val summary: String
    get() = OutsideActivity.summary(activities)
}

/** Verbinding met een gedeelde hond op de server. De geheime sleutel staat apart bewaard. */
@Serializable
data class CloudLink(
  val serverUrl: String,
  val userId: String,
  val userName: String,
  val dogId: String,
  val role: String,
  val pushToken: String? = null,
)

@Serializable data class HouseholdMember(val userId: String, val name: String, val role: String)

/** Een nog niet verstuurde gebeurtenis (maaltijd of buiten geweest). */
@Serializable
data class SyncEvent(val id: String, val kind: String, val at: Long, val payload: JsonObject)

/** Een gebeurtenis zoals de server die teruggeeft, inclusief wie het deed. */
@Serializable
data class RemoteEvent(
  val seq: Int,
  val id: String,
  val kind: String,
  val at: Long,
  val payload: JsonObject,
  val userId: String,
  val userName: String,
)

/**
 * De uitkomst van een maaltijd, met het nieuwe schema dat daaruit volgt, zodat andere toestellen
 * exact hetzelfde schema krijgen. Zelfde velden als in de iOS-app.
 */
@Serializable
data class MealEventPayload(
  val logId: String,
  val scheduleItemId: String,
  val mealType: MealType,
  val itemLabel: String,
  val plannedAt: Long,
  val attempt: Int,
  val outcome: Outcome,
  val retry: Retry? = null,
  val override: TimeOverride? = null,
)

@Serializable
data class OutsideEventPayload(
  val logId: String,
  val activities: List<String> = emptyList(),
  /** Voor oudere servers en apps. */
  val activity: String = "other",
  val weather: WeatherSnapshot? = null,
) {
  fun resolved(): List<OutsideActivity> {
    val list = activities.mapNotNull { OutsideActivity.fromWire(it) }
    return list.ifEmpty { OutsideActivity.fromLegacy(activity) }
  }
}

/** Wat er in de gedeelde profiel-JSON staat: de hond en het schema. */
@Serializable data class SharedProfile(val dog: Dog, val schedule: List<ScheduleItem>)

/** Een uitnodiging die via een link of code binnenkomt. */
data class JoinInvite(val code: String, val serverUrl: String? = null) {
  /** "ABCD-EFGH" voor in het scherm. */
  val display: String
    get() = if (code.length == 8) "${code.take(4)}-${code.takeLast(4)}" else code

  companion object {
    fun normalizeCode(raw: String): String = raw.uppercase().filter { it.isLetterOrDigit() }

    /** Haalt de code (en eventueel de server) uit een geplakte link, een `mydog://`-link of een losse code. */
    fun parse(text: String): JoinInvite? {
      val trimmed = text.trim()
      if (trimmed.isEmpty()) return null
      val uri = runCatching { java.net.URI(trimmed) }.getOrNull()
      if (uri != null && uri.scheme != null && uri.host != null) {
        val query =
          (uri.rawQuery ?: "").split("&").filter { it.contains("=") }.associate {
            val (k, v) = it.split("=", limit = 2)
            k to java.net.URLDecoder.decode(v, "UTF-8")
          }
        if (uri.scheme.equals("mydog", ignoreCase = true)) {
          val code = query["code"] ?: return null
          return JoinInvite(normalizeCode(code), query["server"])
        }
        val parts = uri.path.split("/").filter { it.isNotEmpty() }
        val index = parts.indexOf("join")
        if (index >= 0 && index + 1 < parts.size) {
          val origin = "${uri.scheme}://${uri.host}" + if (uri.port != -1) ":${uri.port}" else ""
          return JoinInvite(normalizeCode(parts[index + 1]), origin)
        }
        return null
      }
      val code = normalizeCode(trimmed)
      return if (code.length == 8) JoinInvite(code) else null
    }
  }
}
