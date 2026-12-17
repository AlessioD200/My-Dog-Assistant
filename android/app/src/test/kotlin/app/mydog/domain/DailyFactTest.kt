package app.mydog.domain

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyFactTest {
  private val factsJson = File("src/main/assets/facts.json").readText()
  private val breedsJson = File("src/main/assets/breeds.json").readText()

  @Test
  fun emptyWithoutFacts() {
    DailyFact.load("[]")
    assertNull(DailyFact.item(LocalDate.of(2026, 12, 14), null))
    DailyFact.load("geen json")
    assertNull(DailyFact.item(LocalDate.of(2026, 12, 14), null))
  }

  @Test
  fun deterministicAndNeverThrows() {
    DailyFact.load(factsJson)
    BreedCatalog.load(breedsJson)
    val breed = BreedCatalog.breeds.first()
    var date = LocalDate.of(1960, 1, 1)
    repeat(400) {
      val a = DailyFact.item(date, null)
      assertNotNull(a)
      assertEquals(a, DailyFact.item(date, null))
      assertNotNull(DailyFact.item(date, breed))
      date = date.plusDays(97)
    }
  }

  @Test
  fun everyThirdDayIsBreedFact() {
    DailyFact.load(factsJson)
    BreedCatalog.load(breedsJson)
    val breed = BreedCatalog.breeds.first()
    val days = (0L..8L).map { LocalDate.ofEpochDay(20000 + it) }
    val items = days.map { DailyFact.item(it, breed)!! }
    val breedDays = days.indices.filter { days[it].toEpochDay() % 3 == 0L }
    breedDays.forEach {
      assertEquals("Weetje over de ${breed.name}", items[it].title)
      assertEquals(breed.fact, items[it].text)
    }
    items.filterIndexed { i, _ -> i !in breedDays }.forEach { assertEquals("Weetje van de dag", it.title) }
    assertTrue(breedDays.size == 3)
  }

  @Test
  fun generalFactsRotate() {
    DailyFact.load(factsJson)
    val texts = (0L..30L).map { DailyFact.item(LocalDate.ofEpochDay(it), null)!!.text }.toSet()
    assertTrue(texts.size > 10)
  }
}
