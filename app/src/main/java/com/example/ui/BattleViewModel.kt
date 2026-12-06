package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CaptureZoneId
import com.example.data.ControlSettings
import com.example.data.ControlSettingsStore
import com.example.data.GameRepository
import com.example.data.MatchMode
import com.example.data.SquadOrderType
import com.example.data.TeamFaction
import com.example.engine.BattleAudioEngine
import com.example.engine.BattleSimulation
import com.example.engine.GyroscopeController
import com.example.engine.HudSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BattleViewModel(
  private val repository: GameRepository?,
  private val currentUserId: String,
  val args: BattleLaunchArgs,
  appContext: Context? = null,
  private val settingsStore: ControlSettingsStore? = appContext?.let { ControlSettingsStore(it) },
) : ViewModel() {

  private val audioEngine: BattleAudioEngine? = appContext?.let { BattleAudioEngine(it) }
  private var gyroController: GyroscopeController? = null

  private val _remoteOrderBanner = MutableStateFlow<String?>(null)
  val remoteOrderBanner: StateFlow<String?> = _remoteOrderBanner.asStateFlow()

  private val _isMuted = MutableStateFlow(false)
  val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

  private val _controlSettings = MutableStateFlow(ControlSettings())
  val controlSettings: StateFlow<ControlSettings> = _controlSettings.asStateFlow()

  val gyroAvailable: Boolean get() = gyroController?.isAvailable == true

  private val _hud = MutableStateFlow(HudSnapshot())
  val hud: StateFlow<HudSnapshot> = _hud.asStateFlow()

  private var statsRecorded = false
  private var matchFinishSynced = false
  private var lastOrderIdSeen: String? = null

  val simulation = BattleSimulation(
    playerTeam = args.team,
    playerRole = args.role,
    isHost = args.isHost,
    aiCountPerTeam = args.aiCountPerTeam,
    initialSpawnX = args.spawnX,
    initialSpawnZ = args.spawnZ,
    initialSpawnYaw = args.spawnYaw,
    onFortificationCreated = { fortType, gridX, gridZ, yaw ->
      val repo = repository ?: return@BattleSimulation
      viewModelScope.launch {
        repo.publishFortification(
          matchId = args.matchId,
          matchMode = args.mode,
          team = args.team,
          fortType = fortType,
          gridX = gridX,
          gridZ = gridZ,
          yaw = yaw.toDouble(),
        )
      }
    },
    onTacticalOrderIssued = { orderType, zone, tx, tz ->
      val repo = repository ?: return@BattleSimulation
      viewModelScope.launch {
        repo.publishTacticalOrder(
          matchId = args.matchId,
          matchMode = args.mode,
          issuerCallsign = args.callsign,
          team = args.team,
          orderType = orderType,
          targetZone = zone,
          targetX = tx.toDouble(),
          targetZ = tz.toDouble(),
        )
      }
    },
    onSoundEffect = { sfx, vol ->
      audioEngine?.playSfx(sfx, vol)
    },
    onVoiceLine = { line ->
      audioEngine?.speakVoice(line)
    }
  )

  init {
    if (appContext != null) {
      gyroController = GyroscopeController(appContext) { yawRad, pitchRad ->
        simulation.addGyroDelta(yawRad, pitchRad)
      }
      gyroController?.start()
    }
    observeControlSettings()
    startHudPoller()
    startFirestoreListeners()
    startSyncLoop()
  }

  private fun observeControlSettings() {
    val store = settingsStore ?: return
    viewModelScope.launch {
      store.settingsFlow.collect { loaded ->
        _controlSettings.value = loaded
        simulation.applyControlSettings(loaded)
      }
    }
  }

  private fun startHudPoller() {
    viewModelScope.launch {
      while (isActive) {
        val snap = simulation.hudSnapshot
        _hud.value = snap
        if (snap.matchOver && !statsRecorded) {
          recordCareerStats(snap)
        }
        delay(60L)
      }
    }
  }

  private fun startFirestoreListeners() {
    val repo = repository ?: return
    if (args.mode == MatchMode.MULTIPLAYER) {
      viewModelScope.launch {
        repo.observeParticipants(args.matchId, args.mode)
          .catch { err ->
            val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && err is CancellationException) throw err
            Log.w(TAG, "Participants stream error", fs ?: err)
          }
          .collect { list ->
            simulation.applyRemoteParticipants(list, currentUserId)
          }
      }

      viewModelScope.launch {
        repo.observeOrders(args.matchId, args.mode)
          .catch { err ->
            val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && err is CancellationException) throw err
            Log.w(TAG, "Orders stream error", fs ?: err)
          }
          .collect { orders ->
            val latest = orders.firstOrNull { it.team == args.team.name && it.userId != currentUserId }
            if (latest != null && latest.id != lastOrderIdSeen) {
              lastOrderIdSeen = latest.id
              val oType = SquadOrderType.safeFrom(latest.orderType)
              val zone = CaptureZoneId.safeFrom(latest.targetZone)
              _remoteOrderBanner.value = "أمر من ${latest.issuerCallsign}: ${oType.arabicLabel} ${if (zone != CaptureZoneId.NONE) zone.arabicLabel else ""}"
            }
          }
      }
    }

    viewModelScope.launch {
      repo.observeFortifications(args.matchId, args.mode)
        .catch { err ->
          val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (fs == null && err is CancellationException) throw err
          Log.w(TAG, "Fortifications stream error", fs ?: err)
        }
        .collect { forts ->
          simulation.applyRemoteFortifications(forts)
        }
    }
  }

  private fun startSyncLoop() {
    val repo = repository ?: return
    viewModelScope.launch {
      val syncDelayMs = if (args.mode == MatchMode.MULTIPLAYER) 450L else 1800L
      while (isActive) {
        val snap = simulation.hudSnapshot
        if (!snap.matchOver) {
          repo.upsertParticipant(
            matchId = args.matchId,
            matchMode = args.mode,
            callsign = args.callsign,
            team = args.team,
            role = args.role,
            commandRank = args.commandRank,
            posX = snap.playerPosX.toDouble(),
            posY = simulation.playerPos.y.toDouble(),
            posZ = snap.playerPosZ.toDouble(),
            yaw = snap.playerYaw.toDouble(),
            pitch = simulation.playerPitch.toDouble(),
            hp = snap.playerHp,
            alive = snap.playerAlive,
            kills = snap.kills,
          )
        }
        if (args.isHost && !matchFinishSynced) {
          val nextStatus = if (snap.matchOver) "FINISHED" else "IN_PROGRESS"
          val res = repo.updateMatchBattleState(
            matchId = args.matchId,
            status = nextStatus,
            alliesTickets = snap.alliesTickets,
            axisTickets = snap.axisTickets,
            zoneAOwner = snap.zoneAOwner,
            zoneBOwner = snap.zoneBOwner,
            zoneCOwner = snap.zoneCOwner,
            winnerTeam = snap.winnerTeam,
          )
          if (snap.matchOver && res.isSuccess) {
            matchFinishSynced = true
          }
        }
        delay(syncDelayMs)
      }
    }
  }

  fun updateControlSettings(updated: ControlSettings) {
    _controlSettings.value = updated
    simulation.applyControlSettings(updated)
    viewModelScope.launch {
      settingsStore?.saveSettings(updated)
    }
  }

  fun setGyroActive(active: Boolean) {
    if (active) gyroController?.start() else gyroController?.stop()
  }

  fun toggleMute() {
    val next = !_isMuted.value
    _isMuted.value = next
    audioEngine?.isMuted = next
  }

  fun dismissRemoteOrderBanner() {
    _remoteOrderBanner.value = null
  }

  fun finalizeBeforeExit() {
    gyroController?.stop()
    audioEngine?.shutdown()
    val snap = simulation.hudSnapshot
    if (!statsRecorded) {
      viewModelScope.launch {
        recordCareerStats(snap)
      }
    }
  }

  override fun onCleared() {
    gyroController?.stop()
    audioEngine?.shutdown()
    super.onCleared()
  }

  private suspend fun recordCareerStats(snap: HudSnapshot) {
    statsRecorded = true
    val repo = repository ?: return
    val won = snap.matchOver && snap.winnerTeam == args.team.name
    repo.updateUserStats(
      addMatch = true,
      addWin = won,
      addKills = snap.kills,
      addTrenches = snap.trenchesDug,
      addBarricades = snap.barricadesBuilt,
    )
  }

  private companion object {
    const val TAG = "BattleViewModel"
  }
}
