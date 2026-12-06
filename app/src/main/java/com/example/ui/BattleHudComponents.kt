package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CaptureZoneId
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
import kotlin.math.sin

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
      .size(98.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(Color(0xD6121A16))
      .border(1.5.dp, BrassAmber.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
  ) {
    val w = size.width
    val h = size.height
    fun mapX(wx: Float): Float = ((90f - wx) / 180f).coerceIn(0.03f, 0.97f) * w
    fun mapZ(wz: Float): Float = ((90f - wz) / 180f).coerceIn(0.03f, 0.97f) * h

    // Sea zone bottom band (Z < -12)
    val seaTop = mapZ(-12f)
    drawRect(
      color = Color(0xFF1A4B7C),
      topLeft = Offset(0f, seaTop),
      size = androidx.compose.ui.geometry.Size(w, h - seaTop)
    )

    // Capture Zones A, B, C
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
        radius = 8.dp.toPx(),
        center = Offset(mapX(zone.worldX), mapZ(zone.worldZ)),
        style = Stroke(width = 2.dp.toPx())
      )
    }

    // Blips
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
        "TANK" -> drawRect(color = col, topLeft = Offset(bx - 4f, bz - 4f), size = androidx.compose.ui.geometry.Size(8f, 8f))
        "SHIP" -> drawRect(color = Color.Cyan, topLeft = Offset(bx - 6f, bz - 3f), size = androidx.compose.ui.geometry.Size(12f, 6f))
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
        else -> drawCircle(color = if (b.kind == "SQUAD") SuccessGreen else col, radius = 2.2.dp.toPx(), center = Offset(bx, bz))
      }
    }
  }
}

@Composable
fun CrosshairOverlay(hud: HudSnapshot) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f

    // Damage red vignette
    if (hud.damageFlashAlpha > 0.01f) {
      drawRect(color = Color.Red.copy(alpha = hud.damageFlashAlpha * 0.35f))
    }

    if (hud.isScoped) {
      // Sniper / Binocular tactical reticle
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

    // Hit marker X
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
      .padding(horizontal = 8.dp, vertical = 5.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = "فرقتي (10):",
      style = MaterialTheme.typography.labelSmall,
      color = BrassAmber,
      fontSize = 10.sp
    )
    members.forEach { m ->
      val hpRatio = (m.hp.toFloat() / m.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(28.dp)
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
      .size(28.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(bg)
      .border(1.dp, BrassAmber.copy(alpha = 0.7f), RoundedCornerShape(6.dp)),
    contentAlignment = Alignment.Center
  ) {
    Text(text = label, color = WarmSand, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
