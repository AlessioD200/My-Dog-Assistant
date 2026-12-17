package app.mydog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mydog.domain.FoodEntry
import app.mydog.domain.FoodKnowledgeBase
import app.mydog.model.Verdict
import app.mydog.ui.components.VerdictCard
import app.mydog.ui.theme.Cream
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.color
import app.mydog.ui.theme.label
import java.text.Collator
import java.util.Locale

private enum class FoodFilter(val title: String, val verdict: Verdict?) {
  ALL("Alles", null),
  SAFE("Mag", Verdict.SAFE),
  CAUTION("Met mate", Verdict.CAUTION),
  DANGEROUS("Niet geven", Verdict.DANGEROUS),
}

private fun visibleEntries(kb: FoodKnowledgeBase, query: String, filter: FoodFilter): List<FoodEntry> {
  val collator = Collator.getInstance(Locale.forLanguageTag("nl-NL"))
  val sorted = { list: List<FoodEntry> -> list.sortedWith { a, b -> collator.compare(a.displayName, b.displayName) } }
  val filtered = kb.entries.filter { filter.verdict == null || it.verdict == filter.verdict }
  val q = FoodKnowledgeBase.normalize(query)
  if (q.isEmpty()) return sorted(filtered)
  val direct = filtered.filter { entry -> entry.names.any { FoodKnowledgeBase.normalize(it).contains(q) } }
  if (direct.isNotEmpty()) return sorted(direct)
  // Geen treffer: toon wat lijkt op wat er getypt is.
  val close = kb.suggest(query)
  return if (close != null && filtered.any { it.id == close.id }) listOf(close) else emptyList()
}

/** De hele lijst van wat een hond wel en niet mag eten, doorzoekbaar en te filteren. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodListScreen(knowledgeBase: FoodKnowledgeBase, onDismiss: () -> Unit) {
  var query by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf(FoodFilter.ALL) }
  var opened by remember { mutableStateOf<FoodEntry?>(null) }
  val entries = remember(query, filter, knowledgeBase) { visibleEntries(knowledgeBase, query, filter) }

  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.fillMaxSize().background(Cream).navigationBarsPadding()) {
      Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Wat mag mijn hond?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(onDismiss) { Text("Sluiten") }
      }
      OutlinedTextField(
        query,
        { query = it },
        placeholder = { Text("Zoek een voedingsmiddel") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      )
      Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FoodFilter.entries.forEach { option ->
          FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option.title) })
        }
      }
      Text(
        "${entries.size} voedingsmiddelen",
        style = MaterialTheme.typography.labelLarge,
        color = Muted,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
      )
      LazyColumn(Modifier.weight(1f)) {
        items(entries, key = { it.id }) { entry ->
          Row(
            Modifier.fillMaxWidth().clickable { opened = entry }.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(entry.verdict.color()))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
              Text(entry.displayName, color = Ink)
              Text(
                entry.summary,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              entry.verdict.label(),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = entry.verdict.color(),
            )
          }
          HorizontalDivider()
        }
        if (entries.isEmpty()) {
          item("empty") {
            Text(
              "Niets gevonden. Typ je het goed? Je kunt de vraag ook stellen in het tabblad Check.",
              color = Muted,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
      }
    }
  }

  opened?.let { entry ->
    ModalBottomSheet(
      onDismissRequest = { opened = null },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
      Column(Modifier.navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton({ opened = null }, Modifier.padding(end = 8.dp)) { Text("Klaar") }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
          VerdictCard(entry.toResult())
        }
      }
    }
  }
}
