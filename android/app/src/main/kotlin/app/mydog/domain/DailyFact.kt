package app.mydog.domain

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class DogFact(val id: String, val text: String, val topic: String = "")

/** Het weetje van de dag: elke dag een ander, af en toe over het ras van je hond. */
object DailyFact {
  private val json = Json { ignoreUnknownKeys = true }

  @Volatile private var facts: List<DogFact> = emptyList()

  data class Item(val title: String, val text: String)

  fun load(jsonText: String) {
    facts = runCatching { json.decodeFromString<List<DogFact>>(jsonText) }.getOrDefault(emptyList())
  }

  fun item(date: LocalDate, breed: BreedInfo?): Item? {
    val day = date.toEpochDay()
    // Elke derde dag een weetje over het ras, de andere dagen een algemeen weetje.
    if (breed != null && breed.fact.isNotEmpty() && day % 3 == 0L) {
      return Item("Weetje over de ${breed.name}", breed.fact)
    }
    val list = facts
    if (list.isEmpty()) return null
    // Een vaste volgorde per dag, die niet herhaalt voordat de lijst op is.
    val index = (((day * 7919) % list.size + list.size) % list.size).toInt()
    return Item("Weetje van de dag", list[index].text)
  }
}
