package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CaptureZoneId
import com.example.data.CombatRole
import com.example.data.DeploymentSpawnPoint
import com.example.data.TeamFaction
import com.example.engine.degToRad
import com.example.ui.theme.AlliedBlue
import com.example.ui.theme.AxisCrimson
import com.example.ui.theme.BorderOlive
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.MutedKhaki
import com.example.ui.theme.OliveDrab
import com.example.ui.theme.SlateCharcoal
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarmSand
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun DeploymentMapScreen(
  team: TeamFaction,
  initialRole: CombatRole,
  aiCountPerTeam: Int,
  isMultiplayer: Boolean,
  onDeploy: (CombatRole, DeploymentSpawnPoint) -> Unit,
  onBack: () -> Unit,
) {
  var selectedRole by remember(initialRole) { mutableStateOf(initialRole) }
  val availableSpawns = remember(team, selectedRole) {
    DeploymentSpawnPoint.optionsFor(team, selectedRole)
  }
  var selectedSpawn by remember(team, selectedRole) {
    mutableStateOf(availableSpawns.first())
  }

  BackHandler { onBack() }

  val teamColor = if (team == TeamFaction.ALLIES) AlliedBlue else AxisCrimson

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(SlateCharcoal)
      .safeDrawingPadding()
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(12.dp)
    ) {
      val wideLayout = maxWidth > 620.dp
      if (wideLayout) {
        Row(
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          OverheadTacticalMapCanvas(
            team = team,
            selectedRole = selectedRole,
            availableSpawns = availableSpawns,
            selectedSpawn = selectedSpawn,
            onSelectSpawn = { selectedSpawn = it },
            modifier = Modifier
              .weight(1.25f)
              .fillMaxHeight()
          )
          DeploymentSidebar(
            team = team,
            teamColor = teamColor,
            aiCountPerTeam = aiCountPerTeam,
            isMultiplayer = isMultiplayer,
            selectedRole = selectedRole,
            availableSpawns = availableSpawns,
            selectedSpawn = selectedSpawn,
            scrollable = true,
            onSelectRole = {
              selectedRole = it
              selectedSpawn = DeploymentSpawnPoint.optionsFor(team, it).first()
            },
            onSelectSpawn = { selectedSpawn = it },
            onDeploy = { onDeploy(selectedRole, selectedSpawn) },
            onBack = onBack,
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
          )
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OverheadTacticalMapCanvas(
            team = team,
            selectedRole = selectedRole,
            availableSpawns = availableSpawns,
            selectedSpawn = selectedSpawn,
            onSelectSpawn = { selectedSpawn = it },
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(1.12f)
          )
          DeploymentSidebar(
            team = team,
            teamColor = teamColor,
            aiCountPerTeam = aiCountPerTeam,
            isMultiplayer = isMultiplayer,
            selectedRole = selectedRole,
            availableSpawns = availableSpawns,
            selectedSpawn = selectedSpawn,
            scrollable = false,
            onSelectRole = {
              selectedRole = it
              selectedSpawn = DeploymentSpawnPoint.optionsFor(team, it).first()
            },
            onSelectSpawn = { selectedSpawn = it },
            onDeploy = { onDeploy(selectedRole, selectedSpawn) },
            onBack = onBack,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }
  }
}

@Composable
private fun OverheadTacticalMapCanvas(
  team: TeamFaction,
  selectedRole: CombatRole,
  availableSpawns: List<DeploymentSpawnPoint>,
  selectedSpawn: DeploymentSpawnPoint,
  onSelectSpawn: (DeploymentSpawnPoint) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier
      .border(1.5.dp, BrassAmber.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
      .testTag("overhead_deployment_map")
  ) {
    Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(12.dp))
          .pointerInput(availableSpawns) {
            detectTapGestures { tap ->
              val w = size.width.toFloat()
              val h = size.height.toFloat()
              var closest: DeploymentSpawnPoint? = null
              var bestDist = Float.MAX_VALUE
              for (sp in availableSpawns) {
                val sx = ((90f - sp.worldX) / 180f) * w
                val sz = ((90f - sp.worldZ) / 180f) * h
                val d = hypot(tap.x - sx, tap.y - sz)
                if (d < bestDist && d < 95f) {
                  bestDist = d
                  closest = sp
                }
              }
              if (closest != null) onSelectSpawn(closest)
            }
          }
      ) {
        val w = size.width
        val h = size.height
        fun mapX(wx: Float): Float = ((90f - wx) / 180f).coerceIn(0f, 1f) * w
        fun mapZ(wz: Float): Float = ((90f - wz) / 180f).coerceIn(0f, 1f) * h

        // Grass countryside base
        drawRect(color = Color(0xFF395430), size = size)

        // East hills & ridge
        drawOval(
          color = Color(0xFF476339),
          topLeft = Offset(mapX(42f), mapZ(62f)),
          size = Size(w * 0.30f, h * 0.30f)
        )

        // Normandy Coastal Sand Beach
        val beachTop = mapZ(8f)
        val seaTop = mapZ(-5f)
        drawRect(
          color = Color(0xFFC5B17E),
          topLeft = Offset(0f, beachTop),
          size = Size(w, seaTop - beachTop)
        )

        // North Ocean
        drawRect(
          color = Color(0xFF1A4B7C),
          topLeft = Offset(0f, seaTop),
          size = Size(w, h - seaTop)
        )

        // Winding Coastal Creek (z ~ 25) + Stone Bridge at x = 0
        val creekY = mapZ(26f)
        drawLine(
          color = Color(0xFF236694),
          start = Offset(mapX(36f), creekY + h * 0.02f),
          end = Offset(mapX(-42f), creekY - h * 0.02f),
          strokeWidth = 9.dp.toPx()
        )
        drawRect(
          color = Color(0xFF888276),
          topLeft = Offset(mapX(3.5f), creekY - 9f),
          size = Size(w * 0.045f, 18f)
        )

        // Main Roads + Village Cobblestone Plaza (Zone B)
        drawLine(
          color = Color(0xFF6B5D45),
          start = Offset(mapX(0f), mapZ(76f)),
          end = Offset(mapX(0f), mapZ(10f)),
          strokeWidth = 6.dp.toPx()
        )
        drawLine(
          color = Color(0xFF6B5D45),
          start = Offset(mapX(-52f), mapZ(34f)),
          end = Offset(mapX(52f), mapZ(34f)),
          strokeWidth = 5.dp.toPx()
        )
        drawCircle(
          color = Color(0xFF7B746A),
          radius = 16.dp.toPx(),
          center = Offset(mapX(CaptureZoneId.B.worldX), mapZ(CaptureZoneId.B.worldZ))
        )

        // West Allies Airfield Concrete Runway + Hangars
        val westLeft = mapX(-52f)
        val westRight = mapX(-64f)
        val westTop = mapZ(48f)
        val westBottom = mapZ(12f)
        drawRect(
          color = Color(0xFF5D6064),
          topLeft = Offset(westLeft, westTop),
          size = Size(westRight - westLeft, westBottom - westTop)
        )
        drawLine(
          color = Color.White.copy(alpha = 0.8f),
          start = Offset((westLeft + westRight) * 0.5f, westTop + 6f),
          end = Offset((westLeft + westRight) * 0.5f, westBottom - 6f),
          strokeWidth = 2.dp.toPx()
        )

        // East Axis Airfield Concrete Runway + Hangars
        val eastLeft = mapX(64f)
        val eastRight = mapX(52f)
        val eastTop = mapZ(70f)
        val eastBottom = mapZ(22f)
        drawRect(
          color = Color(0xFF5D6064),
          topLeft = Offset(eastLeft, eastTop),
          size = Size(eastRight - eastLeft, eastBottom - eastTop)
        )
        drawLine(
          color = Color.White.copy(alpha = 0.8f),
          start = Offset((eastLeft + eastRight) * 0.5f, eastTop + 6f),
          end = Offset((eastLeft + eastRight) * 0.5f, eastBottom - 6f),
          strokeWidth = 2.dp.toPx()
        )

        // Harbor Pier & Lighthouse Marker
        drawRect(
          color = Color(0xFF7D5D3B),
          topLeft = Offset(mapX(-36f), mapZ(4f)),
          size = Size(w * 0.025f, h * 0.09f)
        )

        // Capture Zones A / B / C
        listOf(CaptureZoneId.A, CaptureZoneId.B, CaptureZoneId.C).forEach { z ->
          val cx = mapX(z.worldX)
          val cz = mapZ(z.worldZ)
          drawCircle(
            color = BrassAmber.copy(alpha = 0.25f),
            radius = 18.dp.toPx(),
            center = Offset(cx, cz)
          )
          drawCircle(
            color = BrassAmber,
            radius = 18.dp.toPx(),
            center = Offset(cx, cz),
            style = Stroke(width = 2.dp.toPx())
          )
        }

        // Available Spawn Points ("الجهة") with heading arrows
        val teamColor = if (team == TeamFaction.ALLIES) AlliedBlue else AxisCrimson
        for (sp in availableSpawns) {
          val sx = mapX(sp.worldX)
          val sz = mapZ(sp.worldZ)
          val isSelected = sp == selectedSpawn
          val rad = degToRad(sp.initialYaw)
          val arrowEnd = Offset(sx - sin(rad) * 26f, sz - cos(rad) * 26f)

          if (isSelected) {
            drawCircle(
              color = BrassAmber.copy(alpha = 0.32f),
              radius = 22.dp.toPx(),
              center = Offset(sx, sz)
            )
          }
          drawLine(
            color = if (isSelected) BrassAmber else teamColor,
            start = Offset(sx, sz),
            end = arrowEnd,
            strokeWidth = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx()
          )
          drawCircle(
            color = if (isSelected) BrassAmber else teamColor,
            radius = if (isSelected) 10.dp.toPx() else 7.dp.toPx(),
            center = Offset(sx, sz)
          )
          drawCircle(
            color = SlateCharcoal,
            radius = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx(),
            center = Offset(sx, sz)
          )
        }
      }

      // Top Map Legend Badges
      Row(
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Surface(color = SlateCharcoal.copy(alpha = 0.85f), shape = RoundedCornerShape(8.dp)) {
          Text(
            text = "الخريطة التكتيكية من فوق — اضغط على نقطة الانطلاق",
            color = BrassAmber,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
      Surface(
        color = SlateCharcoal.copy(alpha = 0.85f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(6.dp)
      ) {
        Text(
          text = "A الشاطئ • B البلدة والجسر • C التلال • ✈ مدارج إقلاع غربي/شرقي",
          color = WarmSand,
          fontSize = 10.sp,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
      }
    }
  }
}

@Composable
private fun DeploymentSidebar(
  team: TeamFaction,
  teamColor: Color,
  aiCountPerTeam: Int,
  isMultiplayer: Boolean,
  selectedRole: CombatRole,
  availableSpawns: List<DeploymentSpawnPoint>,
  selectedSpawn: DeploymentSpawnPoint,
  scrollable: Boolean,
  onSelectRole: (CombatRole) -> Unit,
  onSelectSpawn: (DeploymentSpawnPoint) -> Unit,
  onDeploy: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.border(1.dp, BorderOlive, RoundedCornerShape(16.dp))
  ) {
    Column(
      modifier = Modifier
        .padding(14.dp)
        .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .background(SlateSurfaceElevated, CircleShape)
              .testTag("deployment_back_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = WarmSand)
          }
          Column {
            Text("خريطة الانتشار", color = BrassAmber, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(
              text = "${team.arabicLabel} • ${if (isMultiplayer) "مولتي" else "سولو"} • ${aiCountPerTeam}v${aiCountPerTeam} بوت",
              color = teamColor,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      Text("١. اختر السلاح / الوحدة:", color = WarmSand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CombatRole.entries.forEach { role ->
          val active = selectedRole == role
          val label = when (role) {
            CombatRole.INFANTRY -> "مشاة"
            CombatRole.TANK -> "دبابة"
            CombatRole.NAVY -> "بحرية"
            CombatRole.AIR -> "طيران"
          }
          Surface(
            color = if (active) BrassAmber else SlateSurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .weight(1f)
              .height(52.dp)
              .border(1.dp, if (active) BrassAmber else BorderOlive, RoundedCornerShape(10.dp))
              .clickable { onSelectRole(role) }
              .testTag("map_role_${role.name.lowercase()}")
          ) {
            Column(
              modifier = Modifier.fillMaxSize(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Icon(
                imageVector = when (role) {
                  CombatRole.INFANTRY -> Icons.Default.MilitaryTech
                  CombatRole.TANK -> Icons.Default.Security
                  CombatRole.NAVY -> Icons.Default.DirectionsBoat
                  CombatRole.AIR -> Icons.Default.FlightTakeoff
                },
                contentDescription = label,
                tint = if (active) SlateCharcoal else WarmSand,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = label,
                color = if (active) SlateCharcoal else WarmSand,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      }

      Text("٢. اختر جهة الانطلاق على الخريطة:", color = WarmSand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        availableSpawns.forEach { sp ->
          val active = selectedSpawn == sp
          Surface(
            color = if (active) OliveDrab.copy(alpha = 0.55f) else SlateSurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) BrassAmber else BorderOlive,
                shape = RoundedCornerShape(10.dp)
              )
              .clickable { onSelectSpawn(sp) }
              .testTag("spawn_point_${sp.name.lowercase()}")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = sp.arabicLabel,
                color = if (active) BrassAmber else WarmSand,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
              )
              if (selectedRole == CombatRole.AIR) {
                Text("إقلاع من المدرج", color = SuccessGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      if (selectedRole == CombatRole.AIR) {
        Surface(
          color = SlateCharcoal.copy(alpha = 0.75f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, BrassAmber.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
        ) {
          Text(
            text = "ملاحظة الإقلاع: تبدأ طائرتك على المدرج — ارفع الثروتل (WEP) واضغط «إقلاع» عند تسارعها!",
            color = MutedKhaki,
            fontSize = 11.sp,
            modifier = Modifier.padding(8.dp)
          )
        }
      }

      Button(
        onClick = onDeploy,
        colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("deploy_from_map_button")
      ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "انطلاق: ${selectedSpawn.arabicLabel}",
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1
        )
      }
    }
  }
}
