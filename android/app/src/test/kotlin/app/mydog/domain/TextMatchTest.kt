package app.mydog.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextMatchTest {
  private val kb = FoodKnowledgeBase.fromJson(File("src/main/assets/foods.json").readText())

  @Test
  fun distanceCountsEditsAndSwaps() {
    assertEquals(0, TextMatch.distance("banaan", "banaan"))
    assertEquals(1, TextMatch.distance("banaat", "banaan"))
    assertEquals(1, TextMatch.distance("banan", "banaan"))
    assertEquals(1, TextMatch.distance("banaan", "banana"))
    assertEquals(6, TextMatch.distance("", "banaan"))
    assertEquals(6, TextMatch.distance("banaan", ""))
  }

  @Test
  fun allowedErrorsGrowWithLength() {
    assertEquals(0, TextMatch.allowedErrors(3))
    assertEquals(1, TextMatch.allowedErrors(4))
    assertEquals(1, TextMatch.allowedErrors(6))
    assertEquals(2, TextMatch.allowedErrors(7))
    assertEquals(2, TextMatch.allowedErrors(12))
    assertEquals(3, TextMatch.allowedErrors(13))
  }

  @Test
  fun suggestsBananaForTypo() {
    val suggestions = kb.suggestions("banaat")
    assertEquals("Banaan", suggestions.first().displayName)
    assertTrue(suggestions.size <= 3)
    assertEquals("Banaan", kb.suggest("Mag mijn hond banaat eten?")?.displayName)
  }

  @Test
  fun exactMatchesGetNoSuggestion() {
    assertEquals("Chocolade", kb.suggest("chocolat")?.displayName)
    assertTrue(kb.lookup("chocolade") != null)
    assertTrue(kb.lookup("chocolat") != null)
  }

  @Test
  fun stopwordsAndShortWordsAreIgnored() {
    assertTrue(kb.suggestions("mag mijn hond").isEmpty())
    assertTrue(kb.suggestions("xyz").isEmpty())
    assertEquals(1, kb.suggestions("banaat", limit = 1).size)
  }

  @Test
  fun teaGearIsNotTea() {
    assertFalse(kb.findEntries("een theelepel").any { it.names.any { n -> n.startsWith("thee") } })
    assertTrue(kb.findEntries("theekop").isEmpty())
    assertTrue(kb.findEntries("thee").isNotEmpty())
    assertTrue(kb.findEntries("een theelepel thee").isNotEmpty())
  }
}
