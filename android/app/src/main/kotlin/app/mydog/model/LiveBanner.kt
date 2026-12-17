package app.mydog.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

/** Een korte melding in de app als iemand anders iets invult, bv. "Alessio is buiten geweest met Fluffie". */
data class LiveBanner(
  val title: String,
  val detail: String?,
  val style: Style,
  val id: Long = System.nanoTime(),
) {
  enum class Style {
    OUTSIDE,
    FOOD,
    WATER,
    REFUSED,
  }

  companion object {
    private val json = Json { ignoreUnknownKeys = true }

    /** Maakt de tekst voor een gebeurtenis van iemand anders; null als er niets te melden valt. */
    fun from(event: RemoteEvent, dogName: String): LiveBanner? =
      when (event.kind) {
        "outside" ->
          runCatching { json.decodeFromJsonElement<OutsideEventPayload>(event.payload) }
            .getOrNull()
            ?.let {
              LiveBanner(
                "${event.userName} is buiten geweest met $dogName",
                listOfNotNull(OutsideActivity.summary(it.resolved()), it.weather?.short)
                  .joinToString(" · "),
                Style.OUTSIDE,
              )
            }
        "meal" ->
          runCatching { json.decodeFromJsonElement<MealEventPayload>(event.payload) }
            .getOrNull()
            ?.let { p ->
              val food = p.mealType == MealType.FOOD
              when (p.outcome) {
                Outcome.EATEN ->
                  LiveBanner(
                    "${event.userName}: $dogName heeft ${if (food) "gegeten" else "gedronken"}",
                    p.itemLabel,
                    if (food) Style.FOOD else Style.WATER,
                  )
                Outcome.PARTIAL ->
                  LiveBanner(
                    "${event.userName}: $dogName ${if (food) "at maar een deel" else "dronk maar een beetje"}",
                    p.itemLabel,
                    Style.REFUSED,
                  )
                Outcome.REFUSED ->
                  LiveBanner(
                    "${event.userName}: $dogName wilde niet ${if (food) "eten" else "drinken"}",
                    p.itemLabel,
                    Style.REFUSED,
                  )
              }
            }
        else -> null
      }
  }
}
