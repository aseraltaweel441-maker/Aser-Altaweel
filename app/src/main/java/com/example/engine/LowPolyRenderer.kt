package com.example.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.CombatRole
import com.example.data.SquadSoldierClass
import com.example.data.SpyTrait
import com.example.data.TeamFaction
import com.example.data.WeaponType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class LowPolyRenderer(
  private val simulation: BattleSimulation,
  private val onFpsUpdated: (Int) -> Unit = {},
) : GLSurfaceView.Renderer {

  private var programId = 0
  private var uMvpLoc = -1
  private var uModelLoc = -1
  private var uTintLoc = -1
  private var uSunDirLoc = -1
  private var uCameraPosLoc = -1
  private var uFogColorLoc = -1
  private var uUnlitLoc = -1
  private var uTimeLoc = -1
  private var uSpecStrengthLoc = -1
  private var uShininessLoc = -1
  private var uIsOceanLoc = -1

  private var terrainGpu: GpuMesh? = null
  private var oceanGpu: GpuMesh? = null
  private var unitCubeGpu: GpuMesh? = null
  private var sphereGpu: GpuMesh? = null
  private var barricadeGpu: GpuMesh? = null
  private var pineTreeGpu: GpuMesh? = null
  private var bunkerGpu: GpuMesh? = null
  private var hedgehogGpu: GpuMesh? = null
  private var cloudGpu: GpuMesh? = null
  private var planePropGpu: GpuMesh? = null
  private var hangarGpu: GpuMesh? = null
  private var towerGpu: GpuMesh? = null
  private var houseGpu: GpuMesh? = null
  private var bridgeGpu: GpuMesh? = null
  private var pierGpu: GpuMesh? = null
  private var lighthouseGpu: GpuMesh? = null
  private var flagPoleGpu: GpuMesh? = null
  private var flagClothGpu: GpuMesh? = null

  private val soldierBodyMeshes = HashMap<Pair<TeamFaction, SquadSoldierClass>, GpuMesh>()
  private val soldierLegMeshes = HashMap<TeamFaction, GpuMesh>()
  private val spyBodyMeshes = HashMap<Pair<TeamFaction, SpyTrait>, GpuMesh>()
  private var spyBootMismatchLegMesh: GpuMesh? = null
  private val commanderMeshes = HashMap<TeamFaction, GpuMesh>()
  private val tankHulls = HashMap<TeamFaction, GpuMesh>()
  private val tankTurrets = HashMap<TeamFaction, GpuMesh>()
  private val tankRoofMgMeshes = HashMap<TeamFaction, GpuMesh>()
  private val tankRoofMannedMeshes = HashMap<TeamFaction, GpuMesh>()
  private val shipMeshes = HashMap<TeamFaction, GpuMesh>()
  private val planeBodyMeshes = HashMap<TeamFaction, GpuMesh>()

  private val propBunkers = listOf(
    floatArrayOf(-26f, 22f, 165f),
    floatArrayOf(28f, 41f, -155f),
    floatArrayOf(0f, 38f, 180f),
  )

  private val propHangars = listOf(
    floatArrayOf(-71f, 22f, 90f),
    floatArrayOf(-71f, 40f, 90f),
    floatArrayOf(71f, 26f, -90f),
    floatArrayOf(71f, 44f, -90f),
  )

  private val propTowers = listOf(
    floatArrayOf(-68f, 11f, 90f),
    floatArrayOf(68f, 55f, -90f),
  )

  private val propHouses = listOf(
    floatArrayOf(-11f, 30f, 12f),
    floatArrayOf(11f, 35f, -15f),
    floatArrayOf(-9f, 41f, 92f),
    floatArrayOf(12f, 23f, 180f),
    floatArrayOf(22f, 46f, -35f),
    floatArrayOf(35f, 39f, 75f),
  )

  private val propHedgehogs = listOf(
    -38f to 7.5f, -26f to 8.2f, -14f to 7.8f, -4f to 8.6f,
    8f to 7.4f, 18f to 8.5f, 30f to 7.9f, 42f to 8.4f,
    -20f to 13f, 14f to 12.5f
  )

  private val propPineTrees = ArrayList<FloatArray>()

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)

  private var aspectRatio = 1.6f
  private var lastFrameNs = System.nanoTime()
  private var fpsCounterFrames = 0
  private var fpsLastReportNs = System.nanoTime()

  private class GpuMesh(val vboId: Int, val vertexCount: Int)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glDisable(GLES30.GL_CULL_FACE)
    GLES30.glClearColor(0.56f, 0.72f, 0.87f, 1.0f)

    programId = buildShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    uMvpLoc = GLES30.glGetUniformLocation(programId, "uMVP")
    uModelLoc = GLES30.glGetUniformLocation(programId, "uModel")
    uTintLoc = GLES30.glGetUniformLocation(programId, "uTint")
    uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
    uCameraPosLoc = GLES30.glGetUniformLocation(programId, "uCameraPos")
    uFogColorLoc = GLES30.glGetUniformLocation(programId, "uFogColor")
    uUnlitLoc = GLES30.glGetUniformLocation(programId, "uUnlit")
    uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
    uSpecStrengthLoc = GLES30.glGetUniformLocation(programId, "uSpecularStrength")
    uShininessLoc = GLES30.glGetUniformLocation(programId, "uShininess")
    uIsOceanLoc = GLES30.glGetUniformLocation(programId, "uIsOcean")

    terrainGpu = uploadMesh(LowPolyMeshes.buildTerrainMesh(simulation.terrain))
    simulation.terrain.meshDirty = false
    oceanGpu = uploadMesh(LowPolyMeshes.buildOceanMesh())
    unitCubeGpu = uploadMesh(LowPolyMeshes.buildUnitCubeMesh())
    sphereGpu = uploadMesh(LowPolyMeshes.buildSphereMesh(10))
    barricadeGpu = uploadMesh(LowPolyMeshes.buildBarricadeMesh())
    pineTreeGpu = uploadMesh(LowPolyMeshes.buildPineTreeMesh())
    bunkerGpu = uploadMesh(LowPolyMeshes.buildBunkerMesh())
    hedgehogGpu = uploadMesh(LowPolyMeshes.buildHedgehogMesh())
    cloudGpu = uploadMesh(LowPolyMeshes.buildCloudMesh())
    planePropGpu = uploadMesh(UnitMeshes.buildPlanePropMesh())
    hangarGpu = uploadMesh(LowPolyMeshes.buildAirfieldHangarMesh())
    towerGpu = uploadMesh(LowPolyMeshes.buildControlTowerMesh())
    houseGpu = uploadMesh(LowPolyMeshes.buildVillageHouseMesh())
    bridgeGpu = uploadMesh(LowPolyMeshes.buildStoneBridgeMesh())
    pierGpu = uploadMesh(LowPolyMeshes.buildHarborPierMesh())
    lighthouseGpu = uploadMesh(LowPolyMeshes.buildLighthouseMesh())
    flagPoleGpu = uploadMesh(LowPolyMeshes.buildFlagPoleMesh())
    flagClothGpu = uploadMesh(LowPolyMeshes.buildFlagClothMesh())

    for (team in TeamFaction.entries) {
      soldierLegMeshes[team] = uploadMesh(UnitMeshes.buildSoldierLegMesh(team))
      for (sClass in SquadSoldierClass.entries) {
        soldierBodyMeshes[team to sClass] = uploadMesh(UnitMeshes.buildSoldierBodyMesh(team, sClass))
      }
      for (trait in SpyTrait.entries) {
        spyBodyMeshes[team to trait] = uploadMesh(UnitMeshes.buildSpyBodyMesh(team, trait))
      }
      commanderMeshes[team] = uploadMesh(UnitMeshes.buildEnemyCommanderMesh(team))
      tankHulls[team] = uploadMesh(UnitMeshes.buildTankHullMesh(team))
      tankTurrets[team] = uploadMesh(UnitMeshes.buildTankTurretMesh(team))
      tankRoofMgMeshes[team] = uploadMesh(UnitMeshes.buildTankRoofMgMesh(team, withGunner = false))
      tankRoofMannedMeshes[team] = uploadMesh(UnitMeshes.buildTankRoofMgMesh(team, withGunner = true))
      shipMeshes[team] = uploadMesh(UnitMeshes.buildWarshipMesh(team))
      planeBodyMeshes[team] = uploadMesh(UnitMeshes.buildPlaneBodyMesh(team))
    }
    spyBootMismatchLegMesh = uploadMesh(
      UnitMeshes.buildSoldierLegMesh(TeamFaction.ALLIES, bootR = 0.88f, bootG = 0.72f, bootB = 0.22f)
    )

    populateCoastalForest()

    lastFrameNs = System.nanoTime()
    fpsLastReportNs = lastFrameNs
    fpsCounterFrames = 0
  }

  private fun populateCoastalForest() {
    propPineTrees.clear()
    val coords = listOf(
      -58f to 28f, -52f to 36f, -64f to 44f, -46f to 52f, -56f to 62f, -42f to 68f,
      54f to 26f, 60f to 34f, 48f to 46f, 62f to 54f, 52f to 66f, 68f to 42f,
      -34f to 54f, 36f to 58f, -18f to 70f, 20f to 72f, -68f to 20f, 68f to 22f,
      -44f to 22f, 44f to 20f
    )
    coords.forEachIndexed { idx, (tx, tz) ->
      val ty = simulation.terrain.getBaseHeightAt(tx, tz)
      if (ty > 1.3f) {
        val sc = 0.85f + (idx % 4) * 0.14f
        propPineTrees.add(floatArrayOf(tx, ty, tz, sc))
      }
    }
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES30.glViewport(0, 0, width, height)
    aspectRatio = width.toFloat() / height.coerceAtLeast(1).toFloat()
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
    lastFrameNs = nowNs

    fpsCounterFrames++
    val fpsElapsedNs = nowNs - fpsLastReportNs
    if (fpsElapsedNs >= 450_000_000L) {
      val fps = ((fpsCounterFrames * 1_000_000_000.0) / fpsElapsedNs).toInt().coerceIn(1, 240)
      onFpsUpdated(fps)
      fpsCounterFrames = 0
      fpsLastReportNs = nowNs
    }

    simulation.step(dt)

    if (simulation.terrain.meshDirty) {
      terrainGpu?.let { GLES30.glDeleteBuffers(1, intArrayOf(it.vboId), 0) }
      terrainGpu = uploadMesh(LowPolyMeshes.buildTerrainMesh(simulation.terrain))
      simulation.terrain.meshDirty = false
    }

    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUseProgram(programId)

    val (camPos, lookAt) = simulation.cameraView()
    val fov = simulation.currentFov()

    var upX = 0f
    var upY = 1f
    var upZ = 0f
    if (simulation.playerRole == CombatRole.AIR && !simulation.isScoped) {
      val rollRad = degToRad(simulation.vehicleState.airRoll * 0.42f)
      val fwd = (lookAt - camPos).normalized()
      val right = Vec3(fwd.z, 0f, -fwd.x).normalized()
      upX = right.x * sin(rollRad)
      upY = cos(rollRad)
      upZ = right.z * sin(rollRad)
    }

    Matrix.perspectiveM(projMatrix, 0, fov, aspectRatio, 0.2f, 400f)
    Matrix.setLookAtM(
      viewMatrix, 0,
      camPos.x, camPos.y, camPos.z,
      lookAt.x, lookAt.y, lookAt.z,
      upX, upY, upZ
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    GLES30.glUniform3f(uSunDirLoc, 0.50f, 0.72f, -0.48f)
    GLES30.glUniform3f(uCameraPosLoc, camPos.x, camPos.y, camPos.z)
    GLES30.glUniform3f(uFogColorLoc, 0.62f, 0.75f, 0.88f)
    GLES30.glUniform1f(uTimeLoc, simulation.elapsedTime)
    GLES30.glUniform1f(uUnlitLoc, 0f)
    GLES30.glUniform1f(uIsOceanLoc, 0f)

    // 1. Terrain & Ocean
    setMaterial(specStrength = 0.08f, shininess = 12f)
    terrainGpu?.let {
      Matrix.setIdentityM(modelMatrix, 0)
      drawMesh(it, 1f, 1f, 1f)
    }

    oceanGpu?.let {
      GLES30.glUniform1f(uIsOceanLoc, 1f)
      setMaterial(specStrength = 0.75f, shininess = 48f)
      Matrix.setIdentityM(modelMatrix, 0)
      drawMesh(it, 1f, 1f, 1f)
      GLES30.glUniform1f(uIsOceanLoc, 0f)
    }

    // 2. Volumetric Clouds
    setMaterial(specStrength = 0.02f, shininess = 6f)
    cloudGpu?.let { cloud ->
      val drift = (simulation.elapsedTime * 1.15f) % 190f
      for (i in 0 until 7) {
        Matrix.setIdentityM(modelMatrix, 0)
        val cx = -95f + ((i * 34f + drift) % 190f)
        val cz = -52f + i * 21f
        Matrix.translateM(modelMatrix, 0, cx, 60f + (i % 3) * 5f, cz)
        drawMesh(cloud, 1f, 1f, 1f)
      }
    }

    // 3. 100x Battlefield Landmarks (Airfields, Hangars, ATC Towers, Village Houses, Bridge, Pier, Lighthouse, Bunkers, Forest)
    setMaterial(specStrength = 0.14f, shininess = 18f)
    hangarGpu?.let { hangar ->
      for (h in propHangars) {
        val hy = simulation.terrain.getBaseHeightAt(h[0], h[1])
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, h[0], hy - 0.1f, h[1])
        Matrix.rotateM(modelMatrix, 0, h[2], 0f, 1f, 0f)
        drawMesh(hangar, 1f, 1f, 1f)
      }
    }
    towerGpu?.let { tower ->
      for (tw in propTowers) {
        val ty = simulation.terrain.getBaseHeightAt(tw[0], tw[1])
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tw[0], ty - 0.1f, tw[1])
        Matrix.rotateM(modelMatrix, 0, tw[2], 0f, 1f, 0f)
        drawMesh(tower, 1f, 1f, 1f)
      }
    }
    houseGpu?.let { house ->
      for (hs in propHouses) {
        val hy = simulation.terrain.getBaseHeightAt(hs[0], hs[1])
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, hs[0], hy - 0.15f, hs[1])
        Matrix.rotateM(modelMatrix, 0, hs[2], 0f, 1f, 0f)
        drawMesh(house, 1f, 1f, 1f)
      }
    }
    bridgeGpu?.let { bridge ->
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, 0f, 0.35f, 26.5f)
      drawMesh(bridge, 1f, 1f, 1f)
    }
    pierGpu?.let { pier ->
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, -38f, 0.1f, -6f)
      drawMesh(pier, 1f, 1f, 1f)
    }
    lighthouseGpu?.let { lh ->
      val ly = simulation.terrain.getBaseHeightAt(-46f, 2f)
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, -46f, ly, 2f)
      drawMesh(lh, 1f, 1f, 1f)
    }

    setMaterial(specStrength = 0.10f, shininess = 14f)
    bunkerGpu?.let { bunker ->
      for (b in propBunkers) {
        val by = simulation.terrain.getBaseHeightAt(b[0], b[1])
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, b[0], by - 0.1f, b[1])
        Matrix.rotateM(modelMatrix, 0, b[2], 0f, 1f, 0f)
        drawMesh(bunker, 1f, 1f, 1f)
      }
    }
    setMaterial(specStrength = 0.35f, shininess = 24f)
    hedgehogGpu?.let { hh ->
      for ((hx, hz) in propHedgehogs) {
        val hy = simulation.terrain.getBaseHeightAt(hx, hz)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, hx, hy, hz)
        Matrix.rotateM(modelMatrix, 0, (hx * 7f) % 45f, 0f, 1f, 0f)
        drawMesh(hh, 1f, 1f, 1f)
      }
    }
    setMaterial(specStrength = 0.08f, shininess = 10f)
    pineTreeGpu?.let { tree ->
      for (t in propPineTrees) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, t[0], t[1] - 0.1f, t[2])
        Matrix.scaleM(modelMatrix, 0, t[3], t[3], t[3])
        drawMesh(tree, 1f, 1f, 1f)
      }
    }

    // 4. Dynamic Flag-Raising Capture Zone Flagpoles
    for (zone in simulation.captureZones) {
      val gy = simulation.terrain.getBaseHeightAt(zone.id.worldX, zone.id.worldZ)
      flagPoleGpu?.let { pole ->
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, zone.id.worldX, gy, zone.id.worldZ)
        drawMesh(pole, 1f, 1f, 1f)
      }
      flagClothGpu?.let { cloth ->
        val flagY = gy + 1.5f + zone.flagHeightFraction * 5.95f
        val swayDeg = sin(simulation.elapsedTime * 2.8f + zone.id.ordinal) * 8f
        val (tr, tg, tb) = when (zone.bannerTeam) {
          "ALLIES" -> Triple(0.22f, 0.54f, 0.96f)
          "AXIS" -> Triple(0.94f, 0.22f, 0.22f)
          else -> Triple(0.88f, 0.86f, 0.78f)
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, zone.id.worldX, flagY, zone.id.worldZ)
        Matrix.rotateM(modelMatrix, 0, swayDeg, 0f, 1f, 0f)
        drawMesh(cloth, tr, tg, tb)
      }
    }

    // 5. Barricades & Trench Timbers
    barricadeGpu?.let { barMesh ->
      for (bar in simulation.barricades) {
        if (bar.hp <= 0) continue
        val gy = simulation.terrain.getBaseHeightAt(bar.x, bar.z)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, bar.x, gy, bar.z)
        Matrix.rotateM(modelMatrix, 0, bar.yaw, 0f, 1f, 0f)
        drawMesh(barMesh, 1f, 1f, 1f)
      }
    }

    // 6. Articulated Soldiers (Body + Animated Legs + Muzzle Flash)
    setMaterial(specStrength = 0.18f, shininess = 18f)
    for (soldier in simulation.soldiers) {
      if (!soldier.alive) continue
      val spyTrait = soldier.spyTrait
      val bodyMesh = when {
        soldier.isEnemyCommander -> commanderMeshes[soldier.team]
        soldier.isSpy && spyTrait != null -> spyBodyMeshes[soldier.apparentTeam to spyTrait]
        else -> soldierBodyMeshes[soldier.team to soldier.soldierClass]
      } ?: continue

      val legMesh = if (soldier.isSpy && spyTrait == SpyTrait.MISMATCHED_BOOTS) {
        spyBootMismatchLegMesh
      } else {
        soldierLegMeshes[if (soldier.isSpy) soldier.apparentTeam else soldier.team]
      }

      val crouchScaleY = if (soldier.crouching) 0.72f else 1.0f
      val cmdScale = if (soldier.isEnemyCommander) 1.12f else 1.0f
      val strideDeg = if (soldier.isMoving) sin(soldier.walkPhase) * 32f else 0f

      // Body
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, soldier.pos.x, soldier.pos.y, soldier.pos.z)
      Matrix.rotateM(modelMatrix, 0, soldier.yaw, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, cmdScale, crouchScaleY * cmdScale, cmdScale)
      drawMesh(bodyMesh, 1f, 1f, 1f)

      // Left & Right Articulated Legs
      if (legMesh != null) {
        for (side in listOf(-1f, 1f)) {
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, soldier.pos.x, soldier.pos.y, soldier.pos.z)
          Matrix.rotateM(modelMatrix, 0, soldier.yaw, 0f, 1f, 0f)
          Matrix.scaleM(modelMatrix, 0, cmdScale, crouchScaleY * cmdScale, cmdScale)
          Matrix.translateM(modelMatrix, 0, side * 0.115f, 0.72f, 0f)
          Matrix.rotateM(modelMatrix, 0, strideDeg * side, 1f, 0f, 0f)
          drawMesh(legMesh, 1f, 1f, 1f)
        }
      }

      // Soldier Muzzle Flash
      if (soldier.muzzleFlashTimer > 0f) {
        unitCubeGpu?.let { cube ->
          GLES30.glUniform1f(uUnlitLoc, 1f)
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, soldier.pos.x, soldier.pos.y + 1.06f * crouchScaleY, soldier.pos.z)
          Matrix.rotateM(modelMatrix, 0, soldier.yaw, 0f, 1f, 0f)
          Matrix.translateM(modelMatrix, 0, 0.12f, 0f, 0.96f)
          Matrix.scaleM(modelMatrix, 0, 0.16f, 0.16f, 0.28f)
          drawMesh(cube, 1.0f, 0.85f, 0.25f)
          GLES30.glUniform1f(uUnlitLoc, 0f)
        }
      }
    }

    // 7. AI Tanks + Player's 3rd-person Tank (with Top-Hatch Roof Pintle MG)
    setMaterial(specStrength = 0.42f, shininess = 32f)
    for (tank in simulation.tanks) {
      if (!tank.alive || tank.isPlayerOwned) continue
      val mountedByPlayer = simulation.mountedTankId == "ai:${tank.id}"
      drawTank(
        team = tank.team,
        pos = tank.pos,
        hullYaw = tank.hullYaw,
        turretYaw = tank.turretYaw,
        roofMgYaw = tank.roofMgYaw,
        pitch = 0f,
        roll = 0f,
        recoil = tank.recoilOffset,
        flashTimer = tank.muzzleFlashTimer,
        roofManned = tank.roofMgManned || mountedByPlayer,
        roofFlashTimer = tank.roofMuzzleFlashTimer
      )
    }
    if (simulation.playerAlive && simulation.playerRole == CombatRole.TANK && !simulation.isScoped) {
      drawTank(
        team = simulation.playerTeam,
        pos = simulation.playerPos,
        hullYaw = simulation.vehicleState.tankHullYaw,
        turretYaw = simulation.vehicleState.tankTurretYaw,
        roofMgYaw = simulation.vehicleState.tankRoofYaw,
        pitch = simulation.vehicleState.tankPitch,
        roll = simulation.vehicleState.tankRoll,
        recoil = simulation.recoilOffset,
        flashTimer = simulation.playerMuzzleFlashTimer,
        roofManned = simulation.vehicleState.tankRoofAiManned || simulation.vehicleState.tankInRoofSeat,
        roofFlashTimer = simulation.vehicleState.tankRoofFlashTimer
      )
    }

    // 8. AI Naval Warships + Player's 3rd-person Destroyer
    setMaterial(specStrength = 0.36f, shininess = 28f)
    for (ship in simulation.ships) {
      if (!ship.alive || ship.isPlayerOwned) continue
      val bob = sin(simulation.elapsedTime * 1.6f + ship.pos.x * 0.1f) * 0.22f
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, ship.pos.x, bob, ship.pos.z)
      Matrix.rotateM(modelMatrix, 0, ship.yaw, 0f, 1f, 0f)
      shipMeshes[ship.team]?.let { drawMesh(it, 1f, 1f, 1f) }
    }
    if (simulation.playerAlive && simulation.playerRole == CombatRole.NAVY && !simulation.isScoped) {
      val bob = sin(simulation.elapsedTime * 1.5f) * 0.20f
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, simulation.playerPos.x, bob, simulation.playerPos.z)
      Matrix.rotateM(modelMatrix, 0, simulation.vehicleState.shipHullYaw, 0f, 1f, 0f)
      shipMeshes[simulation.playerTeam]?.let { drawMesh(it, 1f, 1f, 1f) }
    }

    // 9. AI Fighter-Bombers + Player's War Thunder Plane (with Spinning Propellers)
    setMaterial(specStrength = 0.55f, shininess = 42f)
    for (plane in simulation.planes) {
      if (!plane.alive || plane.isPlayerOwned) continue
      val spin = (simulation.elapsedTime * 1100f + plane.orbitPhase * 90f) % 360f
      drawPlane(plane.team, plane.pos, plane.yaw, plane.pitch, plane.roll, spin)
    }
    if (simulation.playerAlive && simulation.playerRole == CombatRole.AIR && !simulation.isScoped) {
      drawPlane(
        team = simulation.playerTeam,
        pos = simulation.playerPos,
        yaw = simulation.playerYaw,
        pitch = simulation.playerPitch,
        roll = simulation.vehicleState.airRoll,
        propAngle = simulation.vehicleState.propAngleDeg
      )
    }

    // 10. Remote Multiplayer Players
    for (remote in simulation.remotePlayers) {
      if (!remote.alive) continue
      when (remote.role) {
        CombatRole.INFANTRY -> {
          val mesh = soldierBodyMeshes[remote.team to SquadSoldierClass.LIGHT_MG] ?: continue
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, remote.pos.x, remote.pos.y, remote.pos.z)
          Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
          drawMesh(mesh, 1f, 1f, 1f)
          soldierLegMeshes[remote.team]?.let { leg ->
            for (side in listOf(-1f, 1f)) {
              Matrix.setIdentityM(modelMatrix, 0)
              Matrix.translateM(modelMatrix, 0, remote.pos.x, remote.pos.y, remote.pos.z)
              Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
              Matrix.translateM(modelMatrix, 0, side * 0.115f, 0.72f, 0f)
              drawMesh(leg, 1f, 1f, 1f)
            }
          }
        }
        CombatRole.TANK -> {
          val mountedByPlayer = simulation.mountedTankId == "remote:${remote.uid}"
          drawTank(
            team = remote.team,
            pos = remote.pos,
            hullYaw = remote.yaw,
            turretYaw = remote.yaw,
            roofMgYaw = if (mountedByPlayer) simulation.playerYaw else remote.yaw,
            pitch = 0f,
            roll = 0f,
            recoil = 0f,
            flashTimer = 0f,
            roofManned = mountedByPlayer,
            roofFlashTimer = if (mountedByPlayer) simulation.vehicleState.tankRoofFlashTimer else 0f
          )
        }
        CombatRole.NAVY -> {
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, remote.pos.x, 0f, remote.pos.z)
          Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
          shipMeshes[remote.team]?.let { drawMesh(it, 1f, 1f, 1f) }
        }
        CombatRole.AIR -> drawPlane(remote.team, remote.pos, remote.yaw, 0f, 0f, (simulation.elapsedTime * 1100f) % 360f)
      }
    }

    // 11. Projectiles, Tracers, Particles & Geodesic Explosions (Unlit emissive)
    GLES30.glUniform1f(uUnlitLoc, 1f)
    unitCubeGpu?.let { cube ->
      for (proj in simulation.projectiles) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, proj.pos.x, proj.pos.y, proj.pos.z)
        val scale = if (proj.explosiveRadius > 0f) 0.44f else 0.18f
        Matrix.scaleM(modelMatrix, 0, scale, scale, scale * 2.5f)
        if (proj.team == TeamFaction.ALLIES) {
          drawMesh(cube, 1.0f, 0.88f, 0.28f)
        } else {
          drawMesh(cube, 1.0f, 0.36f, 0.20f)
        }
      }
    }
    sphereGpu?.let { sphere ->
      for (p in simulation.particles) {
        val ratio = (p.life / p.maxLife.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
        val s = p.size * (0.6f + (1f - ratio) * 1.4f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, p.pos.x, p.pos.y, p.pos.z)
        Matrix.scaleM(modelMatrix, 0, s, s, s)
        drawMesh(sphere, p.r * ratio + 0.15f, p.g * ratio + 0.15f, p.b * ratio + 0.15f)
      }
      for (exp in simulation.explosions) {
        val s = exp.currentRadius
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, exp.pos.x, exp.pos.y, exp.pos.z)
        Matrix.scaleM(modelMatrix, 0, s, s, s)
        drawMesh(sphere, 1.0f, 0.45f + (1f - exp.progress) * 0.40f, 0.10f)

        val core = s * 0.55f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, exp.pos.x, exp.pos.y, exp.pos.z)
        Matrix.scaleM(modelMatrix, 0, core, core, core)
        drawMesh(sphere, 1.0f, 0.94f, 0.72f)
      }
    }

    // 12. First-Person Viewmodel Overlay
    renderFirstPersonViewmodel()
  }

  private fun drawTank(
    team: TeamFaction,
    pos: Vec3,
    hullYaw: Float,
    turretYaw: Float,
    roofMgYaw: Float,
    pitch: Float,
    roll: Float,
    recoil: Float,
    flashTimer: Float,
    roofManned: Boolean,
    roofFlashTimer: Float,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
    Matrix.rotateM(modelMatrix, 0, hullYaw, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, -pitch, 1f, 0f, 0f)
    Matrix.rotateM(modelMatrix, 0, roll, 0f, 0f, 1f)
    tankHulls[team]?.let { drawMesh(it, 1f, 1f, 1f) }

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
    Matrix.rotateM(modelMatrix, 0, turretYaw, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, -pitch * 0.5f, 1f, 0f, 0f)
    Matrix.translateM(modelMatrix, 0, 0f, 0f, -recoil * 0.32f)
    tankTurrets[team]?.let { drawMesh(it, 1f, 1f, 1f) }

    // Top-hatch pintle .50 cal MG (with 2nd crew gunner when manned)
    val roofMesh = if (roofManned) tankRoofMannedMeshes[team] else tankRoofMgMeshes[team]
    roofMesh?.let { mg ->
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, pos.x, pos.y + 2.28f, pos.z)
      Matrix.rotateM(modelMatrix, 0, roofMgYaw, 0f, 1f, 0f)
      drawMesh(mg, 1f, 1f, 1f)
    }

    if (roofFlashTimer > 0f) {
      unitCubeGpu?.let { cube ->
        GLES30.glUniform1f(uUnlitLoc, 1f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y + 2.65f, pos.z)
        Matrix.rotateM(modelMatrix, 0, roofMgYaw, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, 0f, 0f, 1.05f)
        Matrix.scaleM(modelMatrix, 0, 0.22f, 0.22f, 0.42f)
        drawMesh(cube, 1.0f, 0.88f, 0.30f)
        GLES30.glUniform1f(uUnlitLoc, 0f)
      }
    }

    if (flashTimer > 0f) {
      unitCubeGpu?.let { cube ->
        GLES30.glUniform1f(uUnlitLoc, 1f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y + 1.74f, pos.z)
        Matrix.rotateM(modelMatrix, 0, turretYaw, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, 0f, 0f, 3.85f)
        Matrix.scaleM(modelMatrix, 0, 0.65f, 0.65f, 0.95f)
        drawMesh(cube, 1.0f, 0.85f, 0.28f)
        GLES30.glUniform1f(uUnlitLoc, 0f)
      }
    }
  }

  private fun drawPlane(
    team: TeamFaction,
    pos: Vec3,
    yaw: Float,
    pitch: Float,
    roll: Float,
    propAngle: Float,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
    Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, -pitch, 1f, 0f, 0f)
    Matrix.rotateM(modelMatrix, 0, roll, 0f, 0f, 1f)
    planeBodyMeshes[team]?.let { drawMesh(it, 1f, 1f, 1f) }

    planePropGpu?.let { prop ->
      Matrix.translateM(modelMatrix, 0, 0f, 0f, 2.75f)
      Matrix.rotateM(modelMatrix, 0, propAngle, 0f, 0f, 1f)
      drawMesh(prop, 1f, 1f, 1f)
    }
  }

  private fun renderFirstPersonViewmodel() {
    val cube = unitCubeGpu ?: return
    if (simulation.playerRole != CombatRole.INFANTRY && !simulation.isScoped) return

    GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUniform1f(uUnlitLoc, 0f)
    setMaterial(specStrength = 0.35f, shininess = 28f)

    Matrix.perspectiveM(projMatrix, 0, 62f, aspectRatio, 0.05f, 20f)
    Matrix.setIdentityM(viewMatrix, 0)
    Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    val recoil = simulation.recoilOffset
    val bob = sin(simulation.walkCycle) * 0.015f

    when (simulation.playerRole) {
      CombatRole.INFANTRY -> {
        if (simulation.mountedTankId != null) {
          // Pintle .50 cal MG barrel in front of co-op mounted gunner
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, 0f, -0.22f, -0.82f + recoil * 0.14f)
          Matrix.scaleM(modelMatrix, 0, 0.10f, 0.10f, 1.1f)
          drawMesh(cube, 0.18f, 0.19f, 0.21f)
          return
        }
        val weapon = simulation.activeWeapon
        if (simulation.isScoped && weapon == WeaponType.SNIPER_RIFLE) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.28f, -0.24f + bob, -0.58f + recoil * 0.18f)
        when (weapon) {
          WeaponType.TRENCH_SHOVEL -> {
            Matrix.rotateM(modelMatrix, 0, -24f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.05f, 0.05f, 0.55f)
            drawMesh(cube, 0.52f, 0.35f, 0.20f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.28f, -0.14f + bob, -0.84f + recoil * 0.18f)
            Matrix.scaleM(modelMatrix, 0, 0.18f, 0.025f, 0.24f)
            drawMesh(cube, 0.65f, 0.68f, 0.72f)
          }
          WeaponType.BARRICADE_KIT -> {
            Matrix.scaleM(modelMatrix, 0, 0.26f, 0.18f, 0.22f)
            drawMesh(cube, 0.76f, 0.66f, 0.44f)
          }
          else -> {
            Matrix.scaleM(modelMatrix, 0, 0.07f, 0.09f, 0.58f)
            drawMesh(cube, 0.22f, 0.23f, 0.24f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.28f, -0.28f + bob, -0.45f + recoil * 0.18f)
            Matrix.scaleM(modelMatrix, 0, 0.08f, 0.08f, 0.32f)
            drawMesh(cube, 0.44f, 0.28f, 0.16f)
          }
        }
      }
      CombatRole.TANK -> {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.38f, -1.6f + recoil * 0.35f)
        Matrix.scaleM(modelMatrix, 0, 0.16f, 0.16f, 2.2f)
        drawMesh(cube, 0.26f, 0.30f, 0.22f)
      }
      CombatRole.NAVY -> {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -0.14f, -0.46f, -1.5f + recoil * 0.25f)
        Matrix.scaleM(modelMatrix, 0, 0.12f, 0.12f, 2.0f)
        drawMesh(cube, 0.32f, 0.36f, 0.40f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.14f, -0.46f, -1.5f + recoil * 0.25f)
        Matrix.scaleM(modelMatrix, 0, 0.12f, 0.12f, 2.0f)
        drawMesh(cube, 0.32f, 0.36f, 0.40f)
      }
      CombatRole.AIR -> {
        // Cockpit canopy struts when in cockpit zoom view
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.45f, -1.1f)
        Matrix.scaleM(modelMatrix, 0, 0.72f, 0.18f, 0.9f)
        drawMesh(cube, 0.26f, 0.32f, 0.24f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -0.48f, 0.08f, -0.8f)
        Matrix.rotateM(modelMatrix, 0, -20f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.04f, 0.85f, 0.04f)
        drawMesh(cube, 0.16f, 0.18f, 0.16f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.48f, 0.08f, -0.8f)
        Matrix.rotateM(modelMatrix, 0, 20f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.04f, 0.85f, 0.04f)
        drawMesh(cube, 0.16f, 0.18f, 0.16f)
      }
    }
  }

  private fun setMaterial(specStrength: Float, shininess: Float) {
    GLES30.glUniform1f(uSpecStrengthLoc, specStrength)
    GLES30.glUniform1f(uShininessLoc, shininess)
  }

  private fun drawMesh(mesh: GpuMesh, tintR: Float, tintG: Float, tintB: Float) {
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
    GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
    GLES30.glUniform3f(uTintLoc, tintR, tintG, tintB)

    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, mesh.vboId)
    val stride = 6 * 4
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
    GLES30.glEnableVertexAttribArray(1)
    GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
    GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, mesh.vertexCount)
  }

  private fun uploadMesh(vertices: FloatArray): GpuMesh {
    val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
      .put(vertices)
    buffer.position(0)

    val ids = IntArray(1)
    GLES30.glGenBuffers(1, ids, 0)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES30.GL_STATIC_DRAW)
    return GpuMesh(ids[0], vertices.size / 6)
  }

  private fun buildShaderProgram(vsSrc: String, fsSrc: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val shader = GLES30.glCreateShader(type)
    GLES30.glShaderSource(shader, src)
    GLES30.glCompileShader(shader)
    return shader
  }

  companion object {
    private const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aColor;
uniform mat4 uMVP;
uniform mat4 uModel;
uniform float uTime;
uniform float uIsOcean;
out vec3 vColor;
out vec3 vWorldPos;
void main() {
  vec4 wp = uModel * vec4(aPosition, 1.0);
  vec3 pos = aPosition;
  if (uIsOcean > 0.5) {
    float wave = sin(wp.x * 0.28 + uTime * 2.1) * 0.16 + cos(wp.z * 0.34 - uTime * 1.7) * 0.14;
    pos.y += wave;
    wp = uModel * vec4(pos, 1.0);
  }
  vWorldPos = wp.xyz;
  vColor = aColor;
  gl_Position = uMVP * vec4(pos, 1.0);
}"""

    private const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec3 vColor;
in vec3 vWorldPos;
uniform vec3 uTint;
uniform vec3 uSunDir;
uniform vec3 uCameraPos;
uniform vec3 uFogColor;
uniform float uUnlit;
uniform float uTime;
uniform float uSpecularStrength;
uniform float uShininess;
uniform float uIsOcean;
out vec4 fragColor;

float detailNoise(vec3 p) {
  return fract(sin(dot(floor(p * 3.5), vec3(12.9898, 78.233, 45.164))) * 43758.5453);
}

void main() {
  vec3 base = vColor * uTint;
  if (uUnlit > 0.5) {
    fragColor = vec4(base, 1.0);
    return;
  }

  vec3 dx = dFdx(vWorldPos);
  vec3 dy = dFdy(vWorldPos);
  vec3 normal = normalize(cross(dx, dy));
  if (!gl_FrontFacing) normal = -normal;

  float grain = (detailNoise(vWorldPos) - 0.5) * 0.06;
  base = clamp(base + vec3(grain), 0.0, 1.0);

  vec3 sunDir = normalize(uSunDir);
  vec3 viewDir = normalize(uCameraPos - vWorldPos);
  vec3 halfVec = normalize(sunDir + viewDir);

  float sunDot = max(dot(normal, sunDir), 0.0);
  float hemi = normal.y * 0.5 + 0.5;
  vec3 skyColor = vec3(0.56, 0.72, 0.92);
  vec3 groundColor = vec3(0.28, 0.24, 0.18);
  vec3 ambient = mix(groundColor, skyColor, hemi) * 0.48;
  vec3 diffuse = vec3(1.0, 0.94, 0.84) * (sunDot * 0.78);

  float spec = pow(max(dot(normal, halfVec), 0.0), max(uShininess, 4.0)) * uSpecularStrength;
  float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 3.0);
  float rim = fresnel * (uIsOcean > 0.5 ? 0.35 : 0.12);

  if (uIsOcean > 0.5) {
    float shimmer = sin(vWorldPos.x * 1.1 + uTime * 3.2) * cos(vWorldPos.z * 0.9 - uTime * 2.4);
    spec += max(shimmer, 0.0) * 0.16;
  }

  vec3 lit = base * (ambient + diffuse) + vec3(1.0, 0.96, 0.88) * (spec + rim);
  float dist = length(vWorldPos - uCameraPos);
  float fog = clamp((dist - 70.0) / 165.0, 0.0, 0.84);
  vec3 finalCol = mix(lit, uFogColor, fog);
  fragColor = vec4(finalCol, 1.0);
}"""
  }
}
