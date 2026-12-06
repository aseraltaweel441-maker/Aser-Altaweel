package com.example.engine

import com.example.data.CaptureZoneId
import com.example.data.CombatRole
import com.example.data.ControlSettings
import com.example.data.DeploymentSpawnPoint
import com.example.data.Fortification
import com.example.data.GyroMode
import com.example.data.MatchParticipant
import com.example.data.SquadOrderType
import com.example.data.SquadSoldierClass
import com.example.data.SpyTrait
import com.example.data.TeamFaction
import com.example.data.WeaponType
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class BattleSimulation(
  val playerTeam: TeamFaction,
  val playerRole: CombatRole,
  val isHost: Boolean = true,
  val aiCountPerTeam: Int = 10,
  private val initialSpawnX: Float? = null,
  private val initialSpawnZ: Float? = null,
  private val initialSpawnYaw: Float? = null,
  private val onFortificationCreated: (fortType: String, gridX: Int, gridZ: Int, yaw: Float) -> Unit = { _, _, _, _ -> },
  private val onTacticalOrderIssued: (SquadOrderType, CaptureZoneId, Float, Float) -> Unit = { _, _, _, _ -> },
  private val onSoundEffect: (BattleSoundEffect, Float) -> Unit = { _, _ -> },
  private val onVoiceLine: (BattleVoiceLine) -> Unit = {},
) {
  val terrain = TerrainMap()
  val soldiers = CopyOnWriteArrayList<SoldierEntity>()
  val tanks = CopyOnWriteArrayList<TankEntity>()
  val ships = CopyOnWriteArrayList<ShipEntity>()
  val planes = CopyOnWriteArrayList<PlaneEntity>()
  val barricades = CopyOnWriteArrayList<BarricadeEntity>()
  val projectiles = CopyOnWriteArrayList<ProjectileEntity>()
  val explosions = CopyOnWriteArrayList<ExplosionEntity>()
  val particles = CopyOnWriteArrayList<ParticleEntity>()
  val remotePlayers = CopyOnWriteArrayList<RemotePlayerEntity>()
  val vehicleState = PlayerVehicleState(playerTeam)

  val captureZones = listOf(
    CaptureZoneState(CaptureZoneId.A),
    CaptureZoneState(CaptureZoneId.B),
    CaptureZoneState(CaptureZoneId.C),
  )

  // Player state
  var playerPos = Vec3(0f, 3f, 6f)
  var playerYaw = if (playerTeam == TeamFaction.ALLIES) 0f else 180f
  var playerPitch = 0f
  var playerHp = maxHpForRole(playerRole)
  var playerMaxHp = maxHpForRole(playerRole)
  var playerAlive = true
  var playerRespawnTimer = 0f
  var playerFireCooldown = 0f
  var playerBombCooldown = 0f
  var crouching = false
  var isScoped = false
  var recoilOffset = 0f
  var walkCycle = 0f
  var elapsedTime = 0f
  var playerMuzzleFlashTimer = 0f

  // Input controls mutated from Compose UI thread
  @Volatile var inputMoveX = 0f
  @Volatile var inputMoveY = 0f
  @Volatile var inputFiring = false

  // Player look sensitivity & gyroscope settings
  @Volatile var lookSensitivity = 1.0f
  @Volatile var scopeSensitivity = 0.7f
  @Volatile var gyroMode = GyroMode.SCOPE_ONLY
  @Volatile var gyroSensitivity = 1.0f
  @Volatile var invertGyroY = false

  // Weapons list for active role
  val roleWeapons: List<WeaponType> = when (playerRole) {
    CombatRole.INFANTRY -> listOf(
      WeaponType.ASSAULT_SMG,
      WeaponType.SNIPER_RIFLE,
      WeaponType.HEAVY_MG,
      WeaponType.AT_ROCKET,
      WeaponType.TRENCH_SHOVEL,
      WeaponType.BARRICADE_KIT,
    )
    CombatRole.TANK -> listOf(WeaponType.TANK_CANNON, WeaponType.TANK_COAX_MG)
    CombatRole.NAVY -> listOf(WeaponType.NAVAL_BATTERY, WeaponType.NAVAL_AA_GUN)
    CombatRole.AIR -> listOf(WeaponType.AIR_AUTOCANNON, WeaponType.AIR_BOMB)
  }

  @Volatile var weaponIndex = 0
  val activeWeapon: WeaponType get() = roleWeapons[weaponIndex % roleWeapons.size]

  // Match stats
  var kills = 0
  var spiesEliminated = 0
  var trenchesDug = 0
  var barricadesBuilt = 0
  var alliesTickets = 250
  var axisTickets = 250
  var matchOver = false
  var winnerTeam = "NONE"

  var currentOrder = SquadOrderType.FOLLOW_ME
  var currentOrderZone = CaptureZoneId.NONE
  private var orderNotice = "الفرقة جاهزة لتلقي أوامرك أيها القائد"
  private var orderNoticeTimer = 4.0f
  private var spySpawnTimer = 24f
  private var spyIdCounter = 1
  private var hitMarkerTimer = 0f
  private var damageFlashTimer = 0f
  private var ticketBleedTimer = 0f

  private val appliedFortIds = HashSet<String>()
  var mountedTankId: String? = null
    private set

  @Volatile
  var hudSnapshot = HudSnapshot()
    private set

  init {
    spawnPlayerAtBase()
    spawnCombinedArmsWorld()
    publishHudSnapshot()
  }

  private fun maxHpForRole(role: CombatRole): Int = when (role) {
    CombatRole.INFANTRY -> 120
    CombatRole.TANK -> 520
    CombatRole.NAVY -> 950
    CombatRole.AIR -> 280
  }

  private fun spawnPlayerAtBase() {
    val defaultSpawn = DeploymentSpawnPoint.optionsFor(playerTeam, playerRole).first()
    val sx = initialSpawnX ?: defaultSpawn.worldX
    val sz = initialSpawnZ ?: defaultSpawn.worldZ
    val syaw = initialSpawnYaw ?: defaultSpawn.initialYaw

    playerPos = when (playerRole) {
      CombatRole.INFANTRY -> Vec3(sx, terrain.getHeightAt(sx, sz), sz)
      CombatRole.TANK -> Vec3(sx, terrain.getBaseHeightAt(sx, sz), sz)
      CombatRole.NAVY -> Vec3(sx, 0f, sz)
      CombatRole.AIR -> Vec3(sx, max(0f, terrain.getBaseHeightAt(sx, sz)) + 0.58f, sz)
    }
    playerYaw = syaw
    playerPitch = 0f
    vehicleState.reset(playerTeam, spawnYaw = syaw)
    mountedTankId = null
    playerMaxHp = maxHpForRole(playerRole)
    playerHp = playerMaxHp
    playerAlive = true
  }

  private fun spawnCombinedArmsWorld() {
    val perTeamCount = aiCountPerTeam.coerceIn(4, 24)
    val squadClasses = listOf(
      SquadSoldierClass.SNIPER,
      SquadSoldierClass.SNIPER,
      SquadSoldierClass.HEAVY_MG,
      SquadSoldierClass.HEAVY_MG,
      SquadSoldierClass.LIGHT_MG,
      SquadSoldierClass.LIGHT_MG,
      SquadSoldierClass.ENGINEER,
      SquadSoldierClass.ENGINEER,
      SquadSoldierClass.TRENCH_DIGGER,
      SquadSoldierClass.BARRICADE_BUILDER,
    )

    // 1. Friendly AI Soldiers (configurable count per team)
    val baseZ = if (playerTeam == TeamFaction.ALLIES) 10f else 60f
    for (idx in 0 until perTeamCount) {
      val sClass = squadClasses[idx % squadClasses.size]
      val col = (idx % 6) - 2
      val row = idx / 6
      val ox = col * 3.1f + (if (idx >= 10) (idx % 3 - 1) * 1.4f else 0f)
      val oz = if (playerTeam == TeamFaction.ALLIES) row * -2.8f else row * 2.8f
      val sx = ox.coerceIn(-76f, 76f)
      val sz = (baseZ + oz).coerceIn(2f, 78f)
      soldiers.add(
        SoldierEntity(
          id = "p_sq_$idx",
          team = playerTeam,
          soldierClass = sClass,
          isPlayerSquad = idx < 10,
          pos = Vec3(sx, terrain.getHeightAt(sx, sz), sz),
          yaw = if (playerTeam == TeamFaction.ALLIES) 0f else 180f,
          maxHp = if (sClass == SquadSoldierClass.HEAVY_MG) 130 else 100,
          hp = if (sClass == SquadSoldierClass.HEAVY_MG) 130 else 100,
          activeOrder = if (idx < 10) SquadOrderType.FOLLOW_ME else SquadOrderType.ATTACK_ZONE,
          orderTarget = Vec3(CaptureZoneId.entries[1 + (idx % 3)].worldX, 0f, CaptureZoneId.entries[1 + (idx % 3)].worldZ),
          formationOffset = Vec3(ox, 0f, oz),
        )
      )
    }

    // 2. Enemy AI Soldiers (same configurable count per team)
    val enemyTeam = playerTeam.opposite()
    val enemyZ = if (enemyTeam == TeamFaction.ALLIES) 10f else 60f
    for (idx in 0 until perTeamCount) {
      val sClass = squadClasses[idx % squadClasses.size]
      val col = (idx % 6) - 2
      val row = idx / 6
      val ox = col * 3.6f
      val sx = (ox + (if (idx % 2 == 0) 6f else -6f)).coerceIn(-76f, 76f)
      val sz = (enemyZ + row * 3f).coerceIn(2f, 78f)
      val targetZone = CaptureZoneId.entries[1 + (idx % 3)]
      soldiers.add(
        SoldierEntity(
          id = "e_sq_$idx",
          team = enemyTeam,
          soldierClass = sClass,
          isPlayerSquad = false,
          pos = Vec3(sx, terrain.getHeightAt(sx, sz), sz),
          yaw = if (enemyTeam == TeamFaction.ALLIES) 0f else 180f,
          activeOrder = SquadOrderType.ATTACK_ZONE,
          orderTarget = Vec3(targetZone.worldX, 0f, targetZone.worldZ),
          formationOffset = Vec3(ox, 0f, 0f),
        )
      )
    }

    // 2b. Enemy Field Commander
    val cmdZ = if (enemyTeam == TeamFaction.ALLIES) 16f else 52f
    soldiers.add(
      SoldierEntity(
        id = "e_commander",
        team = enemyTeam,
        soldierClass = SquadSoldierClass.HEAVY_MG,
        isPlayerSquad = false,
        pos = Vec3(8f, terrain.getHeightAt(8f, cmdZ), cmdZ),
        yaw = if (enemyTeam == TeamFaction.ALLIES) 0f else 180f,
        hp = 260,
        maxHp = 260,
        activeOrder = SquadOrderType.DEFEND_ZONE,
        orderTarget = Vec3(CaptureZoneId.B.worldX, 0f, CaptureZoneId.B.worldZ),
        isEnemyCommander = true,
      )
    )

    // 2c. Infiltrating Enemy Spy disguised among friendly forces
    spawnDisguisedSpy(initial = true)

    // 3. Tanks (scaled with army size)
    tanks.add(TankEntity("tank_allies_1", TeamFaction.ALLIES, Vec3(-22f, terrain.getBaseHeightAt(-22f, 14f), 14f), 0f, 0f))
    tanks.add(TankEntity("tank_allies_2", TeamFaction.ALLIES, Vec3(20f, terrain.getBaseHeightAt(20f, 16f), 16f), 0f, 0f))
    tanks.add(TankEntity("tank_axis_1", TeamFaction.AXIS, Vec3(-18f, terrain.getBaseHeightAt(-18f, 58f), 58f), 180f, 180f))
    tanks.add(TankEntity("tank_axis_2", TeamFaction.AXIS, Vec3(24f, terrain.getBaseHeightAt(24f, 60f), 60f), 180f, 180f))
    if (perTeamCount >= 14) {
      tanks.add(TankEntity("tank_allies_3", TeamFaction.ALLIES, Vec3(2f, terrain.getBaseHeightAt(2f, 12f), 12f), 0f, 0f))
      tanks.add(TankEntity("tank_axis_3", TeamFaction.AXIS, Vec3(-2f, terrain.getBaseHeightAt(-2f, 62f), 62f), 180f, 180f))
    }

    // 4. Naval Warships
    ships.add(ShipEntity("ship_allies_1", TeamFaction.ALLIES, Vec3(-34f, 0f, -28f), 90f, patrolDir = 1f))
    ships.add(ShipEntity("ship_allies_2", TeamFaction.ALLIES, Vec3(26f, 0f, -38f), -90f, patrolDir = -1f))
    ships.add(ShipEntity("ship_axis_1", TeamFaction.AXIS, Vec3(-28f, 0f, -60f), 90f, patrolDir = 1f))
    ships.add(ShipEntity("ship_axis_2", TeamFaction.AXIS, Vec3(32f, 0f, -52f), -90f, patrolDir = -1f))

    // 5. Fighter-Bombers
    planes.add(PlaneEntity("plane_allies_1", TeamFaction.ALLIES, Vec3(-30f, 34f, -20f), 20f, orbitPhase = 0f))
    planes.add(PlaneEntity("plane_allies_2", TeamFaction.ALLIES, Vec3(25f, 38f, 10f), -20f, orbitPhase = 2.2f))
    planes.add(PlaneEntity("plane_axis_1", TeamFaction.AXIS, Vec3(15f, 36f, 55f), 180f, orbitPhase = 1.1f))
    planes.add(PlaneEntity("plane_axis_2", TeamFaction.AXIS, Vec3(-25f, 40f, 40f), 160f, orbitPhase = 3.8f))
    if (perTeamCount >= 16) {
      planes.add(PlaneEntity("plane_allies_3", TeamFaction.ALLIES, Vec3(0f, 42f, -30f), 0f, orbitPhase = 4.6f))
      planes.add(PlaneEntity("plane_axis_3", TeamFaction.AXIS, Vec3(8f, 44f, 64f), 180f, orbitPhase = 5.4f))
    }

    // 6. Initial Coastal Barricades near Zone B
    barricades.add(BarricadeEntity("init_bar_1", TeamFaction.AXIS, -6f, 31f, 0f))
    barricades.add(BarricadeEntity("init_bar_2", TeamFaction.AXIS, 6f, 31f, 0f))
  }

  private fun spawnDisguisedSpy(initial: Boolean = false) {
    val enemyTeam = playerTeam.opposite()
    val trait = SpyTrait.entries.random()
    val ox = if (initial) 7.5f else (Random.nextFloat() - 0.5f) * 16f
    val oz = if (playerTeam == TeamFaction.ALLIES) -1.5f else 1.5f
    val baseZ = if (playerTeam == TeamFaction.ALLIES) 14f else 56f
    val sx = (ox + (Random.nextFloat() - 0.5f) * 4f).coerceIn(-70f, 70f)
    val sz = (baseZ + oz).coerceIn(2f, 78f)
    soldiers.add(
      SoldierEntity(
        id = "spy_${spyIdCounter++}",
        team = enemyTeam,
        soldierClass = SquadSoldierClass.LIGHT_MG,
        isPlayerSquad = false,
        pos = Vec3(sx, terrain.getHeightAt(sx, sz), sz),
        yaw = if (playerTeam == TeamFaction.ALLIES) 0f else 180f,
        hp = 95,
        maxHp = 95,
        activeOrder = SquadOrderType.FOLLOW_ME,
        formationOffset = Vec3(ox, 0f, oz),
        isSpy = true,
        apparentTeam = playerTeam,
        spyTrait = trait,
        spySabotageTimer = if (initial) 26f else 22f,
      )
    )
  }

  fun cameraView(): Pair<Vec3, Vec3> =
    computeCameraView(playerRole, isScoped, crouching, playerPos, playerYaw, playerPitch, vehicleState, terrain)

  fun cameraPosition(): Vec3 = cameraView().first

  fun currentFov(): Float = when {
    isScoped -> activeWeapon.zoomFov
    playerRole == CombatRole.AIR -> 64f + (vehicleState.airThrottle - 0.6f).coerceAtLeast(0f) * 18f
    playerRole == CombatRole.TANK -> 64f
    else -> 68f
  }

  fun setAirThrottle(value: Float) {
    vehicleState.airThrottle = value.coerceIn(0f, 1.10f)
  }

  fun triggerTakeoffPullUp() {
    if (!playerAlive || playerRole != CombatRole.AIR) return
    if (!vehicleState.airAirborne) {
      if (vehicleState.airThrottle < 0.92f) {
        vehicleState.airThrottle = 1.0f
      }
      playerPitch = 14f
      orderNotice = "دفع المحرك للإقلاع من المدرج..."
      orderNoticeTimer = 2.0f
    }
  }

  fun dropAirBomb() {
    if (!playerAlive || playerRole != CombatRole.AIR || playerBombCooldown > 0f) return
    if (!vehicleState.airAirborne && playerPos.y < 4f) {
      orderNotice = "أقلع بالطائرة من المدرج أولاً قبل إسقاط القنابل!"
      orderNoticeTimer = 2.2f
      return
    }
    playerBombCooldown = WeaponType.AIR_BOMB.fireIntervalSec
    val forward = forwardFromYawPitch(playerYaw, playerPitch)
    projectiles.add(
      ProjectileEntity(
        team = playerTeam,
        fromPlayer = true,
        pos = playerPos - Vec3(0f, 1.2f, 0f),
        vel = Vec3(forward.x * vehicleState.airSpeed * 0.72f, -8f, forward.z * vehicleState.airSpeed * 0.72f),
        damage = WeaponType.AIR_BOMB.damage,
        explosiveRadius = WeaponType.AIR_BOMB.explosiveRadius,
        gravity = 18f,
        life = 4.5f,
      )
    )
    onSoundEffect(BattleSoundEffect.CANNON_BOOM, 0.75f)
  }

  fun selectWeapon(index: Int) {
    weaponIndex = index.coerceIn(0, roleWeapons.size - 1)
    isScoped = false
    hudSnapshot = hudSnapshot.copy(
      activeWeapon = activeWeapon,
      roleWeaponIndex = weaponIndex % roleWeapons.size,
      isScoped = false,
    )
  }

  fun toggleTankRoofSeat() {
    if (!playerAlive || playerRole != CombatRole.TANK) return
    vehicleState.tankInRoofSeat = !vehicleState.tankInRoofSeat
    isScoped = false
    if (vehicleState.tankInRoofSeat) {
      playerYaw = vehicleState.tankRoofYaw
      orderNotice = "انتقلت إلى مقعد الرامي الثاني (الرشاش العلوي .50)"
    } else {
      playerYaw = vehicleState.tankTurretYaw
      orderNotice = "عدت إلى مقعد المدفع الرئيسي للدبابة"
    }
    orderNoticeTimer = 2.5f
    hudSnapshot = hudSnapshot.copy(
      tankInRoofSeat = vehicleState.tankInRoofSeat,
      isScoped = false,
      orderNotice = orderNotice,
    )
  }

  fun toggleTankRoofAiGunner() {
    if (!playerAlive || playerRole != CombatRole.TANK) return
    vehicleState.tankRoofAiManned = !vehicleState.tankRoofAiManned
    orderNotice = if (vehicleState.tankRoofAiManned) {
      "الجندي الثاني استلم الرشاش العلوي للدبابة ويغطيك!"
    } else {
      "تم إنزال الرامي الثاني عن الرشاش العلوي"
    }
    orderNoticeTimer = 2.8f
    hudSnapshot = hudSnapshot.copy(
      tankRoofAiManned = vehicleState.tankRoofAiManned,
      orderNotice = orderNotice,
    )
  }

  fun toggleMountTeammateTank() {
    if (!playerAlive || playerRole != CombatRole.INFANTRY) return
    if (mountedTankId != null) {
      mountedTankId = null
      orderNotice = "نزلت من الرشاش العلوي للدبابة"
      orderNoticeTimer = 2.0f
      hudSnapshot = hudSnapshot.copy(mountedTeammateTank = false, orderNotice = orderNotice)
      return
    }
    val nearId = findNearestFriendlyTankId()
    if (nearId != null) {
      mountedTankId = nearId
      isScoped = false
      crouching = false
      orderNotice = "صعدت على سطح الدبابة كرامٍ ثانٍ للرشاش العلوي!"
      orderNoticeTimer = 2.6f
      hudSnapshot = hudSnapshot.copy(mountedTeammateTank = true, canMountTeammateTank = false, orderNotice = orderNotice)
    }
  }

  private fun findNearestFriendlyTankId(): String? {
    var bestId: String? = null
    var bestDist = 7.5f
    for (r in remotePlayers) {
      if (!r.alive || r.team != playerTeam || r.role != CombatRole.TANK) continue
      val d = (r.pos - playerPos).length2D()
      if (d < bestDist) {
        bestDist = d
        bestId = "remote:${r.uid}"
      }
    }
    for (t in tanks) {
      if (!t.alive || t.team != playerTeam) continue
      val d = (t.pos - playerPos).length2D()
      if (d < bestDist) {
        bestDist = d
        bestId = "ai:${t.id}"
      }
    }
    return bestId
  }

  private fun mountedTankPosition(id: String): Vec3? = when {
    id.startsWith("remote:") -> {
      val uid = id.removePrefix("remote:")
      remotePlayers.firstOrNull { it.uid == uid && it.alive && it.role == CombatRole.TANK }?.pos
    }
    id.startsWith("ai:") -> {
      val tid = id.removePrefix("ai:")
      tanks.firstOrNull { it.id == tid && it.alive }?.pos
    }
    else -> null
  }

  fun applyControlSettings(settings: ControlSettings) {
    lookSensitivity = settings.lookSensitivity
    scopeSensitivity = settings.scopeSensitivity
    gyroMode = settings.gyroMode
    gyroSensitivity = settings.gyroSensitivity
    invertGyroY = settings.invertGyroY
  }

  fun addLookDelta(dx: Float, dy: Float) {
    val base = if (isScoped) 0.14f * scopeSensitivity else 0.28f * lookSensitivity
    playerYaw = wrapAngleDeg(playerYaw - dx * base)
    playerPitch = (playerPitch - dy * base).coerceIn(-68f, 68f)
  }

  fun addGyroDelta(yawRadDelta: Float, pitchRadDelta: Float) {
    if (!playerAlive) return
    val active = when (gyroMode) {
      GyroMode.OFF -> false
      GyroMode.SCOPE_ONLY -> isScoped
      GyroMode.ALWAYS_ON -> true
    }
    if (!active) return
    val scale = gyroSensitivity * (if (isScoped) 0.65f * scopeSensitivity.coerceAtLeast(0.35f) else 1.15f)
    val yawDeg = radToDeg(yawRadDelta) * scale
    val pitchSign = if (invertGyroY) -1f else 1f
    val pitchDeg = radToDeg(pitchRadDelta) * scale * pitchSign
    playerYaw = wrapAngleDeg(playerYaw + yawDeg)
    playerPitch = (playerPitch + pitchDeg).coerceIn(-68f, 68f)
  }

  fun cycleWeapon() {
    weaponIndex = (weaponIndex + 1) % roleWeapons.size
    isScoped = false
  }

  fun toggleScope() {
    isScoped = !isScoped
  }

  fun toggleCrouch() {
    if (playerRole == CombatRole.INFANTRY) {
      crouching = !crouching
    }
  }

  fun issueSquadOrder(order: SquadOrderType, zone: CaptureZoneId = CaptureZoneId.NONE) {
    currentOrder = order
    currentOrderZone = zone

    val forward = forwardFromYawPitch(playerYaw, 0f)
    val enemyCmdPos = soldiers.firstOrNull { it.isEnemyCommander && it.alive }?.pos
    val aimedPos = when (order) {
      SquadOrderType.ATTACK_ZONE, SquadOrderType.DEFEND_ZONE ->
        Vec3(zone.worldX, terrain.getBaseHeightAt(zone.worldX, zone.worldZ), zone.worldZ)
      SquadOrderType.ATTACK_ENEMY_COMMANDER ->
        enemyCmdPos ?: Vec3(CaptureZoneId.B.worldX, terrain.getBaseHeightAt(CaptureZoneId.B.worldX, CaptureZoneId.B.worldZ), CaptureZoneId.B.worldZ)
      SquadOrderType.DIG_TRENCH, SquadOrderType.BUILD_BARRICADE -> {
        val tx = (playerPos.x + forward.x * 8f).coerceIn(-82f, 82f)
        val tz = (playerPos.z + forward.z * 8f).coerceIn(0f, 80f)
        Vec3(tx, terrain.getBaseHeightAt(tx, tz), tz)
      }
      SquadOrderType.FOLLOW_ME -> playerPos
      SquadOrderType.HOLD_POSITION -> playerPos
      SquadOrderType.REPAIR_SUPPORT -> {
        val nearTank = tanks.firstOrNull { it.team == playerTeam && it.alive }
        nearTank?.pos ?: playerPos
      }
    }

    for (s in soldiers) {
      if (!s.isPlayerSquad || !s.alive) continue
      s.activeOrder = order
      s.orderTarget = aimedPos
      s.taskTimer = 0f
    }

    orderNotice = when (order) {
      SquadOrderType.ATTACK_ZONE -> "تم! الفرقة تتقدم للهجوم على ${zone.arabicLabel}"
      SquadOrderType.DEFEND_ZONE -> "تم! الفرقة تتمركز للدفاع عن ${zone.arabicLabel}"
      SquadOrderType.ATTACK_ENEMY_COMMANDER ->
        if (enemyCmdPos != null) "تم! الفرقة تهاجم قائد العدو!" else "قائد العدو سقط مؤقتاً — الفرقة تتقدم للمنطقة B"
      SquadOrderType.DIG_TRENCH -> "تم! الحفار يتحرك لحفر خندق جديد هنا"
      SquadOrderType.BUILD_BARRICADE -> "تم! البناء يتجه لبناء متراس دفاعي"
      SquadOrderType.FOLLOW_ME -> "الفرقة تتبعك بتشكيل قتالي"
      SquadOrderType.HOLD_POSITION -> "القناصون والرشاشات الثقيلة في وضع التغطية"
      SquadOrderType.REPAIR_SUPPORT -> "المهندسون يتحركون لإصلاح ودعم الدبابات"
    }
    orderNoticeTimer = 3.5f
    onTacticalOrderIssued(order, zone, aimedPos.x, aimedPos.z)
    onVoiceLine(
      when (order) {
        SquadOrderType.ATTACK_ZONE -> BattleVoiceLine.ORDER_ATTACK
        SquadOrderType.DEFEND_ZONE -> BattleVoiceLine.ORDER_DEFEND
        SquadOrderType.ATTACK_ENEMY_COMMANDER -> BattleVoiceLine.ORDER_ATTACK_COMMANDER
        SquadOrderType.DIG_TRENCH -> BattleVoiceLine.ORDER_DIG_TRENCH
        SquadOrderType.BUILD_BARRICADE -> BattleVoiceLine.ORDER_BUILD_BARRICADE
        SquadOrderType.FOLLOW_ME -> BattleVoiceLine.ORDER_FOLLOW
        SquadOrderType.HOLD_POSITION -> BattleVoiceLine.ORDER_HOLD
        SquadOrderType.REPAIR_SUPPORT -> BattleVoiceLine.ORDER_REPAIR
      }
    )
  }

  fun applyRemoteFortifications(list: List<Fortification>) {
    for (f in list) {
      if (!appliedFortIds.add(f.id)) continue
      val gx = f.gridX.toInt()
      val gz = f.gridZ.toInt()
      if (f.fortType == "TRENCH") {
        terrain.digTrenchAtCell(gx, gz)
      } else {
        val wx = terrain.cellCenterX(gx)
        val wz = terrain.cellCenterZ(gz)
        barricades.add(BarricadeEntity(f.id, TeamFaction.safeFrom(f.team), wx, wz, f.yaw.toFloat(), f.hp.toInt()))
      }
    }
  }

  fun applyRemoteParticipants(participants: List<MatchParticipant>, localUid: String) {
    val activeUids = HashSet<String>()
    for (p in participants) {
      if (p.userId == localUid || p.userId.isBlank()) continue
      activeUids.add(p.userId)
      val existing = remotePlayers.firstOrNull { it.uid == p.userId }
      val target = Vec3(p.posX.toFloat(), p.posY.toFloat(), p.posZ.toFloat())
      if (existing != null) {
        existing.team = TeamFaction.safeFrom(p.team)
        existing.role = CombatRole.safeFrom(p.role)
        existing.targetPos = target
        existing.targetYaw = p.yaw.toFloat()
        existing.hp = p.hp.toInt()
        existing.alive = p.alive
      } else {
        remotePlayers.add(
          RemotePlayerEntity(
            uid = p.userId,
            callsign = p.callsign,
            team = TeamFaction.safeFrom(p.team),
            role = CombatRole.safeFrom(p.role),
            pos = target,
            targetPos = target,
            yaw = p.yaw.toFloat(),
            targetYaw = p.yaw.toFloat(),
            hp = p.hp.toInt(),
            alive = p.alive,
          )
        )
      }
    }
    remotePlayers.removeAll { it.uid !in activeUids }
  }

  fun step(dt: Float) {
    elapsedTime += dt
    if (orderNoticeTimer > 0f) orderNoticeTimer = max(0f, orderNoticeTimer - dt)
    if (hitMarkerTimer > 0f) hitMarkerTimer = max(0f, hitMarkerTimer - dt)
    if (damageFlashTimer > 0f) damageFlashTimer = max(0f, damageFlashTimer - dt)
    if (recoilOffset > 0f) recoilOffset = max(0f, recoilOffset - dt * 5f)

    if (playerMuzzleFlashTimer > 0f) playerMuzzleFlashTimer = max(0f, playerMuzzleFlashTimer - dt)
    if (playerBombCooldown > 0f) playerBombCooldown = max(0f, playerBombCooldown - dt)

    if (!matchOver) {
      updatePlayer(dt)
      updateSoldiers(dt)
      updateTanks(dt)
      updateShips(dt)
      updatePlanes(dt)
      updateProjectiles(dt)
      updateCaptureZones(dt)
    }
    updateExplosions(dt)
    updateParticles(dt)
    interpolateRemotes(dt)
    publishHudSnapshot()
  }

  private fun updatePlayer(dt: Float) {
    if (!playerAlive) {
      playerRespawnTimer -= dt
      if (playerRespawnTimer <= 0f) {
        spawnPlayerAtBase()
      }
      return
    }

    if (playerFireCooldown > 0f) playerFireCooldown -= dt
    if (vehicleState.tankRoofAiCooldown > 0f) vehicleState.tankRoofAiCooldown -= dt
    if (vehicleState.tankRoofFlashTimer > 0f) vehicleState.tankRoofFlashTimer = max(0f, vehicleState.tankRoofFlashTimer - dt)

    val forward = forwardFromYawPitch(playerYaw, if (playerRole == CombatRole.AIR) playerPitch else 0f)
    val right = Vec3(cos(degToRad(playerYaw)), 0f, -sin(degToRad(playerYaw)))

    when (playerRole) {
      CombatRole.INFANTRY -> {
        val mId = mountedTankId
        val mountedPos = mId?.let { mountedTankPosition(it) }
        if (mId != null && mountedPos != null) {
          playerPos = mountedPos + Vec3(0f, 1.48f, 0f)
          if (mId.startsWith("ai:")) {
            val tid = mId.removePrefix("ai:")
            tanks.firstOrNull { it.id == tid }?.let {
              it.roofMgYaw = playerYaw
              it.roofMgManned = true
            }
          }
        } else {
          if (mId != null) mountedTankId = null
          val speed = if (crouching) 4.4f else 7.8f
          val moveVec = (Vec3(forward.x, 0f, forward.z).normalized() * inputMoveY + right * (-inputMoveX)) * speed * dt
          val nx = (playerPos.x + moveVec.x).coerceIn(-84f, 84f)
          val nz = (playerPos.z + moveVec.z).coerceIn(-2f, 84f)
          playerPos = Vec3(nx, terrain.getHeightAt(nx, nz), nz)
          if (absMove() > 0.1f) walkCycle += dt * 10f
        }
      }
      CombatRole.TANK -> {
        stepTankPhysics(dt, vehicleState, playerPos, playerYaw, inputMoveX, inputMoveY, terrain) {
          playerPos = it
        }
        if (abs(vehicleState.tankSpeed) > 3.5f && particles.size < 160 && Random.nextFloat() < 0.35f) {
          spawnParticle(playerPos + Vec3((Random.nextFloat() - 0.5f) * 1.8f, 0.3f, (Random.nextFloat() - 0.5f) * 1.8f), Vec3(0f, 1.4f, 0f), 0.65f, 0.58f, 0.44f, 0.55f, 0.65f)
        }
        // AI 2nd Crew Gunner operating the top-hatch .50 cal MG
        if (vehicleState.tankRoofAiManned && !vehicleState.tankInRoofSeat) {
          val roofTarget = findNearestEnemyRoofTarget(playerTeam, playerPos, 74f)
          if (roofTarget != null) {
            val origin = playerPos + Vec3(0f, 2.65f, 0f)
            val aim = roofTarget - origin
            val desiredYaw = radToDeg(atan2(aim.x, aim.z))
            val deltaYaw = wrapAngleDeg(desiredYaw - vehicleState.tankRoofYaw)
            vehicleState.tankRoofYaw = wrapAngleDeg(vehicleState.tankRoofYaw + deltaYaw.coerceIn(-160f * dt, 160f * dt))
            if (vehicleState.tankRoofAiCooldown <= 0f && abs(deltaYaw) < 24f) {
              vehicleState.tankRoofAiCooldown = 0.17f
              vehicleState.tankRoofFlashTimer = 0.06f
              val dir = aim.normalized()
              projectiles.add(
                ProjectileEntity(
                  team = playerTeam,
                  fromPlayer = true,
                  pos = origin + dir * 1.15f,
                  vel = dir * 120f,
                  damage = 18,
                  explosiveRadius = 0f,
                  gravity = 0.35f,
                  life = 1.25f,
                )
              )
              onSoundEffect(BattleSoundEffect.RIFLE_SHOT, 0.45f)
            }
          }
        }
      }
      CombatRole.NAVY -> {
        stepNavyPhysics(dt, vehicleState, playerPos, inputMoveX, inputMoveY) {
          playerPos = it
        }
      }
      CombatRole.AIR -> {
        stepAirFlightPhysics(
          dt = dt,
          state = vehicleState,
          pos = playerPos,
          aimYaw = playerYaw,
          aimPitch = playerPitch,
          inputStickX = inputMoveX,
          inputStickY = inputMoveY,
          terrain = terrain,
          onPositionUpdated = { playerPos = it },
          onAnglesUpdated = { y, p -> playerYaw = y; playerPitch = p }
        )
        if (vehicleState.airThrottle > 0.92f && particles.size < 160 && Random.nextFloat() < 0.4f) {
          spawnParticle(playerPos - forwardFromYawPitch(playerYaw, playerPitch) * 2.5f, Vec3(0f, 0.2f, 0f), 0.90f, 0.92f, 0.95f, 0.35f, 0.45f)
        }
      }
    }

    if (inputFiring && playerFireCooldown <= 0f) {
      firePlayerWeapon()
    }
  }

  private fun absMove(): Float = sqrt(inputMoveX * inputMoveX + inputMoveY * inputMoveY)

  private fun firePlayerWeapon() {
    // 1. Co-op mounted teammate tank roof MG OR Tank 2nd Roof Gunner Seat
    if ((playerRole == CombatRole.TANK && vehicleState.tankInRoofSeat) ||
      (playerRole == CombatRole.INFANTRY && mountedTankId != null)
    ) {
      playerFireCooldown = 0.09f
      recoilOffset = 0.4f
      playerMuzzleFlashTimer = 0.07f
      vehicleState.tankRoofFlashTimer = 0.07f
      val mId = mountedTankId
      if (mId != null && mId.startsWith("ai:")) {
        val tid = mId.removePrefix("ai:")
        tanks.firstOrNull { it.id == tid }?.roofMuzzleFlashTimer = 0.07f
      }
      onSoundEffect(BattleSoundEffect.RIFLE_SHOT, 0.85f)
      val yaw = if (playerRole == CombatRole.TANK) vehicleState.tankRoofYaw else playerYaw
      val origin = if (playerRole == CombatRole.TANK) {
        Vec3(playerPos.x, playerPos.y + 2.68f, playerPos.z)
      } else {
        Vec3(playerPos.x, playerPos.y + 1.25f, playerPos.z)
      }
      val dir = forwardFromYawPitch(yaw + (Random.nextFloat() - 0.5f) * 1.4f, playerPitch + (Random.nextFloat() - 0.5f) * 1.2f)
      projectiles.add(
        ProjectileEntity(
          team = playerTeam,
          fromPlayer = true,
          pos = origin + dir * 1.25f,
          vel = dir * 124f,
          damage = 26,
          explosiveRadius = 0f,
          gravity = 0.35f,
          life = 1.35f,
        )
      )
      return
    }

    val w = activeWeapon
    if (playerRole == CombatRole.AIR && w == WeaponType.AIR_BOMB && !vehicleState.airAirborne && playerPos.y < 4f) {
      orderNotice = "أقلع بالطائرة أولاً قبل استخدام القنابل!"
      orderNoticeTimer = 2.0f
      return
    }

    playerFireCooldown = w.fireIntervalSec
    recoilOffset = 1f
    playerMuzzleFlashTimer = 0.08f

    if (w == WeaponType.TRENCH_SHOVEL) {
      val forward = forwardFromYawPitch(playerYaw, 0f)
      val tx = (playerPos.x + forward.x * 3.5f).coerceIn(-84f, 84f)
      val tz = (playerPos.z + forward.z * 3.5f).coerceIn(0f, 84f)
      val cell = terrain.digTrenchAtWorld(tx, tz)
      if (cell != null) {
        trenchesDug++
        orderNotice = "تم حفر خندق! (+55% حماية داخل الخندق)"
        orderNoticeTimer = 2.5f
        onFortificationCreated("TRENCH", cell.first, cell.second, playerYaw)
        onSoundEffect(BattleSoundEffect.SHOVEL_DIG, 0.85f)
      }
      return
    }

    if (w == WeaponType.BARRICADE_KIT) {
      val forward = forwardFromYawPitch(playerYaw, 0f)
      val bx = (playerPos.x + forward.x * 3.2f).coerceIn(-84f, 84f)
      val bz = (playerPos.z + forward.z * 3.2f).coerceIn(0f, 84f)
      val cx = terrain.worldToCellX(bx)
      val cz = terrain.worldToCellZ(bz)
      barricades.add(BarricadeEntity("p_bar_${elapsedTime.toInt()}_${barricades.size}", playerTeam, bx, bz, playerYaw, 250))
      barricadesBuilt++
      orderNotice = "تم بناء متراس دفاعي!"
      orderNoticeTimer = 2.5f
      onFortificationCreated("BARRICADE", cx, cz, playerYaw)
      onSoundEffect(BattleSoundEffect.BARRICADE_BUILD, 0.85f)
      return
    }

    onSoundEffect(
      when (w) {
        WeaponType.SNIPER_RIFLE -> BattleSoundEffect.SNIPER_SHOT
        WeaponType.TANK_CANNON, WeaponType.NAVAL_BATTERY, WeaponType.AT_ROCKET, WeaponType.AIR_BOMB ->
          BattleSoundEffect.CANNON_BOOM
        else -> BattleSoundEffect.RIFLE_SHOT
      },
      0.88f
    )

    val fireYaw = if (playerRole == CombatRole.TANK) vehicleState.tankTurretYaw else playerYaw
    val origin = when (playerRole) {
      CombatRole.TANK -> Vec3(playerPos.x, playerPos.y + 1.85f, playerPos.z)
      CombatRole.NAVY -> Vec3(playerPos.x, 3.4f, playerPos.z)
      CombatRole.AIR -> playerPos
      CombatRole.INFANTRY -> cameraPosition()
    }
    val dir = forwardFromYawPitch(
      fireYaw + (Random.nextFloat() - 0.5f) * radToDeg(w.spread),
      playerPitch + (Random.nextFloat() - 0.5f) * radToDeg(w.spread)
    )
    val grav = when (w) {
      WeaponType.AIR_BOMB -> 18f
      WeaponType.NAVAL_BATTERY, WeaponType.TANK_CANNON -> 5.8f
      else -> 0.5f
    }
    val launchOffset = when (playerRole) {
      CombatRole.TANK -> 3.6f
      CombatRole.NAVY -> 6.8f
      CombatRole.AIR -> 3.2f
      CombatRole.INFANTRY -> 1.3f
    }
    val launchPos = origin + dir * launchOffset
    val vel = if (w == WeaponType.AIR_BOMB) {
      Vec3(dir.x * vehicleState.airSpeed * 0.72f, -7f, dir.z * vehicleState.airSpeed * 0.72f)
    } else {
      dir * w.projectileSpeed
    }
    projectiles.add(
      ProjectileEntity(
        team = playerTeam,
        fromPlayer = true,
        pos = launchPos,
        vel = vel,
        damage = w.damage,
        explosiveRadius = w.explosiveRadius,
        gravity = grav,
        life = w.range / w.projectileSpeed.coerceAtLeast(10f) + 1.5f,
      )
    )
    if (w.explosiveRadius > 0f) {
      spawnParticle(launchPos, dir * 4f, 0.92f, 0.78f, 0.45f, 0.75f, 0.35f)
    }
  }

  private fun updateSoldiers(dt: Float) {
    soldiers.removeAll { it.isSpy && !it.alive }
    val activeSpies = soldiers.count { it.isSpy && it.alive }
    if (activeSpies < 2) {
      spySpawnTimer -= dt
      if (spySpawnTimer <= 0f) {
        spawnDisguisedSpy(initial = false)
        spySpawnTimer = 25f
        if (orderNoticeTimer <= 0f) {
          orderNotice = "تنبيه استخباراتي: جاسوس متنكر تسلل قرب فرقتك — راقب الحذاء واللباس والسلاح واقتله!"
          orderNoticeTimer = 4.0f
        }
        onSoundEffect(BattleSoundEffect.SPY_ALERT, 0.85f)
        onVoiceLine(BattleVoiceLine.SPY_INFILTRATED)
      }
    }

    val liveEnemyCommander = soldiers.firstOrNull { it.isEnemyCommander && it.alive }

    for (s in soldiers) {
      if (!s.alive) {
        s.respawnTimer -= dt
        if (s.respawnTimer <= 0f) {
          val spawnZ = if (s.team == TeamFaction.ALLIES) 8f else 62f
          val sx = (s.formationOffset.x + (Random.nextFloat() - 0.5f) * 6f).coerceIn(-75f, 75f)
          s.pos = Vec3(sx, terrain.getHeightAt(sx, spawnZ), spawnZ)
          s.hp = s.maxHp
          s.alive = true
        }
        continue
      }

      if (s.fireCooldown > 0f) s.fireCooldown -= dt
      if (s.muzzleFlashTimer > 0f) s.muzzleFlashTimer = max(0f, s.muzzleFlashTimer - dt)

      // Special Spy behavior: blend in near player / friendly squad, then sabotage if undiscovered
      if (s.isSpy) {
        val anchor = if (playerRole == CombatRole.INFANTRY) playerPos else {
          soldiers.firstOrNull { it.isPlayerSquad && it.alive }?.pos ?: playerPos
        }
        val dest = anchor + s.formationOffset
        val delta = Vec3(dest.x - s.pos.x, 0f, dest.z - s.pos.z)
        val dist = delta.length()
        if (dist > 1.8f) {
          val stepVec = delta.normalized() * 5.2f * dt
          val nx = (s.pos.x + stepVec.x).coerceIn(-84f, 84f)
          val nz = (s.pos.z + stepVec.z).coerceIn(-1f, 84f)
          s.pos = Vec3(nx, terrain.getHeightAt(nx, nz), nz)
          s.yaw = radToDeg(atan2(delta.x, delta.z))
          s.isMoving = true
          s.walkPhase += dt * 11f
        } else {
          s.yaw = playerYaw
          s.isMoving = false
        }

        s.spySabotageTimer -= dt
        if (s.spySabotageTimer <= 0f) {
          s.spySabotageTimer = 14f
          if (playerAlive && (playerRole == CombatRole.INFANTRY || (playerPos - s.pos).length() < 35f)) {
            applyDamageToPlayer(32)
          }
          val victimMate = soldiers.firstOrNull { it.isPlayerSquad && it.alive && (it.pos - s.pos).length() < 28f }
          if (victimMate != null) {
            applyDamageToSoldier(victimMate, 45, fromPlayer = false)
          }
          val nearBarricade = barricades.firstOrNull { it.team == playerTeam && it.hp > 0 }
          if (nearBarricade != null) {
            nearBarricade.hp = (nearBarricade.hp - 120).coerceAtLeast(0)
          }
          orderNotice = "تخريب! جاسوس مخترق (${s.spyTrait?.arabicHint ?: "متنكر"}) هاجم الفرقة!"
          orderNoticeTimer = 4.2f
          onSoundEffect(BattleSoundEffect.SPY_ALERT, 0.95f)
          onVoiceLine(BattleVoiceLine.SPY_SABOTAGE)
        }
        continue
      }

      // 1. Determine movement target based on activeOrder
      val dest = if (s.isEnemyCommander) {
        val cmdZ = if (s.team == TeamFaction.ALLIES) 24f else 44f
        Vec3(12f * sin(elapsedTime * 0.25f), 0f, cmdZ)
      } else {
        when (s.activeOrder) {
          SquadOrderType.FOLLOW_ME -> {
            if (s.isPlayerSquad) playerPos + s.formationOffset
            else s.orderTarget + s.formationOffset
          }
          SquadOrderType.ATTACK_ZONE -> s.orderTarget + s.formationOffset * 0.7f
          SquadOrderType.DEFEND_ZONE -> s.orderTarget + s.formationOffset * 0.85f
          SquadOrderType.ATTACK_ENEMY_COMMANDER ->
            (liveEnemyCommander?.pos ?: s.orderTarget) + s.formationOffset * 0.55f
          SquadOrderType.DIG_TRENCH -> {
            if (s.soldierClass == SquadSoldierClass.TRENCH_DIGGER) s.orderTarget
            else s.orderTarget + s.formationOffset * 0.6f
          }
          SquadOrderType.BUILD_BARRICADE -> {
            if (s.soldierClass == SquadSoldierClass.BARRICADE_BUILDER) s.orderTarget
            else s.orderTarget + s.formationOffset * 0.6f
          }
          SquadOrderType.HOLD_POSITION -> s.pos
          SquadOrderType.REPAIR_SUPPORT -> {
            val friendTank = tanks.firstOrNull { it.team == s.team && it.alive && it.hp < it.maxHp }
            friendTank?.pos ?: (s.orderTarget + s.formationOffset * 0.5f)
          }
        }
      }

      val delta = Vec3(dest.x - s.pos.x, 0f, dest.z - s.pos.z)
      val dist = delta.length()
      if (dist > 1.8f && s.activeOrder != SquadOrderType.HOLD_POSITION) {
        val speed = when {
          s.isEnemyCommander -> 4.8f
          s.soldierClass == SquadSoldierClass.HEAVY_MG -> 4.2f
          else -> 5.5f
        }
        val stepVec = delta.normalized() * speed * dt
        val nx = (s.pos.x + stepVec.x).coerceIn(-84f, 84f)
        val nz = (s.pos.z + stepVec.z).coerceIn(-1f, 84f)
        s.pos = Vec3(nx, terrain.getHeightAt(nx, nz), nz)
        s.yaw = radToDeg(atan2(delta.x, delta.z))
        s.isMoving = true
        s.walkPhase += dt * (speed * 2.1f)
      } else {
        s.isMoving = false
      }

      // 2. Specialized Class Actions (Digger, Builder, Engineer)
      if (!s.isEnemyCommander && s.soldierClass == SquadSoldierClass.TRENCH_DIGGER && s.activeOrder == SquadOrderType.DIG_TRENCH && dist < 3.0f) {
        s.taskTimer += dt
        s.crouching = true
        if (s.taskTimer >= 1.4f) {
          val cell = terrain.digTrenchAtWorld(s.pos.x, s.pos.z)
          s.activeOrder = SquadOrderType.HOLD_POSITION
          s.taskTimer = 0f
          if (s.isPlayerSquad && cell != null) {
            trenchesDug++
            orderNotice = "الحفار أتمّ حفر الخندق!"
            orderNoticeTimer = 2.5f
            onFortificationCreated("TRENCH", cell.first, cell.second, s.yaw)
          }
        }
      } else if (!s.isEnemyCommander && s.soldierClass == SquadSoldierClass.BARRICADE_BUILDER && s.activeOrder == SquadOrderType.BUILD_BARRICADE && dist < 3.0f) {
        s.taskTimer += dt
        s.crouching = true
        if (s.taskTimer >= 1.4f) {
          val cx = terrain.worldToCellX(s.pos.x)
          val cz = terrain.worldToCellZ(s.pos.z)
          barricades.add(BarricadeEntity("sq_bar_${s.id}_${elapsedTime.toInt()}", s.team, s.pos.x, s.pos.z, s.yaw, 250))
          s.activeOrder = SquadOrderType.HOLD_POSITION
          s.taskTimer = 0f
          if (s.isPlayerSquad) {
            barricadesBuilt++
            orderNotice = "المتراس الدفاعي جاهز!"
            orderNoticeTimer = 2.5f
            onFortificationCreated("BARRICADE", cx, cz, s.yaw)
          }
        }
      } else {
        s.crouching = terrain.isTrenchAtWorld(s.pos.x, s.pos.z) || s.activeOrder == SquadOrderType.HOLD_POSITION
      }

      // Engineers repair nearby friendly tanks
      if (!s.isEnemyCommander && s.soldierClass == SquadSoldierClass.ENGINEER) {
        val nearTank = tanks.firstOrNull { it.team == s.team && it.alive && (it.pos - s.pos).length2D() < 7f && it.hp < it.maxHp }
        if (nearTank != null) {
          s.taskTimer += dt
          if (s.taskTimer >= 0.8f) {
            s.taskTimer = 0f
            nearTank.hp = (nearTank.hp + 25).coerceAtMost(nearTank.maxHp)
          }
        }
      }

      // 3. Combat AI firing at nearest visible enemy (or prioritized enemy commander)
      val combatRange = when {
        s.isEnemyCommander -> 68f
        s.soldierClass == SquadSoldierClass.SNIPER -> 85f
        s.soldierClass == SquadSoldierClass.HEAVY_MG -> 62f
        else -> 48f
      }
      if (s.fireCooldown <= 0f) {
        val prioritizedCmd = if (
          s.activeOrder == SquadOrderType.ATTACK_ENEMY_COMMANDER &&
          liveEnemyCommander != null &&
          liveEnemyCommander.team != s.team &&
          (liveEnemyCommander.pos - s.pos).length() < combatRange * 1.4f
        ) liveEnemyCommander.pos else null

        val targetPos = prioritizedCmd ?: findNearestEnemyGroundTarget(s.team, s.pos, combatRange)
        if (targetPos != null) {
          val aim = (targetPos + Vec3(0f, 1.0f, 0f)) - (s.pos + Vec3(0f, 1.2f, 0f))
          s.yaw = radToDeg(atan2(aim.x, aim.z))
          val (cd, dmg, spd) = if (s.isEnemyCommander) {
            Triple(0.35f, 18, 96f)
          } else when (s.soldierClass) {
            SquadSoldierClass.SNIPER -> Triple(1.5f, 45, 130f)
            SquadSoldierClass.HEAVY_MG -> Triple(0.28f, 14, 92f)
            SquadSoldierClass.LIGHT_MG -> Triple(0.36f, 12, 88f)
            SquadSoldierClass.ENGINEER -> Triple(0.95f, 22, 82f)
            else -> Triple(0.7f, 10, 78f)
          }
          s.fireCooldown = cd + Random.nextFloat() * 0.25f
          s.muzzleFlashTimer = 0.08f
          val dir = aim.normalized()
          projectiles.add(
            ProjectileEntity(
              team = s.team,
              fromPlayer = false,
              pos = s.pos + Vec3(0f, 1.25f, 0f) + dir * 0.9f,
              vel = dir * spd,
              damage = dmg,
              explosiveRadius = 0f,
              gravity = 0.4f,
              life = 1.4f,
            )
          )
        }
      }
    }
  }

  private fun updateTanks(dt: Float) {
    for (tank in tanks) {
      if (!tank.alive) {
        tank.respawnTimer -= dt
        if (tank.respawnTimer <= 0f) {
          tank.hp = tank.maxHp
          tank.alive = true
          val rz = if (tank.team == TeamFaction.ALLIES) 14f else 60f
          tank.pos = Vec3(tank.pos.x, terrain.getBaseHeightAt(tank.pos.x, rz), rz)
        }
        continue
      }
      if (tank.fireCooldown > 0f) tank.fireCooldown -= dt
      if (tank.roofMgCooldown > 0f) tank.roofMgCooldown -= dt
      if (tank.recoilOffset > 0f) tank.recoilOffset = max(0f, tank.recoilOffset - dt * 2.5f)
      if (tank.muzzleFlashTimer > 0f) tank.muzzleFlashTimer = max(0f, tank.muzzleFlashTimer - dt)
      if (tank.roofMuzzleFlashTimer > 0f) tank.roofMuzzleFlashTimer = max(0f, tank.roofMuzzleFlashTimer - dt)

      // Advance slowly toward Zone B/A/C
      val goalZone = if (tank.pos.x < 0f) CaptureZoneId.A else CaptureZoneId.C
      val goal = Vec3(goalZone.worldX * 0.6f, 0f, if (tank.team == TeamFaction.ALLIES) 28f else 42f)
      val delta = Vec3(goal.x - tank.pos.x, 0f, goal.z - tank.pos.z)
      if (delta.length() > 6f) {
        val dir = delta.normalized()
        val nx = (tank.pos.x + dir.x * 3.8f * dt).coerceIn(-80f, 80f)
        val nz = (tank.pos.z + dir.z * 3.8f * dt).coerceIn(4f, 80f)
        tank.pos = Vec3(nx, terrain.getBaseHeightAt(nx, nz), nz)
        tank.hullYaw = radToDeg(atan2(dir.x, dir.z))
      }

      val target = findNearestEnemyGroundTarget(tank.team, tank.pos, 95f)
      if (target != null) {
        val aim = (target + Vec3(0f, 1.0f, 0f)) - (tank.pos + Vec3(0f, 1.8f, 0f))
        tank.turretYaw = radToDeg(atan2(aim.x, aim.z))
        if (tank.fireCooldown <= 0f) {
          tank.fireCooldown = 2.6f + Random.nextFloat() * 0.8f
          tank.recoilOffset = 1f
          tank.muzzleFlashTimer = 0.1f
          val dir = aim.normalized()
          val muzzlePos = tank.pos + Vec3(0f, 1.9f, 0f) + dir * 2.8f
          spawnParticle(muzzlePos, dir * 5f, 0.90f, 0.78f, 0.50f, 0.9f, 0.45f)
          projectiles.add(
            ProjectileEntity(
              team = tank.team,
              fromPlayer = false,
              pos = muzzlePos,
              vel = dir * 72f,
              damage = 80,
              explosiveRadius = 6f,
              gravity = 4.5f,
              life = 2.2f,
            )
          )
        }
      } else {
        tank.turretYaw = tank.hullYaw
      }

      // 2nd crew gunner firing the top-hatch .50 cal pintle MG at infantry/aircraft
      if (tank.roofMgManned && mountedTankId != "ai:${tank.id}") {
        val roofTarget = findNearestEnemyRoofTarget(tank.team, tank.pos, 64f)
        if (roofTarget != null) {
          val roofOrigin = tank.pos + Vec3(0f, 2.55f, 0f)
          val roofAim = roofTarget - roofOrigin
          tank.roofMgYaw = radToDeg(atan2(roofAim.x, roofAim.z))
          if (tank.roofMgCooldown <= 0f) {
            tank.roofMgCooldown = 0.25f + Random.nextFloat() * 0.12f
            tank.roofMuzzleFlashTimer = 0.06f
            val rDir = roofAim.normalized()
            projectiles.add(
              ProjectileEntity(
                team = tank.team,
                fromPlayer = false,
                pos = roofOrigin + rDir * 1.1f,
                vel = rDir * 112f,
                damage = 14,
                explosiveRadius = 0f,
                gravity = 0.35f,
                life = 1.2f,
              )
            )
          }
        } else {
          tank.roofMgYaw = tank.turretYaw
        }
      }
    }
  }

  private fun updateShips(dt: Float) {
    for (ship in ships) {
      if (!ship.alive) {
        ship.respawnTimer -= dt
        if (ship.respawnTimer <= 0f) {
          ship.hp = ship.maxHp
          ship.alive = true
        }
        continue
      }
      if (ship.mainBatteryCooldown > 0f) ship.mainBatteryCooldown -= dt
      if (ship.aaCooldown > 0f) ship.aaCooldown -= dt

      // Patrol East-West offshore
      val nx = ship.pos.x + ship.patrolDir * 5.2f * dt
      if (nx > 68f) ship.patrolDir = -1f
      if (nx < -68f) ship.patrolDir = 1f
      ship.yaw = if (ship.patrolDir > 0f) 90f else -90f
      ship.pos = Vec3(nx.coerceIn(-72f, 72f), 0f, ship.pos.z)

      // 1. Main Naval Battery: Bombard enemy warships or coastal tanks/zones
      if (ship.mainBatteryCooldown <= 0f) {
        val enemyShip = ships.firstOrNull { it.team != ship.team && it.alive }
        val target = enemyShip?.pos ?: findNearestEnemyGroundTarget(ship.team, ship.pos, 150f)
        if (target != null) {
          ship.mainBatteryCooldown = 3.6f + Random.nextFloat() * 1.2f
          val toTarget = target - (ship.pos + Vec3(0f, 3.2f, 0f))
          val dist = toTarget.length().coerceAtLeast(10f)
          val spd = 62f
          val flightT = dist / spd
          val vy = (toTarget.y + 0.5f * 9.5f * flightT * flightT) / flightT
          val vel = Vec3(toTarget.x / flightT, vy, toTarget.z / flightT)
          projectiles.add(
            ProjectileEntity(
              team = ship.team,
              fromPlayer = false,
              pos = ship.pos + Vec3(0f, 3.5f, 0f),
              vel = vel,
              damage = 95,
              explosiveRadius = 9f,
              gravity = 9.5f,
              life = flightT + 1.0f,
            )
          )
        }
      }

      // 2. Naval AA Defense against enemy planes
      if (ship.aaCooldown <= 0f) {
        val enemyPlane = planes.firstOrNull { it.team != ship.team && it.alive && (it.pos - ship.pos).length() < 120f }
        if (enemyPlane != null) {
          ship.aaCooldown = 0.45f
          val aim = (enemyPlane.pos - (ship.pos + Vec3(0f, 4f, 0f))).normalized()
          projectiles.add(
            ProjectileEntity(
              team = ship.team,
              fromPlayer = false,
              pos = ship.pos + Vec3(0f, 4.2f, 0f),
              vel = aim * 115f,
              damage = 18,
              explosiveRadius = 0f,
              gravity = 0.2f,
              life = 1.4f,
            )
          )
        }
      }
    }
  }

  private fun updatePlanes(dt: Float) {
    for (plane in planes) {
      if (!plane.alive) {
        plane.respawnTimer -= dt
        if (plane.respawnTimer <= 0f) {
          plane.hp = plane.maxHp
          plane.alive = true
        }
        continue
      }
      if (plane.gunCooldown > 0f) plane.gunCooldown -= dt
      if (plane.bombCooldown > 0f) plane.bombCooldown -= dt

      plane.orbitPhase += dt * 0.34f
      val targetX = cos(plane.orbitPhase) * 58f
      val targetZ = sin(plane.orbitPhase * 0.8f) * 56f + 8f
      val targetY = 32f + sin(plane.orbitPhase * 1.5f) * 6f
      val move = Vec3(targetX - plane.pos.x, targetY - plane.pos.y, targetZ - plane.pos.z)
      if (move.length() > 1f) {
        val dir = move.normalized()
        plane.pos = plane.pos + dir * 22f * dt
        plane.yaw = radToDeg(atan2(dir.x, dir.z))
        plane.pitch = (dir.y * 30f).coerceIn(-25f, 25f)
        plane.roll = 18f
      }

      // Bomb ground tanks / soldiers / ships below
      if (plane.bombCooldown <= 0f) {
        val groundOrSea = ships.firstOrNull { it.team != plane.team && it.alive && (it.pos - plane.pos).length2D() < 26f }?.pos
          ?: findNearestEnemyGroundTarget(plane.team, plane.pos, 32f)
        if (groundOrSea != null) {
          plane.bombCooldown = 4.2f + Random.nextFloat() * 1.4f
          projectiles.add(
            ProjectileEntity(
              team = plane.team,
              fromPlayer = false,
              pos = plane.pos - Vec3(0f, 1.5f, 0f),
              vel = Vec3((groundOrSea.x - plane.pos.x) * 0.6f, -12f, (groundOrSea.z - plane.pos.z) * 0.6f),
              damage = 110,
              explosiveRadius = 11f,
              gravity = 16f,
              life = 3.5f,
            )
          )
        }
      }

      // Dogfight enemy planes
      if (plane.gunCooldown <= 0f) {
        val enemyPlane = planes.firstOrNull { it.team != plane.team && it.alive && (it.pos - plane.pos).length() < 95f }
        if (enemyPlane != null) {
          plane.gunCooldown = 0.32f
          val dir = (enemyPlane.pos - plane.pos).normalized()
          projectiles.add(
            ProjectileEntity(
              team = plane.team,
              fromPlayer = false,
              pos = plane.pos + dir * 3.5f,
              vel = dir * 135f,
              damage = 22,
              explosiveRadius = 0f,
              gravity = 0f,
              life = 1.0f,
            )
          )
        }
      }
    }
  }

  private fun updateProjectiles(dt: Float) {
    val iter = projectiles.iterator()
    val toRemove = ArrayList<ProjectileEntity>()
    for (p in projectiles) {
      p.life -= dt
      if (p.life <= 0f) {
        toRemove.add(p)
        continue
      }
      val prevPos = p.pos
      p.vel = Vec3(p.vel.x, p.vel.y - p.gravity * dt, p.vel.z)
      p.pos = prevPos + p.vel * dt

      // Terrain / Ocean impact check
      val groundY = max(0f, terrain.getBaseHeightAt(p.pos.x, p.pos.z))
      if (p.pos.y <= groundY) {
        if (p.explosiveRadius > 0f) {
          detonateExplosion(p.pos, p.explosiveRadius, p.damage, p.team, p.fromPlayer)
        }
        toRemove.add(p)
        continue
      }

      // Barricade shield check
      var blockedByBarricade = false
      for (b in barricades) {
        if (b.hp <= 0 || b.team == p.team) continue
        val bPos = Vec3(b.x, terrain.getBaseHeightAt(b.x, b.z) + 0.6f, b.z)
        if ((p.pos - bPos).length() < 1.8f) {
          b.hp -= p.damage
          blockedByBarricade = true
          if (p.fromPlayer) hitMarkerTimer = 0.16f
          break
        }
      }
      if (blockedByBarricade) {
        if (p.explosiveRadius > 0f) detonateExplosion(p.pos, p.explosiveRadius, p.damage, p.team, p.fromPlayer)
        toRemove.add(p)
        continue
      }

      // Direct hit checks on Soldiers (friendly bots are fooled by disguised spies; only player can shoot them)
      var hitSomething = false
      for (s in soldiers) {
        if (!s.alive || s.team == p.team) continue
        if (s.isSpy && !p.fromPlayer) continue
        if ((p.pos - (s.pos + Vec3(0f, 1.0f, 0f))).length() < 1.15f) {
          applyDamageToSoldier(s, p.damage, p.fromPlayer)
          hitSomething = true
          break
        }
      }
      if (!hitSomething) {
        for (t in tanks) {
          if (!t.alive || t.team == p.team) continue
          if ((p.pos - (t.pos + Vec3(0f, 1.3f, 0f))).length() < 2.6f) {
            applyDamageToTank(t, p.damage, p.fromPlayer)
            hitSomething = true
            break
          }
        }
      }
      if (!hitSomething) {
        for (sh in ships) {
          if (!sh.alive || sh.team == p.team) continue
          if ((p.pos - (sh.pos + Vec3(0f, 2.0f, 0f))).length() < 6.5f) {
            applyDamageToShip(sh, p.damage, p.fromPlayer)
            hitSomething = true
            break
          }
        }
      }
      if (!hitSomething) {
        for (pl in planes) {
          if (!pl.alive || pl.team == p.team) continue
          if ((p.pos - pl.pos).length() < 4.2f) {
            applyDamageToPlane(pl, p.damage, p.fromPlayer)
            hitSomething = true
            break
          }
        }
      }
      if (!hitSomething && playerAlive && p.team != playerTeam) {
        val pRadius = when (playerRole) {
          CombatRole.INFANTRY -> 1.1f
          CombatRole.TANK -> 2.8f
          CombatRole.NAVY -> 6.0f
          CombatRole.AIR -> 4.0f
        }
        if ((p.pos - cameraPosition()).length() < pRadius) {
          applyDamageToPlayer(p.damage)
          hitSomething = true
        }
      }

      if (hitSomething) {
        if (p.explosiveRadius > 0f) {
          detonateExplosion(p.pos, p.explosiveRadius, p.damage / 2, p.team, p.fromPlayer)
        }
        toRemove.add(p)
      }
    }
    projectiles.removeAll(toRemove)
  }

  private fun detonateExplosion(center: Vec3, radius: Float, damage: Int, attackerTeam: TeamFaction, fromPlayer: Boolean) {
    explosions.add(ExplosionEntity(center, radius * 0.65f))
    repeat(6) {
      val vx = (Random.nextFloat() - 0.5f) * 8f
      val vz = (Random.nextFloat() - 0.5f) * 8f
      val vy = 2.5f + Random.nextFloat() * 6f
      val isFire = it % 2 == 0
      spawnParticle(
        pos = center + Vec3(0f, 0.4f, 0f),
        vel = Vec3(vx, vy, vz),
        r = if (isFire) 0.96f else 0.28f,
        g = if (isFire) 0.52f else 0.27f,
        b = if (isFire) 0.14f else 0.25f,
        size = 0.65f + Random.nextFloat() * 0.6f,
        life = 0.9f + Random.nextFloat() * 0.6f
      )
    }
    val distToPlayer = (center - playerPos).length()
    if (distToPlayer < 105f) {
      onSoundEffect(BattleSoundEffect.EXPLOSION, (1f - distToPlayer / 105f).coerceIn(0.22f, 1.0f))
    }
    for (s in soldiers) {
      if (!s.alive || s.team == attackerTeam) continue
      if (s.isSpy && !fromPlayer) continue
      val d = (s.pos - center).length()
      if (d <= radius) {
        val falloff = 1f - (d / radius) * 0.65f
        applyDamageToSoldier(s, (damage * falloff).toInt(), fromPlayer)
      }
    }
    for (t in tanks) {
      if (!t.alive || t.team == attackerTeam) continue
      val d = (t.pos - center).length()
      if (d <= radius + 2f) {
        applyDamageToTank(t, damage, fromPlayer)
      }
    }
    for (sh in ships) {
      if (!sh.alive || sh.team == attackerTeam) continue
      val d = (sh.pos - center).length()
      if (d <= radius + 5f) {
        applyDamageToShip(sh, damage, fromPlayer)
      }
    }
    if (playerAlive && attackerTeam != playerTeam) {
      val d = (playerPos - center).length()
      if (d <= radius) {
        applyDamageToPlayer((damage * (1f - d / radius)).toInt())
      }
    }
  }

  private fun applyDamageToSoldier(s: SoldierEntity, rawDamage: Int, fromPlayer: Boolean) {
    // Trench protection: 55% damage reduction!
    val dmg = if (terrain.isTrenchAtWorld(s.pos.x, s.pos.z)) (rawDamage * 0.45f).toInt().coerceAtLeast(4) else rawDamage
    s.hp -= dmg
    if (fromPlayer) {
      hitMarkerTimer = 0.2f
      onSoundEffect(BattleSoundEffect.HIT_MARKER, 0.78f)
    }
    if (s.hp <= 0) {
      s.alive = false
      if (s.isSpy) {
        s.respawnTimer = 999f
        spiesEliminated++
        if (fromPlayer) kills++
        orderNotice = "أحسنت! تم كشف وقتل الجاسوس (${s.spyTrait?.arabicHint ?: "متنكر"})"
        orderNoticeTimer = 3.8f
        onVoiceLine(BattleVoiceLine.SPY_SPOTTED_KILLED)
        decrementTeamTicket(s.team, 5)
      } else if (s.isEnemyCommander) {
        s.respawnTimer = 18f
        if (fromPlayer) kills++
        orderNotice = "تم القضاء على قائد العدو! (-15 تذكرة للعدو)"
        orderNoticeTimer = 4.0f
        onVoiceLine(BattleVoiceLine.ENEMY_COMMANDER_DOWN)
        decrementTeamTicket(s.team, 15)
      } else {
        s.respawnTimer = 8f
        if (fromPlayer) kills++
        if (s.isPlayerSquad) {
          onVoiceLine(BattleVoiceLine.SQUAD_MAN_DOWN)
        }
        decrementTeamTicket(s.team, 2)
      }
    }
  }

  private fun applyDamageToTank(t: TankEntity, dmg: Int, fromPlayer: Boolean) {
    t.hp -= dmg
    if (fromPlayer) {
      hitMarkerTimer = 0.2f
      onSoundEffect(BattleSoundEffect.HIT_MARKER, 0.78f)
    }
    if (t.hp <= 0) {
      t.alive = false
      t.respawnTimer = 14f
      explosions.add(ExplosionEntity(t.pos + Vec3(0f, 1.5f, 0f), 6.5f))
      repeat(5) {
        spawnParticle(t.pos + Vec3(0f, 1.4f, 0f), Vec3((Random.nextFloat() - 0.5f) * 5f, 4f + Random.nextFloat() * 4f, (Random.nextFloat() - 0.5f) * 5f), 0.24f, 0.24f, 0.22f, 1.1f, 1.4f)
      }
      onSoundEffect(BattleSoundEffect.EXPLOSION, 0.85f)
      if (fromPlayer) kills++
      decrementTeamTicket(t.team, 8)
    }
  }

  private fun applyDamageToShip(sh: ShipEntity, dmg: Int, fromPlayer: Boolean) {
    sh.hp -= dmg
    if (fromPlayer) {
      hitMarkerTimer = 0.2f
      onSoundEffect(BattleSoundEffect.HIT_MARKER, 0.78f)
    }
    if (sh.hp <= 0) {
      sh.alive = false
      sh.respawnTimer = 18f
      explosions.add(ExplosionEntity(sh.pos + Vec3(0f, 3f, 0f), 10f))
      repeat(5) {
        spawnParticle(sh.pos + Vec3(0f, 3f, 0f), Vec3((Random.nextFloat() - 0.5f) * 6f, 5f + Random.nextFloat() * 5f, (Random.nextFloat() - 0.5f) * 6f), 0.25f, 0.25f, 0.25f, 1.4f, 1.5f)
      }
      onSoundEffect(BattleSoundEffect.EXPLOSION, 0.9f)
      if (fromPlayer) kills++
      decrementTeamTicket(sh.team, 14)
    }
  }

  private fun applyDamageToPlane(pl: PlaneEntity, dmg: Int, fromPlayer: Boolean) {
    pl.hp -= dmg
    if (fromPlayer) {
      hitMarkerTimer = 0.2f
      onSoundEffect(BattleSoundEffect.HIT_MARKER, 0.78f)
    }
    if (pl.hp <= 0) {
      pl.alive = false
      pl.respawnTimer = 14f
      explosions.add(ExplosionEntity(pl.pos, 7f))
      repeat(5) {
        spawnParticle(pl.pos, Vec3((Random.nextFloat() - 0.5f) * 8f, (Random.nextFloat() - 0.5f) * 5f, (Random.nextFloat() - 0.5f) * 8f), 0.30f, 0.28f, 0.26f, 1.2f, 1.3f)
      }
      onSoundEffect(BattleSoundEffect.EXPLOSION, 0.8f)
      if (fromPlayer) kills++
      decrementTeamTicket(pl.team, 10)
    }
  }

  private fun applyDamageToPlayer(rawDamage: Int) {
    val dmg = if (playerRole == CombatRole.INFANTRY && terrain.isTrenchAtWorld(playerPos.x, playerPos.z)) {
      (rawDamage * 0.45f).toInt().coerceAtLeast(3)
    } else rawDamage
    playerHp -= dmg
    damageFlashTimer = 0.28f
    onSoundEffect(BattleSoundEffect.DAMAGE_IMPACT, 0.85f)
    if (playerHp <= 0) {
      playerHp = 0
      playerAlive = false
      playerRespawnTimer = 5.0f
      decrementTeamTicket(playerTeam, 3)
    }
  }

  private fun decrementTeamTicket(team: TeamFaction, amount: Int) {
    if (team == TeamFaction.ALLIES) {
      alliesTickets = (alliesTickets - amount).coerceAtLeast(0)
    } else {
      axisTickets = (axisTickets - amount).coerceAtLeast(0)
    }
    checkMatchEnd()
  }

  private fun updateCaptureZones(dt: Float) {
    for (zone in captureZones) {
      val prevOwner = zone.owner
      var alliesPresence = 0
      var axisPresence = 0
      val zx = zone.id.worldX
      val zz = zone.id.worldZ

      if (playerAlive && playerRole != CombatRole.AIR && (Vec3(playerPos.x - zx, 0f, playerPos.z - zz).length()) < 12f) {
        if (playerTeam == TeamFaction.ALLIES) alliesPresence += 2 else axisPresence += 2
      }
      for (s in soldiers) {
        if (!s.alive) continue
        if (Vec3(s.pos.x - zx, 0f, s.pos.z - zz).length() < 12f) {
          if (s.team == TeamFaction.ALLIES) alliesPresence++ else axisPresence++
        }
      }
      for (t in tanks) {
        if (!t.alive) continue
        if (Vec3(t.pos.x - zx, 0f, t.pos.z - zz).length() < 12f) {
          if (t.team == TeamFaction.ALLIES) alliesPresence += 2 else axisPresence += 2
        }
      }
      val diff = (alliesPresence - axisPresence).coerceIn(-5, 5)
      if (diff != 0) {
        zone.captureProgress = (zone.captureProgress + diff * 18f * dt).coerceIn(-100f, 100f)
        if (zone.captureProgress >= 85f) zone.owner = "ALLIES"
        else if (zone.captureProgress <= -85f) zone.owner = "AXIS"
        else if (abs(zone.captureProgress) < 12f) zone.owner = "NEUTRAL"
      }
      if (zone.owner != prevOwner) {
        if (zone.owner == playerTeam.name) {
          onVoiceLine(BattleVoiceLine.ZONE_CAPTURED)
        } else if (zone.owner == playerTeam.opposite().name) {
          onVoiceLine(BattleVoiceLine.ZONE_LOST)
        }
      }
    }

    ticketBleedTimer += dt
    if (ticketBleedTimer >= 2.0f) {
      ticketBleedTimer = 0f
      val alliesZones = captureZones.count { it.owner == "ALLIES" }
      val axisZones = captureZones.count { it.owner == "AXIS" }
      if (alliesZones > axisZones) axisTickets = (axisTickets - (alliesZones - axisZones)).coerceAtLeast(0)
      if (axisZones > alliesZones) alliesTickets = (alliesTickets - (axisZones - alliesZones)).coerceAtLeast(0)
      checkMatchEnd()
    }
  }

  private fun checkMatchEnd() {
    val wasOver = matchOver
    if (alliesTickets <= 0) {
      matchOver = true
      winnerTeam = "AXIS"
    } else if (axisTickets <= 0) {
      matchOver = true
      winnerTeam = "ALLIES"
    }
    if (!wasOver && matchOver) {
      if (winnerTeam == playerTeam.name) {
        onVoiceLine(BattleVoiceLine.VICTORY)
      } else {
        onVoiceLine(BattleVoiceLine.DEFEAT)
      }
    }
  }

  private fun updateExplosions(dt: Float) {
    val dead = ArrayList<ExplosionEntity>()
    for (e in explosions) {
      e.progress += dt * 1.9f
      if (e.progress >= 1f) dead.add(e)
    }
    explosions.removeAll(dead)
  }

  private fun spawnParticle(pos: Vec3, vel: Vec3, r: Float, g: Float, b: Float, size: Float, life: Float) {
    if (particles.size >= 160) return
    particles.add(ParticleEntity(pos, vel, r, g, b, size, life, life))
  }

  private fun updateParticles(dt: Float) {
    if (particles.isEmpty()) return
    val dead = ArrayList<ParticleEntity>()
    for (p in particles) {
      p.life -= dt
      if (p.life <= 0f) {
        dead.add(p)
      } else {
        p.pos = p.pos + p.vel * dt
        p.vel = Vec3(p.vel.x * 0.96f, p.vel.y + 0.4f * dt, p.vel.z * 0.96f)
      }
    }
    particles.removeAll(dead)
  }

  private fun interpolateRemotes(dt: Float) {
    val t = (dt * 6f).coerceIn(0f, 1f)
    for (r in remotePlayers) {
      r.pos = Vec3(
        lerp(r.pos.x, r.targetPos.x, t),
        lerp(r.pos.y, r.targetPos.y, t),
        lerp(r.pos.z, r.targetPos.z, t)
      )
      r.yaw = lerp(r.yaw, r.targetYaw, t)
    }
  }

  private fun findNearestEnemyGroundTarget(myTeam: TeamFaction, origin: Vec3, maxRange: Float): Vec3? {
    var bestPos: Vec3? = null
    var bestDist = maxRange
    for (s in soldiers) {
      if (!s.alive || s.team == myTeam || s.isSpy) continue
      val d = (s.pos - origin).length()
      if (d < bestDist) {
        bestDist = d
        bestPos = s.pos
      }
    }
    for (t in tanks) {
      if (!t.alive || t.team == myTeam) continue
      val d = (t.pos - origin).length()
      if (d < bestDist) {
        bestDist = d
        bestPos = t.pos
      }
    }
    if (playerAlive && playerTeam != myTeam && playerRole != CombatRole.AIR) {
      val d = (playerPos - origin).length()
      if (d < bestDist) {
        bestPos = playerPos
      }
    }
    return bestPos
  }

  private fun computeInspectedTargetHint(): String {
    if (!playerAlive) return ""
    val cam = cameraPosition()
    val dir = forwardFromYawPitch(playerYaw, playerPitch)
    val maxInspectDist = if (isScoped) 75f else 28f
    var bestSoldier: SoldierEntity? = null
    var bestDist = maxInspectDist
    for (s in soldiers) {
      if (!s.alive) continue
      val center = s.pos + Vec3(0f, 1.15f, 0f)
      val toTarget = center - cam
      val along = toTarget.x * dir.x + toTarget.y * dir.y + toTarget.z * dir.z
      if (along < 1.2f || along > bestDist) continue
      val lenSq = toTarget.x * toTarget.x + toTarget.y * toTarget.y + toTarget.z * toTarget.z
      val perpSq = lenSq - along * along
      if (perpSq <= 1.35f * 1.35f) {
        bestDist = along
        bestSoldier = s
      }
    }
    val target = bestSoldier ?: return ""
    return when {
      target.isEnemyCommander -> "هدف رئيسي: قائد العدو (${target.hp}/${target.maxHp} HP)"
      target.isSpy -> {
        if (isScoped || bestDist < 15f) {
          "مشتبه به (جاسوس!): ${target.spyTrait?.arabicHint ?: "مظهر مريب"}"
        } else {
          "جندي قريب — قرّب المنظار لفحص حذائه وملابسه وسلاحه"
        }
      }
      target.isPlayerSquad -> "جندي فرقتك (${target.soldierClass.arabicLabel}) — التجهيز نظامي"
      else -> "جندي عدو (${target.soldierClass.arabicLabel})"
    }
  }

  private fun findNearestEnemyRoofTarget(myTeam: TeamFaction, origin: Vec3, maxRange: Float): Vec3? {
    var bestPos: Vec3? = null
    var bestDist = maxRange
    for (s in soldiers) {
      if (!s.alive || s.team == myTeam || s.isSpy) continue
      val d = (s.pos - origin).length()
      if (d < bestDist) {
        bestDist = d
        bestPos = s.pos + Vec3(0f, 1.0f, 0f)
      }
    }
    for (pl in planes) {
      if (!pl.alive || pl.team == myTeam) continue
      val d = (pl.pos - origin).length()
      if (d < bestDist + 20f) {
        bestDist = d
        bestPos = pl.pos
      }
    }
    if (playerAlive && playerTeam != myTeam) {
      val d = (playerPos - origin).length()
      if (d < bestDist) {
        bestPos = playerPos + Vec3(0f, 1.0f, 0f)
      }
    }
    return bestPos
  }

  private fun publishHudSnapshot() {
    val squadHud = soldiers.filter { it.isPlayerSquad }.map {
      SquadMemberHud(it.id, it.soldierClass, it.hp, it.maxHp, it.alive, it.activeOrder)
    }
    val blips = ArrayList<MinimapBlip>(48)
    blips.add(MinimapBlip(playerPos.x, playerPos.z, playerTeam, "PLAYER"))
    for (s in soldiers) {
      if (!s.alive) continue
      val blipTeam = if (s.isSpy) s.apparentTeam else s.team
      val blipKind = when {
        s.isEnemyCommander -> "COMMANDER"
        s.isPlayerSquad || s.isSpy -> "SQUAD"
        else -> "SOLDIER"
      }
      blips.add(MinimapBlip(s.pos.x, s.pos.z, blipTeam, blipKind))
    }
    for (t in tanks) {
      if (t.alive) blips.add(MinimapBlip(t.pos.x, t.pos.z, t.team, "TANK"))
    }
    for (sh in ships) {
      if (sh.alive) blips.add(MinimapBlip(sh.pos.x, sh.pos.z, sh.team, "SHIP"))
    }
    for (pl in planes) {
      if (pl.alive) blips.add(MinimapBlip(pl.pos.x, pl.pos.z, pl.team, "PLANE"))
    }

    val activeSpyCount = soldiers.count { it.isSpy && it.alive }
    val enemyCmdAlive = soldiers.any { it.isEnemyCommander && it.alive }
    val activeZone = if (playerAlive && playerRole != CombatRole.AIR) {
      captureZones.firstOrNull { Vec3(playerPos.x - it.id.worldX, 0f, playerPos.z - it.id.worldZ).length() < 12f }
    } else null

    hudSnapshot = HudSnapshot(
      playerHp = playerHp.coerceAtLeast(0),
      playerMaxHp = playerMaxHp,
      playerAlive = playerAlive,
      respawnSeconds = kotlin.math.ceil(playerRespawnTimer.toDouble()).toInt().coerceAtLeast(0),
      playerRole = playerRole,
      activeWeapon = activeWeapon,
      roleWeaponIndex = weaponIndex % roleWeapons.size,
      roleWeaponsCount = roleWeapons.size,
      isScoped = isScoped,
      inTrench = playerRole == CombatRole.INFANTRY && terrain.isTrenchAtWorld(playerPos.x, playerPos.z),
      crouching = crouching,
      kills = kills,
      spiesEliminated = spiesEliminated,
      activeSpyCount = activeSpyCount,
      enemyCommanderAlive = enemyCmdAlive,
      inspectedTargetHint = computeInspectedTargetHint(),
      trenchesDug = trenchesDug,
      barricadesBuilt = barricadesBuilt,
      alliesTickets = alliesTickets,
      axisTickets = axisTickets,
      zoneAOwner = captureZones[0].owner,
      zoneBOwner = captureZones[1].owner,
      zoneCOwner = captureZones[2].owner,
      zoneAProgress = captureZones[0].captureProgress,
      zoneBProgress = captureZones[1].captureProgress,
      zoneCProgress = captureZones[2].captureProgress,
      activeCaptureZoneName = activeZone?.id?.arabicLabel ?: "",
      activeCaptureProgressAbs = abs(activeZone?.captureProgress ?: 0f).toInt(),
      activeCaptureColorTeam = activeZone?.bannerTeam ?: "NEUTRAL",
      activeOrder = currentOrder,
      activeOrderTargetZone = currentOrderZone,
      orderNotice = if (orderNoticeTimer > 0f) orderNotice else "",
      hitMarkerAlpha = (hitMarkerTimer / 0.2f).coerceIn(0f, 1f),
      damageFlashAlpha = (damageFlashTimer / 0.28f).coerceIn(0f, 1f),
      matchOver = matchOver,
      winnerTeam = winnerTeam,
      playerPosX = playerPos.x,
      playerPosZ = playerPos.z,
      playerYaw = playerYaw,
      airThrottle = vehicleState.airThrottle,
      airSpeedKmh = (vehicleState.airSpeed * 10f).toInt(),
      airAltitudeM = playerPos.y.toInt(),
      airRollDeg = vehicleState.airRoll,
      airStallWarning = vehicleState.airStallWarning,
      airAirborne = vehicleState.airAirborne,
      airGearDown = vehicleState.airGearDown,
      tankHullYaw = vehicleState.tankHullYaw,
      tankTurretYaw = vehicleState.tankTurretYaw,
      tankRoofYaw = vehicleState.tankRoofYaw,
      tankSpeedKmh = abs(vehicleState.tankSpeed * 3.6f).toInt(),
      tankGearLabel = vehicleState.tankGearLabel,
      tankReloadProgress = (1f - (playerFireCooldown / activeWeapon.fireIntervalSec.coerceAtLeast(0.05f))).coerceIn(0f, 1f),
      tankInRoofSeat = vehicleState.tankInRoofSeat,
      tankRoofAiManned = vehicleState.tankRoofAiManned,
      canMountTeammateTank = playerRole == CombatRole.INFANTRY && playerAlive && mountedTankId == null && findNearestFriendlyTankId() != null,
      mountedTeammateTank = playerRole == CombatRole.INFANTRY && mountedTankId != null,
      squadMembers = squadHud,
      minimapBlips = blips,
    )
  }
}
