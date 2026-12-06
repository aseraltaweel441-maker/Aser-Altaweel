package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CombatRole
import com.example.data.CommandRank
import com.example.data.MatchMode
import com.example.data.MatchRoom
import com.example.data.TeamFaction
import com.example.data.UserProfile
import com.example.ui.theme.AlliedBlue
import com.example.ui.theme.AxisCrimson
import com.example.ui.theme.BorderOlive
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.MutedKhaki
import com.example.ui.theme.OliveDrab
import com.example.ui.theme.SlateCharcoal
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.WarmSand

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarRoomLobbyScreen(
  viewModel: LobbyViewModel,
  onLaunchBattle: (BattleLaunchArgs) -> Unit,
  onSignedOut: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }

  val selection by viewModel.selection.collectAsStateWithLifecycle()
  val controlSettings by viewModel.controlSettings.collectAsStateWithLifecycle()
  val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
  val matchesState by viewModel.openMatchesState.collectAsStateWithLifecycle()
  val actionError by viewModel.actionError.collectAsStateWithLifecycle()
  val isLaunching by viewModel.isLaunching.collectAsStateWithLifecycle()
  var showSettings by remember { mutableStateOf(false) }
  var showHudEditor by remember { mutableStateOf(false) }

  BackHandler(enabled = showSettings || showHudEditor) {
    if (showHudEditor) showHudEditor = false else showSettings = false
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(SlateCharcoal)
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      // Hero Banner Header
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = SlateSurface,
          modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .border(1.dp, BorderOlive, RoundedCornerShape(16.dp))
        ) {
          Box(modifier = Modifier.fillMaxWidth()) {
            Image(
              painter = painterResource(id = R.drawable.bg_war_room_banner_1796493799565),
              contentDescription = "War Room Map",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
            )
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .background(
                  Brush.verticalGradient(
                    listOf(Color(0x55121614), Color(0xEE121614))
                  )
                )
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "FRONTLINE 1944",
                  style = MaterialTheme.typography.headlineMedium,
                  color = BrassAmber
                )
                Text(
                  text = "غرفة العمليات — اختيار السلاح والفرقة",
                  style = MaterialTheme.typography.titleMedium,
                  color = WarmSand
                )
                Spacer(modifier = Modifier.height(6.dp))
                val profile = (profileState as? UiState.Success)?.data
                CareerBadgeRow(profile = profile)
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                  onClick = { showSettings = true },
                  modifier = Modifier
                    .size(48.dp)
                    .background(SlateCharcoal.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                    .border(1.dp, BrassAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .testTag("lobby_settings_button")
                ) {
                  Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Control Settings",
                    tint = BrassAmber
                  )
                }
                IconButton(
                  onClick = {
                    signOut(credentialManager, scope, onSignOutComplete = onSignedOut)
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .background(SlateCharcoal.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                    .testTag("sign_out_button")
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Sign Out",
                    tint = WarmSand
                  )
                }
              }
            }
          }
        }
      }

      // Error banner if any
      if (actionError != null) {
        item {
          Surface(
            color = AxisCrimson.copy(alpha = 0.2f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .widthIn(max = 720.dp)
              .fillMaxWidth()
              .border(1.dp, AxisCrimson, RoundedCornerShape(10.dp))
              .clickable { viewModel.clearError() }
          ) {
            Text(
              text = actionError!!,
              color = WarmSand,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(12.dp)
            )
          }
        }
      }

      // Mode Toggle: Solo vs Bots OR Multiplayer 10v10
      item {
        Row(
          modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          MatchMode.entries.forEach { mode ->
            val selected = selection.mode == mode
            Surface(
              color = if (selected) BrassAmber else SlateSurface,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .border(1.dp, if (selected) BrassAmber else BorderOlive, RoundedCornerShape(12.dp))
                .clickable { viewModel.setMode(mode) }
                .testTag("mode_${mode.name.lowercase()}")
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
              ) {
                Icon(
                  imageVector = if (mode == MatchMode.SOLO) Icons.Default.Person else Icons.Default.Groups,
                  contentDescription = null,
                  tint = if (selected) SlateCharcoal else WarmSand,
                  modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = mode.arabicLabel,
                  style = MaterialTheme.typography.titleMedium,
                  color = if (selected) SlateCharcoal else WarmSand,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }

      // Faction & Role Selection
      item {
        Surface(
          color = SlateSurface,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .border(1.dp, BorderOlive, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = "١. اختر المعسكر والدور القتالي (منظور الشخص الأول)",
              style = MaterialTheme.typography.titleMedium,
              color = BrassAmber
            )

            // Team Faction Row
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              TeamFaction.entries.forEach { team ->
                val isSelected = selection.team == team
                val teamColor = if (team == TeamFaction.ALLIES) AlliedBlue else AxisCrimson
                Surface(
                  color = if (isSelected) teamColor.copy(alpha = 0.25f) else SlateSurfaceElevated,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.5.dp, if (isSelected) teamColor else BorderOlive, RoundedCornerShape(10.dp))
                    .clickable { viewModel.setTeam(team) }
                    .testTag("team_${team.name.lowercase()}")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                      text = team.arabicLabel,
                      style = MaterialTheme.typography.titleMedium,
                      color = WarmSand,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            }

            // Combat Branch Grid (Infantry, Tank, Navy, Air)
            FlowRow(
              maxItemsInEachRow = 2,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              CombatRole.entries.forEach { role ->
                val isSelected = selection.role == role
                Surface(
                  color = if (isSelected) OliveDrab.copy(alpha = 0.55f) else SlateSurfaceElevated,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .border(
                      width = if (isSelected) 2.dp else 1.dp,
                      color = if (isSelected) BrassAmber else BorderOlive,
                      shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { viewModel.setRole(role) }
                    .testTag("role_${role.name.lowercase()}")
                ) {
                  Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Icon(
                        imageVector = roleIcon(role),
                        contentDescription = role.englishLabel,
                        tint = if (isSelected) BrassAmber else WarmSand,
                        modifier = Modifier.size(22.dp)
                      )
                      Text(
                        text = role.arabicLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = WarmSand
                      )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = role.subtitleAr,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MutedKhaki
                    )
                  }
                }
              }
            }

            // AI Army Size Selector (4..24 soldiers per team)
            AiArmySizePicker(
              aiCount = selection.aiCountPerTeam,
              onAiCountChange = viewModel::setAiCountPerTeam
            )

            // Dynamic Squad Composition Preview & Battlefield Map Briefing
            Surface(
              color = SlateCharcoal.copy(alpha = 0.7f),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "قوات الميدان (${selection.aiCountPerTeam} ضد ${selection.aiCountPerTeam} جنود AI + دبابات وسفن وطائرات):",
                  style = MaterialTheme.typography.labelLarge,
                  color = BrassAmber
                )
                Text(
                  text = "تشكيلة متنوعة: قناص • رشاش ثقيل • رشاش خفيف • مهندس • حافر خنادق • باني متاريس",
                  style = MaterialTheme.typography.bodyMedium,
                  color = WarmSand
                )
                Text(
                  text = "مخطط الخريطة (180×180م): البحر شمالاً للمدمرات • الشاطئ الرملي • المنطقة A (الشاطئ الغربي) • B (الخنادق الوسطى) • C (التلال المحصنة)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MutedKhaki
                )
                Text(
                  text = "تحذير أمني: جواسيس العدو يتنكرون بين جنودك — راقب اختلاف الحذاء أو اللباس أو العتاد أو الشارات أو السلاح واقتلهم فوراً!",
                  style = MaterialTheme.typography.bodySmall,
                  color = AxisCrimson
                )
              }
            }
          }
        }
      }

      // Launch Solo OR Create/Join Multiplayer 10v10
      if (selection.mode == MatchMode.SOLO) {
        item {
          Button(
            onClick = { viewModel.launchSoloBattle(onLaunchBattle) },
            enabled = !isLaunching,
            colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .widthIn(max = 720.dp)
              .fillMaxWidth()
              .height(58.dp)
              .testTag("launch_solo_button")
          ) {
            if (isLaunching) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp), color = SlateCharcoal, strokeWidth = 2.dp)
            } else {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "التالي: خريطة الانتشار (${selection.role.arabicLabel})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      } else {
        item {
          Surface(
            color = SlateSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .widthIn(max = 720.dp)
              .fillMaxWidth()
              .border(1.dp, BorderOlive, RoundedCornerShape(16.dp))
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "٢. القيادة وغرف المولتي بلاير (حتى ١٠ ضد ١٠)",
                style = MaterialTheme.typography.titleMedium,
                color = BrassAmber
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CommandRank.entries.forEach { rank ->
                  val selected = selection.commandRank == rank
                  Surface(
                    color = if (selected) OliveDrab.copy(alpha = 0.6f) else SlateSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                      .weight(1f)
                      .border(1.dp, if (selected) BrassAmber else BorderOlive, RoundedCornerShape(10.dp))
                      .clickable { viewModel.setCommandRank(rank) }
                  ) {
                    Text(
                      text = rank.arabicLabel,
                      style = MaterialTheme.typography.bodyMedium,
                      color = WarmSand,
                      modifier = Modifier.padding(10.dp)
                    )
                  }
                }
              }

              OutlinedTextField(
                value = selection.roomTitle,
                onValueChange = viewModel::setRoomTitle,
                label = { Text("اسم غرفة المعركة") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = BrassAmber,
                  unfocusedBorderColor = BorderOlive,
                  focusedTextColor = WarmSand,
                  unfocusedTextColor = WarmSand
                ),
                modifier = Modifier.fillMaxWidth()
              )

              Button(
                onClick = { viewModel.createAndJoinMultiplayerRoom(onLaunchBattle) },
                enabled = !isLaunching,
                colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(52.dp)
                  .testTag("create_room_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("إنشاء غرفة 10v10 والانتشار فوراً", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        // Open Multiplayer Rooms List
        when (val state = matchesState) {
          is UiState.Loading -> {
            item {
              CircularProgressIndicator(color = BrassAmber, modifier = Modifier.padding(16.dp))
            }
          }
          is UiState.Error -> {
            item {
              Text(
                text = state.message,
                color = AxisCrimson,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp)
              )
            }
          }
          is UiState.Success -> {
            if (state.data.isEmpty()) {
              item {
                Surface(
                  color = SlateSurface,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
                ) {
                  Text(
                    text = "لا توجد غرف مفتوحة حالياً — أنشئ غرفة 10v10 لتبدأ المعركة وينضم اللاعبون مع البوتات!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedKhaki,
                    modifier = Modifier.padding(16.dp)
                  )
                }
              }
            } else {
              items(state.data, key = { it.id }) { room ->
                MultiplayerRoomCard(
                  room = room,
                  isLaunching = isLaunching,
                  onJoin = { viewModel.joinExistingMultiplayerRoom(room, onLaunchBattle) }
                )
              }
            }
          }
        }
      }
    }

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

@Composable
private fun CareerBadgeRow(profile: UserProfile?) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val kills = profile?.kills ?: 0L
    val wins = profile?.wins ?: 0L
    val trenches = profile?.trenchesDug ?: 0L
    StatMiniPill("انتصارات: $wins")
    StatMiniPill("قتلى: $kills")
    StatMiniPill("خنادق: $trenches")
  }
}

@Composable
private fun StatMiniPill(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = WarmSand,
    modifier = Modifier
      .background(SlateCharcoal.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
      .border(1.dp, BrassAmber.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
      .padding(horizontal = 8.dp, vertical = 4.dp)
  )
}

@Composable
private fun MultiplayerRoomCard(
  room: MatchRoom,
  isLaunching: Boolean,
  onJoin: () -> Unit,
) {
  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier
      .widthIn(max = 720.dp)
      .fillMaxWidth()
      .border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = room.title, style = MaterialTheme.typography.titleMedium, color = WarmSand)
        Text(
          text = "اللاعبون: ${room.playerCount}/${room.maxPlayers} (+ بوتات تكتيكية) • الحلفاء ${room.alliesTickets} - المحور ${room.axisTickets}",
          style = MaterialTheme.typography.bodyMedium,
          color = MutedKhaki
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Button(
        onClick = onJoin,
        enabled = !isLaunching,
        colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
        modifier = Modifier.height(48.dp)
      ) {
        Text("انضمام", fontWeight = FontWeight.Bold)
      }
    }
  }
}

private fun roleIcon(role: CombatRole): ImageVector = when (role) {
  CombatRole.INFANTRY -> Icons.Default.MilitaryTech
  CombatRole.TANK -> Icons.Default.Security
  CombatRole.NAVY -> Icons.Default.DirectionsBoat
  CombatRole.AIR -> Icons.Default.Flight
}
