package app.mydog.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import app.mydog.model.LiveBanner
import app.mydog.ui.components.LiveBannerView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import app.mydog.ui.screens.FoodCheckScreen
import app.mydog.ui.screens.JoinInviteSheet
import app.mydog.ui.screens.MyFoodsScreen
import app.mydog.ui.screens.OnboardingScreen
import app.mydog.ui.screens.ProfileScreen
import app.mydog.ui.screens.ScheduleScreen
import app.mydog.ui.screens.TodayScreen

private enum class Tab(val label: String, val icon: String) {
  TODAY("Vandaag", "🐾"),
  SCHEDULE("Schema", "🕒"),
  CHECK("Check", "🔍"),
  FOODS("Voeding", "🥕"),
  PROFILE("Profiel", "🐶"),
}

@Composable
fun MyDogRoot(viewModel: AppViewModel) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val snackbar = remember { SnackbarHostState() }
  var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }

  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.rescheduleNotifications()
    }

  LaunchedEffect(Unit) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

  // Een melding bovenaan als iemand anders iets invult; verdwijnt na een paar seconden.
  var banner by remember { mutableStateOf<LiveBanner?>(null) }
  LaunchedEffect(Unit) { viewModel.banners.collect { banner = it } }
  LaunchedEffect(banner?.id) {
    if (banner != null) {
      delay(5_500)
      banner = null
    }
  }
  val focusManager = LocalFocusManager.current

  // Haalt elke 20 seconden de nieuwste gegevens op zolang de app open staat.
  val lifecycleOwner = LocalLifecycleOwner.current
  val shared = state?.cloud != null
  LaunchedEffect(shared, lifecycleOwner) {
    if (!shared) return@LaunchedEffect
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
      while (true) {
        viewModel.sync().join()
        delay(20_000)
      }
    }
  }
  val pendingJoin by viewModel.pendingJoin.collectAsStateWithLifecycle()
  LaunchedEffect(state?.dog != null) {
    if (state?.dog != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  val current = state
  if (current == null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    return
  }
  if (current.dog == null) {
    OnboardingScreen(viewModel)
    return
  }

  pendingJoin?.let { invite ->
    JoinInviteSheet(viewModel, invite, onDismiss = { viewModel.setPendingJoin(null) })
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbar) },
    bottomBar = {
      NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Tab.entries.forEach { item ->
          NavigationBarItem(
            selected = tab == item,
            onClick = { tab = item },
            icon = { Text(item.icon, fontSize = 20.sp) },
            label = { Text(item.label) },
            colors =
              NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer
              ),
          )
        }
      }
    },
  ) { padding ->
    // Tikken naast een invoerveld sluit het toetsenbord. Er wordt niets geconsumeerd, dus knoppen
    // en velden eronder blijven gewoon reageren.
    val modifier =
      Modifier.padding(padding).pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          if (waitForUpOrCancellation() != null) focusManager.clearFocus()
        }
      }
    when (tab) {
      Tab.TODAY -> TodayScreen(viewModel, current, modifier, onOpenCheck = { tab = Tab.CHECK })
      Tab.SCHEDULE -> ScheduleScreen(viewModel, current, modifier)
      Tab.CHECK -> FoodCheckScreen(viewModel, modifier)
      Tab.FOODS -> MyFoodsScreen(viewModel, current, modifier)
      Tab.PROFILE -> ProfileScreen(viewModel, current, modifier)
    }
  }

  AnimatedVisibility(
    visible = banner != null,
    enter = slideInVertically(spring(dampingRatio = 0.6f)) { -it } + fadeIn(),
    exit = slideOutVertically { -it } + fadeOut(),
    modifier = Modifier.statusBarsPadding().padding(top = 6.dp),
  ) {
    banner?.let { LiveBannerView(it, onDismiss = { banner = null }) }
  }
}
