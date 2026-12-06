package com.example

import com.example.data.CaptureZoneId
import com.example.data.CombatRole
import com.example.data.SquadOrderType
import com.example.data.SquadSoldierClass
import com.example.data.TeamFaction
import com.example.engine.BattleSimulation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun squadAndCombinedArmsSimulation_initializesAndExecutesOrders() {
    val sim = BattleSimulation(
      playerTeam = TeamFaction.ALLIES,
      playerRole = CombatRole.INFANTRY,
      isHost = true
    )

    // Verify 10-soldier player squad + 10-soldier enemy squad + tanks + ships + planes
    val playerSquad = sim.soldiers.filter { it.isPlayerSquad }
    assertEquals(10, playerSquad.size)
    assertEquals(2, playerSquad.count { it.soldierClass == SquadSoldierClass.SNIPER })
    assertEquals(2, playerSquad.count { it.soldierClass == SquadSoldierClass.HEAVY_MG })
    assertEquals(2, playerSquad.count { it.soldierClass == SquadSoldierClass.LIGHT_MG })
    assertEquals(2, playerSquad.count { it.soldierClass == SquadSoldierClass.ENGINEER })
    assertEquals(1, playerSquad.count { it.soldierClass == SquadSoldierClass.TRENCH_DIGGER })
    assertEquals(1, playerSquad.count { it.soldierClass == SquadSoldierClass.BARRICADE_BUILDER })
    assertTrue(sim.tanks.isNotEmpty())
    assertTrue(sim.ships.isNotEmpty())
    assertTrue(sim.planes.isNotEmpty())

    // Issue Attack Zone B order
    sim.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.B)
    assertEquals(SquadOrderType.ATTACK_ZONE, sim.currentOrder)
    assertEquals(CaptureZoneId.B, sim.currentOrderZone)

    // Verify trench digging lowers terrain elevation
    val baseBefore = sim.terrain.getHeightAt(12f, 22f)
    val cell = sim.terrain.digTrenchAtWorld(12f, 22f)
    assertTrue(cell != null)
    val heightAfter = sim.terrain.getHeightAt(12f, 22f)
    assertTrue(heightAfter < baseBefore - 1.0f)

    // Step simulation cleanly
    sim.step(0.016f)
    assertTrue(sim.hudSnapshot.squadMembers.size == 10)

    // Verify Enemy Commander and disguised Spy are present
    val enemyCommander = sim.soldiers.firstOrNull { it.isEnemyCommander && it.alive }
    assertTrue(enemyCommander != null)
    val spy = sim.soldiers.firstOrNull { it.isSpy && it.alive }
    assertTrue(spy != null)
    assertTrue(spy?.spyTrait != null)

    // Issue Defend Zone A and Attack Enemy Commander orders
    sim.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.A)
    assertEquals(SquadOrderType.DEFEND_ZONE, sim.currentOrder)
    assertEquals(CaptureZoneId.A, sim.currentOrderZone)

    sim.issueSquadOrder(SquadOrderType.ATTACK_ENEMY_COMMANDER)
    assertEquals(SquadOrderType.ATTACK_ENEMY_COMMANDER, sim.currentOrder)

    // Verify player can shoot and eliminate a disguised spy
    val targetSpy = spy!!
    sim.playerPos = targetSpy.pos - com.example.engine.Vec3(0f, 0f, 3f)
    sim.playerYaw = 0f
    sim.playerPitch = 0f
    val killsBefore = sim.spiesEliminated
    targetSpy.hp = 10
    sim.projectiles.add(
      com.example.engine.ProjectileEntity(
        team = TeamFaction.ALLIES,
        fromPlayer = true,
        pos = targetSpy.pos + com.example.engine.Vec3(0f, 1.0f, 0f),
        vel = com.example.engine.Vec3(0f, 0f, 1f),
        damage = 50,
        explosiveRadius = 0f,
        gravity = 0f,
        life = 1f,
      )
    )
    sim.step(0.016f)
    assertEquals(killsBefore + 1, sim.spiesEliminated)

    // Verify sound effects & Arabic voice callouts trigger on orders, casualties, and victory
    val triggeredVoices = mutableListOf<com.example.engine.BattleVoiceLine>()
    val triggeredSfx = mutableListOf<com.example.engine.BattleSoundEffect>()
    val audioSim = BattleSimulation(
      playerTeam = TeamFaction.ALLIES,
      playerRole = CombatRole.INFANTRY,
      onSoundEffect = { sfx, _ -> triggeredSfx.add(sfx) },
      onVoiceLine = { line -> triggeredVoices.add(line) },
    )
    audioSim.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.B)
    audioSim.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.A)
    assertTrue(com.example.engine.BattleVoiceLine.ORDER_ATTACK in triggeredVoices)
    assertTrue(com.example.engine.BattleVoiceLine.ORDER_DEFEND in triggeredVoices)

    // Simulate squadmate falling
    val allyMate = audioSim.soldiers.first { it.isPlayerSquad && it.alive }
    allyMate.hp = 5
    audioSim.projectiles.add(
      com.example.engine.ProjectileEntity(
        team = TeamFaction.AXIS,
        fromPlayer = false,
        pos = allyMate.pos + com.example.engine.Vec3(0f, 1.0f, 0f),
        vel = com.example.engine.Vec3(0f, 0f, 1f),
        damage = 40,
        explosiveRadius = 0f,
        gravity = 0f,
        life = 1f,
      )
    )
    audioSim.step(0.016f)
    assertTrue(com.example.engine.BattleVoiceLine.SQUAD_MAN_DOWN in triggeredVoices)

    // Verify sensitivity, gyroscope modes, and custom HUD layout positions
    val baseSettings = com.example.data.ControlSettings(
      lookSensitivity = 2.0f,
      scopeSensitivity = 0.5f,
      gyroMode = com.example.data.GyroMode.SCOPE_ONLY,
      gyroSensitivity = 1.5f,
      invertGyroY = false,
    )
    audioSim.applyControlSettings(baseSettings)
    val yawBefore = audioSim.playerYaw
    audioSim.isScoped = false
    audioSim.addGyroDelta(0.2f, 0.1f) // Should be ignored in SCOPE_ONLY when unscoped
    assertEquals(yawBefore, audioSim.playerYaw, 0.001f)

    audioSim.isScoped = true
    audioSim.addGyroDelta(0.2f, 0.1f) // Active when scoped
    assertTrue(audioSim.playerYaw != yawBefore)

    val moved = baseSettings.withPosition(com.example.data.HudControlId.FIRE, 0.25f, 0.45f)
    assertEquals(0.25f, moved.firePos.xFrac, 0.001f)
    assertEquals(0.45f, moved.firePos.yFrac, 0.001f)
    val reset = moved.withDefaultLayout()
    assertEquals(com.example.data.HudControlId.FIRE.defaultX, reset.firePos.xFrac, 0.001f)
  }

  @Test
  fun allCombatRolesAndMultiplayerSync_workWithoutErrors() {
    for (role in CombatRole.entries) {
      val sim = BattleSimulation(
        playerTeam = TeamFaction.AXIS,
        playerRole = role,
        isHost = false
      )
      sim.inputMoveX = 0.5f
      sim.inputMoveY = 1.0f
      sim.inputFiring = true
      sim.step(0.05f)
      assertTrue(sim.roleWeapons.isNotEmpty())
      sim.cycleWeapon()
      sim.toggleScope()
      assertTrue(sim.hudSnapshot.minimapBlips.isNotEmpty())
    }

    // Gyro ALWAYS_ON + invertY and OFF
    val voices = mutableListOf<com.example.engine.BattleVoiceLine>()
    val sim = BattleSimulation(
      playerTeam = TeamFaction.ALLIES,
      playerRole = CombatRole.INFANTRY,
      onVoiceLine = { voices.add(it) }
    )
    sim.applyControlSettings(
      com.example.data.ControlSettings(
        gyroMode = com.example.data.GyroMode.ALWAYS_ON,
        gyroSensitivity = 2.0f,
        invertGyroY = true,
      )
    )
    val startYaw = sim.playerYaw
    val startPitch = sim.playerPitch
    sim.addGyroDelta(0.15f, 0.1f)
    assertTrue(sim.playerYaw != startYaw)
    assertTrue(sim.playerPitch < startPitch) // inverted Y

    sim.applyControlSettings(com.example.data.ControlSettings(gyroMode = com.example.data.GyroMode.OFF))
    val lockedYaw = sim.playerYaw
    sim.addGyroDelta(0.3f, 0.2f)
    assertEquals(lockedYaw, sim.playerYaw, 0.0001f)

    // Remote participants and fortifications sync
    sim.applyRemoteParticipants(
      listOf(
        com.example.data.MatchParticipant(
          id = "remote_1",
          userId = "remote_1",
          callsign = "AllyTank",
          team = TeamFaction.ALLIES.name,
          role = CombatRole.TANK.name,
          posX = 12.0,
          posY = 2.5,
          posZ = 20.0,
          yaw = 45.0,
          hp = 400L,
          alive = true,
        )
      ),
      localUid = "local_user"
    )
    assertEquals(1, sim.remotePlayers.size)

    sim.applyRemoteFortifications(
      listOf(
        com.example.data.Fortification(
          id = "remote_trench_1",
          userId = "remote_1",
          team = TeamFaction.ALLIES.name,
          fortType = "TRENCH",
          gridX = 25L,
          gridZ = 35L,
        )
      )
    )
    assertTrue(sim.terrain.isTrenchAtWorld(sim.terrain.cellCenterX(25), sim.terrain.cellCenterZ(35)))

    // Victory trigger when enemy commander drops final tickets
    sim.axisTickets = 10
    val cmd = sim.soldiers.first { it.isEnemyCommander }
    cmd.hp = 5
    sim.projectiles.add(
      com.example.engine.ProjectileEntity(
        team = TeamFaction.ALLIES,
        fromPlayer = true,
        pos = cmd.pos + com.example.engine.Vec3(0f, 1.0f, 0f),
        vel = com.example.engine.Vec3(0f, 0f, 1f),
        damage = 40,
        explosiveRadius = 0f,
        gravity = 0f,
        life = 1f,
      )
    )
    sim.step(0.016f)
    assertTrue(sim.matchOver)
    assertEquals("ALLIES", sim.winnerTeam)
    assertTrue(com.example.engine.BattleVoiceLine.VICTORY in voices)
  }
}
