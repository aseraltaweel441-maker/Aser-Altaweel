package com.example.engine

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
  operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
  operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
  operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
  fun length(): Float = sqrt(x * x + y * y + z * z)
  fun length2D(): Float = sqrt(x * x + z * z)
  fun normalized(): Vec3 {
    val l = length()
    return if (l > 0.0001f) Vec3(x / l, y / l, z / l) else Vec3(0f, 0f, 1f)
  }
}

fun degToRad(deg: Float): Float = (deg * Math.PI / 180.0).toFloat()

fun radToDeg(rad: Float): Float = (rad * 180.0 / Math.PI).toFloat()

fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

fun wrapAngleDeg(deg: Float): Float {
  var d = deg % 360f
  if (d > 180f) d -= 360f
  if (d < -180f) d += 360f
  return d
}

fun forwardFromYawPitch(yawDeg: Float, pitchDeg: Float): Vec3 {
  val yRad = degToRad(yawDeg)
  val pRad = degToRad(pitchDeg)
  val cosP = cos(pRad)
  return Vec3(
    x = sin(yRad) * cosP,
    y = sin(pRad),
    z = cos(yRad) * cosP
  ).normalized()
}

fun raySphereHit(
  origin: Vec3,
  dir: Vec3,
  center: Vec3,
  radius: Float,
  maxDist: Float,
): Float? {
  val oc = origin - center
  val b = oc.x * dir.x + oc.y * dir.y + oc.z * dir.z
  val c = (oc.x * oc.x + oc.y * oc.y + oc.z * oc.z) - radius * radius
  val disc = b * b - c
  if (disc < 0f) return null
  val t = -b - sqrt(disc)
  if (t in 0f..maxDist) return t
  return null
}

class TerrainMap(
  val gridSize: Int = 60,
  val cellSize: Float = 3.0f,
) {
  val halfWorld: Float = (gridSize * cellSize) / 2f
  private val baseHeights = FloatArray((gridSize + 1) * (gridSize + 1))
  val trenchGrid = BooleanArray(gridSize * gridSize)
  @Volatile
  var meshDirty: Boolean = true

  init {
    generateCoastalTheatre()
  }

  private fun idxV(vx: Int, vz: Int): Int = vz * (gridSize + 1) + vx
  private fun idxC(cx: Int, cz: Int): Int = cz * gridSize + cx

  private fun generateCoastalTheatre() {
    for (vz in 0..gridSize) {
      val wz = -halfWorld + vz * cellSize
      for (vx in 0..gridSize) {
        val wx = -halfWorld + vx * cellSize
        val h = when {
          wz < -14f -> {
            // Sea floor sloping down
            -4.2f + ((wz + 90f) / 76f).coerceIn(0f, 1f) * 3.0f
          }
          wz < 6f -> {
            // Sandy beachhead rising gently from waterline
            val t = (wz + 14f) / 20f
            -1.2f + t * 3.2f + sin(wx * 0.08f) * 0.25f
          }
          else -> {
            // Rolling WW2 coastal ridges & hills
            val hillA = expPeak(wx, wz, -28f, 18f, 22f, 2.2f)
            val hillB = expPeak(wx, wz, 0f, 34f, 24f, 3.6f)
            val hillC = expPeak(wx, wz, 28f, 44f, 22f, 4.4f)
            val ridge = sin(wx * 0.06f) * cos(wz * 0.055f) * 1.4f
            2.1f + ((wz - 6f) / 80f) * 2.8f + hillA + hillB + hillC + ridge
          }
        }
        baseHeights[idxV(vx, vz)] = h
      }
    }

    // Carve initial WW2 coastal trench lines near Zone A, Zone B, Zone C
    for (gx in 18..42) {
      if (gx % 2 == 0 || gx in 24..36) {
        carveInitialTrenchCell(gx, 36) // Forward coastal trench line
        carveInitialTrenchCell(gx, 42) // Mid-ridge trench line
      }
    }
    for (gx in 15..25) carveInitialTrenchCell(gx, 33)
    for (gx in 35..46) carveInitialTrenchCell(gx, 46)
    meshDirty = true
  }

  private fun expPeak(x: Float, z: Float, cx: Float, cz: Float, rad: Float, amp: Float): Float {
    val dx = x - cx
    val dz = z - cz
    val d2 = (dx * dx + dz * dz) / (rad * rad)
    return if (d2 > 3f) 0f else amp * kotlin.math.exp(-d2)
  }

  private fun carveInitialTrenchCell(cx: Int, cz: Int) {
    if (cx in 1 until gridSize - 1 && cz in 1 until gridSize - 1) {
      trenchGrid[idxC(cx, cz)] = true
    }
  }

  fun worldToCellX(wx: Float): Int =
    floor((wx + halfWorld) / cellSize).toInt().coerceIn(0, gridSize - 1)

  fun worldToCellZ(wz: Float): Int =
    floor((wz + halfWorld) / cellSize).toInt().coerceIn(0, gridSize - 1)

  fun cellCenterX(cx: Int): Float = -halfWorld + (cx + 0.5f) * cellSize
  fun cellCenterZ(cz: Int): Float = -halfWorld + (cz + 0.5f) * cellSize

  fun isTrenchAtWorld(wx: Float, wz: Float): Boolean {
    val cx = worldToCellX(wx)
    val cz = worldToCellZ(wz)
    return trenchGrid[idxC(cx, cz)]
  }

  fun isLandAtWorld(wx: Float, wz: Float): Boolean = getBaseHeightAt(wx, wz) > 0.25f

  fun digTrenchAtWorld(wx: Float, wz: Float): Pair<Int, Int>? {
    if (wz < -4f) return null // Cannot dig trench in the sea
    val cx = worldToCellX(wx).coerceIn(1, gridSize - 2)
    val cz = worldToCellZ(wz).coerceIn(1, gridSize - 2)
    val idx = idxC(cx, cz)
    if (!trenchGrid[idx]) {
      trenchGrid[idx] = true
      meshDirty = true
    }
    return cx to cz
  }

  fun digTrenchAtCell(cx: Int, cz: Int) {
    if (cx in 1 until gridSize - 1 && cz in 1 until gridSize - 1) {
      val idx = idxC(cx, cz)
      if (!trenchGrid[idx]) {
        trenchGrid[idx] = true
        meshDirty = true
      }
    }
  }

  fun getVertexHeight(vx: Int, vz: Int): Float {
    val cVx = vx.coerceIn(0, gridSize)
    val cVz = vz.coerceIn(0, gridSize)
    var h = baseHeights[idxV(cVx, cVz)]
    // Lower vertex if adjacent to any dug trench cell
    var nearTrench = false
    for (dz in -1..0) {
      for (dx in -1..0) {
        val cx = cVx + dx
        val cz = cVz + dz
        if (cx in 0 until gridSize && cz in 0 until gridSize && trenchGrid[idxC(cx, cz)]) {
          nearTrench = true
        }
      }
    }
    if (nearTrench) h -= 1.32f
    return h
  }

  fun getBaseHeightAt(wx: Float, wz: Float): Float {
    val fx = ((wx + halfWorld) / cellSize).coerceIn(0f, gridSize - 0.001f)
    val fz = ((wz + halfWorld) / cellSize).coerceIn(0f, gridSize - 0.001f)
    val vx0 = fx.toInt()
    val vz0 = fz.toInt()
    val tx = fx - vx0
    val tz = fz - vz0
    val h00 = baseHeights[idxV(vx0, vz0)]
    val h10 = baseHeights[idxV(vx0 + 1, vz0)]
    val h01 = baseHeights[idxV(vx0, vz0 + 1)]
    val h11 = baseHeights[idxV(vx0 + 1, vz0 + 1)]
    return lerp(lerp(h00, h10, tx), lerp(h01, h11, tx), tz)
  }

  fun getHeightAt(wx: Float, wz: Float): Float {
    val base = getBaseHeightAt(wx, wz)
    return if (isTrenchAtWorld(wx, wz)) base - 1.32f else base
  }
}
