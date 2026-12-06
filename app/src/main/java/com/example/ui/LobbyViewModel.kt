package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CombatRole
import com.example.data.CommandRank
import com.example.data.ControlSettings
import com.example.data.ControlSettingsStore
import com.example.data.GameRepository
import com.example.data.MatchMode
import com.example.data.MatchRoom
import com.example.data.TeamFaction
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

data class LobbySelection(
  val mode: MatchMode = MatchMode.SOLO,
  val team: TeamFaction = TeamFaction.ALLIES,
  val role: CombatRole = CombatRole.INFANTRY,
  val commandRank: CommandRank = CommandRank.FIELD_COMMANDER,
  val aiCountPerTeam: Int = 10,
  val callsign: String = "Commander",
  val roomTitle: String = "معركة الساحل 1944",
)

data class BattleLaunchArgs(
  val matchId: String,
  val mode: MatchMode,
  val team: TeamFaction,
  val role: CombatRole,
  val commandRank: CommandRank,
  val callsign: String,
  val isHost: Boolean,
  val aiCountPerTeam: Int = 10,
  val spawnX: Float? = null,
  val spawnZ: Float? = null,
  val spawnYaw: Float? = null,
)

class LobbyViewModel(
  private val repository: GameRepository,
  private val currentUserId: String,
  defaultDisplayName: String,
  private val settingsStore: ControlSettingsStore? = null,
  val gyroAvailable: Boolean = false,
) : ViewModel() {

  private val _selection = MutableStateFlow(
    LobbySelection(callsign = defaultDisplayName.take(30).ifBlank { "Commander" })
  )
  val selection: StateFlow<LobbySelection> = _selection.asStateFlow()

  val controlSettings: StateFlow<ControlSettings> = (settingsStore?.settingsFlow
    ?: kotlinx.coroutines.flow.flowOf(ControlSettings()))
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = ControlSettings()
    )

  private val _actionError = MutableStateFlow<String?>(null)
  val actionError: StateFlow<String?> = _actionError.asStateFlow()

  private val _isLaunching = MutableStateFlow(false)
  val isLaunching: StateFlow<Boolean> = _isLaunching.asStateFlow()

  val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
    .map<UserProfile?, UiState<UserProfile?>> { profile ->
      if (profile != null && _selection.value.callsign == "Commander" && profile.callsign.isNotBlank()) {
        _selection.value = _selection.value.copy(
          callsign = profile.callsign,
          role = CombatRole.safeFrom(profile.preferredRole)
        )
      }
      UiState.Success(profile)
    }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing profile", rootError)
      emit(UiState.Error(rootError.message ?: "تعذر تحميل ملف القائد"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = UiState.Loading
    )

  val openMatchesState: StateFlow<UiState<List<MatchRoom>>> = repository.observeMultiplayerMatches()
    .map<List<MatchRoom>, UiState<List<MatchRoom>>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing multiplayer rooms", rootError)
      emit(UiState.Error(rootError.message ?: "تعذر تحميل غرف المولتي بلاير"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = UiState.Loading
    )

  init {
    viewModelScope.launch {
      repository.ensureUserProfile(defaultDisplayName.ifBlank { "Commander" })
    }
  }

  fun setMode(mode: MatchMode) {
    _selection.value = _selection.value.copy(mode = mode)
  }

  fun setTeam(team: TeamFaction) {
    _selection.value = _selection.value.copy(team = team)
  }

  fun setRole(role: CombatRole) {
    _selection.value = _selection.value.copy(role = role)
    viewModelScope.launch {
      repository.updateUserStats(preferredRole = role)
    }
  }

  fun setCommandRank(rank: CommandRank) {
    _selection.value = _selection.value.copy(commandRank = rank)
  }

  fun setCallsign(name: String) {
    _selection.value = _selection.value.copy(callsign = name.take(30))
  }

  fun setAiCountPerTeam(count: Int) {
    _selection.value = _selection.value.copy(aiCountPerTeam = count.coerceIn(4, 24))
  }

  fun setRoomTitle(title: String) {
    _selection.value = _selection.value.copy(roomTitle = title.take(50))
  }

  fun clearError() {
    _actionError.value = null
  }

  fun updateControlSettings(updated: ControlSettings) {
    viewModelScope.launch {
      settingsStore?.saveSettings(updated)
    }
  }

  fun launchSoloBattle(onLaunch: (BattleLaunchArgs) -> Unit) {
    if (_isLaunching.value) return
    val sel = _selection.value
    viewModelScope.launch {
      _isLaunching.value = true
      _actionError.value = null
      val res = repository.createMatchRoom(
        title = "معركة فردية • ${sel.role.arabicLabel}",
        mode = MatchMode.SOLO,
        callsign = sel.callsign,
        team = sel.team,
        role = sel.role,
        commandRank = CommandRank.FIELD_COMMANDER,
      )
      _isLaunching.value = false
      res.onSuccess { matchId ->
        onLaunch(
          BattleLaunchArgs(
            matchId = matchId,
            mode = MatchMode.SOLO,
            team = sel.team,
            role = sel.role,
            commandRank = CommandRank.FIELD_COMMANDER,
            callsign = sel.callsign,
            isHost = true,
            aiCountPerTeam = sel.aiCountPerTeam
          )
        )
      }.onFailure { err ->
        _actionError.value = err.localizedMessage ?: "تعذر بدء المعركة الفردية"
      }
    }
  }

  fun createAndJoinMultiplayerRoom(onLaunch: (BattleLaunchArgs) -> Unit) {
    if (_isLaunching.value) return
    val sel = _selection.value
    viewModelScope.launch {
      _isLaunching.value = true
      _actionError.value = null
      val res = repository.createMatchRoom(
        title = sel.roomTitle.ifBlank { "غرفة 10v10 الساحل" },
        mode = MatchMode.MULTIPLAYER,
        callsign = sel.callsign,
        team = sel.team,
        role = sel.role,
        commandRank = sel.commandRank,
      )
      _isLaunching.value = false
      res.onSuccess { matchId ->
        repository.updateMatchBattleState(
          matchId = matchId,
          status = "IN_PROGRESS",
          alliesTickets = 250,
          axisTickets = 250,
          zoneAOwner = "NEUTRAL",
          zoneBOwner = "NEUTRAL",
          zoneCOwner = "NEUTRAL",
          winnerTeam = "NONE",
        )
        onLaunch(
          BattleLaunchArgs(
            matchId = matchId,
            mode = MatchMode.MULTIPLAYER,
            team = sel.team,
            role = sel.role,
            commandRank = sel.commandRank,
            callsign = sel.callsign,
            isHost = true,
            aiCountPerTeam = sel.aiCountPerTeam
          )
        )
      }.onFailure { err ->
        _actionError.value = err.localizedMessage ?: "تعذر إنشاء غرفة اللعب"
      }
    }
  }

  fun joinExistingMultiplayerRoom(room: MatchRoom, onLaunch: (BattleLaunchArgs) -> Unit) {
    if (_isLaunching.value) return
    val sel = _selection.value
    viewModelScope.launch {
      _isLaunching.value = true
      _actionError.value = null
      val res = repository.joinMultiplayerRoom(
        match = room,
        callsign = sel.callsign,
        team = sel.team,
        role = sel.role,
        commandRank = sel.commandRank,
      )
      _isLaunching.value = false
      res.onSuccess {
        onLaunch(
          BattleLaunchArgs(
            matchId = room.id,
            mode = MatchMode.MULTIPLAYER,
            team = sel.team,
            role = sel.role,
            commandRank = sel.commandRank,
            callsign = sel.callsign,
            isHost = room.hostUid == currentUserId,
            aiCountPerTeam = sel.aiCountPerTeam
          )
        )
      }.onFailure { err ->
        _actionError.value = err.localizedMessage ?: "تعذر الانضمام للغرفة"
      }
    }
  }

  private companion object {
    const val TAG = "LobbyViewModel"
  }
}
