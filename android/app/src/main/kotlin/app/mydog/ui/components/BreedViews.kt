package app.mydog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mydog.domain.BreedCatalog
import app.mydog.domain.BreedInfo
import app.mydog.domain.NumRange
import app.mydog.domain.WeightStatus
import app.mydog.ui.theme.Cream
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.ForestLight
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate

private fun String.capitalizeWords(): String =
  split(" ").joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

private fun Double.plain(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

/** Zoekbare lijst van alle rassen. Een eigen naam typen kan ook (bv. een kruising). */
@Composable
fun BreedPickerDialog(
  current: String,
  onPick: (name: String, info: BreedInfo?) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var detail by remember { mutableStateOf<BreedInfo?>(null) }
  val typed = query.trim()
  val results = remember(query) { BreedCatalog.search(query) }

  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.fillMaxSize().background(Cream).navigationBarsPadding()) {
      Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Kies een ras", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(onDismiss) { Text("Sluiten") }
      }
      OutlinedTextField(
        query,
        { query = it },
        placeholder = { Text("Zoek een ras") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      )
      LazyColumn(Modifier.weight(1f)) {
        if (typed.isNotEmpty() && results.none { it.name.equals(typed, ignoreCase = true) }) {
          item("custom") {
            Text(
              "Gebruik \"$typed\"",
              color = Forest,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.fillMaxWidth().clickable { onPick(typed, null) }.padding(horizontal = 20.dp, vertical = 16.dp),
            )
            HorizontalDivider()
          }
        }
        items(results, key = { it.id }) { breed ->
          Row(
            Modifier.fillMaxWidth().clickable { onPick(breed.name, breed) }.padding(start = 20.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(breed.name, color = Ink)
                if (breed.name == current) Text("  ✓", color = Forest, fontWeight = FontWeight.Bold)
              }
              Text(
                "${breed.size.replaceFirstChar { it.uppercase() }} · ${breed.weightRangeText}",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
              )
            }
            TextButton(
              onClick = { detail = breed },
              modifier = Modifier.semantics { contentDescription = "Meer over ${breed.name}" },
            ) {
              Text("ⓘ", color = Forest, style = MaterialTheme.typography.titleLarge)
            }
          }
          HorizontalDivider()
        }
        if (results.isEmpty() && typed.isEmpty()) {
          item("empty") { Text("Geen rassen gevonden.", color = Muted, modifier = Modifier.padding(20.dp)) }
        }
      }
    }
  }

  detail?.let { BreedDetailDialog(it, dogWeight = null, onDismiss = { detail = null }) }
}

/** Kenmerken van een ras in een uitschuifbaar scherm met een "Klaar"-knop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreedDetailDialog(breed: BreedInfo, dogWeight: Double?, onDismiss: () -> Unit) {
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.navigationBarsPadding()) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onDismiss, Modifier.padding(end = 8.dp)) { Text("Klaar") }
      }
      Box(Modifier.weight(1f, fill = false)) { BreedDetail(breed, dogWeight) }
    }
  }
}

/** Kenmerken van een ras. */
@Composable
fun BreedDetail(breed: BreedInfo, dogWeight: Double?, modifier: Modifier = Modifier) {
  Column(
    modifier.verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(breed.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
      Text("${breed.group} · ${breed.origin}", color = Muted)
      BreedTags(breed.temperament)
    }

    DetailCard {
      Fact("⚖️", "Gewicht", breed.weightRangeText)
      Fact("📏", "Schofthoogte", breed.heightCm.text("cm"))
      Fact("❤️", "Levensduur", breed.lifespanYears.text("jaar"))
      val status = dogWeight?.let { breed.weightStatus(it) }
      if (dogWeight != null && status != null) {
        HorizontalDivider()
        val kg = dogWeight.plain()
        when (status) {
          WeightStatus.NORMAL ->
            Text("✓ Jouw hond ($kg kg) zit in het gebruikelijke bereik.", color = StatusHealthy)
          WeightStatus.BELOW ->
            Text("↓ Jouw hond ($kg kg) weegt minder dan gebruikelijk voor dit ras.", color = StatusModerate)
          WeightStatus.ABOVE ->
            Text("↑ Jouw hond ($kg kg) weegt meer dan gebruikelijk voor dit ras.", color = StatusModerate)
        }
      }
    }

    DetailCard {
      Rating("⚡", "Energie", breed.energy)
      Rating("🎓", "Trainbaarheid", breed.trainability)
      Rating("👨‍👧", "Goed met kinderen", breed.goodWithKids)
      Rating("🪮", "Vacht verzorgen", breed.grooming)
      Rating("💨", "Haren verliezen", breed.shedding)
      Rating("🔊", "Blaffen", breed.barking)
      HorizontalDivider()
      Fact("🚶", "Beweging", "± ${breed.exerciseMinutes} min per dag")
      Fact(
        "🏢",
        "Flat of appartement",
        if (breed.apartmentFriendly) "Past goed" else "Liever met tuin of veel uitloop",
      )
    }

    if (breed.healthNotes.isNotEmpty()) {
      DetailCard {
        Text("🩺 Let op bij dit ras", style = MaterialTheme.typography.titleMedium)
        Text(breed.healthNotes.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        Text(
          "Dit zijn aandachtspunten voor het ras in het algemeen, geen diagnose voor jouw hond.",
          style = MaterialTheme.typography.bodySmall,
          color = Muted,
        )
      }
    }

    if (breed.fact.isNotEmpty()) {
      Text(
        "💡 ${breed.fact}",
        style = MaterialTheme.typography.bodyMedium,
        color = Ink,
        modifier =
          Modifier.fillMaxWidth()
            .background(StatusModerate.copy(alpha = 0.14f), MaterialTheme.shapes.large)
            .padding(16.dp),
      )
    }
  }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
  Card(
    Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
  }
}

@Composable
private fun Fact(icon: String, title: String, value: String) {
  Row(verticalAlignment = Alignment.Top) {
    Text(icon, modifier = Modifier.width(32.dp))
    Text(title, color = Muted, style = MaterialTheme.typography.bodyMedium)
    Text(
      value,
      style = MaterialTheme.typography.bodyMedium,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f).padding(start = 12.dp),
    )
  }
}

@Composable
private fun Rating(icon: String, title: String, value: Int) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(icon, modifier = Modifier.width(32.dp))
    Text(title, color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.semantics { contentDescription = "$value van 5" },
    ) {
      (1..5).forEach { index ->
        Box(
          Modifier.size(10.dp)
            .clip(CircleShape)
            .background(if (index <= value) Forest else Forest.copy(alpha = 0.18f))
        )
      }
    }
  }
}

/** Korte kenmerken als kleine labels. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BreedTags(tags: List<String>) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    tags.forEach { tag ->
      Text(
        tag.capitalizeWords(),
        color = Forest,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier =
          Modifier.background(ForestLight, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun BreedDetailPreview() {
  BreedDetail(
    BreedInfo(
      id = "labrador",
      name = "Labrador retriever",
      group = "Retrievers",
      size = "groot",
      weightKg = NumRange(25.0, 36.0),
      heightCm = NumRange(55.0, 62.0),
      lifespanYears = NumRange(10.0, 12.0),
      origin = "Canada",
      temperament = listOf("vriendelijk", "actief"),
      energy = 4,
      exerciseMinutes = 90,
      grooming = 2,
      shedding = 4,
      trainability = 5,
      goodWithKids = 5,
      barking = 2,
      apartmentFriendly = false,
      healthNotes = listOf("Heupdysplasie", "Overgewicht"),
      fact = "Labradors zijn gek op water.",
    ),
    dogWeight = 30.0,
  )
}
