package app.mydog

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.mydog.model.JoinInvite
import app.mydog.ui.AppViewModel
import app.mydog.ui.MyDogRoot
import app.mydog.ui.theme.MyDogTheme

class MainActivity : ComponentActivity() {
  private val viewModel: AppViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleIntent(intent)
    setContent { MyDogTheme { MyDogRoot(viewModel) } }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIntent(intent)
  }

  private fun handleIntent(intent: Intent?) {
    val uri = intent?.data ?: return
    JoinInvite.parse(uri.toString())?.let(viewModel::setPendingJoin)
  }

  override fun onResume() {
    super.onResume()
    viewModel.rescheduleNotifications()
  }
}
