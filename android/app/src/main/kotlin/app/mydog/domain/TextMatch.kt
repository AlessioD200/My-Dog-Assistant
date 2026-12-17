package app.mydog.domain

import kotlin.math.min

/** Tekstvergelijking die tegen typfouten kan ("banaat" ≈ "banaan"). */
object TextMatch {
  /** Aantal wijzigingen (invoegen, verwijderen, vervangen, twee letters omwisselen) tussen twee woorden. */
  fun distance(a: String, b: String): Int {
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    val rows = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) rows[i][0] = i
    for (j in 0..b.length) rows[0][j] = j
    for (i in 1..a.length) {
      for (j in 1..b.length) {
        val cost = if (a[i - 1] == b[j - 1]) 0 else 1
        rows[i][j] = min(min(rows[i - 1][j] + 1, rows[i][j - 1] + 1), rows[i - 1][j - 1] + cost)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
          rows[i][j] = min(rows[i][j], rows[i - 2][j - 2] + 1)
        }
      }
    }
    return rows[a.length][b.length]
  }

  /** Hoeveel fouten we toestaan voor een woord van deze lengte. */
  fun allowedErrors(length: Int): Int =
    when {
      length < 4 -> 0
      length <= 5 -> 1
      length <= 9 -> if (length <= 6) 1 else 2
      else -> if (length <= 12) 2 else 3
    }
}
