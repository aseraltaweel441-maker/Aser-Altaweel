package com.example.engine

import com.example.data.CaptureZoneId
import com.example.data.CombatRole
import com.example.data.SquadOrderType
import com.example.data.SquadSoldierClass
import com.example.data.SpyTrait
import com.example.data.TeamFaction
import com.example.data.WeaponType
import kotlin.math.abs

class SoldierEntity(
  val id: String,
  val team: TeamFaction,
  val soldierClass: SquadSoldierClass,
  val isPlayerSquad: Boolean,
  var pos: Vec3,
  var yaw: Float = 0f,
  var hp: Int = 100,
  var maxHp: Int = 100,
  var alive: Boolean = true,
  var crouching: Boolean = false,
  var fireCooldown: Float = 0f,
  var taskTimer: Float = 0f,
  var respawnTimer: Float = 0f,
  var activeOrder: SquadOrderType = SquadOrderType.FOLLOW_ME,
  var orderTarget: Vec3 = pos,
  val formationOffset: Vec3 = Vec3(),
  val isEnemyCommander: Boolean = false,
  val isSpy: Boolean = false,
  val apparentTeam: TeamFaction = team,
  val spyTrait: SpyTrait? = null,
  var spySabotageTimer: Float = 22f,
  var walkPhase: Float = 0f,
  var isMoving: Boolean = false,
  var muzzleFlashTimer: Float = 0f,
)

class TankEntity(
  val id: String,
  val team: TeamFaction,
  var pos: Vec3,
  var hullYaw: Float = 0f,
  var turretYaw: Float = 0f,
  var hp: Int = 480,
  var maxHp: Int = 480,
  var alive: Boolean = true,
  var fireCooldown: Float = 0f,
  var respawnTimer: Float = 0f,
  var isPlayerOwned: Boolean = false,
  var recoilOffset: Float = 0f,
  var muzzleFlashTimer: Float = 0f,
  var roofMgYaw: Float = hullYaw,
  var roofMgCooldown: Float = 0f,
  var roofMgManned: Boolean = true,
  var roofMuzzleFlashTimer: Float = 0f,
)

class ShipEntity(
  val id: String,
  val team: TeamFaction,
  var pos: Vec3,
  var yaw: Float = 90f,
  var hp: Int = 900,
  var maxHp: Int = 900,
  var alive: Boolean = true,
  var mainBatteryCooldown: Float = 0f,
  var aaCooldown: Float = 0f,
  var patrolDir: Float = 1f,
  var respawnTimer: Float = 0f,
  var isPlayerOwned: Boolean = false,
)

class PlaneEntity(
  val id: String,
  val team: TeamFaction,
  var pos: Vec3,
  var yaw: Float = 0f,
  var pitch: Float = 0f,
  var roll: Float = 0f,
  var hp: Int = 260,
  var maxHp: Int = 260,
  var alive: Boolean = true,
  var gunCooldown: Float = 0f,
  var bombCooldown: Float = 0f,
  var orbitPhase: Float = 0f,
  var respawnTimer: Float = 0f,
  var isPlayerOwned: Boolean = false,
)

class BarricadeEntity(
  val id: String,
  val team: TeamFaction,
  val x: Float,
  val z: Float,
  val yaw: Float,
  var hp: Int = 250,
)

class CaptureZoneState(
  val id: CaptureZoneId,
  var owner: String = "NEUTRAL",
  var captureProgress: Float = 0f, // -100 (AXIS) .. +100 (ALLIES)
) {
  val bannerTeam: String
    get() = when {
      captureProgress > 6f -> "ALLIES"
      captureProgress < -6f -> "AXIS"
      else -> "NEUTRAL"
    }

  val flagHeightFraction: Float
    get() = (abs(captureProgress) / 100f).coerceIn(0.05f, 1.0f)
}

class ProjectileEntity(
  val team: TeamFaction,
  val fromPlayer: Boolean,
  var pos: Vec3,
  var vel: Vec3,
  val damage: Int,
  val explosiveRadius: Float,
  val gravity: Float,
  var life: Float,
)

class ExplosionEntity(
  val pos: Vec3,
  val maxRadius: Float,
  var progress: Float = 0f,
) {
  val currentRadius: Float get() = 0.5f + maxRadius * progress
}

class ParticleEntity(
  var pos: Vec3,
  var vel: Vec3,
  var r: Float,
  var g: Float,
  var b: Float,
  var size: Float,
  var life: Float,
  val maxLife: Float,
)

class RemotePlayerEntity(
  val uid: String,
  val callsign: String,
  var team: TeamFaction,
  var role: CombatRole,
  var pos: Vec3,
  var targetPos: Vec3,
  var yaw: Float,
  var targetYaw: Float,
  var hp: Int,
  var alive: Boolean,
)

data class SquadMemberHud(
  val id: String,
  val soldierClass: SquadSoldierClass,
  val hp: Int,
  val maxHp: Int,
  val alive: Boolean,
  val order: SquadOrderType,
)

data class MinimapBlip(
  val x: Float,
  val z: Float,
  val team: TeamFaction,
  val kind: String, // "PLAYER", "SQUAD", "SOLDIER", "COMMANDER", "TANK", "SHIP", "PLANE"
)

data class HudSnapshot(
  val playerHp: Int = 100,
  val playerMaxHp: Int = 100,
  val playerAlive: Boolean = true,
  val respawnSeconds: Int = 0,
  val playerRole: CombatRole = CombatRole.INFANTRY,
  val activeWeapon: WeaponType = WeaponType.ASSAULT_SMG,
  val roleWeaponIndex: Int = 0,
  val roleWeaponsCount: Int = 1,
  val isScoped: Boolean = false,
  val inTrench: Boolean = false,
  val crouching: Boolean = false,
  val kills: Int = 0,
  val spiesEliminated: Int = 0,
  val activeSpyCount: Int = 0,
  val enemyCommanderAlive: Boolean = true,
  val inspectedTargetHint: String = "",
  val trenchesDug: Int = 0,
  val barricadesBuilt: Int = 0,
  val alliesTickets: Int = 250,
  val axisTickets: Int = 250,
  val zoneAOwner: String = "NEUTRAL",
  val zoneBOwner: String = "NEUTRAL",
  val zoneCOwner: String = "NEUTRAL",
  val zoneAProgress: Float = 0f,
  val zoneBProgress: Float = 0f,
  val zoneCProgress: Float = 0f,
  val activeCaptureZoneName: String = "",
  val activeCaptureProgressAbs: Int = 0,
  val activeCaptureColorTeam: String = "NEUTRAL",
  val activeOrder: SquadOrderType = SquadOrderType.FOLLOW_ME,
  val activeOrderTargetZone: CaptureZoneId = CaptureZoneId.NONE,
  val orderNotice: String = "",
  val hitMarkerAlpha: Float = 0f,
  val damageFlashAlpha: Float = 0f,
  val matchOver: Boolean = false,
  val winnerTeam: String = "NONE",
  val playerPosX: Float = 0f,
  val playerPosZ: Float = 0f,
  val playerYaw: Float = 0f,
  val airThrottle: Float = 0f,
  val airSpeedKmh: Int = 0,
  val airAltitudeM: Int = 2,
  val airRollDeg: Float = 0f,
  val airStallWarning: Boolean = false,
  val airAirborne: Boolean = false,
  val airGearDown: Boolean = true,
  val tankHullYaw: Float = 0f,
  val tankTurretYaw: Float = 0f,
  val tankRoofYaw: Float = 0f,
  val tankSpeedKmh: Int = 0,
  val tankGearLabel: String = "N",
  val tankReloadProgress: Float = 1f,
  val tankInRoofSeat: Boolean = false,
  val tankRoofAiManned: Boolean = false,
  val canMountTeammateTank: Boolean = false,
  val mountedTeammateTank: Boolean = false,
  val squadMembers: List<SquadMemberHud> = emptyList(),
  val minimapBlips: List<MinimapBlip> = emptyList(),
)
