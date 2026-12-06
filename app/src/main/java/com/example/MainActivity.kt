package com.example

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CombatRole
import com.example.data.CommandRank
import com.example.data.ControlSettingsStore
import com.example.data.GameRepository
import com.example.data.MatchMode
import com.example.data.TeamFaction
import com.example.ui.AuthScreen
import com.example.ui.BattleLaunchArgs
import com.example.ui.BattleScreen
import com.example.ui.BattleViewModel
import com.example.ui.DeploymentMapScreen
import com.example.ui.LobbyViewModel
import com.example.ui.WarRoomLobbyScreen
import com.example.ui.theme.FrontlineTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FrontlineTheme {
        AppNavigation()
      }
    }
  }
}

private data class PendingGuestSetup(
  val team: TeamFaction,
  val role: CombatRole,
  val aiCount: Int,
)

@Composable
fun AppNavigation(auth: FirebaseAuth? = remember { runCatching { Firebase.auth }.getOrNull() }) {
  var currentUser by remember(auth) { mutableStateOf(auth?.currentUser) }
  var pendingGuestSetup by remember { mutableStateOf<PendingGuestSetup?>(null) }
  var guestBattleArgs by remember { mutableStateOf<BattleLaunchArgs?>(null) }

  DisposableEffect(auth) {
    if (auth == null) {
      onDispose {}
    } else {
      val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        currentUser = firebaseAuth.currentUser
      }
      auth.addAuthStateListener(listener)
      onDispose { auth.removeAuthStateListener(listener) }
    }
  }

  val user = currentUser
  if (user == null) {
    val guestArgs = guestBattleArgs
    val pendingGuest = pendingGuestSetup
    when {
      guestArgs != null -> {
        val guestViewModel: BattleViewModel = viewModel(
          key = guestArgs.matchId,
          factory = viewModelFactory {
            initializer {
              val app = checkNotNull(this[APPLICATION_KEY])
              BattleViewModel(
                repository = null,
                currentUserId = "local_guest",
                args = guestArgs,
                appContext = app.applicationContext,
                settingsStore = ControlSettingsStore(app.applicationContext),
              )
            }
          }
        )
        BattleScreen(
          viewModel = guestViewModel,
          onExitToLobby = {
            guestBattleArgs = null
            pendingGuestSetup = null
          }
        )
      }
      pendingGuest != null -> {
        DeploymentMapScreen(
          team = pendingGuest.team,
          initialRole = pendingGuest.role,
          aiCountPerTeam = pendingGuest.aiCount,
          isMultiplayer = false,
          onDeploy = { chosenRole, spawn ->
            guestBattleArgs = BattleLaunchArgs(
              matchId = "guest_offline_${System.currentTimeMillis()}",
              mode = MatchMode.SOLO,
              team = pendingGuest.team,
              role = chosenRole,
              commandRank = CommandRank.FIELD_COMMANDER,
              callsign = "ضيف الميدان",
              isHost = false,
              aiCountPerTeam = pendingGuest.aiCount,
              spawnX = spawn.worldX,
              spawnZ = spawn.worldZ,
              spawnYaw = spawn.initialYaw,
            )
          },
          onBack = { pendingGuestSetup = null }
        )
      }
      else -> {
        AuthScreen(
          onAuthSuccess = {
            guestBattleArgs = null
            pendingGuestSetup = null
            currentUser = auth?.currentUser
          },
          onPlaySoloConfigured = { team, role, aiCount ->
            pendingGuestSetup = PendingGuestSetup(team, role, aiCount)
          }
        )
      }
    }
  } else {
    val uid = user.uid
    val displayName = user.displayName ?: "Commander"
    key(uid) {
      AuthenticatedAppFlow(
        currentUserId = uid,
        defaultDisplayName = displayName,
        onSignedOut = {
          guestBattleArgs = null
          pendingGuestSetup = null
          currentUser = null
        }
      )
    }
  }
}

@Composable
private fun AuthenticatedAppFlow(
  currentUserId: String,
  defaultDisplayName: String,
  onSignedOut: () -> Unit,
) {
  var pendingDeployArgs by remember { mutableStateOf<BattleLaunchArgs?>(null) }
  var activeBattle by remember { mutableStateOf<BattleLaunchArgs?>(null) }

  val battle = activeBattle
  val pending = pendingDeployArgs
  when {
    battle != null -> {
      val battleKey = "${currentUserId}_${battle.matchId}"
      val battleViewModel: BattleViewModel = viewModel(
        key = battleKey,
        factory = viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
            val store = ControlSettingsStore(app.applicationContext)
            BattleViewModel(GameRepository(db), currentUserId, battle, app.applicationContext, store)
          }
        }
      )
      BattleScreen(
        viewModel = battleViewModel,
        onExitToLobby = {
          activeBattle = null
          pendingDeployArgs = null
        }
      )
    }
    pending != null -> {
      DeploymentMapScreen(
        team = pending.team,
        initialRole = pending.role,
        aiCountPerTeam = pending.aiCountPerTeam,
        isMultiplayer = pending.mode == MatchMode.MULTIPLAYER,
        onDeploy = { chosenRole, spawn ->
          activeBattle = pending.copy(
            role = chosenRole,
            spawnX = spawn.worldX,
            spawnZ = spawn.worldZ,
            spawnYaw = spawn.initialYaw,
          )
        },
        onBack = { pendingDeployArgs = null }
      )
    }
    else -> {
      val lobbyViewModel: LobbyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
            val sm = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val hasGyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
            LobbyViewModel(
              repository = GameRepository(db),
              currentUserId = currentUserId,
              defaultDisplayName = defaultDisplayName,
              settingsStore = ControlSettingsStore(app.applicationContext),
              gyroAvailable = hasGyro,
            )
          }
        }
      )
      WarRoomLobbyScreen(
        viewModel = lobbyViewModel,
        onLaunchBattle = { args -> pendingDeployArgs = args },
        onSignedOut = onSignedOut
      )
    }
  }
}
