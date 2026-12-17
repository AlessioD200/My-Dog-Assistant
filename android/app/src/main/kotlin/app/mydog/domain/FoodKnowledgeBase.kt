package app.mydog.domain

import app.mydog.model.FoodResult
import app.mydog.model.ResultSource
import app.mydog.model.Verdict
import java.text.Normalizer
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Eén voedingsmiddel uit shared/foods.json. */
@Serializable
data class FoodEntry(
  val id: String,
  val names: List<String>,
  val category: String,
  val verdict: Verdict,
  val safety: Int,
  val quality: Int,
  val summary: String,
  val reasons: List<String>,
  val portion: String,
) {
  val displayName: String
    get() = names.first().replaceFirstChar { it.uppercase() }

  fun toResult(): FoodResult =
    FoodResult(
      name = displayName,
      verdict = verdict,
      safetyScore = safety,
      qualityScore = quality,
      summary = summary,
      reasons = reasons,
      portionAdvice = portion,
      seeVet = verdict == Verdict.DANGEROUS,
      source = ResultSource.LOCAL,
    )
}

/** Lokale kennisbank: werkt zonder internet en is altijd de eerste stap. */
class FoodKnowledgeBase(val entries: List<FoodEntry>) {

  private data class Match(val entry: FoodEntry, val start: Int, val end: Int) {
    val length: Int
      get() = end - start
  }

  /**
   * Alle voedingsmiddelen die in de tekst voorkomen. Kortere treffers binnen een langere vallen
   * weg.
   */
  fun findEntries(text: String): List<FoodEntry> {
    // "theelepel" en "theekop" gaan over thee-gerei, niet over thee.
    val query =
      normalize(text)
        .split(" ")
        .filter { !it.startsWith("theelepel") && !it.startsWith("theekop") && !it.startsWith("theeglas") }
        .joinToString(" ")
        .trim()
    if (query.isBlank()) return emptyList()
    val padded = " $query "

    val matches = entries.flatMap { entry ->
      entry.names.mapNotNull { rawName ->
        val name = normalize(rawName)
        if (name.isEmpty()) return@mapNotNull null
        // Korte namen ("ui", "ei", "kip") enkel als los woord; langere namen moeten aan het begin
        // van een woord staan ("chocoladekoekjes" vindt chocolade, "ongezouten" vindt geen zout).
        val needle = if (name.length <= 3) " $name " else " $name"
        val index = padded.indexOf(needle)
        if (index < 0) null else Match(entry, index, index + needle.length)
      }
    }

    val kept = matches.filter { match ->
      matches.none { other ->
        other !== match &&
          other.entry.id != match.entry.id &&
          other.start <= match.start &&
          other.end >= match.end &&
          other.length > match.length
      }
    }

    return kept
      .groupBy { it.entry.id }
      .map { (_, group) -> group.maxBy { it.length } }
      .sortedBy { it.start }
      .map { it.entry }
  }

  /**
   * Beoordeelt een vrije vraag of naam. Bij meerdere treffers telt het gevaarlijkste ingrediënt.
   */
  fun lookup(text: String): FoodResult? {
    val found = findEntries(text)
    if (found.isEmpty()) return null
    if (found.size == 1) return found.first().toResult()

    val worst = found.maxBy { it.verdict.severity * 1000 + (100 - it.safety) }
    val allSafe = found.all { it.verdict == Verdict.SAFE }
    return FoodResult(
      name = found.joinToString(" + ") { it.displayName },
      verdict = worst.verdict,
      safetyScore = found.minOf { it.safety },
      qualityScore = found.map { it.quality }.average().toInt(),
      summary = if (allSafe) "Al deze ingrediënten zijn veilig voor je hond." else worst.summary,
      reasons = found.map { "${it.displayName}: ${it.summary}" },
      portionAdvice = worst.portion,
      seeVet = worst.verdict == Verdict.DANGEROUS,
      source = ResultSource.LOCAL,
    )
  }

  private data class Candidate(val entry: FoodEntry, val distance: Int, val prefix: Int, val length: Int)

  /**
   * Voedingsmiddelen die lijken op wat er getypt is ("banaat" → banaan), voor "Bedoelde je ...?". De
   * beste eerst: eerst de minste fouten, dan de langste gelijke beginletters, dan het kortste woord.
   */
  fun suggestions(text: String, limit: Int = 3): List<FoodEntry> {
    val tokens =
      normalize(text).split(" ").filter { it.length >= 4 && it !in STOPWORDS }
    if (tokens.isEmpty()) return emptyList()

    val best = mutableMapOf<String, Candidate>()
    for (entry in entries) {
      for (rawName in entry.names) {
        for (word in normalize(rawName).split(" ")) {
          if (word.length < 4) continue
          for (token in tokens) {
            // Alleen woorden van ongeveer dezelfde lengte vergelijken.
            if (abs(token.length - word.length) > 2) continue
            val allowed = TextMatch.allowedErrors(minOf(token.length, word.length))
            val distance = TextMatch.distance(token, word)
            if (distance == 0 || distance > allowed) continue
            val prefix = token.zip(word).takeWhile { (a, b) -> a == b }.size
            val candidate = Candidate(entry, distance, prefix, word.length)
            val old = best[entry.id]
            if (old != null && COMPARATOR.compare(old, candidate) <= 0) continue
            best[entry.id] = candidate
          }
        }
      }
    }
    return best.values.sortedWith(COMPARATOR).take(limit).map { it.entry }
  }

  fun suggest(text: String): FoodEntry? = suggestions(text, 1).firstOrNull()

  companion object {
    private val STOPWORDS =
      setOf(
        "mag", "mijn", "hond", "honden", "de", "het", "een", "eten", "geven", "kan", "dit", "van",
        "met", "zonder", "stukje", "beetje", "ook", "hij", "zij", "eet", "wel", "niet", "dat", "dan",
        "voor", "bij", "wat", "wie", "kunnen", "mogen", "gezond", "slecht", "veilig", "puppy", "pup",
        "hondje", "snoepje", "lekker",
      )

    private val COMPARATOR =
      compareBy<Candidate>({ it.distance }, { -it.prefix }, { it.length })

    private val json = Json { ignoreUnknownKeys = true }

    fun fromJson(text: String): FoodKnowledgeBase =
      FoodKnowledgeBase(json.decodeFromString<List<FoodEntry>>(text))

    /** Kleine letters, zonder accenten en leestekens. */
    fun normalize(text: String): String =
      Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
  }
}
