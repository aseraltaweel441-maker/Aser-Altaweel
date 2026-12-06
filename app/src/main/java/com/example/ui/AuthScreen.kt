package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.CombatRole
import com.example.data.MatchMode
import com.example.data.TeamFaction
import com.example.ui.theme.AlliedBlue
import com.example.ui.theme.AxisCrimson
import com.example.ui.theme.BorderOlive
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.MutedKhaki
import com.example.ui.theme.SlateCharcoal
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.WarmSand
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Suppress("DiscouragedApi")
private fun resolveDefaultWebClientId(context: Context): String? {
  val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
  if (resId == 0) return null
  return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

private fun safeFirebaseAuth() = runCatching { Firebase.auth }.getOrNull()

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  val auth = safeFirebaseAuth()
  if (auth == null) {
    onUnauthenticated()
    return
  }
  if (auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val activity = context.findActivity()
  val clientId = resolveDefaultWebClientId(context)
  if (activity == null || clientId == null) {
    onUnauthenticated()
    return
  }
  val googleIdOption = GetGoogleIdOption.Builder()
    .setFilterByAuthorizedAccounts(true)
    .setServerClientId(clientId)
    .setAutoSelectEnabled(true)
    .build()
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(googleIdOption)
    .build()

  scope.launch {
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  val auth = safeFirebaseAuth()
  val clientId = resolveDefaultWebClientId(context)
  if (auth == null || clientId == null) {
    onAuthError("ملف ربط Google غير مضمّن في نسخة GitHub الحالية — أضفه في Secrets أو العب وضع سولو فوراً بالأسفل.")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(signInOption)
    .build()

  scope.launch {
    try {
      val activity = context.findActivity()
      if (activity == null) {
        onAuthError("تعذر العثور على نافذة التطبيق لتسجيل الدخول")
        return@launch
      }
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("نوع بيانات الاعتماد غير متوقع")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: NoCredentialException) {
      Log.w("Auth", "No Google credentials found on device: ${e.message}", e)
      onAuthError("لا يوجد حساب Google مسجل على الجهاز — أضف حساب Google من إعدادات الهاتف ثم أعد المحاولة.")
    } catch (e: GetCredentialException) {
      Log.e("Auth", "Credential Manager error", e)
      onAuthError("تعذر إتمام تسجيل الدخول بحساب Google: ${e.errorMessage ?: e.localizedMessage ?: "خطأ في خدمات Google"}")
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "فشل تسجيل الدخول")
    }
  }
}

fun signOut(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        safeFirebaseAuth()?.signOut()
        onSignOutComplete()
      }
    }
  }
}

@Composable
fun AuthScreen(
  onAuthSuccess: () -> Unit,
  onPlayGuestOffline: ((CombatRole) -> Unit)? = null,
  onPlaySoloConfigured: ((TeamFaction, CombatRole, Int) -> Unit)? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var selectedMode by remember { mutableStateOf(MatchMode.SOLO) }
  var selectedTeam by remember { mutableStateOf(TeamFaction.ALLIES) }
  var selectedRole by remember { mutableStateOf(CombatRole.INFANTRY) }
  var aiCountPerTeam by remember { mutableIntStateOf(10) }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = onAuthSuccess,
      onUnauthenticated = {},
      scope = scope
    )
  }

  val startGoogleLogin = {
    errorMessage = null
    isLoading = true
    onGoogleSignInClicked(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = {
        isLoading = false
        onAuthSuccess()
      },
      onAuthError = { msg ->
        isLoading = false
        errorMessage = msg
      },
      scope = scope,
      onAuthCancelled = { isLoading = false }
    )
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(SlateCharcoal)
  ) {
    Image(
      painter = painterResource(id = R.drawable.bg_war_room_banner_1796493799565),
      contentDescription = "Frontline 1944 Coastal Battlefield",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xAA0D120F), Color(0xCC121614), Color(0xF5121614))
          )
        )
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Surface(
        color = SlateSurface.copy(alpha = 0.93f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
          .widthIn(max = 580.dp)
          .fillMaxWidth()
          .border(1.5.dp, BrassAmber.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          // Header with Emblem + Google Link Status
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_frontline_emblem_1796493778485),
              contentDescription = "Frontline 1944 Emblem",
              modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BrassAmber.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "FRONTLINE 1944",
                style = MaterialTheme.typography.headlineSmall,
                color = BrassAmber,
                fontWeight = FontWeight.ExtraBold
              )
              Text(
                text = "القائمة الرئيسية • سولو ومولتي • War Thunder طيران ودبابات",
                style = MaterialTheme.typography.bodySmall,
                color = WarmSand
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // First-Screen Mode Switcher: SOLO vs MULTIPLAYER
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            MatchMode.entries.forEach { mode ->
              val selected = selectedMode == mode
              Surface(
                color = if (selected) BrassAmber else SlateSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .border(1.dp, if (selected) BrassAmber else BorderOlive, RoundedCornerShape(10.dp))
                  .clickable { selectedMode = mode }
                  .testTag("menu_mode_${mode.name.lowercase()}")
              ) {
                Row(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center
                ) {
                  Icon(
                    imageVector = if (mode == MatchMode.SOLO) Icons.Default.Person else Icons.Default.Groups,
                    contentDescription = null,
                    tint = if (selected) SlateCharcoal else WarmSand,
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = if (mode == MatchMode.SOLO) "سولو (SOLO)" else "مولتي (MULTI)",
                    color = if (selected) SlateCharcoal else WarmSand,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                  )
                }
              }
            }
          }

          if (errorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = errorMessage!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
              textAlign = TextAlign.Center
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          if (selectedMode == MatchMode.SOLO && (onPlaySoloConfigured != null || onPlayGuestOffline != null)) {
            // Team Faction Row
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              TeamFaction.entries.forEach { team ->
                val isSelected = selectedTeam == team
                val teamColor = if (team == TeamFaction.ALLIES) AlliedBlue else AxisCrimson
                Surface(
                  color = if (isSelected) teamColor.copy(alpha = 0.28f) else SlateSurfaceElevated,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .border(1.5.dp, if (isSelected) teamColor else BorderOlive, RoundedCornerShape(8.dp))
                    .clickable { selectedTeam = team }
                    .testTag("guest_team_${team.name.lowercase()}")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(team.arabicLabel, color = WarmSand, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Role Selector Row
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              CombatRole.entries.forEach { role ->
                val selected = selectedRole == role
                val shortLabel = when (role) {
                  CombatRole.INFANTRY -> "مشاة"
                  CombatRole.TANK -> "دبابة"
                  CombatRole.NAVY -> "بحرية"
                  CombatRole.AIR -> "طيران"
                }
                Surface(
                  color = if (selected) BrassAmber.copy(alpha = 0.24f) else SlateSurfaceElevated,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(
                      width = if (selected) 1.5.dp else 1.dp,
                      color = if (selected) BrassAmber else BorderOlive,
                      shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { selectedRole = role }
                    .testTag("guest_role_${role.name.lowercase()}")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                      text = shortLabel,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) BrassAmber else WarmSand,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1
                    )
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // AI Army Size Selector (4..24 soldiers per team)
            AiArmySizePicker(
              aiCount = aiCountPerTeam,
              onAiCountChange = { aiCountPerTeam = it }
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
              onClick = {
                if (onPlaySoloConfigured != null) {
                  onPlaySoloConfigured(selectedTeam, selectedRole, aiCountPerTeam)
                } else {
                  onPlayGuestOffline?.invoke(selectedRole)
                }
              },
              enabled = !isLoading,
              colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("guest_offline_play_button")
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "التالي: خريطة الانتشار (${selectedRole.arabicLabel} • ${aiCountPerTeam}v${aiCountPerTeam})",
                fontWeight = FontWeight.ExtraBold
              )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = BorderOlive.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))
          } else if (selectedMode == MatchMode.MULTIPLAYER) {
            Surface(
              color = SlateSurfaceElevated,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, BrassAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            ) {
              Text(
                text = "وضع المولتي بلاير الحي (10 ضد 10) يحفظ تقدمك ويربطك مع اللاعبين عبر حساب Google.",
                color = WarmSand,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(12.dp)
              )
            }
            Spacer(modifier = Modifier.height(12.dp))
          }

          // Google Sign-In Link Button
          OutlinedButton(
            onClick = startGoogleLogin,
            enabled = !isLoading,
            border = BorderStroke(1.5.dp, BrassAmber),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("google_sign_in_button")
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = BrassAmber,
                strokeWidth = 2.5.dp
              )
            } else {
              Text(
                text = "ربط / تسجيل الدخول بحساب Google",
                color = BrassAmber,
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
fun AiArmySizePicker(
  aiCount: Int,
  onAiCountChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = SlateSurfaceElevated.copy(alpha = 0.85f),
    shape = RoundedCornerShape(10.dp),
    modifier = modifier
      .fillMaxWidth()
      .border(1.dp, BorderOlive, RoundedCornerShape(10.dp))
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "حجم جنود الـ AI (لكل فريق):",
          color = WarmSand,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "$aiCount ضد $aiCount",
          color = BrassAmber,
          fontSize = 13.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.testTag("ai_count_value_label")
        )
      }
      Slider(
        value = aiCount.toFloat(),
        onValueChange = { onAiCountChange(it.roundToInt().coerceIn(4, 24)) },
        valueRange = 4f..24f,
        steps = 19,
        colors = SliderDefaults.colors(
          thumbColor = BrassAmber,
          activeTrackColor = BrassAmber,
          inactiveTrackColor = BorderOlive
        ),
        modifier = Modifier.testTag("ai_count_slider")
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        listOf(4, 8, 10, 16, 24).forEach { preset ->
          val active = aiCount == preset
          Surface(
            color = if (active) BrassAmber else SlateCharcoal,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
              .weight(1f)
              .height(32.dp)
              .border(1.dp, if (active) BrassAmber else BorderOlive, RoundedCornerShape(6.dp))
              .clickable { onAiCountChange(preset) }
              .testTag("ai_preset_$preset")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "$preset",
                color = if (active) SlateCharcoal else WarmSand,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      }
    }
  }
}
