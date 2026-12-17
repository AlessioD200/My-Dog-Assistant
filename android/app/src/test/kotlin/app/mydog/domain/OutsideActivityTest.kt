package app.mydog.domain

import app.mydog.model.JoinInvite
import app.mydog.model.OutsideActivity
import app.mydog.model.OutsideActivity.OTHER
import app.mydog.model.OutsideActivity.PEE
import app.mydog.model.OutsideActivity.POOP
import app.mydog.model.OutsideActivity.WALK
import app.mydog.model.OutsideEventPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutsideActivityTest {
  @Test
  fun summaryCombinesActivities() {
    assertEquals("Plas en poep", OutsideActivity.summary(listOf(PEE, POOP)))
    assertEquals("Plas en poep", OutsideActivity.summary(listOf(POOP, PEE)))
    // Zelfde uitkomst als iOS: "plas en poep" blijft één deel
    assertEquals("Wandeling, plas en poep", OutsideActivity.summary(listOf(WALK, PEE, POOP)))
    assertEquals("Wandeling en plas", OutsideActivity.summary(listOf(PEE, WALK)))
    assertEquals("Poep", OutsideActivity.summary(listOf(POOP)))
    assertEquals("Even buiten", OutsideActivity.summary(emptyList()))
    assertEquals("Even buiten", OutsideActivity.summary(listOf(OTHER)))
  }

  @Test
  fun legacyConversion() {
    assertEquals(listOf(PEE, POOP), OutsideActivity.fromLegacy("pee_poop"))
    assertEquals(listOf(WALK), OutsideActivity.fromLegacy("walk"))
    assertEquals(listOf(OTHER), OutsideActivity.fromLegacy("onbekend"))
    assertEquals("pee_poop", OutsideActivity.legacyValue(listOf(PEE, POOP)))
    assertEquals("walk", OutsideActivity.legacyValue(listOf(PEE, POOP, WALK)))
    assertEquals("other", OutsideActivity.legacyValue(emptyList()))
  }

  @Test
  fun payloadResolvesLegacyField() {
    assertEquals(listOf(PEE, POOP), OutsideEventPayload("1", activity = "pee_poop").resolved())
    assertEquals(listOf(WALK, PEE), OutsideEventPayload("1", listOf("walk", "pee"), "walk").resolved())
  }

  @Test
  fun joinInviteParsesLinksAndCodes() {
    val deep = JoinInvite.parse("mydog://join?code=abcd-efgh&server=https%3A%2F%2Fexample.com")
    assertEquals(JoinInvite("ABCDEFGH", "https://example.com"), deep)
    assertEquals("ABCD-EFGH", deep?.display)

    val web = JoinInvite.parse("  https://mydog.example.com/join/abcd-efgh  ")
    assertEquals(JoinInvite("ABCDEFGH", "https://mydog.example.com"), web)
    assertEquals("https://host:8080", JoinInvite.parse("https://host:8080/join/ABCDEFGH")?.serverUrl)

    assertEquals(JoinInvite("ABCDEFGH"), JoinInvite.parse("abcd-efgh"))
    assertEquals(JoinInvite("ABCDEFGH"), JoinInvite.parse("ABCDEFGH"))
  }

  @Test
  fun joinInviteRejectsGarbage() {
    assertNull(JoinInvite.parse(""))
    assertNull(JoinInvite.parse("abc"))
    assertNull(JoinInvite.parse("https://example.com/other"))
    assertNull(JoinInvite.parse("mydog://join"))
  }
}
