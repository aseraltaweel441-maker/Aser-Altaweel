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
) : GLSurfaceView.Renderer {

  private var programId = 0
  private var uMvpLoc = -1
  private var uModelLoc = -1
  private var uTintLoc = -1
  private var uSunDirLoc = -1
  private var uCameraPosLoc = -1
  private var uFogColorLoc = -1
  private var uUnlitLoc = -1

  private var terrainGpu: GpuMesh? = null
  private var oceanGpu: GpuMesh? = null
  private var unitCubeGpu: GpuMesh? = null
  private var barricadeGpu: GpuMesh? = null
  private var cloudGpu: GpuMesh? = null

  private val soldierMeshes = HashMap<Pair<TeamFaction, SquadSoldierClass>, GpuMesh>()
  private val spyMeshes = HashMap<Pair<TeamFaction, SpyTrait>, GpuMesh>()
  private val commanderMeshes = HashMap<TeamFaction, GpuMesh>()
  private val tankHulls = HashMap<TeamFaction, GpuMesh>()
  private val tankTurrets = HashMap<TeamFaction, GpuMesh>()
  private val shipMeshes = HashMap<TeamFaction, GpuMesh>()
  private val planeMeshes = HashMap<TeamFaction, GpuMesh>()
  private val zoneFlagMeshes = HashMap<String, GpuMesh>()

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)

  private var aspectRatio = 1.6f
  private var lastFrameNs = System.nanoTime()

  private class GpuMesh(val vboId: Int, val vertexCount: Int)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glDisable(GLES30.GL_CULL_FACE)
    GLES30.glClearColor(0.56f, 0.74f, 0.88f, 1.0f)

    programId = buildShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    uMvpLoc = GLES30.glGetUniformLocation(programId, "uMVP")
    uModelLoc = GLES30.glGetUniformLocation(programId, "uModel")
    uTintLoc = GLES30.glGetUniformLocation(programId, "uTint")
    uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
    uCameraPosLoc = GLES30.glGetUniformLocation(programId, "uCameraPos")
    uFogColorLoc = GLES30.glGetUniformLocation(programId, "uFogColor")
    uUnlitLoc = GLES30.glGetUniformLocation(programId, "uUnlit")

    terrainGpu = uploadMesh(LowPolyMeshes.buildTerrainMesh(simulation.terrain))
    simulation.terrain.meshDirty = false
    oceanGpu = uploadMesh(LowPolyMeshes.buildOceanMesh())
    unitCubeGpu = uploadMesh(LowPolyMeshes.buildUnitCubeMesh())
    barricadeGpu = uploadMesh(LowPolyMeshes.buildBarricadeMesh())
    cloudGpu = uploadMesh(LowPolyMeshes.buildCloudMesh())

    for (team in TeamFaction.entries) {
      for (sClass in SquadSoldierClass.entries) {
        soldierMeshes[team to sClass] = uploadMesh(LowPolyMeshes.buildSoldierMesh(team, sClass))
      }
      for (trait in SpyTrait.entries) {
        spyMeshes[team to trait] = uploadMesh(LowPolyMeshes.buildSpySoldierMesh(team, trait))
      }
      commanderMeshes[team] = uploadMesh(LowPolyMeshes.buildEnemyCommanderMesh(team))
      tankHulls[team] = uploadMesh(LowPolyMeshes.buildTankHullMesh(team))
      tankTurrets[team] = uploadMesh(LowPolyMeshes.buildTankTurretMesh(team))
      shipMeshes[team] = uploadMesh(LowPolyMeshes.buildWarshipMesh(team))
      planeMeshes[team] = uploadMesh(LowPolyMeshes.buildPlaneMesh(team))
    }

    zoneFlagMeshes["NEUTRAL"] = uploadMesh(LowPolyMeshes.buildZoneFlagMesh(0.88f, 0.86f, 0.78f))
    zoneFlagMeshes["ALLIES"] = uploadMesh(LowPolyMeshes.buildZoneFlagMesh(0.24f, 0.52f, 0.96f))
    zoneFlagMeshes["AXIS"] = uploadMesh(LowPolyMeshes.buildZoneFlagMesh(0.92f, 0.24f, 0.24f))

    lastFrameNs = System.nanoTime()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES30.glViewport(0, 0, width, height)
    aspectRatio = width.toFloat() / height.coerceAtLeast(1).toFloat()
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
    lastFrameNs = nowNs

    simulation.step(dt)

    if (simulation.terrain.meshDirty) {
      terrainGpu?.let { GLES30.glDeleteBuffers(1, intArrayOf(it.vboId), 0) }
      terrainGpu = uploadMesh(LowPolyMeshes.buildTerrainMesh(simulation.terrain))
      simulation.terrain.meshDirty = false
    }

    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUseProgram(programId)

    val camPos = simulation.cameraPosition()
    val camForward = forwardFromYawPitch(simulation.playerYaw, simulation.playerPitch)
    val fov = simulation.currentFov()

    Matrix.perspectiveM(projMatrix, 0, fov, aspectRatio, 0.2f, 360f)
    Matrix.setLookAtM(
      viewMatrix, 0,
      camPos.x, camPos.y, camPos.z,
      camPos.x + camForward.x * 10f,
      camPos.y + camForward.y * 10f,
      camPos.z + camForward.z * 10f,
      0f, 1f, 0f
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    GLES30.glUniform3f(uSunDirLoc, 0.45f, 0.78f, -0.42f)
    GLES30.glUniform3f(uCameraPosLoc, camPos.x, camPos.y, camPos.z)
    GLES30.glUniform3f(uFogColorLoc, 0.56f, 0.74f, 0.88f)
    GLES30.glUniform1f(uUnlitLoc, 0f)

    // 1. Terrain & Ocean
    terrainGpu?.let {
      Matrix.setIdentityM(modelMatrix, 0)
      drawMesh(it, 1f, 1f, 1f)
    }
    oceanGpu?.let {
      Matrix.setIdentityM(modelMatrix, 0)
      val bob = sin(simulation.elapsedTime * 1.4f) * 0.14f
      Matrix.translateM(modelMatrix, 0, 0f, bob, 0f)
      drawMesh(it, 1f, 1f, 1f)
    }

    // 2. Clouds
    cloudGpu?.let { cloud ->
      val drift = (simulation.elapsedTime * 1.2f) % 180f
      for (i in 0 until 6) {
        Matrix.setIdentityM(modelMatrix, 0)
        val cx = -90f + ((i * 37f + drift) % 180f)
        val cz = -45f + i * 22f
        Matrix.translateM(modelMatrix, 0, cx, 58f + (i % 3) * 4f, cz)
        drawMesh(cloud, 1f, 1f, 1f)
      }
    }

    // 3. Capture Zone Flags
    for (zone in simulation.captureZones) {
      val mesh = zoneFlagMeshes[zone.owner] ?: zoneFlagMeshes["NEUTRAL"]!!
      val gy = simulation.terrain.getBaseHeightAt(zone.id.worldX, zone.id.worldZ)
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, zone.id.worldX, gy, zone.id.worldZ)
      drawMesh(mesh, 1f, 1f, 1f)
    }

    // 4. Barricades & Trench Timbers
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

    // 5. Squad, Enemy Soldiers, Enemy Commander & Disguised Spies
    for (soldier in simulation.soldiers) {
      if (!soldier.alive) continue
      val spyTrait = soldier.spyTrait
      val mesh = when {
        soldier.isEnemyCommander -> commanderMeshes[soldier.team]
        soldier.isSpy && spyTrait != null -> spyMeshes[soldier.apparentTeam to spyTrait]
        else -> soldierMeshes[soldier.team to soldier.soldierClass]
      } ?: continue
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, soldier.pos.x, soldier.pos.y, soldier.pos.z)
      Matrix.rotateM(modelMatrix, 0, soldier.yaw, 0f, 1f, 0f)
      if (soldier.crouching) {
        Matrix.scaleM(modelMatrix, 0, 1f, 0.72f, 1f)
      }
      if (soldier.isEnemyCommander) {
        Matrix.scaleM(modelMatrix, 0, 1.12f, 1.12f, 1.12f)
      }
      drawMesh(mesh, 1f, 1f, 1f)
    }

    // 6. Tanks
    for (tank in simulation.tanks) {
      if (!tank.alive || tank.isPlayerOwned) continue
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, tank.pos.x, tank.pos.y, tank.pos.z)
      Matrix.rotateM(modelMatrix, 0, tank.hullYaw, 0f, 1f, 0f)
      tankHulls[tank.team]?.let { drawMesh(it, 1f, 1f, 1f) }

      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, tank.pos.x, tank.pos.y, tank.pos.z)
      Matrix.rotateM(modelMatrix, 0, tank.turretYaw, 0f, 1f, 0f)
      tankTurrets[tank.team]?.let { drawMesh(it, 1f, 1f, 1f) }
    }

    // 7. Naval Destroyers
    for (ship in simulation.ships) {
      if (!ship.alive || ship.isPlayerOwned) continue
      val bob = sin(simulation.elapsedTime * 1.6f + ship.pos.x * 0.1f) * 0.22f
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, ship.pos.x, bob, ship.pos.z)
      Matrix.rotateM(modelMatrix, 0, ship.yaw, 0f, 1f, 0f)
      shipMeshes[ship.team]?.let { drawMesh(it, 1f, 1f, 1f) }
    }

    // 8. Fighter-Bomber Aircraft
    for (plane in simulation.planes) {
      if (!plane.alive || plane.isPlayerOwned) continue
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, plane.pos.x, plane.pos.y, plane.pos.z)
      Matrix.rotateM(modelMatrix, 0, plane.yaw, 0f, 1f, 0f)
      Matrix.rotateM(modelMatrix, 0, -plane.pitch, 1f, 0f, 0f)
      Matrix.rotateM(modelMatrix, 0, plane.roll, 0f, 0f, 1f)
      planeMeshes[plane.team]?.let { drawMesh(it, 1f, 1f, 1f) }
    }

    // 9. Remote Multiplayer Players
    for (remote in simulation.remotePlayers) {
      if (!remote.alive) continue
      when (remote.role) {
        CombatRole.INFANTRY -> {
          val mesh = soldierMeshes[remote.team to SquadSoldierClass.LIGHT_MG] ?: continue
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, remote.pos.x, remote.pos.y, remote.pos.z)
          Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
          drawMesh(mesh, 1f, 1f, 1f)
        }
        CombatRole.TANK -> {
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, remote.pos.x, remote.pos.y, remote.pos.z)
          Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
          tankHulls[remote.team]?.let { drawMesh(it, 1f, 1f, 1f) }
          tankTurrets[remote.team]?.let { drawMesh(it, 1f, 1f, 1f) }
        }
        CombatRole.NAVY -> {
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, remote.pos.x, 0f, remote.pos.z)
          Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
          shipMeshes[remote.team]?.let { drawMesh(it, 1f, 1f, 1f) }
        }
        CombatRole.AIR -> {
          Matrix.setIdentityM(modelMatrix, 0)
          Matrix.translateM(modelMatrix, 0, remote.pos.x, remote.pos.y, remote.pos.z)
          Matrix.rotateM(modelMatrix, 0, remote.yaw, 0f, 1f, 0f)
          planeMeshes[remote.team]?.let { drawMesh(it, 1f, 1f, 1f) }
        }
      }
    }

    // 10. Projectiles, Tracers & Explosions (Unlit bright emissive)
    GLES30.glUniform1f(uUnlitLoc, 1f)
    unitCubeGpu?.let { cube ->
      for (proj in simulation.projectiles) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, proj.pos.x, proj.pos.y, proj.pos.z)
        val scale = if (proj.explosiveRadius > 0f) 0.42f else 0.18f
        Matrix.scaleM(modelMatrix, 0, scale, scale, scale * 2.4f)
        if (proj.team == TeamFaction.ALLIES) {
          drawMesh(cube, 1.0f, 0.85f, 0.25f)
        } else {
          drawMesh(cube, 1.0f, 0.35f, 0.20f)
        }
      }
      for (exp in simulation.explosions) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, exp.pos.x, exp.pos.y, exp.pos.z)
        val s = exp.currentRadius
        Matrix.scaleM(modelMatrix, 0, s, s, s)
        drawMesh(cube, 1.0f, 0.55f + (1f - exp.progress) * 0.35f, 0.14f)
      }
    }

    // 11. First-Person Viewmodel Overlay (Weapon / Tank Cannon / Ship Deck / Cockpit Frame)
    renderFirstPersonViewmodel()
  }

  private fun renderFirstPersonViewmodel() {
    val cube = unitCubeGpu ?: return
    GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUniform1f(uUnlitLoc, 0f)

    // View-space perspective for crisp FP weapon/vehicle viewmodel
    Matrix.perspectiveM(projMatrix, 0, 62f, aspectRatio, 0.05f, 20f)
    Matrix.setIdentityM(viewMatrix, 0)
    Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    val recoil = simulation.recoilOffset
    val bob = sin(simulation.walkCycle) * 0.015f

    when (simulation.playerRole) {
      CombatRole.INFANTRY -> {
        val weapon = simulation.activeWeapon
        if (simulation.isScoped && weapon == WeaponType.SNIPER_RIFLE) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.28f, -0.24f + bob, -0.58f + recoil * 0.18f)
        when (weapon) {
          WeaponType.TRENCH_SHOVEL -> {
            // Wooden handle + steel spade blade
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
            // Gun barrel & receiver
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
        // Long tank cannon barrel visible below gunsight
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.38f, -1.6f + recoil * 0.35f)
        Matrix.scaleM(modelMatrix, 0, 0.16f, 0.16f, 2.2f)
        drawMesh(cube, 0.26f, 0.30f, 0.22f)
      }
      CombatRole.NAVY -> {
        // Destroyer foredeck turret & twin barrels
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
        // Cockpit canopy struts & nose cowling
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
out vec3 vColor;
out vec3 vWorldPos;
void main() {
  vec4 wp = uModel * vec4(aPosition, 1.0);
  vWorldPos = wp.xyz;
  vColor = aColor;
  gl_Position = uMVP * vec4(aPosition, 1.0);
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
out vec4 fragColor;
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
  float sunDot = max(dot(normal, normalize(uSunDir)), 0.0);
  float hemi = normal.y * 0.5 + 0.5;
  vec3 lit = base * (0.40 + 0.22 * hemi + 0.68 * sunDot);
  float dist = length(vWorldPos - uCameraPos);
  float fog = clamp((dist - 75.0) / 145.0, 0.0, 0.85);
  vec3 finalCol = mix(lit, uFogColor, fog);
  fragColor = vec4(finalCol, 1.0);
}"""
  }
}
