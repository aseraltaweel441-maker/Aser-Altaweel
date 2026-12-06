package com.example.ui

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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

@Composable
fun BattleScreen(
  viewModel: BattleViewModel,
  onExitToLobby: () -> Unit,
) {
  val hud by viewModel.hud.collectAsStateWithLifecycle()
  val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
  val controlSettings by viewModel.controlSettings.collectAsStateWithLifecycle()
  val remoteOrderBanner by viewModel.remoteOrderBanner.collectAsStateWithLifecycle()
  var ordersDrawerOpen by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showHudEditor by remember { mutableStateOf(false) }
  var glSurfaceRef by remember { mutableStateOf<GLSurfaceView?>(null) }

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
    // 1. Live 3D Low-Poly OpenGL ES 3.0 Battlefield
    AndroidView(
      factory = { ctx ->
        GLSurfaceView(ctx).apply {
          setEGLContextClientVersion(3)
          setRenderer(LowPolyRenderer(viewModel.simulation))
          renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
          glSurfaceRef = this
        }
      },
      modifier = Modifier.fillMaxSize()
    )

    // 2. First-Person Touch-Drag Look Surface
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

    // 3. Crosshair, Scope & Hit Marker Layer
    CrosshairOverlay(hud = hud)

    // 4. Tactical HUD Overlay
    Column(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // TOP BAR: Tickets, Zones A/B/C, Minimap & Exit
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top
        ) {
          // Score & Zones Bar
          Surface(
            color = HudTranslucent,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text("${hud.alliesTickets}", color = AlliedBlue, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              ZonePill("A", hud.zoneAOwner)
              ZonePill("B", hud.zoneBOwner)
              ZonePill("C", hud.zoneCOwner)
              Text("${hud.axisTickets}", color = AxisCrimson, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            TacticalMinimap(hud = hud)
            IconButton(
              onClick = { showSettings = true },
              modifier = Modifier
                .size(48.dp)
                .background(HudTranslucent, RoundedCornerShape(12.dp))
                .border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
                .testTag("battle_settings_button")
            ) {
              Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Control Settings",
                tint = BrassAmber
              )
            }
            IconButton(
              onClick = { viewModel.toggleMute() },
              modifier = Modifier
                .size(48.dp)
                .background(if (isMuted) AxisCrimson.copy(alpha = 0.75f) else HudTranslucent, RoundedCornerShape(12.dp))
                .border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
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
                .background(HudTranslucent, RoundedCornerShape(12.dp))
                .border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
                .testTag("exit_battle_button")
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = "Exit Battle",
                tint = WarmSand
              )
            }
          }
        }

        // 10-Soldier Squad Strip & Trench Indicator
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          SquadRosterBar(
            members = hud.squadMembers,
            modifier = Modifier.horizontalScroll(rememberScrollState())
          )
        }

        // Order / Remote Commander Notice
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
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
          }
        }
        // Spy Counter-Intelligence Alert Pill + Crosshair Target Inspection Hint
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
                text = "جواسيس متسللين: ${hud.activeSpyCount} | كُشفوا: ${hud.spiesEliminated}",
                color = WarmSand,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
              )
            }
          }
        }

        // Sleek single-row Orders Bar under top HUD (never overlaps bottom thumb controls)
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
            OrderChipButton(
              label = "هجوم A",
              active = hud.activeOrder == SquadOrderType.ATTACK_ZONE && hud.activeOrderTargetZone == CaptureZoneId.A,
              testTagName = "order_attack_a"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.A)
            }
            OrderChipButton(
              label = "هجوم B",
              active = hud.activeOrder == SquadOrderType.ATTACK_ZONE && hud.activeOrderTargetZone == CaptureZoneId.B,
              testTagName = "order_attack_b"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.B)
            }
            OrderChipButton(
              label = "هجوم C",
              active = hud.activeOrder == SquadOrderType.ATTACK_ZONE && hud.activeOrderTargetZone == CaptureZoneId.C,
              testTagName = "order_attack_c"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ZONE, CaptureZoneId.C)
            }
            OrderChipButton(
              label = "دفاع A",
              active = hud.activeOrder == SquadOrderType.DEFEND_ZONE && hud.activeOrderTargetZone == CaptureZoneId.A,
              testTagName = "order_defend_a"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.A)
            }
            OrderChipButton(
              label = "دفاع B",
              active = hud.activeOrder == SquadOrderType.DEFEND_ZONE && hud.activeOrderTargetZone == CaptureZoneId.B,
              testTagName = "order_defend_b"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.B)
            }
            OrderChipButton(
              label = "دفاع C",
              active = hud.activeOrder == SquadOrderType.DEFEND_ZONE && hud.activeOrderTargetZone == CaptureZoneId.C,
              testTagName = "order_defend_c"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DEFEND_ZONE, CaptureZoneId.C)
            }
            OrderChipButton(
              label = "هاجم قائد العدو",
              active = hud.activeOrder == SquadOrderType.ATTACK_ENEMY_COMMANDER,
              testTagName = "order_attack_commander"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.ATTACK_ENEMY_COMMANDER)
            }
            OrderChipButton(
              label = "احفر خندق",
              active = hud.activeOrder == SquadOrderType.DIG_TRENCH,
              testTagName = "order_dig_trench"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.DIG_TRENCH)
            }
            OrderChipButton(
              label = "ابني متراس",
              active = hud.activeOrder == SquadOrderType.BUILD_BARRICADE,
              testTagName = "order_build_barricade"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.BUILD_BARRICADE)
            }
            OrderChipButton(
              label = "اتبعني",
              active = hud.activeOrder == SquadOrderType.FOLLOW_ME,
              testTagName = "order_follow_me"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.FOLLOW_ME)
            }
            OrderChipButton(
              label = "تغطية",
              active = hud.activeOrder == SquadOrderType.HOLD_POSITION,
              testTagName = "order_hold"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.HOLD_POSITION)
            }
            OrderChipButton(
              label = "إصلاح الدبابة",
              active = hud.activeOrder == SquadOrderType.REPAIR_SUPPORT,
              testTagName = "order_repair"
            ) {
              viewModel.simulation.issueSquadOrder(SquadOrderType.REPAIR_SUPPORT)
            }
          }
        }
      }

      // MIDDLE: Respawn notice if killed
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

        // Bottom Center: Weapon/HP Pill
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Surface(
            color = HudTranslucent,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .widthIn(max = 260.dp)
              .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "HP ${hud.playerHp}/${hud.playerMaxHp}",
                  color = if (hud.playerHp > 40) SuccessGreen else AxisCrimson,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp
                )
                Text(
                  text = "قتلى: ${hud.kills}",
                  color = BrassAmber,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp
                )
                if (hud.inTrench) {
                  Text(
                    text = "داخل خندق (+55% حماية)",
                    color = SuccessGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
              Text(
                text = hud.activeWeapon.arabicName,
                color = WarmSand,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1
              )
            }
          }
        }
      }

    // 4b. Customizable Finger-Position Touch Controls Layer
    if (!hud.matchOver && !showHudEditor) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .safeDrawingPadding()
          .navigationBarsPadding()
      ) {
        val scale = controlSettings.buttonScale
        val joySize = 116.dp * scale
        val fireSize = 76.dp * scale
        val btnSize = (48.dp * scale).coerceAtLeast(48.dp)

        fun posX(frac: Float, itemSize: androidx.compose.ui.unit.Dp) =
          (maxWidth * frac - itemSize / 2f).coerceIn(0.dp, maxWidth - itemSize)
        fun posY(frac: Float, itemSize: androidx.compose.ui.unit.Dp) =
          (maxHeight * frac - itemSize / 2f).coerceIn(64.dp, maxHeight - itemSize)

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
