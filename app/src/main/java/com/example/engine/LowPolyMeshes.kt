package com.example.engine

import com.example.data.SquadSoldierClass
import com.example.data.SpyTrait
import com.example.data.TeamFaction
import kotlin.math.cos
import kotlin.math.sin

class MeshBuilder {
  private val data = ArrayList<Float>(4096)

  fun addTri(
    x1: Float, y1: Float, z1: Float,
    x2: Float, y2: Float, z2: Float,
    x3: Float, y3: Float, z3: Float,
    r: Float, g: Float, b: Float,
  ) {
    data.add(x1); data.add(y1); data.add(z1); data.add(r); data.add(g); data.add(b)
    data.add(x2); data.add(y2); data.add(z2); data.add(r); data.add(g); data.add(b)
    data.add(x3); data.add(y3); data.add(z3); data.add(r); data.add(g); data.add(b)
  }

  fun addQuad(
    x1: Float, y1: Float, z1: Float,
    x2: Float, y2: Float, z2: Float,
    x3: Float, y3: Float, z3: Float,
    x4: Float, y4: Float, z4: Float,
    r: Float, g: Float, b: Float,
  ) {
    addTri(x1, y1, z1, x2, y2, z2, x3, y3, z3, r, g, b)
    addTri(x1, y1, z1, x3, y3, z3, x4, y4, z4, r, g, b)
  }

  fun addBox(
    cx: Float, cy: Float, cz: Float,
    sx: Float, sy: Float, sz: Float,
    r: Float, g: Float, b: Float,
  ) {
    val hx = sx * 0.5f
    val hy = sy * 0.5f
    val hz = sz * 0.5f
    val x0 = cx - hx; val x1 = cx + hx
    val y0 = cy - hy; val y1 = cy + hy
    val z0 = cz - hz; val z1 = cz + hz

    // Top
    addQuad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, (r * 1.08f).coerceAtMost(1f), (g * 1.08f).coerceAtMost(1f), (b * 1.08f).coerceAtMost(1f))
    // Bottom
    addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.72f, g * 0.72f, b * 0.72f)
    // Front (+Z)
    addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b)
    // Back (-Z)
    addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.9f, g * 0.9f, b * 0.9f)
    // Left (-X)
    addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.85f, g * 0.85f, b * 0.85f)
    // Right (+X)
    addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.95f, g * 0.95f, b * 0.95f)
  }

  fun addPrismProw(
    cx: Float, cy: Float, cz: Float,
    halfW: Float, halfH: Float, length: Float,
    r: Float, g: Float, b: Float,
  ) {
    val y0 = cy - halfH
    val y1 = cy + halfH
    val zTip = cz + length
    addTri(cx - halfW, y1, cz, cx, y1, zTip, cx + halfW, y1, cz, r * 1.05f, g * 1.05f, b * 1.05f)
    addQuad(cx - halfW, y0, cz, cx, y0, zTip, cx, y1, zTip, cx - halfW, y1, cz, r * 0.86f, g * 0.86f, b * 0.86f)
    addQuad(cx, y0, zTip, cx + halfW, y0, cz, cx + halfW, y1, cz, cx, y1, zTip, r * 0.95f, g * 0.95f, b * 0.95f)
  }

  fun build(): FloatArray = data.toFloatArray()
}

object LowPolyMeshes {

  fun buildTerrainMesh(terrain: TerrainMap): FloatArray {
    val mb = MeshBuilder()
    val gs = terrain.gridSize
    for (cz in 0 until gs) {
      val z0 = -terrain.halfWorld + cz * terrain.cellSize
      val z1 = z0 + terrain.cellSize
      for (cx in 0 until gs) {
        val x0 = -terrain.halfWorld + cx * terrain.cellSize
        val x1 = x0 + terrain.cellSize
        val h00 = terrain.getVertexHeight(cx, cz)
        val h10 = terrain.getVertexHeight(cx + 1, cz)
        val h01 = terrain.getVertexHeight(cx, cz + 1)
        val h11 = terrain.getVertexHeight(cx + 1, cz + 1)
        val isTrench = terrain.trenchGrid[cz * gs + cx]
        val avgH = (h00 + h10 + h01 + h11) * 0.25f

        val (r, g, b) = when {
          isTrench -> Triple(0.36f, 0.27f, 0.18f) // Dark mud trench earth
          avgH < -0.1f -> Triple(0.16f, 0.24f, 0.28f) // Submerged seabed
          avgH < 1.15f -> Triple(0.84f, 0.74f, 0.50f) // Golden Normandy beach sand
          avgH < 3.4f -> {
            val jitter = ((cx * 17 + cz * 31) % 7) * 0.012f
            Triple(0.36f + jitter, 0.48f + jitter, 0.22f) // Olive coastal grass
          }
          avgH < 5.5f -> Triple(0.30f, 0.40f, 0.20f) // Highland brush
          else -> Triple(0.46f, 0.45f, 0.40f) // Rocky ridge crest
        }

        // Diagonal triangulation alternating per checkerboard for crisp low-poly terrain facets
        if ((cx + cz) % 2 == 0) {
          mb.addTri(x0, h00, z0, x0, h01, z1, x1, h11, z1, r, g, b)
          mb.addTri(x0, h00, z0, x1, h11, z1, x1, h10, z0, r * 0.94f, g * 0.94f, b * 0.94f)
        } else {
          mb.addTri(x0, h00, z0, x0, h01, z1, x1, h10, z0, r, g, b)
          mb.addTri(x1, h10, z0, x0, h01, z1, x1, h11, z1, r * 0.94f, g * 0.94f, b * 0.94f)
        }
      }
    }
    return mb.build()
  }

  fun buildOceanMesh(): FloatArray {
    val mb = MeshBuilder()
    val cols = 32
    val rows = 18
    val minX = -135f
    val maxX = 135f
    val minZ = -135f
    val maxZ = 2f
    val dx = (maxX - minX) / cols
    val dz = (maxZ - minZ) / rows
    for (rz in 0 until rows) {
      val z0 = minZ + rz * dz
      val z1 = z0 + dz
      for (cx in 0 until cols) {
        val x0 = minX + cx * dx
        val x1 = x0 + dx
        val wave00 = sin(x0 * 0.14f + z0 * 0.18f) * 0.18f
        val wave10 = sin(x1 * 0.14f + z0 * 0.18f) * 0.18f
        val wave01 = sin(x0 * 0.14f + z1 * 0.18f) * 0.18f
        val wave11 = sin(x1 * 0.14f + z1 * 0.18f) * 0.18f
        val foamBoost = if (z1 > -12f) 0.14f else 0f
        val r = 0.08f + foamBoost
        val g = 0.42f + foamBoost
        val b = 0.68f + foamBoost * 0.5f
        mb.addTri(x0, wave00, z0, x0, wave01, z1, x1, wave11, z1, r, g, b)
        mb.addTri(x0, wave00, z0, x1, wave11, z1, x1, wave10, z0, r * 0.92f, g * 0.95f, b)
      }
    }
    return mb.build()
  }

  fun buildSoldierMesh(team: TeamFaction, soldierClass: SquadSoldierClass): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val uniR = if (isAllies) 0.34f else 0.32f
    val uniG = if (isAllies) 0.42f else 0.35f
    val uniB = if (isAllies) 0.22f else 0.36f
    val helmR = if (isAllies) 0.25f else 0.20f
    val helmG = if (isAllies) 0.32f else 0.22f
    val helmB = if (isAllies) 0.18f else 0.24f

    // Legs
    mb.addBox(-0.12f, 0.36f, 0f, 0.16f, 0.72f, 0.18f, uniR * 0.85f, uniG * 0.85f, uniB * 0.85f)
    mb.addBox(0.12f, 0.36f, 0f, 0.16f, 0.72f, 0.18f, uniR * 0.85f, uniG * 0.85f, uniB * 0.85f)
    // Torso
    mb.addBox(0f, 1.02f, 0f, 0.46f, 0.62f, 0.26f, uniR, uniG, uniB)
    // Head + WW2 Helmet
    mb.addBox(0f, 1.46f, 0f, 0.26f, 0.26f, 0.26f, 0.82f, 0.67f, 0.54f)
    mb.addBox(0f, 1.59f, -0.01f, 0.33f, 0.16f, 0.34f, helmR, helmG, helmB)
    // Backpack / Class marker accent
    val (packR, packG, packB) = when (soldierClass) {
      SquadSoldierClass.SNIPER -> Triple(0.24f, 0.38f, 0.18f)
      SquadSoldierClass.HEAVY_MG -> Triple(0.85f, 0.56f, 0.18f)
      SquadSoldierClass.LIGHT_MG -> Triple(0.45f, 0.50f, 0.30f)
      SquadSoldierClass.ENGINEER -> Triple(0.88f, 0.38f, 0.18f)
      SquadSoldierClass.TRENCH_DIGGER -> Triple(0.55f, 0.36f, 0.18f)
      SquadSoldierClass.BARRICADE_BUILDER -> Triple(0.76f, 0.66f, 0.42f)
    }
    mb.addBox(0f, 1.06f, -0.18f, 0.30f, 0.42f, 0.14f, packR, packG, packB)

    // Weapon / Tool silhouette extending forward (+Z)
    when (soldierClass) {
      SquadSoldierClass.SNIPER -> {
        mb.addBox(0.20f, 1.06f, 0.44f, 0.07f, 0.10f, 0.95f, 0.38f, 0.24f, 0.14f)
        mb.addBox(0.20f, 1.14f, 0.35f, 0.06f, 0.06f, 0.28f, 0.16f, 0.16f, 0.18f)
      }
      SquadSoldierClass.HEAVY_MG -> {
        mb.addBox(0.22f, 1.02f, 0.42f, 0.14f, 0.16f, 0.88f, 0.18f, 0.19f, 0.20f)
        mb.addBox(0.22f, 0.90f, 0.62f, 0.28f, 0.14f, 0.08f, 0.25f, 0.25f, 0.25f)
      }
      SquadSoldierClass.TRENCH_DIGGER -> {
        mb.addBox(0.22f, 1.04f, 0.34f, 0.06f, 0.06f, 0.76f, 0.54f, 0.36f, 0.20f)
        mb.addBox(0.22f, 1.04f, 0.74f, 0.20f, 0.05f, 0.22f, 0.62f, 0.65f, 0.68f)
      }
      SquadSoldierClass.BARRICADE_BUILDER -> {
        mb.addBox(0.22f, 1.02f, 0.30f, 0.28f, 0.20f, 0.22f, 0.76f, 0.66f, 0.44f)
      }
      else -> {
        mb.addBox(0.20f, 1.04f, 0.36f, 0.08f, 0.11f, 0.72f, 0.24f, 0.20f, 0.18f)
      }
    }
    return mb.build()
  }

  fun buildSpySoldierMesh(apparentTeam: TeamFaction, trait: SpyTrait): FloatArray {
    val mb = MeshBuilder()
    val isAllies = apparentTeam == TeamFaction.ALLIES
    val uniR = if (isAllies) 0.34f else 0.32f
    val uniG = if (isAllies) 0.42f else 0.35f
    val uniB = if (isAllies) 0.22f else 0.36f
    val helmR = if (isAllies) 0.25f else 0.20f
    val helmG = if (isAllies) 0.32f else 0.22f
    val helmB = if (isAllies) 0.18f else 0.24f

    // 1. Boots & Legs (MISMATCHED_BOOTS gives bright contrasting crimson/tan enemy boots)
    if (trait == SpyTrait.MISMATCHED_BOOTS) {
      mb.addBox(-0.12f, 0.14f, 0.04f, 0.20f, 0.28f, 0.28f, 0.78f, 0.22f, 0.16f)
      mb.addBox(0.12f, 0.14f, 0.04f, 0.20f, 0.28f, 0.28f, 0.78f, 0.22f, 0.16f)
      mb.addBox(-0.12f, 0.48f, 0f, 0.16f, 0.44f, 0.18f, uniR * 0.85f, uniG * 0.85f, uniB * 0.85f)
      mb.addBox(0.12f, 0.48f, 0f, 0.16f, 0.44f, 0.18f, uniR * 0.85f, uniG * 0.85f, uniB * 0.85f)
    } else {
      mb.addBox(-0.12f, 0.36f, 0f, 0.16f, 0.72f, 0.18f, uniR * 0.85f, uniG * 0.85f, uniB * 0.85f)
      mb.addBox(0.12f, 0.36f, 0f, 0.16f, 0.72f, 0.18f, uniR * 0.85f, uniG * 0.85f, uniB * 0.85f)
    }

    // 2. Torso (MISMATCHED_UNIFORM swaps jacket color to opposing faction desert-tan/charcoal)
    val tR = if (trait == SpyTrait.MISMATCHED_UNIFORM) (if (isAllies) 0.62f else 0.24f) else uniR
    val tG = if (trait == SpyTrait.MISMATCHED_UNIFORM) (if (isAllies) 0.50f else 0.48f) else uniG
    val tB = if (trait == SpyTrait.MISMATCHED_UNIFORM) (if (isAllies) 0.38f else 0.22f) else uniB
    mb.addBox(0f, 1.02f, 0f, 0.46f, 0.62f, 0.26f, tR, tG, tB)

    // 3. Head + Helmet
    mb.addBox(0f, 1.46f, 0f, 0.26f, 0.26f, 0.26f, 0.82f, 0.67f, 0.54f)
    mb.addBox(0f, 1.59f, -0.01f, 0.33f, 0.16f, 0.34f, helmR, helmG, helmB)

    // 4. Backpack / MISMATCHED_GEAR
    if (trait == SpyTrait.MISMATCHED_GEAR) {
      mb.addBox(0f, 1.12f, -0.22f, 0.38f, 0.54f, 0.22f, 0.68f, 0.20f, 0.20f)
      mb.addBox(0.14f, 1.52f, -0.22f, 0.04f, 0.48f, 0.04f, 0.88f, 0.88f, 0.88f)
    } else {
      mb.addBox(0f, 1.06f, -0.18f, 0.30f, 0.42f, 0.14f, 0.45f, 0.50f, 0.30f)
    }

    // 5. EXTRA_ACCESSORY (Suspicious crimson armband + brass chest sash)
    if (trait == SpyTrait.EXTRA_ACCESSORY) {
      mb.addBox(-0.27f, 1.10f, 0f, 0.12f, 0.22f, 0.28f, 0.90f, 0.18f, 0.18f)
      mb.addBox(0.0f, 1.08f, 0.15f, 0.28f, 0.22f, 0.08f, 0.92f, 0.72f, 0.20f)
    }

    // 6. Weapon / ENEMY_WEAPON (Distinct red-trimmed enemy weapon silhouette)
    if (trait == SpyTrait.ENEMY_WEAPON) {
      mb.addBox(0.22f, 1.04f, 0.40f, 0.09f, 0.12f, 0.86f, 0.72f, 0.18f, 0.16f)
      mb.addBox(0.22f, 0.86f, 0.48f, 0.06f, 0.26f, 0.08f, 0.14f, 0.14f, 0.16f)
    } else {
      mb.addBox(0.20f, 1.04f, 0.36f, 0.08f, 0.11f, 0.72f, 0.24f, 0.20f, 0.18f)
    }
    return mb.build()
  }

  fun buildEnemyCommanderMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val coatR = if (isAllies) 0.28f else 0.22f
    val coatG = if (isAllies) 0.36f else 0.24f
    val coatB = if (isAllies) 0.20f else 0.28f
    // Tall officer greatcoat & legs
    mb.addBox(-0.13f, 0.38f, 0f, 0.17f, 0.76f, 0.20f, 0.16f, 0.16f, 0.18f)
    mb.addBox(0.13f, 0.38f, 0f, 0.17f, 0.76f, 0.20f, 0.16f, 0.16f, 0.18f)
    mb.addBox(0f, 1.06f, 0f, 0.52f, 0.72f, 0.30f, coatR, coatG, coatB)
    // Gold officer epaulets
    mb.addBox(-0.28f, 1.38f, 0f, 0.16f, 0.08f, 0.24f, 0.94f, 0.72f, 0.20f)
    mb.addBox(0.28f, 1.38f, 0f, 0.16f, 0.08f, 0.24f, 0.94f, 0.72f, 0.20f)
    // Head + Officer Peaked Cap with crimson/gold emblem
    mb.addBox(0f, 1.54f, 0f, 0.27f, 0.27f, 0.27f, 0.84f, 0.68f, 0.55f)
    mb.addBox(0f, 1.69f, 0.02f, 0.34f, 0.14f, 0.38f, coatR * 0.9f, coatG * 0.9f, coatB * 0.9f)
    mb.addBox(0f, 1.72f, 0.20f, 0.12f, 0.09f, 0.06f, 0.96f, 0.75f, 0.18f)
    // Officer pistol / carbine
    mb.addBox(0.24f, 1.10f, 0.34f, 0.07f, 0.10f, 0.55f, 0.18f, 0.18f, 0.20f)
    return mb.build()
  }

  fun buildTankHullMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val r = if (isAllies) 0.35f else 0.36f
    val g = if (isAllies) 0.42f else 0.37f
    val b = if (isAllies) 0.24f else 0.34f
    // Left & Right tracks
    mb.addBox(-1.35f, 0.45f, 0f, 0.55f, 0.85f, 4.4f, 0.16f, 0.16f, 0.16f)
    mb.addBox(1.35f, 0.45f, 0f, 0.55f, 0.85f, 4.4f, 0.16f, 0.16f, 0.16f)
    // Armored Hull
    mb.addBox(0f, 0.88f, 0f, 2.3f, 0.92f, 4.1f, r, g, b)
    mb.addBox(0f, 1.1f, 1.85f, 2.1f, 0.55f, 0.75f, r * 0.92f, g * 0.92f, b * 0.92f)
    // Team stripe
    val sr = if (isAllies) 0.25f else 0.82f
    val sg = if (isAllies) 0.55f else 0.20f
    val sb = if (isAllies) 0.92f else 0.20f
    mb.addBox(0f, 1.36f, -1.2f, 1.4f, 0.06f, 0.35f, sr, sg, sb)
    return mb.build()
  }

  fun buildTankTurretMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val r = if (isAllies) 0.38f else 0.40f
    val g = if (isAllies) 0.46f else 0.41f
    val b = if (isAllies) 0.26f else 0.38f
    // Turret body
    mb.addBox(0f, 1.72f, 0f, 1.65f, 0.76f, 1.95f, r, g, b)
    // Commander cupola
    mb.addBox(-0.35f, 2.22f, -0.35f, 0.52f, 0.28f, 0.52f, r * 0.9f, g * 0.9f, b * 0.9f)
    // 75mm Barrel
    mb.addBox(0f, 1.72f, 2.1f, 0.20f, 0.20f, 2.6f, 0.22f, 0.23f, 0.24f)
    return mb.build()
  }

  fun buildWarshipMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val hullR = if (isAllies) 0.38f else 0.32f
    val hullG = if (isAllies) 0.44f else 0.34f
    val hullB = if (isAllies) 0.50f else 0.38f
    // Main destroyer hull + pointed prow
    mb.addBox(0f, 0.8f, -2.5f, 4.4f, 2.2f, 13.0f, hullR, hullG, hullB)
    mb.addPrismProw(0f, 0.8f, 4.0f, 2.2f, 1.1f, 5.5f, hullR, hullG, hullB)
    // Deck plank
    mb.addBox(0f, 1.95f, -1.5f, 4.0f, 0.14f, 13.5f, 0.52f, 0.46f, 0.36f)
    // Bridge superstructure
    mb.addBox(0f, 3.2f, 1.2f, 2.8f, 2.4f, 3.4f, hullR * 1.1f, hullG * 1.1f, hullB * 1.1f)
    // Twin smokestacks
    mb.addBox(0f, 3.6f, -2.0f, 1.2f, 2.2f, 1.2f, 0.22f, 0.22f, 0.24f)
    mb.addBox(0f, 3.4f, -4.4f, 1.1f, 1.8f, 1.1f, 0.22f, 0.22f, 0.24f)
    // Fore & Aft naval gun turrets
    mb.addBox(0f, 2.45f, 4.8f, 1.5f, 0.9f, 1.6f, 0.28f, 0.30f, 0.34f)
    mb.addBox(0f, 2.55f, 6.4f, 0.22f, 0.22f, 2.4f, 0.18f, 0.18f, 0.20f)
    mb.addBox(0f, 2.45f, -6.8f, 1.5f, 0.9f, 1.6f, 0.28f, 0.30f, 0.34f)
    mb.addBox(0f, 2.55f, -8.4f, 0.22f, 0.22f, 2.2f, 0.18f, 0.18f, 0.20f)
    // Team pennant band
    val br = if (isAllies) 0.22f else 0.88f
    val bg = if (isAllies) 0.56f else 0.20f
    val bb = if (isAllies) 0.95f else 0.20f
    mb.addBox(0f, 4.55f, 1.2f, 1.6f, 0.3f, 0.6f, br, bg, bb)
    return mb.build()
  }

  fun buildPlaneMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val r = if (isAllies) 0.32f else 0.42f
    val g = if (isAllies) 0.46f else 0.42f
    val b = if (isAllies) 0.30f else 0.38f
    // Fuselage
    mb.addBox(0f, 0f, 0f, 0.85f, 0.82f, 5.2f, r, g, b)
    // Cockpit canopy
    mb.addBox(0f, 0.56f, 0.3f, 0.56f, 0.46f, 1.4f, 0.55f, 0.78f, 0.92f)
    // Main wings
    mb.addBox(0f, -0.08f, 0.5f, 7.6f, 0.16f, 1.45f, r * 1.08f, g * 1.08f, b * 1.08f)
    // Tail stabilizers
    mb.addBox(0f, 0.05f, -2.2f, 2.6f, 0.12f, 0.75f, r, g, b)
    mb.addBox(0f, 0.55f, -2.2f, 0.14f, 1.05f, 0.85f, if (isAllies) 0.25f else 0.85f, if (isAllies) 0.55f else 0.20f, if (isAllies) 0.92f else 0.20f)
    // Nose cowling & propeller disc
    mb.addBox(0f, 0f, 2.75f, 0.72f, 0.72f, 0.45f, 0.85f, 0.65f, 0.22f)
    mb.addBox(0f, 0f, 3.05f, 1.9f, 0.16f, 0.08f, 0.18f, 0.18f, 0.20f)
    return mb.build()
  }

  fun buildBarricadeMesh(): FloatArray {
    val mb = MeshBuilder()
    // Stacked sandbags + wooden parapet
    mb.addBox(-0.6f, 0.28f, 0f, 1.1f, 0.52f, 0.65f, 0.76f, 0.67f, 0.46f)
    mb.addBox(0.6f, 0.28f, 0f, 1.1f, 0.52f, 0.65f, 0.72f, 0.63f, 0.43f)
    mb.addBox(0f, 0.76f, 0f, 1.3f, 0.46f, 0.58f, 0.80f, 0.71f, 0.50f)
    // Timber stakes
    mb.addBox(-1.1f, 0.62f, 0.25f, 0.16f, 1.24f, 0.16f, 0.44f, 0.30f, 0.18f)
    mb.addBox(1.1f, 0.62f, 0.25f, 0.16f, 1.24f, 0.16f, 0.44f, 0.30f, 0.18f)
    return mb.build()
  }

  fun buildUnitCubeMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f)
    return mb.build()
  }

  fun buildZoneFlagMesh(r: Float, g: Float, b: Float): FloatArray {
    val mb = MeshBuilder()
    mb.addBox(0f, 4.0f, 0f, 0.22f, 8.0f, 0.22f, 0.72f, 0.74f, 0.76f)
    mb.addBox(1.3f, 7.2f, 0f, 2.4f, 1.3f, 0.12f, r, g, b)
    mb.addBox(0f, 0.25f, 0f, 2.2f, 0.5f, 2.2f, 0.45f, 0.45f, 0.42f)
    return mb.build()
  }

  fun buildCloudMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addBox(0f, 0f, 0f, 10f, 2.4f, 6.5f, 0.96f, 0.95f, 0.92f)
    mb.addBox(2.5f, 1.1f, 0.6f, 6.5f, 2.0f, 4.8f, 0.98f, 0.97f, 0.95f)
    mb.addBox(-3.0f, 0.7f, -0.5f, 5.2f, 1.6f, 4.2f, 0.94f, 0.93f, 0.91f)
    return mb.build()
  }
}
