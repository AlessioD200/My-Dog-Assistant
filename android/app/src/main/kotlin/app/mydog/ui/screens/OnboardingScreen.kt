package app.mydog.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mydog.ui.AppViewModel
import app.mydog.ui.components.AnimatedDog
import app.mydog.ui.components.DogForm
import app.mydog.ui.components.DogMood
import app.mydog.ui.theme.CardWhite
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.ForestLight
import app.mydog.ui.theme.Muted

private enum class Step { CHOOSE, OWN_DOG, JOIN }

@Composable
fun OnboardingScreen(viewModel: AppViewModel, modifier: Modifier = Modifier) {
  var step by rememberSaveable { mutableStateOf(Step.CHOOSE) }
  var myName by rememberSaveable { mutableStateOf("") }
  val pendingJoin by viewModel.pendingJoin.collectAsStateWithLifecycle()

  LaunchedEffect(pendingJoin) { if (pendingJoin != null) step = Step.JOIN }
  BackHandler(enabled = step != Step.CHOOSE) { step = Step.CHOOSE }

  Column(
    modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .verticalScroll(rememberScrollState())
      .padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (step != Step.CHOOSE) {
      TextButton({ step = Step.CHOOSE }) { Text("‹  Terug") }
    }
    AnimatedDog(DogMood.HAPPY, Modifier.fillMaxWidth().height(162.dp))
    Text(
      "Welkom bij My DOG",
      style = MaterialTheme.typography.displaySmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(top = 8.dp),
    )
    when (step) {
      Step.CHOOSE -> Choose(onOwn = { step = Step.OWN_DOG }, onJoin = { step = Step.JOIN })
      Step.OWN_DOG -> {
        Text(
          "Vertel ons wie je hond is. We maken meteen een voedings- en drinkschema dat je later kunt aanpassen.",
          color = Muted,
        )
        OutlinedTextField(
          myName,
          { myName = it },
          label = { Text("Jouw naam (bv. Wendy)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          "Zo zie je later wie met de hond buiten is geweest of hem eten gaf, ook als je het met familie deelt.",
          style = MaterialTheme.typography.bodySmall,
          color = Muted,
        )
        DogForm(
          initial = null,
          buttonText = "Start",
          onSave = { dog ->
            viewModel.saveMyName(myName)
            viewModel.saveDog(dog)
          },
          modifier = Modifier.padding(top = 4.dp),
        )
      }
      Step.JOIN -> {
        Text(
          "Vul de code of plak de link die je kreeg. Je ziet dan wie de hond eten en water geeft en wanneer hij buiten is geweest.",
          color = Muted,
        )
        JoinForm(viewModel, invite = pendingJoin, modifier = Modifier.padding(top = 4.dp), onJoined = {})
      }
    }
  }
}

@Composable
private fun Choose(onOwn: () -> Unit, onJoin: () -> Unit) {
  Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Hoe wil je beginnen?", color = Muted)
    OptionCard("Mijn eigen hond", "Maak een voedings- en drinkschema voor je hond.", "🐾", onOwn)
    OptionCard(
      "Hond van iemand anders",
      "Volg een hond van familie of vrienden met een uitnodigingscode of link.",
      "👪",
      onJoin,
    )
  }
}

@Composable
private fun OptionCard(title: String, text: String, symbol: String, onClick: () -> Unit) {
  Card(
    onClick,
    Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = CardWhite),
    shape = MaterialTheme.shapes.large,
  ) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier.size(52.dp).background(ForestLight, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Text(symbol, fontSize = 24.sp, color = Forest)
      }
      Spacer(Modifier.size(14.dp))
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
      }
      Text("›", fontSize = 24.sp, color = Muted)
    }
  }
}
