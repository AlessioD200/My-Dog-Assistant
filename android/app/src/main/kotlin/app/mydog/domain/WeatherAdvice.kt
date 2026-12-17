package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.CurrentWeather
import app.mydog.model.Dog

/** Praktisch wandeladvies voor de hond bij dit weer. Pure functie, alle teksten in het Nederlands. */
object WeatherAdvice {
  private val flatFaced =
    listOf("mops", "franse bulldog", "bulldog", "boxer", "pekingees", "shih tzu", "boston")

  fun lines(weather: CurrentWeather, dog: Dog?, breed: BreedInfo?): List<String> =
    lines(weather.tempC, weather.apparentC, weather.code, dog, breed)

  fun lines(tempC: Double, apparentC: Double, code: Int, dog: Dog?, breed: BreedInfo?): List<String> {
    val lines = mutableListOf<String>()
    val feels = maxOf(tempC, apparentC)

    if (code in 95..99) lines += "Onweer: blijf binnen, veel honden zijn bang voor onweer."
    if (feels >= 27) {
      lines +=
        "Het is warm. Wandel in de ochtend of avond, neem water mee en voel of het asfalt niet te heet is (hou 7 seconden je hand erop)."
    } else if (feels >= 22) {
      lines += "Warm weer: houd de wandeling kort, zoek schaduw en laat je hond nooit in de auto."
    }
    if (feels >= 22) {
      val name = breed?.name?.lowercase() ?: ""
      val sensitive =
        (breed?.healthNotes?.any { it.lowercase().contains("brachycefaal") } ?: false) ||
          flatFaced.any { name.contains(it) }
      if (sensitive) {
        lines += "Platneuzige rassen oververhitten sneller. Wees extra voorzichtig en beperk de inspanning."
      }
      if (dog?.ageGroup == AgeGroup.PUPPY || dog?.ageGroup == AgeGroup.SENIOR) {
        lines += "Pups en oudere honden hebben meer last van warmte. Laat ze vaak rusten."
      }
    }
    if (tempC <= 0) lines += "Vorst: strooizout kan de pootjes irriteren, spoel ze na de wandeling af."
    if (code in 51..67 || code in 80..82) lines += "Regen: droog je hond na de wandeling goed af."
    if (code in 71..77 || code in 85..86) {
      lines += "Sneeuw: check de pootjes op ijsklompjes tussen de tenen."
    }
    if (lines.isEmpty()) lines += "Fijn weer voor een wandeling."
    return lines
  }
}
