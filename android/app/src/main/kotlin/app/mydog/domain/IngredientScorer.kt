package app.mydog.domain

import app.mydog.model.FoodResult
import app.mydog.model.ResultSource
import app.mydog.model.Verdict

/**
 * Berekent een veiligheidsscore en een kwaliteitsscore voor zelf toegevoegde voeding op basis van
 * de ingrediëntenlijst. Werkt volledig offline; de AI-analyse is een optionele tweede mening.
 */
object IngredientScorer {

  private val proteinWords =
    listOf(
      "vlees",
      "gevogelte",
      "vis",
      "zalm",
      "kip",
      "rund",
      "lam",
      "eend",
      "kalkoen",
      "hert",
      "konijn",
      "meat",
      "poultry",
      "fish",
    )

  private val fillerWords =
    listOf(
      "suiker",
      "zout",
      "kleurstof",
      "aroma",
      "conserveermiddel",
      "bijproduct",
      "bijproducten",
      "tarwe",
      "soja",
      "glucose",
      "melasse",
      "sugar",
      "salt",
      "by product",
      "wheat",
      "soy",
    )

  fun score(name: String, ingredients: List<String>, kb: FoodKnowledgeBase): FoodResult {
    val cleaned = ingredients.map { it.trim() }.filter { it.isNotEmpty() }
    val all = if (cleaned.isEmpty()) listOf(name) else cleaned

    val reasons = mutableListOf<String>()
    var safety = 100
    var quality = 50
    var worst = Verdict.SAFE
    var unknownCount = 0
    var proteinCount = 0
    var vegetableCount = 0
    var fillerCount = 0

    all.forEachIndexed { index, ingredient ->
      val normalized = " " + FoodKnowledgeBase.normalize(ingredient)
      val entries = kb.findEntries(ingredient)
      val isProtein =
        entries.any { it.category == "protein" } || proteinWords.any { normalized.contains(" $it") }
      val isFiller = fillerWords.any { normalized.contains(" $it") }

      if (entries.isEmpty() && !isProtein && !isFiller) unknownCount++

      entries.forEach { entry ->
        when (entry.verdict) {
          Verdict.DANGEROUS -> {
            safety = minOf(safety, 10)
            reasons += "Bevat ${entry.displayName.lowercase()}: ${entry.summary}"
          }
          Verdict.CAUTION -> {
            safety -= 15
            reasons += "Let op ${entry.displayName.lowercase()}: ${entry.summary}"
          }
          else -> Unit
        }
        if (entry.verdict.severity > worst.severity) worst = entry.verdict
        if (entry.category == "vegetable" || entry.category == "fruit") vegetableCount++
      }

      if (isProtein) {
        proteinCount++
        if (index == 0) quality += 20
      }
      if (isFiller) fillerCount++
    }

    safety -= minOf(unknownCount * 3, 15)
    quality += minOf((proteinCount - 1).coerceAtLeast(0) * 5, 15)
    quality += minOf(vegetableCount * 3, 9)
    quality -= fillerCount * 8
    if (worst == Verdict.DANGEROUS) quality = minOf(quality, 10)

    safety = safety.coerceIn(0, 100)
    quality = quality.coerceIn(0, 100)

    val verdict =
      when {
        worst == Verdict.DANGEROUS || safety < 40 -> Verdict.DANGEROUS
        safety < 75 -> Verdict.CAUTION
        else -> Verdict.SAFE
      }

    if (proteinCount > 0 && quality >= 60) reasons += "Goede eiwitbron als hoofdingrediënt."
    if (fillerCount > 0)
      reasons += "Bevat $fillerCount vulstof(fen) of toevoeging(en) zonder voedingswaarde."
    if (unknownCount > 0)
      reasons += "$unknownCount ingrediënt(en) niet herkend; controleer het etiket zelf."

    val summary =
      when (verdict) {
        Verdict.DANGEROUS -> "Niet geven: dit bevat iets wat gevaarlijk is voor honden."
        Verdict.CAUTION -> "Met mate geven: let op de genoemde ingrediënten."
        else -> "Veilig voor je hond."
      }
    val portion =
      when (verdict) {
        Verdict.DANGEROUS -> "Niet geven."
        Verdict.CAUTION -> "Alleen af en toe en in kleine hoeveelheden."
        else -> "Houd snacks onder 10% van de dagelijkse voeding."
      }

    return FoodResult(
      name = name.trim(),
      verdict = verdict,
      safetyScore = safety,
      qualityScore = quality,
      summary = summary,
      reasons = reasons.distinct(),
      portionAdvice = portion,
      seeVet = verdict == Verdict.DANGEROUS,
      source = ResultSource.LOCAL,
    )
  }
}
