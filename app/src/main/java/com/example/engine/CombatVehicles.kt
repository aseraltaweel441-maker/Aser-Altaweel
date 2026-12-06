package com.example.engine

import com.example.data.CombatRole
import com.example.data.TeamFaction
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class PlayerVehicleState(initialTeam: TeamFaction) {
  private val startYaw = if (initialTeam == TeamFaction.ALLIES) 0f else 180f

  // War Thunder style aircraft state (starts on airfield runway for takeoff!)
  var airThrottle = 0f             // 0.0..1.10 (WEP > 1.0)
  var airSpeed = 0f                // m/s (displayed *10 = km/h)
  var airRoll = 0f                 // deg -70..70
  var airAirborne = false
  var airGearDown = true
  var airStallWarning = false
  var propAngleDeg = 0f

  // Realistic tank state (hull + heavy turret traverse + top-hatch roof MG)
  var tankHullYaw = startYaw
  var tankTurretYaw = startYaw
  var tankRoofYaw = startYaw
  var tankSpeed = 0f               // m/s (-6.5..13.5)
  var tankPitch = 0f
  var tankRoll = 0f
  var tankWheelPhase = 0f
  var tankInRoofSeat = false       // Player seated in top-hatch pintle MG
  var tankRoofAiManned = false     // 2nd crew/AI gunner operating roof MG
  var tankRoofAiCooldown = 0f
  var tankRoofFlashTimer = 0f

  // Naval destroyer inertia state
  var shipHullYaw = startYaw
  var shipSpeed = 0f

  val tankGearLabel: String
    get() = when {
      tankSpeed < -0.5f -> "R"
      abs(tankSpeed) <= 0.5f -> "N"
      tankSpeed < 4.5f -> "1"
      tankSpeed < 9.5f -> "2"
      else -> "3"
    }

  fun reset(team: TeamFaction, spawnYaw: Float? = null) {
    val yaw = spawnYaw ?: if (team == TeamFaction.ALLIES) 0f else 180f
    airThrottle = 0f
    airSpeed = 0f
    airRoll = 0f
    airAirborne = false
    airGearDown = true
    airStallWarning = false
    tankHullYaw = yaw
    tankTurretYaw = yaw
    tankRoofYaw = yaw
    tankSpeed = 0f
    tankPitch = 0f
    tankRoll = 0f
    tankInRoofSeat = false
    tankRoofFlashTimer = 0f
    shipHullYaw = yaw
    shipSpeed = 0f
  }
}

internal fun stepAirFlightPhysics(
  dt: Float,
  state: PlayerVehicleState,
  pos: Vec3,
  aimYaw: Float,
  aimPitch: Float,
  inputStickX: Float,
  inputStickY: Float,
  terrain: TerrainMap,
  onPositionUpdated: (Vec3) -> Unit,
  onAnglesUpdated: (yaw: Float, pitch: Float) -> Unit,
) {
  // Stick Y adjusts throttle smoothly (or user slides HUD Throttle bar directly)
  if (abs(inputStickY) > 0.14f) {
    state.airThrottle = (state.airThrottle + inputStickY * 0.45f * dt).coerceIn(0f, 1.10f)
  }

  val groundY = max(0f, terrain.getBaseHeightAt(pos.x, pos.z))

  if (!state.airAirborne) {
    // Ground Runway Takeoff Roll Physics!
    state.airStallWarning = false
    state.airRoll = lerp(state.airRoll, 0f, (dt * 6f).coerceIn(0f, 1f))
    val targetGroundSpeed = state.airThrottle * 29.0f // Up to ~320 km/h on runway with WEP
    val accel = if (targetGroundSpeed > state.airSpeed) 12.5f else 6.0f
    state.airSpeed = lerp(state.airSpeed, targetGroundSpeed, (dt * (accel / 10f)).coerceIn(0f, 1f))
    if (state.airThrottle > 0.15f && state.airSpeed < targetGroundSpeed) {
      state.airSpeed = (state.airSpeed + state.airThrottle * 14.5f * dt).coerceAtMost(34f)
    }

    // Rudder / nosewheel steering on runway
    val steerRate = if (state.airSpeed > 1f) 24f else 0f
    val nextYaw = wrapAngleDeg(aimYaw - inputStickX * steerRate * dt)

    // Keep wings level & nose slightly pitched up during rotation
    val noseAngle = if (state.airSpeed > 13f) aimPitch.coerceIn(0f, 16f) else 0f
    val forward = forwardFromYawPitch(nextYaw, 0f)
    val nx = (pos.x + forward.x * state.airSpeed * dt).coerceIn(-102f, 102f)
    val nz = (pos.z + forward.z * state.airSpeed * dt).coerceIn(-102f, 102f)
    val nextGroundY = max(0f, terrain.getBaseHeightAt(nx, nz))

    // Liftoff threshold at 155+ km/h when pilot pulls up (or auto-lift at 210 km/h)
    if (state.airSpeed >= 15.5f && (aimPitch > 4.5f || state.airSpeed >= 21.0f)) {
      state.airAirborne = true
      state.airGearDown = false
      val climbPitch = max(aimPitch, 10f).coerceIn(8f, 28f)
      onAnglesUpdated(nextYaw, climbPitch)
      onPositionUpdated(Vec3(nx, nextGroundY + 1.2f, nz))
    } else {
      onAnglesUpdated(nextYaw, noseAngle)
      onPositionUpdated(Vec3(nx, nextGroundY + 0.58f, nz))
    }
    state.propAngleDeg = (state.propAngleDeg + (120f + state.airThrottle * 1350f) * dt) % 360f
    return
  }

  // Airborne War Thunder Flight Model
  val targetCruise = 13f + state.airThrottle * 39f
  val climbSin = sin(degToRad(aimPitch))
  val gravityAccel = -climbSin * 16.5f
  val thrustDragAccel = (targetCruise - state.airSpeed) * 1.15f
  state.airSpeed = (state.airSpeed + (thrustDragAccel + gravityAccel) * dt).coerceIn(11f, 68f)

  state.airStallWarning = state.airSpeed < 16.5f
  var effectivePitch = aimPitch
  if (state.airStallWarning) {
    effectivePitch = (effectivePitch - 22f * dt).coerceIn(-68f, 68f)
  }

  val speedTurnAuthority = (state.airSpeed / 30f).coerceIn(0.45f, 1.25f)
  val nextYaw = wrapAngleDeg(aimYaw - inputStickX * 54f * speedTurnAuthority * dt)
  val desiredRoll = (-inputStickX * 58f).coerceIn(-68f, 68f)
  state.airRoll = lerp(state.airRoll, desiredRoll, (dt * 5.2f).coerceIn(0f, 1f))
  val bankTurnRate = -sin(degToRad(state.airRoll)) * 22f * speedTurnAuthority
  val finalYaw = wrapAngleDeg(nextYaw + bankTurnRate * dt)

  if (pos.y < groundY + 4.5f && effectivePitch < 0f && !(terrain.isOnRunway(pos.x, pos.z) && state.airThrottle < 0.25f)) {
    effectivePitch = lerp(effectivePitch, 10f, (dt * 6f).coerceIn(0f, 1f))
  }

  val forward = forwardFromYawPitch(finalYaw, effectivePitch)
  var nx = pos.x + forward.x * state.airSpeed * dt
  var ny = pos.y + forward.y * state.airSpeed * dt
  var nz = pos.z + forward.z * state.airSpeed * dt

  var clampedYaw = finalYaw
  if (abs(nx) > 105f || abs(nz) > 105f) {
    clampedYaw = wrapAngleDeg(finalYaw + 95f * dt)
    nx = nx.coerceIn(-108f, 108f)
    nz = nz.coerceIn(-108f, 108f)
  }

  val nextGroundY = max(0f, terrain.getBaseHeightAt(nx, nz))
  if (terrain.isOnRunway(nx, nz) && ny <= nextGroundY + 1.1f && state.airThrottle < 0.28f && state.airSpeed < 22f) {
    // Touchdown landing on runway!
    state.airAirborne = false
    state.airGearDown = true
    ny = nextGroundY + 0.58f
    effectivePitch = 0f
  } else {
    ny = ny.coerceIn(max(nextGroundY + 2.4f, 6f), 88f)
  }

  state.propAngleDeg = (state.propAngleDeg + (360f + state.airThrottle * 1100f) * dt) % 360f
  onAnglesUpdated(clampedYaw, effectivePitch)
  onPositionUpdated(Vec3(nx, ny, nz))
}

internal fun stepTankPhysics(
  dt: Float,
  state: PlayerVehicleState,
  pos: Vec3,
  aimYaw: Float,
  inputStickX: Float,
  inputStickY: Float,
  terrain: TerrainMap,
  onPositionUpdated: (Vec3) -> Unit,
) {
  // Smooth track propulsion (faster gears + responsive neutral steering)
  val targetSpeed = when {
    inputStickY > 0.08f -> inputStickY * 13.5f
    inputStickY < -0.08f -> inputStickY * 6.5f
    else -> 0f
  }
  val accelRate = if (abs(targetSpeed) > abs(state.tankSpeed)) 15.5f else 22.0f
  val diff = targetSpeed - state.tankSpeed
  val maxDelta = accelRate * dt
  state.tankSpeed = if (abs(diff) <= maxDelta) targetSpeed else state.tankSpeed + kotlin.math.sign(diff) * maxDelta

  val steerDir = if (state.tankSpeed < -0.5f) -1f else 1f
  val turnRateDeg = (if (abs(state.tankSpeed) < 1.0f) 76f else 64f) * steerDir
  state.tankHullYaw = wrapAngleDeg(state.tankHullYaw - inputStickX * turnRateDeg * dt)

  if (state.tankInRoofSeat) {
    // 2nd crew seat controls top-hatch pintle MG directly
    state.tankRoofYaw = aimYaw
  } else {
    val turretDelta = wrapAngleDeg(aimYaw - state.tankTurretYaw)
    val maxTurretStep = 92f * dt
    state.tankTurretYaw = if (abs(turretDelta) <= maxTurretStep) {
      aimYaw
    } else {
      wrapAngleDeg(state.tankTurretYaw + kotlin.math.sign(turretDelta) * maxTurretStep)
    }
    if (!state.tankRoofAiManned) {
      state.tankRoofYaw = state.tankTurretYaw
    }
  }

  val hullForward = forwardFromYawPitch(state.tankHullYaw, 0f)
  val nx = (pos.x + hullForward.x * state.tankSpeed * dt).coerceIn(-82f, 82f)
  val nz = (pos.z + hullForward.z * state.tankSpeed * dt).coerceIn(1.5f, 82f)
  val ny = terrain.getBaseHeightAt(nx, nz)
  state.tankWheelPhase += state.tankSpeed * dt * 2.6f

  val hFront = terrain.getBaseHeightAt(nx + hullForward.x * 2.0f, nz + hullForward.z * 2.0f)
  val hBack = terrain.getBaseHeightAt(nx - hullForward.x * 2.0f, nz - hullForward.z * 2.0f)
  val hullRight = Vec3(cos(degToRad(state.tankHullYaw)), 0f, -sin(degToRad(state.tankHullYaw)))
  val hRight = terrain.getBaseHeightAt(nx + hullRight.x * 1.4f, nz + hullRight.z * 1.4f)
  val hLeft = terrain.getBaseHeightAt(nx - hullRight.x * 1.4f, nz - hullRight.z * 1.4f)
  state.tankPitch = lerp(state.tankPitch, radToDeg(kotlin.math.atan2(hFront - hBack, 4.0f)).coerceIn(-22f, 22f), (dt * 8f).coerceIn(0f, 1f))
  state.tankRoll = lerp(state.tankRoll, radToDeg(kotlin.math.atan2(hLeft - hRight, 2.8f)).coerceIn(-18f, 18f), (dt * 8f).coerceIn(0f, 1f))

  onPositionUpdated(Vec3(nx, ny, nz))
}

internal fun stepNavyPhysics(
  dt: Float,
  state: PlayerVehicleState,
  pos: Vec3,
  inputStickX: Float,
  inputStickY: Float,
  onPositionUpdated: (Vec3) -> Unit,
) {
  val targetSpeed = inputStickY * 14.0f
  state.shipSpeed = lerp(state.shipSpeed, targetSpeed, (dt * 1.8f).coerceIn(0f, 1f))
  state.shipHullYaw = wrapAngleDeg(state.shipHullYaw - inputStickX * 32f * dt)
  val forward = forwardFromYawPitch(state.shipHullYaw, 0f)
  val nx = (pos.x + forward.x * state.shipSpeed * dt).coerceIn(-85f, 85f)
  val nz = (pos.z + forward.z * state.shipSpeed * dt).coerceIn(-86f, -15f)
  onPositionUpdated(Vec3(nx, 0f, nz))
}

internal fun computeCameraView(
  role: CombatRole,
  isScoped: Boolean,
  crouching: Boolean,
  playerPos: Vec3,
  playerYaw: Float,
  playerPitch: Float,
  vehicle: PlayerVehicleState,
  terrain: TerrainMap,
): Pair<Vec3, Vec3> {
  return when (role) {
    CombatRole.INFANTRY -> {
      val eyeH = if (crouching || terrain.isTrenchAtWorld(playerPos.x, playerPos.z)) 1.05f else 1.65f
      val cam = Vec3(playerPos.x, playerPos.y + eyeH, playerPos.z)
      val fwd = forwardFromYawPitch(playerYaw, playerPitch)
      cam to (cam + fwd * 12f)
    }
    CombatRole.TANK -> {
      if (vehicle.tankInRoofSeat) {
        val roofFwd = forwardFromYawPitch(vehicle.tankRoofYaw, playerPitch)
        val cam = Vec3(playerPos.x, playerPos.y + 3.0f, playerPos.z) - roofFwd * 2.1f
        val safeCamY = max(cam.y, terrain.getBaseHeightAt(cam.x, cam.z) + 1.4f)
        Vec3(cam.x, safeCamY, cam.z) to (Vec3(playerPos.x, playerPos.y + 2.65f, playerPos.z) + roofFwd * 16f)
      } else {
        val aimFwd = forwardFromYawPitch(vehicle.tankTurretYaw, playerPitch)
        if (isScoped) {
          val cam = Vec3(playerPos.x, playerPos.y + 2.35f, playerPos.z) + aimFwd * 0.8f
          cam to (cam + aimFwd * 20f)
        } else {
          val cam = Vec3(playerPos.x, playerPos.y + 4.3f, playerPos.z) - aimFwd * 8.6f
          val safeCamY = max(cam.y, terrain.getBaseHeightAt(cam.x, cam.z) + 1.4f)
          Vec3(cam.x, safeCamY, cam.z) to (Vec3(playerPos.x, playerPos.y + 1.9f, playerPos.z) + aimFwd * 12f)
        }
      }
    }
    CombatRole.NAVY -> {
      val aimFwd = forwardFromYawPitch(playerYaw, playerPitch)
      if (isScoped) {
        val cam = Vec3(playerPos.x, 5.2f, playerPos.z)
        cam to (cam + aimFwd * 24f)
      } else {
        val cam = Vec3(playerPos.x, 9.5f, playerPos.z) - aimFwd * 18f
        cam to (Vec3(playerPos.x, 3.0f, playerPos.z) + aimFwd * 16f)
      }
    }
    CombatRole.AIR -> {
      val fwd = forwardFromYawPitch(playerYaw, playerPitch)
      if (isScoped) {
        val cam = playerPos + Vec3(0f, 0.55f, 0f) + fwd * 0.6f
        cam to (cam + fwd * 24f)
      } else {
        val cam = playerPos - fwd * 12.2f + Vec3(0f, 3.3f, 0f)
        val safeCamY = max(cam.y, terrain.getBaseHeightAt(cam.x, cam.z) + 1.2f)
        val lookAt = playerPos + fwd * 16f
        Vec3(cam.x, safeCamY, cam.z) to lookAt
      }
    }
  }
}
