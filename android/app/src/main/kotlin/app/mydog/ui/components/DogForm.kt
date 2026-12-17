package app.mydog.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import app.mydog.domain.BreedCatalog
import app.mydog.domain.plain
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mydog.model.AgeGroup
import app.mydog.model.Dog

private fun AgeGroup.label(): String =
  when (this) {
    AgeGroup.PUPPY -> "Pup (< 1 jaar)"
    AgeGroup.ADULT -> "Volwassen"
    AgeGroup.SENIOR -> "Senior (8+)"
  }

/** Formulier voor naam, ras, gewicht en leeftijd van de hond. */
@Composable
fun DogForm(
  initial: Dog?,
  buttonText: String,
  onSave: (Dog) -> Unit,
  modifier: Modifier = Modifier,
) {
  var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
  var breed by rememberSaveable { mutableStateOf(initial?.breed.orEmpty()) }
  var weight by rememberSaveable { mutableStateOf(initial?.weightKg?.plain() ?: "") }
  var ageGroup by rememberSaveable { mutableStateOf(initial?.ageGroup ?: AgeGroup.ADULT) }
  var neutered by rememberSaveable { mutableStateOf(initial?.neutered ?: true) }
  var kcal by rememberSaveable { mutableStateOf(initial?.foodKcalPer100g?.let { it.plain() } ?: "") }
  var showBreeds by rememberSaveable { mutableStateOf(false) }
  var showFood by rememberSaveable { mutableStateOf(false) }
  val breedInfo = BreedCatalog.find(breed)
  val weightValue = weight.replace(',', '.').toDoubleOrNull()
  val valid = name.isNotBlank() && weightValue != null && weightValue in 0.5..120.0

  Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    OutlinedTextField(
      name,
      { name = it },
      label = { Text("Naam") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Box {
      OutlinedTextField(
        breed,
        {},
        readOnly = true,
        label = { Text("Ras (optioneel)") },
        placeholder = { Text("Ras kiezen") },
        trailingIcon = {
          if (breed.isNotEmpty()) {
            TextButton(onClick = { breed = "" }) { Text("Wis") }
          } else {
            Text("▾", modifier = Modifier.padding(end = 12.dp))
          }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      // Een doorzichtige laag, zodat een tik op het veld de kiezer opent.
      Box(Modifier.matchParentSize().clickable { showBreeds = true })
    }
    if (showBreeds) {
      BreedPickerDialog(
        current = breed,
        onPick = { picked, info ->
          breed = picked
          if (weight.isEmpty() && info != null) {
            val mid = (info.weightKg.min + info.weightKg.max) / 2
            weight = ((mid * 10).roundToInt() / 10.0).plain()
          }
        },
        onDismiss = { showBreeds = false },
      )
    }
    OutlinedTextField(
      weight,
      { weight = it },
      label = { Text("Gewicht (kg)") },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier.fillMaxWidth(),
    )
    if (breedInfo != null) {
      Text(
        "Gebruikelijk voor ${breedInfo.name}: ${breedInfo.weightRangeText}.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text("Leeftijd", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AgeGroup.entries.forEach { group ->
        FilterChip(
          selected = ageGroup == group,
          onClick = { ageGroup = group },
          label = { Text(group.label()) },
        )
      }
    }
    TextButton(onClick = { showFood = !showFood }) {
      Text(if (showFood) "Voeding en energie ▴" else "Voeding en energie ▾")
    }
    if (showFood) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Gesteriliseerd of gecastreerd", modifier = Modifier.weight(1f))
        Switch(checked = neutered, onCheckedChange = { neutered = it })
      }
      OutlinedTextField(
        kcal,
        { kcal = it },
        label = { Text("Voer: kcal per 100 g (standaard 350)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
      )
      Text(
        "Droogvoer is meestal 330 tot 400, natvoer 70 tot 110. Staat op de verpakking. Hiermee rekenen we uit hoeveel gram je hond per dag nodig heeft.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Button(
      onClick = {
        val energy = kcal.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..600.0 }
        onSave(
          Dog(name.trim(), breed.trim(), weightValue ?: 10.0, ageGroup, neutered, energy)
        )
      },
      enabled = valid,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(buttonText)
    }
  }
}
