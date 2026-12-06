package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CaptureZoneId
import com.example.data.CombatRole
import com.example.data.TeamFaction
import com.example.engine.HudSnapshot
import com.example.engine.SquadMemberHud
import com.example.engine.degToRad
import com.example.ui.theme.AlliedBlue
import com.example.ui.theme.AxisCrimson
import com.example.ui.theme.BorderOlive
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.HudTranslucent
import com.example.ui.theme.MutedKhaki
import com.example.ui.theme.SlateCharcoal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarmSand
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FpsCounterBadge(
  fps: Int,
  modifier: Modifier = Modifier,
) {
  val fpsColor = when {
    fps >= 50 -> SuccessGreen
    fps >= 30 -> BrassAmber
    else -> AxisCrimson
  }
  Surface(
    color = HudTranslucent,
    shape = RoundedCornerShape(8.dp),
    modifier = modifier
      .border(1.dp, fpsColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
      .testTag("fps_counter_badge")
  ) {
    Text(
      text = "FPS $fps",
      color = fpsColor,
      fontSize = 12.sp,
      fontWeight = FontWeight.ExtraBold,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
    )
  }
}

@Composable
fun AirThrottleSlider(
  throttle: Float,
  speedKmh: Int,
  altitudeM: Int,
  stallWarning: Boolean,
  airborne: Boolean,
  gearDown: Boolean,
  onThrottleChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val pct = (throttle * 100f).roundToInt()
  val isWep = throttle > 0.98f
  Surface(
    color = HudTranslucent,
    shape = RoundedCornerShape(12.dp),
    modifier = modifier
      .width(74.dp)
      .border(1.dp, if (stallWarning) AxisCrimson else BrassAmber.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
      .testTag("air_throttle_slider")
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Text(
        text = if (airborne) "جوي" else "على المدرج",
        color = if (airborne) SuccessGreen else BrassAmber,
        fontSize = 9.sp,
        fontWeight = FontWeight.ExtraBold
      )
      Text(
        text = if (isWep) "WEP" else "THR $pct%",
        color = if (isWep) AxisCrimson else BrassAmber,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold
      )
      Box(
        modifier = Modifier
          .width(26.dp)
          .height(98.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(SlateCharcoal)
          .border(1.dp, BorderOlive, RoundedCornerShape(8.dp))
          .pointerInput(Unit) {
            detectVerticalDragGestures { change, dragAmount ->
              change.consume()
              val next = (throttle - dragAmount / 180f).coerceIn(0f, 1.10f)
              onThrottleChange(next)
            }
          },
        contentAlignment = Alignment.BottomCenter
      ) {
        val fillFrac = (throttle / 1.10f).coerceIn(0.03f, 1f)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(fillFrac)
            .background(
              when {
                isWep -> AxisCrimson
                throttle > 0.7f -> BrassAmber
                else -> SuccessGreen
              }
            )
        )
      }
      Text(text = "$speedKmh km/h", color = if (stallWarning) AxisCrimson else WarmSand, fontSize = 9.sp, fontWeight = FontWeight.Bold)
      Text(text = "ALT ${altitudeM}m", color = MutedKhaki, fontSize = 9.sp)
      Text(
        text = if (gearDown) "GEAR DN" else "GEAR UP",
        color = if (gearDown) BrassAmber else MutedKhaki,
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
fun TankCrewHudPanel(
  hud: HudSnapshot,
  onToggleRoofSeat: () -> Unit,
  onToggleRoofAi: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = HudTranslucent,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier
      .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
      .testTag("tank_telemetry_badge")
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Hull vs Turret vs Roof MG Compass Diagram
      Canvas(modifier = Modifier.size(36.dp)) {
        val c = center
        drawCircle(color = BrassAmber.copy(alpha = 0.25f), radius = size.minDimension * 0.48f, style = Stroke(width = 1.5f))
        rotate(degrees = hud.tankHullYaw, pivot = c) {
          drawRect(
            color = MutedKhaki.copy(alpha = 0.85f),
            topLeft = Offset(c.x - 6.dp.toPx(), c.y - 9.dp.toPx()),
            size = Size(12.dp.toPx(), 18.dp.toPx()),
            style = Stroke(width = 1.8f)
          )
        }
        rotate(degrees = hud.tankTurretYaw, pivot = c) {
          drawLine(color = BrassAmber, start = c, end = Offset(c.x, c.y - 14.dp.toPx()), strokeWidth = 2.6f)
        }
        rotate(degrees = hud.tankRoofYaw, pivot = c) {
          drawLine(
            color = if (hud.tankRoofAiManned || hud.tankInRoofSeat) SuccessGreen else WarmSand,
            start = c,
            end = Offset(c.x, c.y - 11.dp.toPx()),
            strokeWidth = 1.6f
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "G:${hud.tankGearLabel}",
            color = BrassAmber,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
          )
          Text(text = "${hud.tankSpeedKmh} km/h", color = WarmSand, fontSize = 10.sp, fontWeight = FontWeight.Bold)
          Text(
            text = if (hud.tankReloadProgress >= 0.99f) "جاهز" else "تلقيم",
            color = if (hud.tankReloadProgress >= 0.99f) SuccessGreen else BrassAmber,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Box(
          modifier = Modifier
            .width(104.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(SlateCharcoal)
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(hud.tankReloadProgress)
              .height(4.dp)
              .background(if (hud.tankReloadProgress >= 0.99f) SuccessGreen else BrassAmber)
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Surface(
            color = if (hud.tankRoofAiManned) SuccessGreen else SlateCharcoal,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
              .height(28.dp)
              .border(1.dp, if (hud.tankRoofAiManned) SuccessGreen else BorderOlive, RoundedCornerShape(6.dp))
              .clickable(onClick = onToggleRoofAi)
              .testTag("tank_roof_ai_button")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
              Text(
                text = if (hud.tankRoofAiManned) "رامي AI ✓" else "رامي AI",
                color = if (hud.tankRoofAiManned) SlateCharcoal else WarmSand,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
          Surface(
            color = if (hud.tankInRoofSeat) BrassAmber else SlateCharcoal,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
              .height(28.dp)
              .border(1.dp, BrassAmber.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
              .clickable(onClick = onToggleRoofSeat)
              .testTag("tank_roof_seat_button")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
              Text(
                text = if (hud.tankInRoofSeat) "المدفع الرئيسي" else "الرشاش العلوي",
                color = if (hud.tankInRoofSeat) SlateCharcoal else BrassAmber,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun NavyBridgeHudPanel(
  hud: HudSnapshot,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = HudTranslucent,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier
      .border(1.dp, Color(0xFF4BA3E3), RoundedCornerShape(10.dp))
      .testTag("navy_bridge_panel")
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text("جسر المدمرة البحرية", color = Color(0xFF70C5FF), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = hud.activeWeapon.arabicName, color = WarmSand, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(
          text = if (hud.tankReloadProgress >= 0.99f) "البطارية جاهزة" else "تذخير...",
          color = if (hud.tankReloadProgress >= 0.99f) SuccessGreen else BrassAmber,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
fun FlagCaptureProgressBanner(
  hud: HudSnapshot,
  modifier: Modifier = Modifier,
) {
  if (hud.activeCaptureZoneName.isBlank()) return
  val barColor = when (hud.activeCaptureColorTeam) {
    "ALLIES" -> AlliedBlue
    "AXIS" -> AxisCrimson
    else -> WarmSand
  }
  val ownerText = when (hud.activeCaptureColorTeam) {
    "ALLIES" -> "علم الحلفاء يرتفع"
    "AXIS" -> "علم المحور يرتفع"
    else -> "إنزال علم الخصم..."
  }
  Surface(
    color = HudTranslucent,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier
      .border(1.5.dp, barColor, RoundedCornerShape(10.dp))
      .testTag("flag_capture_banner")
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "${hud.activeCaptureZoneName} — $ownerText",
          color = WarmSand,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold
        )
        Text(
          text = "${hud.activeCaptureProgressAbs}%",
          color = barColor,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
      Box(
        modifier = Modifier
          .width(190.dp)
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(SlateCharcoal)
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth((hud.activeCaptureProgressAbs / 100f).coerceIn(0.04f, 1f))
            .height(6.dp)
            .background(barColor)
        )
      }
    }
  }
}

@Composable
fun InfantryWeaponStrip(
  activeIndex: Int,
  onSelectWeapon: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val labels = listOf("SMG", "قنص", "HMG", "صاروخ", "حفر", "متراس")
  Row(
    modifier = modifier
      .background(HudTranslucent, RoundedCornerShape(10.dp))
      .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
      .padding(horizontal = 6.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    labels.forEachIndexed { idx, label ->
      val active = idx == activeIndex
      Surface(
        color = if (active) BrassAmber else SlateCharcoal,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
          .height(32.dp)
          .border(1.dp, if (active) BrassAmber else BorderOlive, RoundedCornerShape(6.dp))
          .clickable { onSelectWeapon(idx) }
          .testTag("infantry_weapon_$idx")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
          Text(
            text = label,
            color = if (active) SlateCharcoal else WarmSand,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
fun VirtualJoystick(
  modifier: Modifier = Modifier,
  size: androidx.compose.ui.unit.Dp = 116.dp,
  onMoveChanged: (x: Float, y: Float) -> Unit,
) {
  var knobOffset by remember { mutableStateOf(Offset.Zero) }
  val scale = (size.value / 116f).coerceIn(0.75f, 1.4f)
  val maxRadius = 46f * scale

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(HudTranslucent)
      .border(1.5.dp, BrassAmber.copy(alpha = 0.55f), CircleShape)
      .pointerInput(maxRadius) {
        detectDragGestures(
          onDragEnd = {
            knobOffset = Offset.Zero
            onMoveChanged(0f, 0f)
          },
          onDragCancel = {
            knobOffset = Offset.Zero
            onMoveChanged(0f, 0f)
          },
          onDrag = { change, dragAmount ->
            change.consume()
            val next = knobOffset + dragAmount
            val dist = hypot(next.x, next.y)
            val clamped = if (dist > maxRadius) {
              Offset(next.x * (maxRadius / dist), next.y * (maxRadius / dist))
            } else next
            knobOffset = clamped
            onMoveChanged(
              (clamped.x / maxRadius).coerceIn(-1f, 1f),
              (-clamped.y / maxRadius).coerceIn(-1f, 1f)
            )
          }
        )
      },
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val c = center
      drawCircle(color = BrassAmber.copy(alpha = 0.25f), radius = this.size.minDimension * 0.36f, center = c, style = Stroke(width = 2f))
      drawCircle(color = BrassAmber.copy(alpha = 0.88f), radius = (22f * scale).dp.toPx(), center = c + knobOffset)
    }
  }
}

@Composable
fun TacticalMinimap(
  hud: HudSnapshot,
  modifier: Modifier = Modifier,
) {
  Canvas(
    modifier = modifier
      .size(86.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xD6121A16))
      .border(1.5.dp, BrassAmber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
  ) {
    val w = size.width
    val h = size.height
    fun mapX(wx: Float): Float = ((90f - wx) / 180f).coerceIn(0.03f, 0.97f) * w
    fun mapZ(wz: Float): Float = ((90f - wz) / 180f).coerceIn(0.03f, 0.97f) * h

    val seaTop = mapZ(-12f)
    drawRect(
      color = Color(0xFF1A4B7C),
      topLeft = Offset(0f, seaTop),
      size = Size(w, h - seaTop)
    )

    listOf(
      Triple(CaptureZoneId.A, hud.zoneAOwner, "A"),
      Triple(CaptureZoneId.B, hud.zoneBOwner, "B"),
      Triple(CaptureZoneId.C, hud.zoneCOwner, "C"),
    ).forEach { (zone, owner, _) ->
      val col = when (owner) {
        "ALLIES" -> AlliedBlue
        "AXIS" -> AxisCrimson
        else -> WarmSand
      }
      drawCircle(
        color = col.copy(alpha = 0.45f),
        radius = 7.dp.toPx(),
        center = Offset(mapX(zone.worldX), mapZ(zone.worldZ)),
        style = Stroke(width = 2.dp.toPx())
      )
    }

    for (b in hud.minimapBlips) {
      val bx = mapX(b.x)
      val bz = mapZ(b.z)
      val col = if (b.team == TeamFaction.ALLIES) AlliedBlue else AxisCrimson
      when (b.kind) {
        "PLAYER" -> {
          val rad = degToRad(hud.playerYaw)
          val tip = Offset(bx - sin(rad) * 10f, bz - cos(rad) * 10f)
          drawLine(color = BrassAmber, start = Offset(bx, bz), end = tip, strokeWidth = 3f)
          drawCircle(color = BrassAmber, radius = 4.dp.toPx(), center = Offset(bx, bz))
        }
        "TANK" -> drawRect(color = col, topLeft = Offset(bx - 4f, bz - 4f), size = Size(8f, 8f))
        "SHIP" -> drawRect(color = Color.Cyan, topLeft = Offset(bx - 6f, bz - 3f), size = Size(12f, 6f))
        "COMMANDER" -> {
          val path = Path().apply {
            moveTo(bx, bz - 6f)
            lineTo(bx + 5f, bz)
            lineTo(bx, bz + 6f)
            lineTo(bx - 5f, bz)
            close()
          }
          drawPath(path, color = col)
          drawPath(path, color = BrassAmber, style = Stroke(width = 1.5f))
        }
        "PLANE" -> {
          val path = Path().apply {
            moveTo(bx, bz - 5f)
            lineTo(bx - 4f, bz + 4f)
            lineTo(bx + 4f, bz + 4f)
            close()
          }
          drawPath(path, color = Color.Yellow)
        }
        else -> drawCircle(color = if (b.kind == "SQUAD") SuccessGreen else col, radius = 2.dp.toPx(), center = Offset(bx, bz))
      }
    }
  }
}

@Composable
fun CrosshairOverlay(hud: HudSnapshot) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f

    if (hud.damageFlashAlpha > 0.01f) {
      drawRect(color = Color.Red.copy(alpha = hud.damageFlashAlpha * 0.35f))
    }

    if (hud.playerRole == CombatRole.AIR) {
      // War Thunder gunsight circle + banked artificial horizon wings
      drawCircle(
        color = BrassAmber.copy(alpha = 0.55f),
        radius = 24.dp.toPx(),
        center = Offset(cx, cy),
        style = Stroke(width = 2f)
      )
      drawCircle(color = BrassAmber, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
      rotate(degrees = -hud.airRollDeg, pivot = Offset(cx, cy)) {
        val wing = 48.dp.toPx()
        val inner = 26.dp.toPx()
        drawLine(SuccessGreen.copy(alpha = 0.7f), Offset(cx - wing, cy), Offset(cx - inner, cy), strokeWidth = 2.5f)
        drawLine(SuccessGreen.copy(alpha = 0.7f), Offset(cx + inner, cy), Offset(cx + wing, cy), strokeWidth = 2.5f)
      }
    } else if (hud.isScoped) {
      drawCircle(color = Color.Black.copy(alpha = 0.72f), radius = size.minDimension * 0.48f, style = Stroke(width = size.minDimension * 0.25f))
      drawLine(color = BrassAmber, start = Offset(cx - 80f, cy), end = Offset(cx + 80f, cy), strokeWidth = 2f)
      drawLine(color = BrassAmber, start = Offset(cx, cy - 80f), end = Offset(cx, cy + 80f), strokeWidth = 2f)
    } else {
      val gap = 8.dp.toPx()
      val len = 10.dp.toPx()
      val col = WarmSand.copy(alpha = 0.85f)
      drawLine(col, Offset(cx - gap - len, cy), Offset(cx - gap, cy), strokeWidth = 2.2f)
      drawLine(col, Offset(cx + gap, cy), Offset(cx + gap + len, cy), strokeWidth = 2.2f)
      drawLine(col, Offset(cx, cy - gap - len), Offset(cx, cy - gap), strokeWidth = 2.2f)
      drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + gap + len), strokeWidth = 2.2f)
    }

    if (hud.hitMarkerAlpha > 0.01f) {
      val hmCol = BrassAmber.copy(alpha = hud.hitMarkerAlpha)
      val d1 = 8.dp.toPx()
      val d2 = 16.dp.toPx()
      drawLine(hmCol, Offset(cx - d2, cy - d2), Offset(cx - d1, cy - d1), strokeWidth = 3f)
      drawLine(hmCol, Offset(cx + d1, cy - d1), Offset(cx + d2, cy - d2), strokeWidth = 3f)
      drawLine(hmCol, Offset(cx - d2, cy + d2), Offset(cx - d1, cy + d1), strokeWidth = 3f)
      drawLine(hmCol, Offset(cx + d1, cy + d1), Offset(cx + d2, cy + d2), strokeWidth = 3f)
    }
  }
}

@Composable
fun SquadRosterBar(members: List<SquadMemberHud>, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .background(HudTranslucent, RoundedCornerShape(10.dp))
      .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
      .padding(horizontal = 8.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = "فرقتي (${members.size}):",
      style = MaterialTheme.typography.labelSmall,
      color = BrassAmber,
      fontSize = 10.sp
    )
    members.forEach { m ->
      val hpRatio = (m.hp.toFloat() / m.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(26.dp)
          .background(
            if (m.alive) SlateCharcoal.copy(alpha = 0.85f) else AxisCrimson.copy(alpha = 0.3f),
            RoundedCornerShape(4.dp)
          )
          .padding(vertical = 2.dp)
      ) {
        Text(
          text = m.soldierClass.shortCode,
          color = if (m.alive) WarmSand else MutedKhaki,
          fontSize = 8.sp,
          fontWeight = FontWeight.Bold
        )
        Box(
          modifier = Modifier
            .fillMaxWidth(0.8f)
            .height(3.dp)
            .background(Color.DarkGray)
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(if (m.alive) hpRatio else 0f)
              .height(3.dp)
              .background(if (hpRatio > 0.4f) SuccessGreen else AxisCrimson)
          )
        }
      }
    }
  }
}

@Composable
fun ZonePill(label: String, owner: String) {
  val bg = when (owner) {
    "ALLIES" -> AlliedBlue
    "AXIS" -> AxisCrimson
    else -> SlateCharcoal
  }
  Box(
    modifier = Modifier
      .size(24.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(bg)
      .border(1.dp, BrassAmber.copy(alpha = 0.7f), RoundedCornerShape(6.dp)),
    contentAlignment = Alignment.Center
  ) {
    Text(text = label, color = WarmSand, fontWeight = FontWeight.Bold, fontSize = 11.sp)
  }
}

@Composable
fun OrderChipButton(
  label: String,
  active: Boolean = false,
  testTagName: String,
  onClick: () -> Unit,
) {
  Surface(
    color = if (active) BrassAmber else HudTranslucent,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .height(48.dp)
      .border(1.dp, if (active) BrassAmber else BrassAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .testTag(testTagName)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
      Text(
        text = label,
        color = if (active) SlateCharcoal else WarmSand,
        style = MaterialTheme.typography.labelLarge,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
    }
  }
}
