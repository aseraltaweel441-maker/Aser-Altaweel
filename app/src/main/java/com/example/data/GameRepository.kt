package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user profile listen." }
    val path = "users/$uid"
    emitAll(
      db.collection("users").document(uid)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun ensureUserProfile(callsign: String): Result<UserProfile> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val docPath = "users/$uid"
    return try {
      val docRef = db.collection("users").document(uid)
      val existing = docRef.get().await()
      if (existing.exists()) {
        val profile = existing.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: UserProfile(userId = uid, callsign = callsign.take(30).ifBlank { "Commander" })
        Result.success(profile)
      } else {
        val cleanCallsign = callsign.trim().take(30).ifBlank { "Commander" }
        val payload = mapOf(
          "userId" to uid,
          "callsign" to cleanCallsign,
          "preferredRole" to CombatRole.INFANTRY.name,
          "matchesPlayed" to 0L,
          "wins" to 0L,
          "kills" to 0L,
          "trenchesDug" to 0L,
          "barricadesBuilt" to 0L,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
        Result.success(UserProfile(id = uid, userId = uid, callsign = cleanCallsign))
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateUserStats(
    callsign: String? = null,
    preferredRole: CombatRole? = null,
    addMatch: Boolean = false,
    addWin: Boolean = false,
    addKills: Int = 0,
    addTrenches: Int = 0,
    addBarricades: Int = 0,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val docPath = "users/$uid"
    return try {
      val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
      if (!callsign.isNullOrBlank()) updates["callsign"] = callsign.trim().take(30)
      if (preferredRole != null) updates["preferredRole"] = preferredRole.name
      if (addMatch) updates["matchesPlayed"] = FieldValue.increment(1L)
      if (addWin) updates["wins"] = FieldValue.increment(1L)
      if (addKills > 0) updates["kills"] = FieldValue.increment(addKills.toLong())
      if (addTrenches > 0) updates["trenchesDug"] = FieldValue.increment(addTrenches.toLong())
      if (addBarricades > 0) updates["barricadesBuilt"] = FieldValue.increment(addBarricades.toLong())
      db.collection("users").document(uid).update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  fun observeMultiplayerMatches(): Flow<List<MatchRoom>> = flow {
    val uid = requireUserId()
    val path = "matches"
    emitAll(
      db.collection("matches")
        .whereEqualTo("mode", MatchMode.MULTIPLAYER.name)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .filter { it.status != "FINISHED" }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeMatchRoom(matchId: String): Flow<MatchRoom?> = flow {
    val uid = requireUserId()
    val path = "matches/$matchId"
    emitAll(
      db.collection("matches").document(matchId)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else snapshot.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun createMatchRoom(
    title: String,
    mode: MatchMode,
    callsign: String,
    team: TeamFaction,
    role: CombatRole,
    commandRank: CommandRank,
  ): Result<String> {
    var docPath = "matches"
    return try {
      val uid = requireUserId()
      val cleanTitle = title.trim().take(50).ifBlank { "معركة الساحل 1944" }
      val matchRef = db.collection("matches").document()
      docPath = matchRef.path
      val startStatus = if (mode == MatchMode.SOLO) "IN_PROGRESS" else "LOBBY"
      val maxPlayers = if (mode == MatchMode.SOLO) 1L else 20L
      val matchPayload = mapOf(
        "hostUid" to uid,
        "title" to cleanTitle,
        "mode" to mode.name,
        "status" to startStatus,
        "maxPlayers" to maxPlayers,
        "alliesTickets" to 250L,
        "axisTickets" to 250L,
        "zoneAOwner" to "NEUTRAL",
        "zoneBOwner" to "NEUTRAL",
        "zoneCOwner" to "NEUTRAL",
        "winnerTeam" to "NONE",
        "playerCount" to 1L,
        "memberUids" to listOf(uid),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      matchRef.set(matchPayload).await()

      upsertParticipant(
        matchId = matchRef.id,
        matchMode = mode,
        callsign = callsign,
        team = team,
        role = role,
        commandRank = commandRank,
        posX = 0.0,
        posY = 2.0,
        posZ = if (team == TeamFaction.ALLIES) 6.0 else 58.0,
        yaw = 0.0,
        pitch = 0.0,
        hp = 100,
        alive = true,
        kills = 0,
      )
      Result.success(matchRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun joinMultiplayerRoom(
    match: MatchRoom,
    callsign: String,
    team: TeamFaction,
    role: CombatRole,
    commandRank: CommandRank,
  ): Result<Unit> {
    val docPath = "matches/${match.id}"
    return try {
      val uid = requireUserId()
      if (!match.memberUids.contains(uid)) {
        val updatedMembers = (match.memberUids + uid).distinct().take(20)
        db.collection("matches").document(match.id).update(
          mapOf(
            "memberUids" to updatedMembers,
            "playerCount" to updatedMembers.size.toLong(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      upsertParticipant(
        matchId = match.id,
        matchMode = MatchMode.MULTIPLAYER,
        callsign = callsign,
        team = team,
        role = role,
        commandRank = commandRank,
        posX = 0.0,
        posY = 2.0,
        posZ = if (team == TeamFaction.ALLIES) 6.0 else 58.0,
        yaw = 0.0,
        pitch = 0.0,
        hp = 100,
        alive = true,
        kills = 0,
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateMatchBattleState(
    matchId: String,
    status: String,
    alliesTickets: Int,
    axisTickets: Int,
    zoneAOwner: String,
    zoneBOwner: String,
    zoneCOwner: String,
    winnerTeam: String,
  ): Result<Unit> {
    val docPath = "matches/$matchId"
    return try {
      requireUserId()
      db.collection("matches").document(matchId).update(
        mapOf(
          "status" to status,
          "alliesTickets" to alliesTickets.coerceIn(0, 500).toLong(),
          "axisTickets" to axisTickets.coerceIn(0, 500).toLong(),
          "zoneAOwner" to zoneAOwner,
          "zoneBOwner" to zoneBOwner,
          "zoneCOwner" to zoneCOwner,
          "winnerTeam" to winnerTeam,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun upsertParticipant(
    matchId: String,
    matchMode: MatchMode,
    callsign: String,
    team: TeamFaction,
    role: CombatRole,
    commandRank: CommandRank,
    posX: Double,
    posY: Double,
    posZ: Double,
    yaw: Double,
    pitch: Double,
    hp: Int,
    alive: Boolean,
    kills: Int,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val docPath = "matches/$matchId/participants/$uid"
    return try {
      val docRef = db.collection("matches").document(matchId)
        .collection("participants").document(uid)
      val snap = docRef.get().await()
      val cleanCallsign = callsign.trim().take(30).ifBlank { "Commander" }
      val clampedX = posX.coerceIn(-490.0, 490.0)
      val clampedY = posY.coerceIn(-45.0, 490.0)
      val clampedZ = posZ.coerceIn(-490.0, 490.0)
      val clampedYaw = yaw.coerceIn(-3500.0, 3500.0)
      val clampedPitch = pitch.coerceIn(-179.0, 179.0)
      val clampedHp = hp.coerceIn(0, 2000).toLong()
      val clampedKills = kills.coerceIn(0, 1000).toLong()

      if (snap.exists()) {
        docRef.update(
          mapOf(
            "callsign" to cleanCallsign,
            "team" to team.name,
            "role" to role.name,
            "commandRank" to commandRank.name,
            "posX" to clampedX,
            "posY" to clampedY,
            "posZ" to clampedZ,
            "yaw" to clampedYaw,
            "pitch" to clampedPitch,
            "hp" to clampedHp,
            "alive" to alive,
            "kills" to clampedKills,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        docRef.set(
          mapOf(
            "userId" to uid,
            "callsign" to cleanCallsign,
            "team" to team.name,
            "role" to role.name,
            "commandRank" to commandRank.name,
            "posX" to clampedX,
            "posY" to clampedY,
            "posZ" to clampedZ,
            "yaw" to clampedYaw,
            "pitch" to clampedPitch,
            "hp" to clampedHp,
            "alive" to alive,
            "kills" to clampedKills,
            "matchMode" to matchMode.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeParticipants(matchId: String, matchMode: MatchMode): Flow<List<MatchParticipant>> = flow {
    val uid = requireUserId()
    val path = "matches/$matchId/participants"
    val base = db.collection("matches").document(matchId).collection("participants")
    val query = if (matchMode == MatchMode.MULTIPLAYER) {
      base.whereEqualTo("matchMode", MatchMode.MULTIPLAYER.name)
    } else {
      base.whereEqualTo("userId", uid)
    }
    emitAll(
      query.snapshots()
        .map { it.toObjects(MatchParticipant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun publishTacticalOrder(
    matchId: String,
    matchMode: MatchMode,
    issuerCallsign: String,
    team: TeamFaction,
    orderType: SquadOrderType,
    targetZone: CaptureZoneId,
    targetX: Double,
    targetZ: Double,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val docPath = "matches/$matchId/orders"
    return try {
      val docRef = db.collection("matches").document(matchId).collection("orders").document()
      docRef.set(
        mapOf(
          "userId" to uid,
          "issuerCallsign" to issuerCallsign.trim().take(30).ifBlank { "Commander" },
          "team" to team.name,
          "orderType" to orderType.name,
          "targetZone" to targetZone.name,
          "targetX" to targetX.coerceIn(-490.0, 490.0),
          "targetZ" to targetZ.coerceIn(-490.0, 490.0),
          "matchMode" to matchMode.name,
          "createdAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun observeOrders(matchId: String, matchMode: MatchMode): Flow<List<TacticalOrder>> = flow {
    val uid = requireUserId()
    val path = "matches/$matchId/orders"
    val base = db.collection("matches").document(matchId).collection("orders")
    val query = if (matchMode == MatchMode.MULTIPLAYER) {
      base.whereEqualTo("matchMode", MatchMode.MULTIPLAYER.name)
    } else {
      base.whereEqualTo("userId", uid)
    }
    emitAll(
      query.snapshots()
        .map { snap ->
          snap.toObjects(TacticalOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
            .take(16)
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun publishFortification(
    matchId: String,
    matchMode: MatchMode,
    team: TeamFaction,
    fortType: String,
    gridX: Int,
    gridZ: Int,
    yaw: Double,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val docPath = "matches/$matchId/fortifications"
    return try {
      val docRef = db.collection("matches").document(matchId).collection("fortifications").document()
      docRef.set(
        mapOf(
          "userId" to uid,
          "team" to team.name,
          "fortType" to if (fortType == "TRENCH") "TRENCH" else "BARRICADE",
          "gridX" to gridX.coerceIn(-100, 100).toLong(),
          "gridZ" to gridZ.coerceIn(-100, 100).toLong(),
          "yaw" to yaw.coerceIn(-3500.0, 3500.0),
          "hp" to 250L,
          "matchMode" to matchMode.name,
          "createdAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun observeFortifications(matchId: String, matchMode: MatchMode): Flow<List<Fortification>> = flow {
    val uid = requireUserId()
    val path = "matches/$matchId/fortifications"
    val base = db.collection("matches").document(matchId).collection("fortifications")
    val query = if (matchMode == MatchMode.MULTIPLAYER) {
      base.whereEqualTo("matchMode", MatchMode.MULTIPLAYER.name)
    } else {
      base.whereEqualTo("userId", uid)
    }
    emitAll(
      query.snapshots()
        .map { it.toObjects(Fortification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }
}
