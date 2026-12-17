package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.Dog
import app.mydog.model.WeatherCodes

/** Wandeladvies voor het weer van dit moment. Pure functie, alle teksten in het Nederlands. */
object WeatherAdvice {
  private val flatFacedNames =
    setOf("mops", "mopshond", "franse bulldog", "bulldog", "engelse bulldog", "boxer", "pekingees", "shih tzu")

  private val thickCoatWords =
    listOf("husky", "malamute", "samoyed", "chow", "sint-bernard", "newfoundlander", "berner sennen", "akita")

  fun isFlatFaced(breed: BreedInfo?): Boolean {
    breed ?: return false
    val notes = breed.healthNotes.joinToString(" ").lowercase()
    return "brachycefaal" in notes || "korte snuit" in notes || breed.name.lowercase() in flatFacedNames
  }

  fun isThickCoated(breed: BreedInfo?): Boolean {
    val name = breed?.name?.lowercase() ?: return false
    return thickCoatWords.any { it in name }
  }

  /** De eerste regel is de belangrijkste; de rest is extra uitleg. */
  fun advice(tempC: Double, apparentC: Double, code: Int, dog: Dog?, breed: BreedInfo?): List<String> {
    val tips = mutableListOf<String>()
    val heat = maxOf(tempC, apparentC)
    when {
      heat >= 27 ->
        tips +=
          "Het is warm. Wandel in de ochtend of avond, neem water mee en voel of het asfalt niet te heet is (hou 7 seconden je hand erop)."
      heat >= 22 ->
        tips += "Warm weer: houd de wandeling kort, zoek schaduw en laat je hond nooit in de auto."
    }
    if (heat >= 22) {
      if (isFlatFaced(breed)) {
        tips += "Platsnuitige rassen krijgen sneller last van de hitte: blijf extra kort en rustig."
      }
      if (isThickCoated(breed)) {
        tips += "Een dikke vacht houdt de warmte vast: kies de koelste uren en bied vaak water aan."
      }
      if (dog?.ageGroup == AgeGroup.PUPPY || dog?.ageGroup == AgeGroup.SENIOR) {
        tips += "Pups en oudere honden hebben extra last van warmte: wandel nog korter."
      }
    }
    if (tempC <= 0) {
      tips += "Vorst: strooizout kan de pootjes irriteren, spoel ze na de wandeling af."
    }
    when {
      WeatherCodes.isThunder(code) ->
        tips += "Onweer: blijf binnen, veel honden zijn bang voor onweer."
      WeatherCodes.isRain(code) -> tips += "Regen: droog je hond na de wandeling goed af."
      WeatherCodes.isSnow(code) ->
        tips += "Sneeuw: controleer na de wandeling of er geen ijsklontjes tussen de tenen zitten."
    }
    // Bij onweer staat die waarschuwing bovenaan.
    val thunder = tips.firstOrNull { it.startsWith("Onweer") }
    if (thunder != null) {
      tips.remove(thunder)
      tips.add(0, thunder)
    }
    if (tips.isEmpty()) tips += "Fijn weer voor een wandeling."
    return tips
  }
}
