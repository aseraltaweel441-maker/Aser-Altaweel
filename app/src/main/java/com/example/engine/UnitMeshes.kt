package com.example.engine

import com.example.data.SquadSoldierClass
import com.example.data.SpyTrait
import com.example.data.TeamFaction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object UnitMeshes {

  fun buildSoldierBodyMesh(team: TeamFaction, soldierClass: SquadSoldierClass): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val uniR = if (isAllies) 0.33f else 0.34f
    val uniG = if (isAllies) 0.42f else 0.37f
    val uniB = if (isAllies) 0.22f else 0.38f
    val helmR = if (isAllies) 0.24f else 0.19f
    val helmG = if (isAllies) 0.31f else 0.21f
    val helmB = if (isAllies) 0.18f else 0.23f
    val gearR = if (isAllies) 0.56f else 0.24f
    val gearG = if (isAllies) 0.50f else 0.24f
    val gearB = if (isAllies) 0.34f else 0.22f

    // Waist / Pelvis & Combat Belt
    mb.addBox(0f, 0.76f, 0f, 0.42f, 0.16f, 0.24f, uniR * 0.88f, uniG * 0.88f, uniB * 0.88f)
    mb.addBox(0f, 0.78f, 0f, 0.44f, 0.08f, 0.27f, 0.20f, 0.16f, 0.12f) // Leather belt
    mb.addBox(0f, 0.78f, 0.14f, 0.09f, 0.07f, 0.03f, 0.78f, 0.64f, 0.24f) // Brass buckle

    // Tunic Chest & Shoulders (sculpted tapered torso + lapel + chest pouches)
    mb.addTaperedBox(0f, 1.08f, 0f, 0.40f, 0.23f, 0.48f, 0.27f, 0.52f, uniR, uniG, uniB)
    // Collar & neck
    mb.addCylinder(0f, 1.38f, 0f, 0.10f, 0.10f, 0.14f, 8, 0.82f, 0.67f, 0.54f)
    // Y-harness webbing straps & ammo pouches
    mb.addBox(-0.12f, 1.08f, 0.14f, 0.07f, 0.50f, 0.04f, gearR, gearG, gearB)
    mb.addBox(0.12f, 1.08f, 0.14f, 0.07f, 0.50f, 0.04f, gearR, gearG, gearB)
    mb.addBox(-0.13f, 0.86f, 0.15f, 0.12f, 0.13f, 0.07f, gearR * 0.9f, gearG * 0.9f, gearB * 0.9f)
    mb.addBox(0.13f, 0.86f, 0.15f, 0.12f, 0.13f, 0.07f, gearR * 0.9f, gearG * 0.9f, gearB * 0.9f)
    // Shoulder insignia patches
    val insR = if (isAllies) 0.24f else 0.78f
    val insG = if (isAllies) 0.54f else 0.22f
    val insB = if (isAllies) 0.92f else 0.22f
    mb.addBox(-0.25f, 1.24f, 0f, 0.04f, 0.10f, 0.10f, insR, insG, insB)
    mb.addBox(0.25f, 1.24f, 0f, 0.04f, 0.10f, 0.10f, insR, insG, insB)

    // Sculpted Head + Jaw + Eyes/Brow + Helmet (M1 dome vs Stahlhelm flared brim)
    mb.addBox(0f, 1.49f, 0.01f, 0.24f, 0.24f, 0.24f, 0.84f, 0.68f, 0.55f) // Face
    mb.addBox(0f, 1.44f, 0.12f, 0.15f, 0.07f, 0.06f, 0.76f, 0.60f, 0.48f) // Chin/jaw
    mb.addBox(-0.06f, 1.52f, 0.13f, 0.05f, 0.03f, 0.02f, 0.14f, 0.12f, 0.10f) // Left eye
    mb.addBox(0.06f, 1.52f, 0.13f, 0.05f, 0.03f, 0.02f, 0.14f, 0.12f, 0.10f) // Right eye
    mb.addBox(0f, 1.47f, 0.14f, 0.04f, 0.05f, 0.04f, 0.80f, 0.63f, 0.50f) // Nose

    // Helmet dome + rim
    mb.addDome(0f, 1.57f, -0.01f, 0.19f, 0.18f, 10, helmR, helmG, helmB)
    if (isAllies) {
      mb.addBox(0f, 1.57f, 0.01f, 0.36f, 0.035f, 0.38f, helmR * 0.92f, helmG * 0.92f, helmB * 0.92f)
      // White tactical helmet band / netting accent
      mb.addBox(0f, 1.61f, -0.01f, 0.33f, 0.03f, 0.33f, 0.42f, 0.46f, 0.34f)
    } else {
      // Axis Stahlhelm neck flare
      mb.addBox(0f, 1.55f, -0.04f, 0.37f, 0.09f, 0.38f, helmR * 0.95f, helmG * 0.95f, helmB * 0.95f)
      mb.addBox(0f, 1.59f, 0.15f, 0.28f, 0.03f, 0.08f, helmR, helmG, helmB)
    }

    // Class Backpack + Bedroll + Canteen
    val (packR, packG, packB) = when (soldierClass) {
      SquadSoldierClass.SNIPER -> Triple(0.24f, 0.36f, 0.18f)
      SquadSoldierClass.HEAVY_MG -> Triple(0.74f, 0.48f, 0.18f)
      SquadSoldierClass.LIGHT_MG -> Triple(0.45f, 0.48f, 0.28f)
      SquadSoldierClass.ENGINEER -> Triple(0.78f, 0.36f, 0.18f)
      SquadSoldierClass.TRENCH_DIGGER -> Triple(0.52f, 0.35f, 0.20f)
      SquadSoldierClass.BARRICADE_BUILDER -> Triple(0.72f, 0.62f, 0.40f)
    }
    mb.addBox(0f, 1.08f, -0.19f, 0.30f, 0.38f, 0.15f, packR, packG, packB)
    mb.addCylinder(0f, 1.29f, -0.20f, 0.07f, 0.07f, 0.32f, 8, gearR, gearG, gearB, axisX = true) // Bedroll
    mb.addCylinder(0.18f, 0.80f, -0.08f, 0.05f, 0.05f, 0.16f, 8, 0.36f, 0.38f, 0.34f) // Canteen

    // Articulated Combat Arms (holding weapon forward)
    // Left support arm
    mb.addBox(-0.26f, 1.18f, 0.06f, 0.12f, 0.26f, 0.12f, uniR, uniG, uniB) // Upper arm
    mb.addBox(-0.14f, 1.03f, 0.22f, 0.11f, 0.11f, 0.28f, uniR * 0.95f, uniG * 0.95f, uniB * 0.95f) // Forearm
    mb.addBox(-0.04f, 1.02f, 0.38f, 0.08f, 0.08f, 0.09f, 0.82f, 0.67f, 0.54f) // Left hand
    // Right trigger arm
    mb.addBox(0.26f, 1.18f, 0.04f, 0.12f, 0.26f, 0.12f, uniR, uniG, uniB) // Upper arm
    mb.addBox(0.20f, 1.04f, 0.18f, 0.11f, 0.11f, 0.24f, uniR * 0.95f, uniG * 0.95f, uniB * 0.95f) // Forearm
    mb.addBox(0.16f, 1.02f, 0.28f, 0.08f, 0.08f, 0.09f, 0.82f, 0.67f, 0.54f) // Right hand

    // High-Detail Weapon / Tool Silhouette
    when (soldierClass) {
      SquadSoldierClass.SNIPER -> {
        mb.addBox(0.12f, 1.03f, 0.36f, 0.065f, 0.09f, 0.64f, 0.42f, 0.24f, 0.12f) // Walnut stock
        mb.addCylinder(0.12f, 1.07f, 0.78f, 0.022f, 0.018f, 0.56f, 8, 0.18f, 0.19f, 0.21f, axisZ = true) // Long barrel
        mb.addCylinder(0.12f, 1.13f, 0.42f, 0.032f, 0.028f, 0.32f, 8, 0.14f, 0.15f, 0.16f, axisZ = true) // Scope
      }
      SquadSoldierClass.HEAVY_MG -> {
        mb.addBox(0.14f, 1.02f, 0.42f, 0.13f, 0.14f, 0.52f, 0.18f, 0.19f, 0.21f) // Receiver
        mb.addCylinder(0.14f, 1.04f, 0.80f, 0.036f, 0.032f, 0.48f, 8, 0.24f, 0.25f, 0.27f, axisZ = true) // Shroud barrel
        mb.addBox(0.02f, 0.98f, 0.44f, 0.14f, 0.14f, 0.16f, 0.32f, 0.38f, 0.20f) // Ammo box
        mb.addBox(0.14f, 0.86f, 0.72f, 0.28f, 0.18f, 0.04f, 0.22f, 0.22f, 0.22f) // Bipod legs
      }
      SquadSoldierClass.TRENCH_DIGGER -> {
        mb.addCylinder(0.16f, 1.04f, 0.38f, 0.026f, 0.026f, 0.78f, 8, 0.54f, 0.36f, 0.20f, axisZ = true) // Handle
        mb.addBox(0.16f, 1.04f, 0.82f, 0.22f, 0.035f, 0.24f, 0.64f, 0.67f, 0.70f) // Spade blade
        mb.addBox(-0.18f, 1.10f, -0.24f, 0.06f, 0.52f, 0.08f, 0.36f, 0.22f, 0.12f) // Slung carbine
      }
      SquadSoldierClass.BARRICADE_BUILDER -> {
        mb.addBox(0.08f, 1.02f, 0.34f, 0.34f, 0.18f, 0.24f, 0.78f, 0.68f, 0.46f) // Sandbag kit
        mb.addBox(-0.18f, 1.10f, -0.24f, 0.06f, 0.52f, 0.08f, 0.36f, 0.22f, 0.12f) // Slung carbine
      }
      else -> {
        mb.addBox(0.12f, 1.02f, 0.34f, 0.065f, 0.09f, 0.52f, 0.40f, 0.24f, 0.13f) // Stock
        mb.addCylinder(0.12f, 1.05f, 0.66f, 0.022f, 0.020f, 0.38f, 8, 0.18f, 0.19f, 0.21f, axisZ = true) // Barrel
        mb.addBox(0.12f, 0.90f, 0.42f, 0.04f, 0.18f, 0.06f, 0.16f, 0.16f, 0.18f) // Magazine
      }
    }
    return mb.build()
  }

  fun buildSoldierLegMesh(team: TeamFaction, bootR: Float? = null, bootG: Float? = null, bootB: Float? = null): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val legR = if (isAllies) 0.29f else 0.30f
    val legG = if (isAllies) 0.37f else 0.33f
    val legB = if (isAllies) 0.19f else 0.34f
    val br = bootR ?: 0.17f
    val bg = bootG ?: 0.13f
    val bb = bootB ?: 0.10f
    // Pivoted around hip (y = 0 -> down to -0.72)
    mb.addTaperedBox(0f, -0.22f, 0f, 0.17f, 0.19f, 0.14f, 0.16f, 0.44f, legR, legG, legB) // Thigh & knee
    mb.addBox(0f, -0.50f, 0f, 0.13f, 0.18f, 0.14f, legR * 0.9f, legG * 0.9f, legB * 0.9f) // Shin gaiter
    mb.addBox(0f, -0.64f, 0.03f, 0.14f, 0.15f, 0.23f, br, bg, bb) // Combat boot
    return mb.build()
  }

  fun buildSpyBodyMesh(apparentTeam: TeamFaction, trait: SpyTrait): FloatArray {
    val mb = MeshBuilder()
    val isAllies = apparentTeam == TeamFaction.ALLIES
    val uniR = if (isAllies) 0.33f else 0.34f
    val uniG = if (isAllies) 0.42f else 0.37f
    val uniB = if (isAllies) 0.22f else 0.38f
    val helmR = if (isAllies) 0.24f else 0.19f
    val helmG = if (isAllies) 0.31f else 0.21f
    val helmB = if (isAllies) 0.18f else 0.23f

    val tR = if (trait == SpyTrait.MISMATCHED_UNIFORM) (if (isAllies) 0.66f else 0.24f) else uniR
    val tG = if (trait == SpyTrait.MISMATCHED_UNIFORM) (if (isAllies) 0.50f else 0.48f) else uniG
    val tB = if (trait == SpyTrait.MISMATCHED_UNIFORM) (if (isAllies) 0.36f else 0.22f) else uniB

    mb.addBox(0f, 0.76f, 0f, 0.42f, 0.16f, 0.24f, tR * 0.88f, tG * 0.88f, tB * 0.88f)
    mb.addBox(0f, 0.78f, 0f, 0.44f, 0.08f, 0.27f, 0.20f, 0.16f, 0.12f)
    mb.addTaperedBox(0f, 1.08f, 0f, 0.40f, 0.23f, 0.48f, 0.27f, 0.52f, tR, tG, tB)
    mb.addCylinder(0f, 1.38f, 0f, 0.10f, 0.10f, 0.14f, 8, 0.82f, 0.67f, 0.54f)
    mb.addBox(0f, 1.49f, 0.01f, 0.24f, 0.24f, 0.24f, 0.84f, 0.68f, 0.55f)
    mb.addDome(0f, 1.57f, -0.01f, 0.19f, 0.18f, 10, helmR, helmG, helmB)
    mb.addBox(0f, 1.57f, 0.01f, 0.36f, 0.04f, 0.38f, helmR * 0.92f, helmG * 0.92f, helmB * 0.92f)

    // Backpack / MISMATCHED_GEAR
    if (trait == SpyTrait.MISMATCHED_GEAR) {
      mb.addBox(0f, 1.12f, -0.22f, 0.38f, 0.52f, 0.22f, 0.72f, 0.20f, 0.20f)
      mb.addCylinder(0.14f, 1.54f, -0.22f, 0.02f, 0.015f, 0.54f, 6, 0.92f, 0.92f, 0.92f)
    } else {
      mb.addBox(0f, 1.08f, -0.19f, 0.30f, 0.38f, 0.15f, 0.45f, 0.48f, 0.28f)
    }

    // EXTRA_ACCESSORY
    if (trait == SpyTrait.EXTRA_ACCESSORY) {
      mb.addBox(-0.27f, 1.12f, 0f, 0.13f, 0.22f, 0.28f, 0.92f, 0.18f, 0.18f)
      mb.addBox(0f, 1.08f, 0.15f, 0.28f, 0.22f, 0.08f, 0.94f, 0.74f, 0.20f)
    }

    // Arms & Weapon
    mb.addBox(-0.26f, 1.18f, 0.06f, 0.12f, 0.26f, 0.12f, tR, tG, tB)
    mb.addBox(-0.14f, 1.03f, 0.22f, 0.11f, 0.11f, 0.28f, tR * 0.95f, tG * 0.95f, tB * 0.95f)
    mb.addBox(0.26f, 1.18f, 0.04f, 0.12f, 0.26f, 0.12f, tR, tG, tB)
    mb.addBox(0.20f, 1.04f, 0.18f, 0.11f, 0.11f, 0.24f, tR * 0.95f, tG * 0.95f, tB * 0.95f)

    if (trait == SpyTrait.ENEMY_WEAPON) {
      mb.addBox(0.14f, 1.03f, 0.38f, 0.08f, 0.11f, 0.64f, 0.76f, 0.18f, 0.16f)
      mb.addCylinder(0.14f, 1.06f, 0.74f, 0.024f, 0.024f, 0.36f, 8, 0.16f, 0.16f, 0.18f, axisZ = true)
      mb.addBox(0.14f, 0.87f, 0.48f, 0.05f, 0.24f, 0.07f, 0.14f, 0.14f, 0.16f)
    } else {
      mb.addBox(0.12f, 1.02f, 0.34f, 0.065f, 0.09f, 0.52f, 0.40f, 0.24f, 0.13f)
      mb.addCylinder(0.12f, 1.05f, 0.66f, 0.022f, 0.020f, 0.38f, 8, 0.18f, 0.19f, 0.21f, axisZ = true)
    }
    return mb.build()
  }

  fun buildEnemyCommanderMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val coatR = if (isAllies) 0.26f else 0.21f
    val coatG = if (isAllies) 0.34f else 0.23f
    val coatB = if (isAllies) 0.19f else 0.27f

    mb.addTaperedBox(0f, 0.72f, 0f, 0.54f, 0.30f, 0.46f, 0.26f, 0.42f, coatR * 0.85f, coatG * 0.85f, coatB * 0.85f) // Long coat skirt
    mb.addTaperedBox(0f, 1.15f, 0f, 0.44f, 0.25f, 0.52f, 0.29f, 0.52f, coatR, coatG, coatB) // Coat chest
    mb.addBox(0f, 0.92f, 0f, 0.48f, 0.08f, 0.29f, 0.18f, 0.14f, 0.10f) // Officer Sam Browne belt
    mb.addBox(-0.28f, 1.41f, 0f, 0.16f, 0.07f, 0.22f, 0.94f, 0.74f, 0.20f) // Gold epaulets
    mb.addBox(0.28f, 1.41f, 0f, 0.16f, 0.07f, 0.22f, 0.94f, 0.74f, 0.20f)
    mb.addBox(0f, 1.56f, 0f, 0.26f, 0.26f, 0.26f, 0.84f, 0.68f, 0.55f) // Head
    mb.addBox(0f, 1.71f, 0.02f, 0.35f, 0.14f, 0.38f, coatR * 0.9f, coatG * 0.9f, coatB * 0.9f) // Officer peaked cap
    mb.addBox(0f, 1.66f, 0.20f, 0.26f, 0.03f, 0.12f, 0.12f, 0.12f, 0.14f) // Cap visor
    mb.addBox(0f, 1.74f, 0.21f, 0.12f, 0.08f, 0.05f, 0.96f, 0.75f, 0.18f) // Crest
    mb.addBox(0.26f, 1.16f, 0.08f, 0.12f, 0.28f, 0.12f, coatR, coatG, coatB)
    mb.addBox(0.22f, 1.10f, 0.36f, 0.07f, 0.09f, 0.50f, 0.18f, 0.18f, 0.20f) // Carbine
    return mb.build()
  }

  fun buildTankHullMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val r = if (isAllies) 0.34f else 0.38f
    val g = if (isAllies) 0.42f else 0.39f
    val b = if (isAllies) 0.23f else 0.34f

    // Heavy left & right track runs + 5 road wheels + drive sprockets each side
    for (side in listOf(-1.35f, 1.35f)) {
      mb.addBox(side, 0.42f, 0f, 0.58f, 0.74f, 4.55f, 0.16f, 0.16f, 0.17f)
      // Side armored track skirt
      mb.addBox(side * 1.04f, 0.78f, 0f, 0.12f, 0.24f, 4.65f, r * 0.88f, g * 0.88f, b * 0.88f)
      for (wIdx in 0..4) {
        val wz = -1.75f + wIdx * 0.88f
        mb.addCylinder(side + (if (side < 0) -0.10f else 0.10f), 0.36f, wz, 0.30f, 0.30f, 0.46f, 10, 0.26f, 0.28f, 0.24f, axisX = true)
        mb.addCylinder(side + (if (side < 0) -0.14f else 0.14f), 0.36f, wz, 0.12f, 0.12f, 0.48f, 8, 0.15f, 0.15f, 0.16f, axisX = true)
      }
      // Front drive sprocket & rear idler
      mb.addCylinder(side, 0.62f, 2.18f, 0.28f, 0.28f, 0.58f, 10, 0.20f, 0.20f, 0.22f, axisX = true)
      mb.addCylinder(side, 0.58f, -2.18f, 0.26f, 0.26f, 0.58f, 10, 0.20f, 0.20f, 0.22f, axisX = true)
    }

    // Main sloped armored chassis
    mb.addTaperedBox(0f, 0.92f, -0.05f, 2.38f, 4.35f, 2.10f, 3.85f, 0.92f, r, g, b)
    // Sloped front glacis armor + driver viewport + hull bow MG
    mb.addTaperedBox(0f, 0.84f, 2.15f, 2.24f, 0.95f, 1.90f, 0.45f, 0.62f, r * 0.95f, g * 0.95f, b * 0.95f)
    mb.addBox(-0.45f, 1.12f, 2.08f, 0.38f, 0.14f, 0.18f, 0.14f, 0.15f, 0.16f) // Driver slit
    mb.addCylinder(0.52f, 0.94f, 2.42f, 0.045f, 0.035f, 0.55f, 6, 0.18f, 0.18f, 0.20f, axisZ = true) // Bow MG
    // Rear engine deck vents & twin exhaust pipes
    mb.addBox(0f, 1.38f, -1.45f, 1.65f, 0.06f, 0.95f, 0.18f, 0.20f, 0.18f)
    mb.addCylinder(-0.62f, 1.04f, -2.28f, 0.09f, 0.09f, 0.52f, 8, 0.24f, 0.20f, 0.18f)
    mb.addCylinder(0.62f, 1.04f, -2.28f, 0.09f, 0.09f, 0.52f, 8, 0.24f, 0.20f, 0.18f)
    // Headlights & team tactical stripe
    mb.addCylinder(-0.85f, 1.24f, 2.02f, 0.10f, 0.10f, 0.14f, 8, 0.95f, 0.90f, 0.65f, axisZ = true)
    mb.addCylinder(0.85f, 1.24f, 2.02f, 0.10f, 0.10f, 0.14f, 8, 0.95f, 0.90f, 0.65f, axisZ = true)
    val sr = if (isAllies) 0.88f else 0.84f
    val sg = if (isAllies) 0.88f else 0.20f
    val sb = if (isAllies) 0.82f else 0.20f
    mb.addBox(0f, 1.40f, -0.6f, 1.35f, 0.04f, 0.28f, sr, sg, sb)
    return mb.build()
  }

  fun buildTankTurretMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val r = if (isAllies) 0.37f else 0.41f
    val g = if (isAllies) 0.45f else 0.42f
    val b = if (isAllies) 0.25f else 0.37f

    // Turret ring & chamfered turret armor
    mb.addCylinder(0f, 1.42f, 0f, 0.96f, 0.96f, 0.18f, 12, r * 0.8f, g * 0.8f, b * 0.8f)
    mb.addTaperedBox(0f, 1.76f, -0.05f, 1.76f, 2.05f, 1.44f, 1.72f, 0.72f, r, g, b)
    // Rear bustle storage rack
    mb.addBox(0f, 1.78f, -1.16f, 1.22f, 0.48f, 0.46f, r * 0.86f, g * 0.86f, b * 0.86f)
    // Commander cupola + hatch + periscope
    mb.addCylinder(-0.36f, 2.22f, -0.30f, 0.32f, 0.29f, 0.28f, 10, r * 0.92f, g * 0.92f, b * 0.92f)
    mb.addCylinder(-0.36f, 2.38f, -0.30f, 0.24f, 0.24f, 0.06f, 10, 0.20f, 0.21f, 0.22f)
    // Gun mantlet + Coaxial MG
    mb.addBox(0f, 1.74f, 0.96f, 0.96f, 0.54f, 0.36f, r * 0.84f, g * 0.84f, b * 0.84f)
    mb.addCylinder(0.28f, 1.74f, 1.32f, 0.035f, 0.03f, 0.55f, 6, 0.16f, 0.16f, 0.18f, axisZ = true)
    // Tapered 75mm/88mm main cannon + fume extractor + muzzle brake
    mb.addCylinder(0f, 1.74f, 2.28f, 0.12f, 0.095f, 2.45f, 10, 0.24f, 0.25f, 0.26f, axisZ = true)
    mb.addCylinder(0f, 1.74f, 1.95f, 0.145f, 0.145f, 0.42f, 10, 0.28f, 0.29f, 0.30f, axisZ = true)
    mb.addBox(0f, 1.74f, 3.56f, 0.28f, 0.22f, 0.24f, 0.18f, 0.19f, 0.20f) // Muzzle brake
    return mb.build()
  }

  fun buildTankRoofMgMesh(team: TeamFaction, withGunner: Boolean): FloatArray {
    val mb = MeshBuilder()
    // Pintle mount post + M2 .50 cal / MG34 heavy roof machine gun (pivoted at 0, 0, 0)
    mb.addCylinder(0f, 0.18f, 0f, 0.045f, 0.055f, 0.36f, 8, 0.18f, 0.19f, 0.21f)
    mb.addBox(0f, 0.36f, 0.12f, 0.13f, 0.13f, 0.48f, 0.16f, 0.17f, 0.19f) // Receiver
    mb.addCylinder(0f, 0.37f, 0.62f, 0.028f, 0.024f, 0.64f, 8, 0.22f, 0.23f, 0.25f, axisZ = true) // Long barrel
    mb.addBox(0.14f, 0.34f, 0.10f, 0.15f, 0.15f, 0.18f, 0.26f, 0.34f, 0.18f) // Ammo box
    if (withGunner) {
      val isAllies = team == TeamFaction.ALLIES
      val uR = if (isAllies) 0.33f else 0.34f
      val uG = if (isAllies) 0.42f else 0.37f
      val uB = if (isAllies) 0.22f else 0.38f
      val hR = if (isAllies) 0.24f else 0.19f
      val hG = if (isAllies) 0.31f else 0.21f
      val hB = if (isAllies) 0.18f else 0.23f
      // 2nd crew gunner leaning out of top cupola holding pintle grips
      mb.addBox(0f, 0.12f, -0.22f, 0.36f, 0.32f, 0.22f, uR, uG, uB)
      mb.addBox(0f, 0.38f, -0.22f, 0.22f, 0.20f, 0.22f, 0.84f, 0.68f, 0.55f)
      mb.addDome(0f, 0.45f, -0.22f, 0.17f, 0.16f, 8, hR, hG, hB)
      mb.addBox(-0.14f, 0.28f, -0.06f, 0.10f, 0.10f, 0.24f, uR, uG, uB)
      mb.addBox(0.14f, 0.28f, -0.06f, 0.10f, 0.10f, 0.24f, uR, uG, uB)
    }
    return mb.build()
  }

  fun buildWarshipMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val hullR = if (isAllies) 0.36f else 0.32f
    val hullG = if (isAllies) 0.43f else 0.35f
    val hullB = if (isAllies) 0.50f else 0.40f

    // Waterline red anti-fouling stripe + main steel hull + flared prow
    mb.addBox(0f, -0.05f, -1.6f, 4.6f, 0.6f, 13.8f, 0.56f, 0.18f, 0.16f)
    mb.addTaperedBox(0f, 0.95f, -2.2f, 4.3f, 13.0f, 4.7f, 13.6f, 1.9f, hullR, hullG, hullB)
    mb.addPrismProw(0f, 0.95f, 4.2f, 2.35f, 1.0f, 6.2f, hullR * 1.05f, hullG * 1.05f, hullB * 1.05f)
    // Teak wooden deck + gunwale rails
    mb.addBox(0f, 1.96f, -1.2f, 4.2f, 0.14f, 14.0f, 0.54f, 0.46f, 0.34f)
    mb.addPrismProw(0f, 1.96f, 4.2f, 2.05f, 0.08f, 5.4f, 0.54f, 0.46f, 0.34f)
    // Multi-tier bridge superstructure + wheelhouse + radar mast
    mb.addBox(0f, 2.85f, 1.4f, 3.1f, 1.7f, 3.8f, hullR * 1.12f, hullG * 1.12f, hullB * 1.12f)
    mb.addBox(0f, 4.10f, 1.8f, 2.3f, 0.9f, 2.4f, hullR * 1.18f, hullG * 1.18f, hullB * 1.18f)
    mb.addBox(0f, 4.25f, 3.05f, 1.8f, 0.25f, 0.15f, 0.14f, 0.22f, 0.28f) // Bridge windows
    mb.addCylinder(0f, 5.8f, 1.4f, 0.12f, 0.06f, 2.6f, 8, 0.72f, 0.74f, 0.76f) // Signal mast
    mb.addBox(0f, 6.8f, 1.4f, 1.5f, 0.25f, 0.14f, 0.85f, 0.85f, 0.88f) // Radar bar
    // Twin angled funnels
    mb.addCylinder(0f, 3.6f, -2.0f, 0.62f, 0.56f, 2.5f, 10, hullR * 0.9f, hullG * 0.9f, hullB * 0.9f)
    mb.addCylinder(0f, 4.85f, -2.0f, 0.58f, 0.58f, 0.35f, 10, 0.14f, 0.14f, 0.16f)
    mb.addCylinder(0f, 3.4f, -4.5f, 0.56f, 0.52f, 2.2f, 10, hullR * 0.9f, hullG * 0.9f, hullB * 0.9f)
    mb.addCylinder(0f, 4.5f, -4.5f, 0.54f, 0.54f, 0.32f, 10, 0.14f, 0.14f, 0.16f)
    // Fore & Aft Twin Naval Turrets
    mb.addBox(0f, 2.48f, 5.1f, 1.65f, 0.92f, 1.75f, 0.28f, 0.31f, 0.36f)
    mb.addCylinder(-0.26f, 2.58f, 6.7f, 0.09f, 0.08f, 2.4f, 8, 0.18f, 0.19f, 0.21f, axisZ = true)
    mb.addCylinder(0.26f, 2.58f, 6.7f, 0.09f, 0.08f, 2.4f, 8, 0.18f, 0.19f, 0.21f, axisZ = true)
    mb.addBox(0f, 2.48f, -6.9f, 1.65f, 0.92f, 1.75f, 0.28f, 0.31f, 0.36f)
    mb.addCylinder(-0.26f, 2.58f, -8.5f, 0.09f, 0.08f, 2.2f, 8, 0.18f, 0.19f, 0.21f, axisZ = true)
    mb.addCylinder(0.26f, 2.58f, -8.5f, 0.09f, 0.08f, 2.2f, 8, 0.18f, 0.19f, 0.21f, axisZ = true)
    // Lifeboats on port/starboard davits
    mb.addBox(-2.2f, 2.55f, -0.5f, 0.45f, 0.38f, 1.8f, 0.88f, 0.85f, 0.78f)
    mb.addBox(2.2f, 2.55f, -0.5f, 0.45f, 0.38f, 1.8f, 0.88f, 0.85f, 0.78f)
    // Team pennant band
    val br = if (isAllies) 0.22f else 0.88f
    val bg = if (isAllies) 0.56f else 0.20f
    val bb = if (isAllies) 0.95f else 0.20f
    mb.addBox(0f, 4.65f, 1.8f, 1.6f, 0.28f, 0.5f, br, bg, bb)
    return mb.build()
  }

  fun buildPlaneBodyMesh(team: TeamFaction): FloatArray {
    val mb = MeshBuilder()
    val isAllies = team == TeamFaction.ALLIES
    val r = if (isAllies) 0.30f else 0.44f
    val g = if (isAllies) 0.44f else 0.43f
    val b = if (isAllies) 0.28f else 0.39f
    val bellyR = if (isAllies) 0.62f else 0.58f
    val bellyG = if (isAllies) 0.68f else 0.64f
    val bellyB = if (isAllies) 0.68f else 0.66f

    // Sleek tapered WWII Fighter Fuselage (nose cowling -> cockpit -> tailcone)
    mb.addCylinder(0f, 0f, 2.05f, 0.48f, 0.40f, 1.45f, 12, r * 0.96f, g * 0.96f, b * 0.96f, axisZ = true)
    mb.addCylinder(0f, 0f, 0.40f, 0.46f, 0.48f, 1.95f, 12, r, g, b, axisZ = true)
    mb.addCylinder(0f, 0.04f, -1.45f, 0.24f, 0.45f, 1.90f, 12, r * 0.95f, g * 0.95f, b * 0.95f, axisZ = true)
    // Belly radiator scoop
    mb.addBox(0f, -0.46f, 0.1f, 0.42f, 0.22f, 1.1f, bellyR, bellyG, bellyB)
    // Exhaust manifolds along nose sides
    for (i in 0..2) {
      val ez = 1.6f + i * 0.34f
      mb.addBox(-0.46f, 0.05f, ez, 0.10f, 0.08f, 0.22f, 0.26f, 0.20f, 0.18f)
      mb.addBox(0.46f, 0.05f, ez, 0.10f, 0.08f, 0.22f, 0.26f, 0.20f, 0.18f)
    }

    // Framed Glass Cockpit Canopy + Pilot Helmet inside
    mb.addDome(0f, 0.42f, 0.35f, 0.34f, 0.36f, 10, 0.56f, 0.80f, 0.94f)
    mb.addBox(0f, 0.44f, 0.30f, 0.50f, 0.38f, 1.15f, 0.48f, 0.72f, 0.88f)
    mb.addBox(0f, 0.42f, 0.35f, 0.18f, 0.22f, 0.20f, 0.28f, 0.20f, 0.14f) // Pilot leather cap
    mb.addBox(0f, 0.62f, 0.55f, 0.44f, 0.05f, 0.08f, 0.18f, 0.20f, 0.18f) // Canopy frame bow

    // Swept Main Wings with Dihedral & Insignia + Wing Cannons + Underwing Bomb
    mb.addWingPair(span = 8.4f, chordRoot = 1.75f, chordTip = 0.88f, zPos = 0.65f, dihedral = 0.28f, r = r * 1.06f, g = g * 1.06f, b = b * 1.06f)
    // Wing Roundels / Crosses
    val ir = if (isAllies) 0.22f else 0.88f
    val ig = if (isAllies) 0.52f else 0.20f
    val ib = if (isAllies) 0.94f else 0.20f
    mb.addBox(-2.6f, 0.19f, 0.62f, 0.72f, 0.04f, 0.72f, ir, ig, ib)
    mb.addBox(2.6f, 0.19f, 0.62f, 0.72f, 0.04f, 0.72f, ir, ig, ib)
    // Wing 20mm cannons
    mb.addCylinder(-1.65f, 0.04f, 1.65f, 0.04f, 0.03f, 0.85f, 6, 0.16f, 0.16f, 0.18f, axisZ = true)
    mb.addCylinder(1.65f, 0.04f, 1.65f, 0.04f, 0.03f, 0.85f, 6, 0.16f, 0.16f, 0.18f, axisZ = true)
    // Belly bomb rack & 250kg bomb
    mb.addCylinder(0f, -0.58f, 0.70f, 0.16f, 0.12f, 1.15f, 8, 0.22f, 0.26f, 0.20f, axisZ = true)

    // Horizontal & Vertical Tail Stabilizers
    mb.addWingPair(span = 3.0f, chordRoot = 0.85f, chordTip = 0.45f, zPos = -2.15f, dihedral = 0.04f, r = r, g = g, b = b)
    mb.addTaperedBox(0f, 0.62f, -2.15f, 0.13f, 0.96f, 0.09f, 0.55f, 1.12f, ir, ig, ib)

    // Spinner Cone (brass/yellow fighter nose)
    mb.addCylinder(0f, 0f, 2.95f, 0.06f, 0.36f, 0.55f, 12, 0.92f, 0.72f, 0.20f, axisZ = true)
    return mb.build()
  }

  fun buildPlanePropMesh(): FloatArray {
    val mb = MeshBuilder()
    // 3-blade steel propeller centered at Z = 0
    for (i in 0 until 3) {
      val ang = i * (2.0 * PI / 3.0)
      val cx = (cos(ang) * 0.55).toFloat()
      val cy = (sin(ang) * 0.55).toFloat()
      mb.addBox(cx, cy, 0f, 0.16f, 1.05f, 0.05f, 0.18f, 0.19f, 0.21f)
      val tx = (cos(ang) * 1.02).toFloat()
      val ty = (sin(ang) * 1.02).toFloat()
      mb.addBox(tx, ty, 0f, 0.14f, 0.16f, 0.05f, 0.94f, 0.78f, 0.18f) // Yellow blade tip
    }
    // Translucent-style blur cross ring
    mb.addBox(0f, 0f, -0.02f, 2.0f, 0.08f, 0.02f, 0.42f, 0.44f, 0.46f)
    mb.addBox(0f, 0f, -0.02f, 0.08f, 2.0f, 0.02f, 0.42f, 0.44f, 0.46f)
    return mb.build()
  }
}
