package app.mydog.domain

import java.text.Collator
import java.util.Locale
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NumRange(val min: Double, val max: Double) {
  /** "3 tot 4,5 kg"; één waarde als beide gelijk zijn. */
  fun text(unit: String): String {
    val low = format(min)
    val high = format(max)
    return if (low == high) "$low $unit" else "$low tot $high $unit"
  }

  private fun format(value: Double): String =
    if (Math.round(value).toDouble() == value) value.toLong().toString()
    else String.format(Locale.ROOT, "%.1f", value).replace('.', ',')
}

enum class WeightStatus {
  BELOW,
  NORMAL,
  ABOVE,
}

/** Eén ras uit shared/breeds.json. */
@Serializable
data class BreedInfo(
  val id: String,
  val name: String,
  val aliases: List<String> = emptyList(),
  val group: String,
  val size: String,
  val weightKg: NumRange,
  val heightCm: NumRange,
  val lifespanYears: NumRange,
  val origin: String,
  val temperament: List<String> = emptyList(),
  val energy: Int,
  val exerciseMinutes: Int,
  val grooming: Int,
  val shedding: Int,
  val trainability: Int,
  val goodWithKids: Int,
  val barking: Int,
  val apartmentFriendly: Boolean,
  val healthNotes: List<String> = emptyList(),
  val fact: String = "",
) {
  val weightRangeText: String
    get() = weightKg.text("kg")

  /** Valt het gewicht ruim buiten wat voor dit ras gebruikelijk is? Individuele honden wijken af, dus met marge. */
  fun weightStatus(kg: Double): WeightStatus? {
    if (group == "Kruising/onbekend") return null
    if (kg < weightKg.min * 0.85) return WeightStatus.BELOW
    if (kg > weightKg.max * 1.15) return WeightStatus.ABOVE
    return WeightStatus.NORMAL
  }
}

/** Alle rassen om uit te kiezen en in te zoeken, offline. */
object BreedCatalog {
  private val json = Json { ignoreUnknownKeys = true }

  private class Entry(val breed: BreedInfo, val keys: List<String>)

  @Volatile private var entries: List<Entry> = emptyList()

  val breeds: List<BreedInfo>
    get() = entries.map { it.breed }

  fun load(jsonText: String) {
    val list = runCatching { json.decodeFromString<List<BreedInfo>>(jsonText) }.getOrDefault(emptyList())
    val collator = Collator.getInstance(Locale.forLanguageTag("nl"))
    entries =
      list.sortedWith { a, b -> collator.compare(a.name, b.name) }.map { breed ->
        Entry(breed, (listOf(breed.name) + breed.aliases).map(FoodKnowledgeBase::normalize))
      }
  }

  /** Zoekt het ras dat bij een opgeslagen naam hoort. */
  fun find(name: String): BreedInfo? {
    val key = FoodKnowledgeBase.normalize(name)
    if (key.isEmpty()) return null
    return entries.firstOrNull { key in it.keys }?.breed
  }

  /** Zoekt op naam en bijnamen: begin van de naam eerst, dan delen van woorden, dan met typfouten. */
  fun search(query: String): List<BreedInfo> {
    val q = FoodKnowledgeBase.normalize(query)
    if (q.isEmpty()) return breeds

    val scored = mutableListOf<Pair<BreedInfo, Int>>()
    for (entry in entries) {
      var best: Int? = null
      entry.keys.forEachIndexed { index, key ->
        val words = key.split(" ").filter { it.isNotEmpty() }
        val score: Int? =
          when {
            key == q -> 0
            key.startsWith(q) -> 1
            words.any { it.startsWith(q) } -> 2
            key.contains(q) -> 3
            q.length >= 4 -> {
              val allowed = TextMatch.allowedErrors(q.length)
              val close =
                words.any {
                  it.length >= 4 &&
                    abs(it.length - q.length) <= 2 &&
                    TextMatch.distance(q, it) <= allowed
                }
              if (close) 4 else null
            }
            else -> null
          }
        if (score != null) {
          val adjusted = score * 2 + if (index == 0) 0 else 1
          best = minOf(best ?: adjusted, adjusted)
        }
      }
      best?.let { scored += entry.breed to it }
    }
    return scored.sortedBy { it.second }.map { it.first }
  }
}
