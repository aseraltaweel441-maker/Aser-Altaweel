package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class MeshBuilder {
  private val data = ArrayList<Float>(8192)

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
    addTaperedBox(cx, cy, cz, sx, sz, sx, sz, sy, r, g, b)
  }

  fun addTaperedBox(
    cx: Float, cy: Float, cz: Float,
    bottomW: Float, bottomD: Float,
    topW: Float, topD: Float,
    height: Float,
    r: Float, g: Float, b: Float,
  ) {
    val hy = height * 0.5f
    val y0 = cy - hy; val y1 = cy + hy
    val bx0 = cx - bottomW * 0.5f; val bx1 = cx + bottomW * 0.5f
    val bz0 = cz - bottomD * 0.5f; val bz1 = cz + bottomD * 0.5f
    val tx0 = cx - topW * 0.5f; val tx1 = cx + topW * 0.5f
    val tz0 = cz - topD * 0.5f; val tz1 = cz + topD * 0.5f

    // Top
    addQuad(tx0, y1, tz0, tx0, y1, tz1, tx1, y1, tz1, tx1, y1, tz0, (r * 1.07f).coerceAtMost(1f), (g * 1.07f).coerceAtMost(1f), (b * 1.07f).coerceAtMost(1f))
    // Bottom
    addQuad(bx0, y0, bz0, bx1, y0, bz0, bx1, y0, bz1, bx0, y0, bz1, r * 0.72f, g * 0.72f, b * 0.72f)
    // Front (+Z)
    addQuad(bx0, y0, bz1, bx1, y0, bz1, tx1, y1, tz1, tx0, y1, tz1, r, g, b)
    // Back (-Z)
    addQuad(bx1, y0, bz0, bx0, y0, bz0, tx0, y1, tz0, tx1, y1, tz0, r * 0.90f, g * 0.90f, b * 0.90f)
    // Left (-X)
    addQuad(bx0, y0, bz0, bx0, y0, bz1, tx0, y1, tz1, tx0, y1, tz0, r * 0.86f, g * 0.86f, b * 0.86f)
    // Right (+X)
    addQuad(bx1, y0, bz1, bx1, y0, bz0, tx1, y1, tz0, tx1, y1, tz1, r * 0.95f, g * 0.95f, b * 0.95f)
  }

  fun addCylinder(
    cx: Float, cy: Float, cz: Float,
    topRadius: Float, bottomRadius: Float, length: Float,
    sides: Int,
    r: Float, g: Float, b: Float,
    axisX: Boolean = false,
    axisZ: Boolean = false,
  ) {
    val half = length * 0.5f
    fun pt(ang: Double, rad: Float, along: Float): Triple<Float, Float, Float> {
      val c = (cos(ang) * rad).toFloat()
      val s = (sin(ang) * rad).toFloat()
      return when {
        axisX -> Triple(cx + along, cy + c, cz + s)
        axisZ -> Triple(cx + c, cy + s, cz + along)
        else -> Triple(cx + c, cy + along, cz + s)
      }
    }
    for (i in 0 until sides) {
      val a0 = i * 2.0 * PI / sides
      val a1 = (i + 1) * 2.0 * PI / sides
      val (b0x, b0y, b0z) = pt(a0, bottomRadius, -half)
      val (b1x, b1y, b1z) = pt(a1, bottomRadius, -half)
      val (t0x, t0y, t0z) = pt(a0, topRadius, half)
      val (t1x, t1y, t1z) = pt(a1, topRadius, half)
      val shade = 0.88f + 0.12f * cos(a0).toFloat()
      addQuad(b0x, b0y, b0z, b1x, b1y, b1z, t1x, t1y, t1z, t0x, t0y, t0z, (r * shade).coerceAtMost(1f), (g * shade).coerceAtMost(1f), (b * shade).coerceAtMost(1f))
      if (topRadius > 0.005f) {
        val (tcx, tcy, tcz) = pt(0.0, 0f, half)
        addTri(tcx, tcy, tcz, t0x, t0y, t0z, t1x, t1y, t1z, (r * 1.05f).coerceAtMost(1f), (g * 1.05f).coerceAtMost(1f), (b * 1.05f).coerceAtMost(1f))
      }
      if (bottomRadius > 0.005f) {
        val (bcx, bcy, bcz) = pt(0.0, 0f, -half)
        addTri(bcx, bcy, bcz, b1x, b1y, b1z, b0x, b0y, b0z, r * 0.78f, g * 0.78f, b * 0.78f)
      }
    }
  }

  fun addDome(
    cx: Float, cy: Float, cz: Float,
    radius: Float, height: Float,
    sides: Int,
    r: Float, g: Float, b: Float,
  ) {
    val rings = 3
    for (ring in 0 until rings) {
      val phi0 = ring * (PI * 0.5 / rings)
      val phi1 = (ring + 1) * (PI * 0.5 / rings)
      val r0 = (cos(phi0) * radius).toFloat()
      val y0 = cy + (sin(phi0) * height).toFloat()
      val r1 = (cos(phi1) * radius).toFloat()
      val y1 = cy + (sin(phi1) * height).toFloat()
      for (i in 0 until sides) {
        val a0 = i * 2.0 * PI / sides
        val a1 = (i + 1) * 2.0 * PI / sides
        val x00 = cx + (cos(a0) * r0).toFloat(); val z00 = cz + (sin(a0) * r0).toFloat()
        val x10 = cx + (cos(a1) * r0).toFloat(); val z10 = cz + (sin(a1) * r0).toFloat()
        val x01 = cx + (cos(a0) * r1).toFloat(); val z01 = cz + (sin(a0) * r1).toFloat()
        val x11 = cx + (cos(a1) * r1).toFloat(); val z11 = cz + (sin(a1) * r1).toFloat()
        val shade = 0.92f + 0.08f * ring / rings
        addQuad(x00, y0, z00, x10, y0, z10, x11, y1, z11, x01, y1, z01, r * shade, g * shade, b * shade)
      }
    }
  }

  fun addWingPair(
    span: Float, chordRoot: Float, chordTip: Float, zPos: Float, dihedral: Float,
    r: Float, g: Float, b: Float,
  ) {
    val halfSpan = span * 0.5f
    val thickness = 0.11f
    for (sign in listOf(-1f, 1f)) {
      val xIn = sign * 0.35f
      val xOut = sign * halfSpan
      val yIn = 0.0f
      val yOut = dihedral
      val zInF = zPos + chordRoot * 0.5f; val zInB = zPos - chordRoot * 0.5f
      val zOutF = zPos + chordTip * 0.35f; val zOutB = zPos - chordTip * 0.65f
      // Top surface
      addQuad(xIn, yIn + thickness, zInB, xIn, yIn + thickness, zInF, xOut, yOut + thickness * 0.6f, zOutF, xOut, yOut + thickness * 0.6f, zOutB, (r * 1.06f).coerceAtMost(1f), (g * 1.06f).coerceAtMost(1f), (b * 1.06f).coerceAtMost(1f))
      // Bottom surface
      addQuad(xIn, yIn - thickness * 0.5f, zInF, xIn, yIn - thickness * 0.5f, zInB, xOut, yOut - thickness * 0.3f, zOutB, xOut, yOut - thickness * 0.3f, zOutF, r * 0.78f, g * 0.80f, b * 0.84f)
      // Leading edge
      addQuad(xIn, yIn - thickness * 0.5f, zInF, xOut, yOut - thickness * 0.3f, zOutF, xOut, yOut + thickness * 0.6f, zOutF, xIn, yIn + thickness, zInF, r, g, b)
      // Wingtip cap
      addQuad(xOut, yOut - thickness * 0.3f, zOutF, xOut, yOut - thickness * 0.3f, zOutB, xOut, yOut + thickness * 0.6f, zOutB, xOut, yOut + thickness * 0.6f, zOutF, r * 0.9f, g * 0.9f, b * 0.9f)
    }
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
    val sub = 2 // 2x2 sub-facets per cell (120x120 = 28,800 crisp coastal terrain triangles)
    val step = terrain.cellSize / sub

    fun heightAtSub(wx: Float, wz: Float, isTrenchCell: Boolean): Float {
      val base = terrain.getBaseHeightAt(wx, wz)
      return if (isTrenchCell) base - 1.32f else base
    }

    for (cz in 0 until gs) {
      val cellZ = -terrain.halfWorld + cz * terrain.cellSize
      for (cx in 0 until gs) {
        val cellX = -terrain.halfWorld + cx * terrain.cellSize
        val isTrench = terrain.trenchGrid[cz * gs + cx]

        for (sz in 0 until sub) {
          val z0 = cellZ + sz * step
          val z1 = z0 + step
          for (sx in 0 until sub) {
            val x0 = cellX + sx * step
            val x1 = x0 + step

            val h00 = heightAtSub(x0, z0, isTrench)
            val h10 = heightAtSub(x1, z0, isTrench)
            val h01 = heightAtSub(x0, z1, isTrench)
            val h11 = heightAtSub(x1, z1, isTrench)

            val avgH = (h00 + h10 + h01 + h11) * 0.25f
            val avgX = (x0 + x1) * 0.5f
            val avgZ = (z0 + z1) * 0.5f
            val slope = max(abs(h10 - h00), abs(h01 - h00)) / step
            val isRoad = avgZ > 4f && abs(avgX - sin(avgZ * 0.08f) * 14f) < 2.6f
            val isRunway = terrain.isOnRunway(avgX, avgZ)
            val isRunwayStripe = isRunway && (abs(avgX + 58f) < 0.7f || abs(avgX - 58f) < 0.7f) && ((avgZ.toInt() % 6) in 0..2)
            val isCreek = terrain.isInCreek(avgX, avgZ)
            val isTownPlaza = abs(avgX) < 12f && avgZ in 29f..41f

            val (r, g, b) = when {
              isTrench -> Triple(0.32f, 0.23f, 0.15f)
              isRunwayStripe -> Triple(0.92f, 0.92f, 0.88f)
              isRunway -> Triple(0.24f, 0.25f, 0.27f)
              isCreek -> Triple(0.14f, 0.42f, 0.58f)
              avgH < -0.15f -> Triple(0.14f, 0.23f, 0.28f)
              avgH < 0.45f -> Triple(0.68f, 0.58f, 0.40f)
              avgH < 1.35f -> Triple(0.86f, 0.76f, 0.52f)
              isTownPlaza -> Triple(0.50f, 0.48f, 0.44f)
              isRoad -> Triple(0.47f, 0.40f, 0.30f)
              slope > 0.52f || avgH > 5.4f -> Triple(0.45f, 0.44f, 0.39f)
              avgH < 3.6f -> {
                val varr = sin(avgX * 0.25f) * cos(avgZ * 0.25f) * 0.035f
                Triple(0.33f + varr, 0.48f + varr, 0.20f)
              }
              else -> Triple(0.28f, 0.40f, 0.19f)
            }

            if ((cx + cz + sx + sz) % 2 == 0) {
              mb.addTri(x0, h00, z0, x0, h01, z1, x1, h11, z1, r, g, b)
              mb.addTri(x0, h00, z0, x1, h11, z1, x1, h10, z0, r * 0.96f, g * 0.96f, b * 0.96f)
            } else {
              mb.addTri(x0, h00, z0, x0, h01, z1, x1, h10, z0, r, g, b)
              mb.addTri(x1, h10, z0, x0, h01, z1, x1, h11, z1, r * 0.96f, g * 0.96f, b * 0.96f)
            }
          }
        }
      }
    }
    return mb.build()
  }

  fun buildOceanMesh(): FloatArray {
    val mb = MeshBuilder()
    val cols = 56
    val rows = 32
    val minX = -140f
    val maxX = 140f
    val minZ = -140f
    val maxZ = 3f
    val dx = (maxX - minX) / cols
    val dz = (maxZ - minZ) / rows
    for (rz in 0 until rows) {
      val z0 = minZ + rz * dz
      val z1 = z0 + dz
      val shallowT = ((z1 + 26f) / 29f).coerceIn(0f, 1f)
      for (cx in 0 until cols) {
        val x0 = minX + cx * dx
        val x1 = x0 + dx
        val w00 = sin(x0 * 0.18f + z0 * 0.22f) * 0.14f
        val w10 = sin(x1 * 0.18f + z0 * 0.22f) * 0.14f
        val w01 = sin(x0 * 0.18f + z1 * 0.22f) * 0.14f
        val w11 = sin(x1 * 0.18f + z1 * 0.22f) * 0.14f
        val foam = if (z1 > -8f) 0.22f else shallowT * 0.10f
        val r = 0.06f + foam
        val g = 0.34f + shallowT * 0.18f + foam
        val b = 0.62f + shallowT * 0.12f + foam * 0.6f
        mb.addTri(x0, w00, z0, x0, w01, z1, x1, w11, z1, r, g, b)
        mb.addTri(x0, w00, z0, x1, w11, z1, x1, w10, z0, r * 0.95f, g * 0.97f, b)
      }
    }
    return mb.build()
  }

  fun buildBarricadeMesh(): FloatArray {
    val mb = MeshBuilder()
    for (row in 0..1) {
      val y = 0.22f + row * 0.38f
      for (col in -1..1) {
        val x = col * 0.85f + (if (row == 1) 0.2f else 0f)
        if (row == 1 && col == 1) continue
        mb.addTaperedBox(x, y, 0f, 0.84f, 0.56f, 0.74f, 0.48f, 0.38f, 0.76f - row * 0.04f, 0.67f - row * 0.04f, 0.46f)
      }
    }
    mb.addCylinder(-1.15f, 0.65f, 0.24f, 0.09f, 0.10f, 1.32f, 8, 0.42f, 0.28f, 0.16f)
    mb.addCylinder(1.15f, 0.65f, 0.24f, 0.09f, 0.10f, 1.32f, 8, 0.42f, 0.28f, 0.16f)
    mb.addBox(0f, 1.10f, 0.24f, 2.45f, 0.11f, 0.12f, 0.46f, 0.31f, 0.18f)
    return mb.build()
  }

  fun buildPineTreeMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addCylinder(0f, 1.1f, 0f, 0.18f, 0.28f, 2.2f, 8, 0.38f, 0.24f, 0.14f)
    mb.addCylinder(0f, 2.6f, 0f, 0.15f, 1.55f, 2.2f, 9, 0.18f, 0.36f, 0.16f)
    mb.addCylinder(0f, 4.0f, 0f, 0.12f, 1.25f, 2.0f, 9, 0.20f, 0.42f, 0.18f)
    mb.addCylinder(0f, 5.2f, 0f, 0.04f, 0.88f, 1.7f, 9, 0.23f, 0.46f, 0.20f)
    return mb.build()
  }

  fun buildBunkerMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addTaperedBox(0f, 1.2f, 0f, 6.2f, 5.2f, 5.4f, 4.4f, 2.4f, 0.56f, 0.55f, 0.50f)
    mb.addBox(0f, 2.55f, 0f, 5.8f, 0.48f, 4.8f, 0.50f, 0.49f, 0.45f)
    mb.addBox(0f, 2.86f, 0f, 4.8f, 0.24f, 3.8f, 0.30f, 0.42f, 0.18f)
    mb.addBox(0f, 1.45f, -2.38f, 3.2f, 0.48f, 0.26f, 0.12f, 0.13f, 0.14f)
    return mb.build()
  }

  fun buildHedgehogMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addBox(0f, 0.72f, 0f, 0.16f, 1.6f, 0.16f, 0.30f, 0.26f, 0.24f)
    mb.addBox(0f, 0.72f, 0f, 1.6f, 0.16f, 0.16f, 0.32f, 0.28f, 0.25f)
    mb.addBox(0f, 0.72f, 0f, 0.16f, 0.16f, 1.6f, 0.28f, 0.24f, 0.22f)
    return mb.build()
  }

  fun buildAirfieldHangarMesh(): FloatArray {
    val mb = MeshBuilder()
    // Corrugated steel aircraft hangar with arched roof & open bay
    mb.addBox(0f, 0.15f, 0f, 11.5f, 0.3f, 12.5f, 0.32f, 0.34f, 0.35f) // Concrete pad
    mb.addBox(-5.2f, 2.8f, 0f, 0.8f, 5.2f, 11.6f, 0.34f, 0.38f, 0.32f) // Left wall
    mb.addBox(5.2f, 2.8f, 0f, 0.8f, 5.2f, 11.6f, 0.34f, 0.38f, 0.32f) // Right wall
    mb.addBox(0f, 2.8f, -5.5f, 10.6f, 5.2f, 0.7f, 0.30f, 0.34f, 0.30f) // Back wall
    mb.addTaperedBox(0f, 6.4f, 0f, 11.8f, 12.0f, 6.2f, 11.8f, 2.2f, 0.26f, 0.30f, 0.28f) // Pitched roof
    return mb.build()
  }

  fun buildControlTowerMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addTaperedBox(0f, 4.2f, 0f, 4.2f, 4.2f, 3.2f, 3.2f, 8.4f, 0.58f, 0.56f, 0.50f) // Concrete shaft
    mb.addBox(0f, 8.9f, 0f, 4.6f, 1.2f, 4.6f, 0.32f, 0.52f, 0.62f) // Glass ATC observation deck
    mb.addBox(0f, 9.8f, 0f, 5.0f, 0.45f, 5.0f, 0.34f, 0.36f, 0.38f) // Roof cap
    mb.addCylinder(0f, 11.4f, 0f, 0.08f, 0.14f, 2.8f, 6, 0.76f, 0.78f, 0.80f) // Radio mast
    mb.addBox(0f, 12.2f, 0f, 1.8f, 0.4f, 0.15f, 0.86f, 0.86f, 0.88f) // Radar dish bar
    return mb.build()
  }

  fun buildVillageHouseMesh(): FloatArray {
    val mb = MeshBuilder()
    // Normandy stone house with timber door, shuttered windows, and terracotta roof
    mb.addBox(0f, 2.2f, 0f, 6.4f, 4.4f, 5.4f, 0.74f, 0.68f, 0.58f)
    mb.addBox(0f, 1.3f, 2.75f, 1.2f, 2.4f, 0.15f, 0.38f, 0.24f, 0.14f) // Wooden door
    mb.addBox(-1.8f, 2.6f, 2.75f, 1.0f, 1.1f, 0.15f, 0.22f, 0.30f, 0.38f) // Window L
    mb.addBox(1.8f, 2.6f, 2.75f, 1.0f, 1.1f, 0.15f, 0.22f, 0.30f, 0.38f) // Window R
    mb.addTaperedBox(0f, 5.4f, 0f, 7.0f, 6.0f, 1.2f, 5.8f, 2.2f, 0.58f, 0.26f, 0.18f) // Pitched roof
    mb.addBox(1.8f, 6.4f, -1.2f, 0.9f, 1.8f, 0.9f, 0.52f, 0.46f, 0.42f) // Chimney
    return mb.build()
  }

  fun buildStoneBridgeMesh(): FloatArray {
    val mb = MeshBuilder()
    // Arched stone bridge spanning the coastal creek
    mb.addBox(0f, 1.2f, 0f, 6.4f, 0.65f, 9.2f, 0.54f, 0.52f, 0.46f) // Road deck
    mb.addBox(-3.0f, 1.9f, 0f, 0.45f, 1.0f, 9.2f, 0.60f, 0.58f, 0.52f) // Parapet L
    mb.addBox(3.0f, 1.9f, 0f, 0.45f, 1.0f, 9.2f, 0.60f, 0.58f, 0.52f) // Parapet R
    mb.addBox(0f, 0.2f, -3.6f, 6.6f, 2.0f, 1.6f, 0.46f, 0.44f, 0.40f) // Pier S
    mb.addBox(0f, 0.2f, 3.6f, 6.6f, 2.0f, 1.6f, 0.46f, 0.44f, 0.40f) // Pier N
    return mb.build()
  }

  fun buildHarborPierMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addBox(0f, 1.2f, 0f, 4.6f, 0.5f, 18.0f, 0.48f, 0.36f, 0.24f) // Timber dock deck
    for (pz in -7..7 step 3) {
      mb.addCylinder(-2.0f, 0f, pz.toFloat(), 0.22f, 0.26f, 3.2f, 6, 0.34f, 0.24f, 0.16f)
      mb.addCylinder(2.0f, 0f, pz.toFloat(), 0.22f, 0.26f, 3.2f, 6, 0.34f, 0.24f, 0.16f)
    }
    mb.addBox(0f, 2.2f, -6.5f, 2.4f, 1.6f, 2.4f, 0.52f, 0.46f, 0.38f) // Supply crates
    return mb.build()
  }

  fun buildLighthouseMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addCylinder(0f, 2.5f, 0f, 1.4f, 1.9f, 5.0f, 10, 0.90f, 0.88f, 0.84f)
    mb.addCylinder(0f, 6.5f, 0f, 1.15f, 1.4f, 3.2f, 10, 0.84f, 0.22f, 0.20f)
    mb.addCylinder(0f, 9.2f, 0f, 1.0f, 1.15f, 2.4f, 10, 0.90f, 0.88f, 0.84f)
    mb.addCylinder(0f, 11.1f, 0f, 0.95f, 0.95f, 1.4f, 10, 0.98f, 0.88f, 0.42f) // Beacon glass
    mb.addDome(0f, 11.8f, 0f, 1.15f, 1.0f, 10, 0.22f, 0.24f, 0.26f)
    return mb.build()
  }

  fun buildSphereMesh(sides: Int = 10): FloatArray {
    val mb = MeshBuilder()
    val rings = 5
    for (ring in 0 until rings) {
      val phi0 = -PI * 0.5 + ring * (PI / rings)
      val phi1 = -PI * 0.5 + (ring + 1) * (PI / rings)
      val r0 = cos(phi0).toFloat()
      val y0 = sin(phi0).toFloat()
      val r1 = cos(phi1).toFloat()
      val y1 = sin(phi1).toFloat()
      for (i in 0 until sides) {
        val a0 = i * 2.0 * PI / sides
        val a1 = (i + 1) * 2.0 * PI / sides
        val x00 = (cos(a0) * r0).toFloat(); val z00 = (sin(a0) * r0).toFloat()
        val x10 = (cos(a1) * r0).toFloat(); val z10 = (sin(a1) * r0).toFloat()
        val x01 = (cos(a0) * r1).toFloat(); val z01 = (sin(a0) * r1).toFloat()
        val x11 = (cos(a1) * r1).toFloat(); val z11 = (sin(a1) * r1).toFloat()
        mb.addQuad(x00, y0, z00, x10, y0, z10, x11, y1, z11, x01, y1, z01, 1f, 1f, 1f)
      }
    }
    return mb.build()
  }

  fun buildUnitCubeMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f)
    return mb.build()
  }

  fun buildFlagPoleMesh(): FloatArray {
    val mb = MeshBuilder()
    // Stone capture plinth + tall steel flagpole + gold finial
    mb.addCylinder(0f, 0.35f, 0f, 1.8f, 2.2f, 0.7f, 12, 0.48f, 0.46f, 0.42f)
    mb.addCylinder(0f, 4.6f, 0f, 0.10f, 0.15f, 9.2f, 8, 0.78f, 0.80f, 0.84f)
    mb.addDome(0f, 9.2f, 0f, 0.24f, 0.24f, 8, 0.94f, 0.76f, 0.22f)
    return mb.build()
  }

  fun buildFlagClothMesh(): FloatArray {
    val mb = MeshBuilder()
    // White-tinted cloth banner positioned at Y=0..1.6, translated vertically along flagpole in renderer
    mb.addBox(1.55f, 0f, 0f, 2.9f, 1.55f, 0.10f, 1f, 1f, 1f)
    return mb.build()
  }

  fun buildZoneFlagMesh(r: Float, g: Float, b: Float): FloatArray {
    val mb = MeshBuilder()
    mb.addCylinder(0f, 4.2f, 0f, 0.10f, 0.14f, 8.4f, 8, 0.75f, 0.77f, 0.80f)
    mb.addBox(1.35f, 7.5f, 0f, 2.5f, 1.4f, 0.10f, r, g, b)
    mb.addCylinder(0f, 0.30f, 0f, 1.3f, 1.5f, 0.6f, 10, 0.45f, 0.44f, 0.40f)
    return mb.build()
  }

  fun buildCloudMesh(): FloatArray {
    val mb = MeshBuilder()
    mb.addTaperedBox(0f, 0f, 0f, 11f, 7f, 8f, 5f, 2.4f, 0.96f, 0.95f, 0.93f)
    mb.addDome(2.4f, 1.1f, 0.4f, 3.6f, 2.1f, 8, 0.99f, 0.98f, 0.96f)
    mb.addDome(-2.6f, 0.8f, -0.4f, 3.0f, 1.7f, 8, 0.95f, 0.94f, 0.92f)
    return mb.build()
  }
}
