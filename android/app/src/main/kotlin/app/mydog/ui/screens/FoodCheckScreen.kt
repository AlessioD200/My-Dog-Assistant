package app.mydog.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mydog.ui.AppViewModel
import app.mydog.ui.CheckUi
import app.mydog.ui.ImageEncoder
import app.mydog.ui.components.VerdictCard
import app.mydog.ui.theme.StatusBad
import java.io.File
import kotlinx.coroutines.launch

private val examples = listOf("Chocolade", "Wortel", "Druiven", "Kaas", "Banaan")

@Composable
fun FoodCheckScreen(viewModel: AppViewModel, modifier: Modifier) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val check by viewModel.check.collectAsStateWithLifecycle()
  var question by rememberSaveable { mutableStateOf("") }
  var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
  var showList by rememberSaveable { mutableStateOf(false) }
  val aiAvailable by viewModel.aiAvailable.collectAsStateWithLifecycle()

  fun send(uri: Uri) {
    scope.launch { viewModel.checkPhoto(ImageEncoder.toJpegBase64(context, uri)) }
  }

  val takePicture =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
      val uri = photoUri
      if (saved && uri != null) send(uri)
    }
  val pickImage =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      uri?.let(::send)
    }

  Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
    Text("Mag mijn hond dit?", style = MaterialTheme.typography.headlineMedium)
    Text(
      if (aiAvailable) {
        "Typ een voedingsmiddel of neem een foto. Bekende voeding wordt meteen herkend, de rest beoordeelt de AI."
      } else {
        "Typ een voedingsmiddel en je ziet meteen of je hond het mag eten."
      },
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
      value = question,
      onValueChange = { question = it },
      placeholder = { Text("Bv. Mag mijn hond een stukje kaas?") },
      modifier = Modifier.fillMaxWidth(),
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { viewModel.askQuestion(question) }),
      singleLine = true,
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
    ) {
      examples.forEach { example ->
        SuggestionChip(
          onClick = {
            question = example
            viewModel.askQuestion(example)
          },
          label = { Text(example) },
        )
      }
    }
    Button(
      onClick = { viewModel.askQuestion(question) },
      enabled = question.isNotBlank(),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("Controleer")
    }
    Spacer(Modifier.height(8.dp))
    if (aiAvailable) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
          onClick = {
            val dir = File(context.cacheDir, "photos").apply { mkdirs() }
            val file = File(dir, "food-${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            photoUri = uri
            takePicture.launch(uri)
          },
          modifier = Modifier.weight(1f),
        ) {
          Text("📷  Foto nemen")
        }
        FilledTonalButton(
          onClick = {
            pickImage.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          modifier = Modifier.weight(1f),
        ) {
          Text("🖼️  Uit galerij")
        }
      }
    }
    FilledTonalButton(
      onClick = { showList = true },
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
      Text("☰  Bekijk de hele lijst")
    }
    Spacer(Modifier.height(20.dp))

    when (val current = check) {
      CheckUi.Idle -> Unit
      CheckUi.Loading ->
        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text("Even kijken…")
          }
        }
      is CheckUi.Error -> Text(current.message, color = StatusBad)
      is CheckUi.Suggestion ->
        Card(
          Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              "Bedoelde je " +
                current.entries.joinToString(" of ") { "\"${it.displayName.lowercase()}\"" } +
                "?",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              "Ik vond niets voor \"${current.original}\", maar dit lijkt erop.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            current.entries.forEachIndexed { index, entry ->
              val onClick = { question = entry.displayName; viewModel.showSuggestion(entry) }
              if (index == 0) {
                Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                  Text("Ja, toon ${entry.displayName.lowercase()}")
                }
              } else {
                FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                  Text("Ja, toon ${entry.displayName.lowercase()}")
                }
              }
            }
            if (aiAvailable) {
              FilledTonalButton(
                onClick = { viewModel.askAi(current.original) },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Nee, vraag de AI")
              }
            }
          }
        }
      is CheckUi.Result ->
        VerdictCard(current.result, onDogAteIt = { viewModel.reportEaten(current.result) })
    }
  }

  if (showList) {
    FoodListScreen(knowledgeBase = viewModel.knowledgeBase, onDismiss = { showList = false })
  }
}
