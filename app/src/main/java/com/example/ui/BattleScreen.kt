package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CaptureZoneId
import com.example.data.CombatRole
import com.example.data.SquadOrderType
import com.example.engine.LowPolyRenderer
import com.example.ui.theme.AlliedBlue
import com.example.ui.theme.AxisCrimson
import com.example.ui.theme.BorderOlive
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.HudTranslucent
import com.example.ui.theme.MutedKhaki
import com.example.ui.theme.SlateCharcoal
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarmSand

private tailrec fun Context.findBattleActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findBattleActivity()
  else -> null
}

@Composable
fun BattleScreen(
  viewModel: BattleViewModel,
  onExitToLobby: () -> Unit,
) {
  val context = LocalContext.current
  val hud by viewModel.hud.collectAsStateWithLifecycle()
  val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
  val controlSettings by viewModel.controlSettings.collectAsStateWithLifecycle()
  val remoteOrderBanner by viewModel.remoteOrderBanner.collectAsStateWithLifecycle()
  var ordersDrawerOpen by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showHudEditor by remember { mutableStateOf(false) }
  var currentFps by remember { mutableIntStateOf(60) }
  var glSurfaceRef by remember { mutableStateOf<GLSurfaceView?>(null) }

  // Force Landscape while playing in battle, restore on exit
  DisposableEffect(Unit) {
    val activity = context.findBattleActivity()
    val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    onDispose {
      activity?.requestedOrientation = prevOrientation
    }
  }

  BackHandler {
    when {
      showHudEditor -> showHudEditor = false
      showSettings -> showSettings = false
      else -> {
        viewModel.finalizeBeforeExit()
        onExitToLobby()
      }
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    glSurfaceRef?.onResume()
    viewModel.setGyroActive(true)
  }
  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
    glSurfaceRef?.onPause()
    viewModel.setGyroActive(false)
  }

  Box(modifier = Modifier.fillMaxSize().background(SlateCharcoal)) {
    // 1. Live 3D OpenGL ES 3.0 Battlefield
    AndroidView(
      factory = { ctx ->
        GLSurfaceView(ctx).apply {
          setEGLContextClientVersion(3)
          setRenderer(
            LowPolyRenderer(
              simulation = viewModel.simulation,
              onFpsUpdated = { fps -> currentFps = fps }
            )
          )
          renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
          glSurfaceRef = this
        }
      },
      modifier = Modifier.fillMaxSize()
    )

    // 2. Touch-Drag Look Surface
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            viewModel.simulation.addLookDelta(dragAmount.x, dragAmount.y)
          }
        }
    )

    // 3. Crosshair, Scope, War Thunder Horizon & Hit Marker Layer
    CrosshairOverlay(hud = hud)

    // 4. Landscape-Optimized Tactical HUD Overlay
    Column(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // TOP BAR: Top-Left FPS + Squad | Top-Center Tickets/Zones | Top-Right Minimap + Controls
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top
        ) {
          // TOP LEFT: FPS Counter + Role-Specific HUD + Squad Strip
          Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.Start) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              FpsCounterBadge(fps = currentFps)
              when (hud.playerRole) {
                CombatRole.TANK -> TankCrewHudPanel(
                  hud = hud,
                  onToggleRoofSeat = { viewModel.simulation.toggleTankRoofSeat() },
                  onToggleRoofAi = { viewModel.simulation.toggleTankRoofAiGunner() }
                )
                CombatRole.NAVY -> NavyBridgeHudPanel(hud = hud)
                else -> {}
              }
            }
            if (hud.squadMembers.isNotEmpty() && hud.playerRole == CombatRole.INFANTRY) {
              SquadRosterBar(
                members = hud.squadMembers,
                modifier = Modifier
                  .widthIn(max = 280.dp)
                  .horizontalScroll(rememberScrollState())
              )
            }
          }

          // TOP CENTER: Score & Capture Zones A/B/C
          Surface(
            color = HudTranslucent,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
              Text("${hud.alliesTickets}", color = AlliedBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              ZonePill("A", hud.zoneAOwner)
              ZonePill("B", hud.zoneBOwner)
              ZonePill("C", hud.zoneCOwner)
              Text("${hud.axisTickets}", color = AxisCrimson, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
          }

          // TOP RIGHT: Minimap & Action Icons
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
            TacticalMinimap(hud = hud)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                  onClick = { showSettings = true },
                  modifier = Modifier
                    .size(48.dp)
                    .background(HudTranslucent, RoundedCornerShape(10.dp))
                    .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
                    .testTag("battle_settings_button")
                ) {
                  Icon(Icons.Default.Settings, contentDescription = "Control Settings", tint = BrassAmber)
                }
                IconButton(
                  onClick = { viewModel.toggleMute() },
                  modifier = Modifier
                    .size(48.dp)
                    .background(if (isMuted) AxisCrimson.copy(alpha = 0.75f) else HudTranslucent, RoundedCornerShape(10.dp))
                    .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
                    .testTag("mute_audio_button")
                ) {
                  Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) "Unmute Audio" else "Mute Audio",
                    tint = WarmSand
                  )
                }
                IconButton(
                  onClick = {
                    viewModel.finalizeBeforeExit()
                    onExitToLobby()
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .background(HudTranslucent, RoundedCornerShape(10.dp))
                    .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
                    .testTag("exit_battle_button")
                ) {
                  Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Exit Battle", tint = WarmSand)
                }
              }
            }
          }
        }

        // Dynamic Flag-Raising Zone Capture Progress Banner
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          FlagCaptureProgressBanner(hud = hud)
        }

        // Stall Warning / Order Notice / Spy Alert
        if (hud.playerRole == CombatRole.AIR && hud.airStallWarning && hud.playerAlive) {
          Surface(
            color = AxisCrimson.copy(alpha = 0.90f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.align(Alignment.CenterHorizontally)
          ) {
            Text(
              text = "تحذير: سرعة الطائرة منخفضة (STALL) — ارفع الثروتل أو انخفض قليلاً!",
              color = WarmSand,
              fontSize = 11.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
          }
        }

        val notice = remoteOrderBanner ?: hud.orderNotice.takeIf { it.isNotBlank() }
        if (notice != null) {
          Surface(
            color = BrassAmber.copy(alpha = 0.90f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.align(Alignment.CenterHorizontally)
          ) {
            Text(
              text = notice,
              color = SlateCharcoal,
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (hud.activeSpyCount > 0 || hud.spiesEliminated > 0) {
            Surface(
              color = if (hud.activeSpyCount > 0) AxisCrimson.copy(alpha = 0.82f) else HudTranslucent,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .border(1.dp, BrassAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .testTag("spy_alert_badge")
            ) {
              Text(
                text = "جواسيس: ${hud.activeSpyCount} | كُشفوا: ${hud.spiesEliminated}",
                color = WarmSand,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
          if (hud.inspectedTargetHint.isNotBlank()) {
            Surface(
              color = HudTranslucent,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .border(1.dp, BrassAmber, RoundedCornerShape(8.dp))
                .testTag("inspected_target_hint")
            ) {
              Text(
                text = hud.inspectedTargetHint,
                color = BrassAmber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
        }

        AnimatedVisibility(
          visible = ordersDrawerOpen,
          enter = fadeIn(),
          exit = fadeOut()
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(top = 2.dp)
          ) {
            OrderChipButton("هجوم A", hud.activeOrder == SquadOrderType.ATTACK_ZONE && hud.activeOrderTargetZone == CaptureZoneId.A, "order_attack_a") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.A)
            }
            OrderChipButton("هجوم B", hud.activeOrder == SquadOrderType.ATTACK_ZONE && hud.activeOrderTargetZone == CaptureZoneId.B, "order_attack_b") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.B)
            }
            OrderChipButton("هجوم C", hud.activeOrder == SquadOrderType.ATTACK_ZONE && hud.activeOrderTargetZone == CaptureZoneId.C, "order_attack_c") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.C)
            }
            OrderChipButton("دفاع A", hud.activeOrder == SquadOrderType.DEFEND_ZONE && hud.activeOrderTargetZone == CaptureZoneId.A, "order_defend_a") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.A)
            }
            OrderChipButton("دفاع B", hud.activeOrder == SquadOrderType.DEFEND_ZONE && hud.activeOrderTargetZone == CaptureZoneId.B, "order_defend_b") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.B)
            }
            OrderChipButton("دفاع C", hud.activeOrder == SquadOrderType.DEFEND_ZONE && hud.activeOrderTargetZone == CaptureZoneId.C, "order_defend_c") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.C)
            }
            OrderChipButton("هاجم قائد العدو", hud.activeOrder == SquadOrderType.ATTACK_ENEMY_COMMANDER, "order_attack_commander") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ENEMY_COMMANDER)
            }
            OrderChipButton("احفر خندق", hud.activeOrder == SquadOrderType.DIG_TRENCH, "order_dig_trench") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DIG_TRENCH)
            }
            OrderChipButton("ابني متراس", hud.activeOrder == SquadOrderType.BUILD_BARRICADE, "order_build_barricade") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.BUILD_BARRICADE)
            }
            OrderChipButton("اتبعني", hud.activeOrder == SquadOrderType.FOLLOW_ME, "order_follow_me") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.FOLLOW_ME)
            }
            OrderChipButton("تغطية", hud.activeOrder == SquadOrderType.HOLD_POSITION, "order_hold") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.HOLD_POSITION)
            }
            OrderChipButton("إصلاح الدبابة", hud.activeOrder == SquadOrderType.REPAIR_SUPPORT, "order_repair") {
              viewModel.simulation.issueSquadOrder(SquadOrderType.REPAIR_SUPPORT)
            }
          }
        }
      }

      if (!hud.playerAlive && !hud.matchOver) {
        Surface(
          color = HudTranslucent,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .border(1.dp, AxisCrimson, RoundedCornerShape(12.dp))
        ) {
          Text(
            text = "تمت إصابتك! إعادة الانتشار خلال ${hud.respawnSeconds} ث...",
            color = WarmSand,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
          )
        }
      }

      // Bottom Center: Role-Specific Weapon Strip / Co-op Tank Mount + Status Pill
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        if (hud.playerRole == CombatRole.INFANTRY && hud.playerAlive) {
          if (hud.canMountTeammateTank || hud.mountedTeammateTank) {
            Surface(
              color = if (hud.mountedTeammateTank) AxisCrimson else BrassAmber,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .border(1.5.dp, SlateCharcoal, RoundedCornerShape(10.dp))
                .testTag("mount_teammate_tank_button"),
              onClick = { viewModel.simulation.toggleMountTeammateTank() }
            ) {
              Text(
                text = if (hud.mountedTeammateTank) "نزول من رشاش الدبابة" else "صعود لرشاش الدبابة (رامي ٢)",
                color = if (hud.mountedTeammateTank) WarmSand else SlateCharcoal,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
              )
            }
          } else {
            InfantryWeaponStrip(
              activeIndex = hud.roleWeaponIndex,
              onSelectWeapon = { viewModel.simulation.selectWeapon(it) }
            )
          }
        }

        Surface(
          color = HudTranslucent,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .widthIn(max = 340.dp)
            .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "HP ${hud.playerHp}/${hud.playerMaxHp}",
              color = if (hud.playerHp > 40) SuccessGreen else AxisCrimson,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp
            )
            Text(
              text = when {
                hud.playerRole == CombatRole.TANK && hud.tankInRoofSeat -> "رشاش سطح الدبابة .50"
                hud.mountedTeammateTank -> "رشاش الدبابة المرافق .50"
                else -> hud.activeWeapon.arabicName
              },
              color = WarmSand,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1
            )
            Text(
              text = "قتلى: ${hud.kills}",
              color = BrassAmber,
              fontWeight = FontWeight.Bold,
              fontSize = 11.sp
            )
            if (hud.inTrench) {
              Text(
                text = "خندق",
                color = SuccessGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      }
    }

    // 4b. Customizable Touch Controls Layer + War Thunder Air Throttle & Bomb
    if (!hud.matchOver && !showHudEditor) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .safeDrawingPadding()
          .navigationBarsPadding()
      ) {
        val scale = controlSettings.buttonScale
        val joySize = 112.dp * scale
        val fireSize = 74.dp * scale
        val btnSize = (48.dp * scale).coerceAtLeast(48.dp)

        fun posX(frac: Float, itemSize: androidx.compose.ui.unit.Dp) =
          (maxWidth * frac - itemSize / 2f).coerceIn(0.dp, maxWidth - itemSize)
        fun posY(frac: Float, itemSize: androidx.compose.ui.unit.Dp) =
          (maxHeight * frac - itemSize / 2f).coerceIn(58.dp, maxHeight - itemSize)

        if (hud.playerRole == CombatRole.AIR) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .align(Alignment.CenterStart)
              .padding(start = 8.dp)
          ) {
            AirThrottleSlider(
              throttle = hud.airThrottle,
              speedKmh = hud.airSpeedKmh,
              altitudeM = hud.airAltitudeM,
              stallWarning = hud.airStallWarning,
              airborne = hud.airAirborne,
              gearDown = hud.airGearDown,
              onThrottleChange = { viewModel.simulation.setAirThrottle(it) },
            )
            if (!hud.airAirborne && hud.playerAlive) {
              Surface(
                color = SuccessGreen.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .height(48.dp)
                  .border(1.5.dp, SlateCharcoal, RoundedCornerShape(12.dp))
                  .testTag("air_takeoff_button"),
                onClick = { viewModel.simulation.triggerTakeoffPullUp() }
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                  Text("إقلاع ✈", color = SlateCharcoal, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
              }
            }
          }

          Surface(
            color = if (hud.airAirborne) BrassAmber.copy(alpha = 0.92f) else HudTranslucent,
            shape = CircleShape,
            modifier = Modifier
              .offset(
                x = posX(controlSettings.crouchPos.xFrac, btnSize),
                y = posY(controlSettings.crouchPos.yFrac, btnSize)
              )
              .size(btnSize)
              .border(1.5.dp, if (hud.airAirborne) SlateCharcoal else BorderOlive, CircleShape)
              .testTag("air_drop_bomb_button"),
            onClick = { viewModel.simulation.dropAirBomb() }
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "قنبلة",
                color = if (hud.airAirborne) SlateCharcoal else MutedKhaki,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
              )
            }
          }
        }

        VirtualJoystick(
          size = joySize,
          modifier = Modifier.offset(
            x = posX(controlSettings.joystickPos.xFrac, joySize),
            y = posY(controlSettings.joystickPos.yFrac, joySize)
          ),
          onMoveChanged = { mx, my ->
            viewModel.simulation.inputMoveX = mx
            viewModel.simulation.inputMoveY = my
          }
        )

        IconButton(
          onClick = { ordersDrawerOpen = !ordersDrawerOpen },
          modifier = Modifier
            .offset(
              x = posX(controlSettings.ordersTogglePos.xFrac, btnSize),
              y = posY(controlSettings.ordersTogglePos.yFrac, btnSize)
            )
            .size(btnSize)
            .background(if (ordersDrawerOpen) BrassAmber else HudTranslucent, CircleShape)
            .border(1.dp, BrassAmber, CircleShape)
            .testTag("toggle_orders_button")
        ) {
          Icon(
            Icons.Default.Campaign,
            contentDescription = "Orders",
            tint = if (ordersDrawerOpen) SlateCharcoal else WarmSand
          )
        }

        IconButton(
          onClick = { viewModel.simulation.cycleWeapon() },
          modifier = Modifier
            .offset(
              x = posX(controlSettings.switchWeaponPos.xFrac, btnSize),
              y = posY(controlSettings.switchWeaponPos.yFrac, btnSize)
            )
            .size(btnSize)
            .background(HudTranslucent, CircleShape)
            .border(1.dp, BorderOlive, CircleShape)
            .testTag("switch_weapon_button")
        ) {
          Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Weapon", tint = WarmSand)
        }

        IconButton(
          onClick = { viewModel.simulation.toggleScope() },
          modifier = Modifier
            .offset(
              x = posX(controlSettings.scopePos.xFrac, btnSize),
              y = posY(controlSettings.scopePos.yFrac, btnSize)
            )
            .size(btnSize)
            .background(if (hud.isScoped) BrassAmber else HudTranslucent, CircleShape)
            .border(1.dp, BrassAmber.copy(alpha = 0.7f), CircleShape)
            .testTag("scope_button")
        ) {
          Icon(
            Icons.Default.CenterFocusStrong,
            contentDescription = "Scope Zoom",
            tint = if (hud.isScoped) SlateCharcoal else WarmSand
          )
        }

        if (hud.playerRole == CombatRole.INFANTRY) {
          Surface(
            color = if (hud.crouching) BrassAmber else HudTranslucent,
            shape = CircleShape,
            modifier = Modifier
              .offset(
                x = posX(controlSettings.crouchPos.xFrac, btnSize),
                y = posY(controlSettings.crouchPos.yFrac, btnSize)
              )
              .size(btnSize)
              .border(1.dp, BorderOlive, CircleShape)
              .testTag("crouch_button"),
            onClick = { viewModel.simulation.toggleCrouch() }
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = if (hud.crouching) "قف" else "انحنِ",
                color = if (hud.crouching) SlateCharcoal else WarmSand,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .offset(
              x = posX(controlSettings.firePos.xFrac, fireSize),
              y = posY(controlSettings.firePos.yFrac, fireSize)
            )
            .size(fireSize)
            .background(AxisCrimson.copy(alpha = 0.88f), CircleShape)
            .border(2.5.dp, BrassAmber, CircleShape)
            .pointerInput(Unit) {
              awaitPointerEventScope {
                while (true) {
                  val event = awaitPointerEvent()
                  val pressed = event.changes.any { it.pressed }
                  viewModel.simulation.inputFiring = pressed
                }
              }
            }
            .testTag("fire_button"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            Icons.Default.MyLocation,
            contentDescription = "Fire Weapon",
            tint = WarmSand,
            modifier = Modifier.size(34.dp * scale)
          )
        }
      }
    }

    // 5. After-Action Victory / Defeat Overlay
    if (hud.matchOver) {
      val won = hud.winnerTeam == viewModel.args.team.name
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xBB0D120F)),
        contentAlignment = Alignment.Center
      ) {
        Surface(
          color = SlateSurface,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .padding(20.dp)
            .border(2.dp, if (won) BrassAmber else AxisCrimson, RoundedCornerShape(18.dp))
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = if (won) "نصر ساحق!" else "انتهت المعركة",
              style = MaterialTheme.typography.headlineMedium,
              color = if (won) BrassAmber else AxisCrimson
            )
            Text(
              text = if (won) "نجحت قوات ${viewModel.args.team.arabicLabel} في حسم الجبهة!" else "سيطر الخصم على الميدان هذه المرة.",
              style = MaterialTheme.typography.bodyLarge,
              color = WarmSand,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("القتلى والمدمرات: ${hud.kills}", color = MutedKhaki)
            Text("الجواسيس المكتشفون: ${hud.spiesEliminated}", color = BrassAmber)
            Text("الخنادق المحفورة: ${hud.trenchesDug}", color = MutedKhaki)
            Text("المتاريس المبنية: ${hud.barricadesBuilt}", color = MutedKhaki)
            Spacer(modifier = Modifier.height(10.dp))
            Button(
              onClick = {
                viewModel.finalizeBeforeExit()
                onExitToLobby()
              },
              colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("after_action_exit_button")
            ) {
              Text("العودة لغرفة العمليات", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // 6. Control Settings & HUD Finger-Position Editor
    if (showSettings && !showHudEditor) {
      ControlSettingsDialog(
        settings = controlSettings,
        gyroAvailable = viewModel.gyroAvailable,
        onSettingsChanged = viewModel::updateControlSettings,
        onOpenLayoutEditor = { showHudEditor = true },
        onDismiss = { showSettings = false }
      )
    }

    if (showHudEditor) {
      HudLayoutEditorOverlay(
        initialSettings = controlSettings,
        onSave = { updated ->
          viewModel.updateControlSettings(updated)
          showHudEditor = false
        },
        onCancel = { showHudEditor = false }
      )
    }
  }
}
