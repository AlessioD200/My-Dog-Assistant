package app.mydog.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BreedCatalogTest {
  @Before
  fun setUp() {
    BreedCatalog.load(File("src/main/assets/breeds.json").readText())
  }

  @Test
  fun loadsAllBreedsSortedByName() {
    val names = BreedCatalog.breeds.map { it.name }
    assertTrue(names.size > 300)
    assertEquals(names.sortedWith(java.text.Collator.getInstance(java.util.Locale.forLanguageTag("nl"))), names)
  }

  @Test
  fun searchFindsLabrador() {
    val result = BreedCatalog.search("labrador")
    assertTrue(result.isNotEmpty())
    assertTrue(result.first().name.contains("Labrador", ignoreCase = true))
  }

  @Test
  fun searchToleratesTypos() {
    val result = BreedCatalog.search("labardor")
    assertTrue(result.any { it.name.contains("Labrador", ignoreCase = true) })
  }

  @Test
  fun emptySearchReturnsEverything() {
    assertEquals(BreedCatalog.breeds, BreedCatalog.search("  "))
    assertTrue(BreedCatalog.search("qqqqzzzz").isEmpty())
  }

  @Test
  fun findMatchesNameAndAliasNormalized() {
    val byName = BreedCatalog.find("Afghaanse windhond")
    assertNotNull(byName)
    assertEquals(byName, BreedCatalog.find("afghaanse WINDHOND "))
    assertEquals(byName, BreedCatalog.find("Afghan Hound"))
    assertNull(BreedCatalog.find("bestaat niet"))
    assertNull(BreedCatalog.find(""))
  }

  @Test
  fun weightStatusUsesMargin() {
    val affen = BreedCatalog.find("Affenpinscher")!!
    assertEquals(WeightStatus.NORMAL, affen.weightStatus(4.0))
    assertEquals(WeightStatus.NORMAL, affen.weightStatus(3.0 * 0.85))
    assertEquals(WeightStatus.BELOW, affen.weightStatus(2.5))
    assertEquals(WeightStatus.ABOVE, affen.weightStatus(5.3))
    assertEquals("3 tot 4,5 kg", affen.weightRangeText)
  }

  @Test
  fun mixedBreedHasNoWeightStatus() {
    val mixed = BreedCatalog.breeds.first { it.group == "Kruising/onbekend" }
    assertNull(mixed.weightStatus(100.0))
  }

  @Test
  fun numRangeFormatsDutch() {
    assertEquals("3 tot 4,5 kg", NumRange(3.0, 4.5).text("kg"))
    assertEquals("10 kg", NumRange(10.0, 10.0).text("kg"))
    assertEquals("12 tot 15 jaar", NumRange(12.0, 15.0).text("jaar"))
  }
}
