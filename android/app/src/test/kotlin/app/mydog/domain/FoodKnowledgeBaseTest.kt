package app.mydog.domain

import app.mydog.model.Verdict
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodKnowledgeBaseTest {
  private val kb = FoodKnowledgeBase.fromJson(File("src/main/assets/foods.json").readText())

  private fun verdictOf(text: String): Verdict? = kb.lookup(text)?.verdict

  @Test
  fun recognisesDangerousFoods() {
    assertEquals(Verdict.DANGEROUS, verdictOf("Mag mijn hond chocolade?"))
    assertEquals(Verdict.DANGEROUS, verdictOf("rozijnen"))
    assertEquals(Verdict.DANGEROUS, verdictOf("Mag hij een stukje ui?"))
    assertEquals(Verdict.DANGEROUS, verdictOf("Chocoladekoekjes"))
    assertEquals(Verdict.DANGEROUS, verdictOf("maïskolf"))
  }

  @Test
  fun recognisesSafeFoods() {
    assertEquals(Verdict.SAFE, verdictOf("Mag mijn hond wortels eten?"))
    assertEquals(Verdict.SAFE, verdictOf("kip met rijst"))
    assertEquals(Verdict.SAFE, verdictOf("zoete aardappel"))
  }

  @Test
  fun shortNamesOnlyMatchWholeWords() {
    // "ui" mag niet matchen in "fruit", "ei" niet in "kleine".
    assertNull(verdictOf("fruitmand"))
    assertNull(verdictOf("een kleine hoeveelheid"))
  }

  @Test
  fun longerMatchWins() {
    val result = assertNotNull(kb.lookup("pindakaas")).let { kb.lookup("pindakaas")!! }
    assertEquals("Pindakaas", result.name)
    assertEquals(1, kb.findEntries("zoete aardappel").size)
  }

  @Test
  fun worstIngredientDecides() {
    val result = kb.lookup("rijst met ui")!!
    assertEquals(Verdict.DANGEROUS, result.verdict)
    assertTrue(result.name.contains("+"))
  }

  @Test
  fun unknownReturnsNull() {
    assertNull(kb.lookup("tafelpoot"))
  }
}
