package com.example.ui

import android.app.Activity
import android.content.Context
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
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.CombatRole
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
  val clientId = resolveDefaultWebClientId(context)
  if (clientId == null) {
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
      val cred = credentialManager.getCredential(context, request).credential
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
    onAuthError("تسجيل الدخول عبر Google غير مفعّل في نسخة GitHub (ينقصها google-services.json). يمكنك اللعب فوراً بالأسفل عبر «لعب كضيف الآن».")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(signInOption)
    .build()

  scope.launch {
    try {
      val activity = context as? Activity
      if (activity == null) {
        onAuthError("Activity context required for sign-in")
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
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var selectedGuestRole by remember { mutableStateOf(CombatRole.INFANTRY) }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = onAuthSuccess,
      onUnauthenticated = {},
      scope = scope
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
            colors = listOf(
              Color(0xAA0D120F),
              Color(0xCC121614),
              Color(0xF2121614)
            )
          )
        )
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Surface(
        color = SlateSurface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
          .widthIn(max = 460.dp)
          .fillMaxWidth()
          .border(1.5.dp, BrassAmber.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_frontline_emblem_1796493778485),
              contentDescription = "Frontline 1944 Emblem",
              modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BrassAmber.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "FRONTLINE 1944",
                style = MaterialTheme.typography.headlineMedium,
                color = BrassAmber,
                fontWeight = FontWeight.ExtraBold
              )
              Text(
                text = "حرب عالمية ثانية 3D • بر وبحر وجو",
                style = MaterialTheme.typography.bodyMedium,
                color = WarmSand
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            FeatureChip(icon = Icons.Default.MilitaryTech, text = "سولو + 10v10")
            FeatureChip(icon = Icons.Default.Shield, text = "خنادق ومتاريس")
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

          Spacer(modifier = Modifier.height(14.dp))

          Button(
            onClick = {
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
            },
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(
              containerColor = BrassAmber,
              contentColor = SlateCharcoal
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("google_sign_in_button")
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = SlateCharcoal,
                strokeWidth = 2.5.dp
              )
            } else {
              Text(
                text = "Sign in with Google • دخول القيادة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
              )
            }
          }

          if (onPlayGuestOffline != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = BorderOlive.copy(alpha = 0.65f))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "تجربة فورية كضيف (سولو أوفلاين ضد البوتات):",
              style = MaterialTheme.typography.bodySmall,
              color = MutedKhaki,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              CombatRole.entries.forEach { role ->
                val selected = selectedGuestRole == role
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
                    .clickable { selectedGuestRole = role }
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
            OutlinedButton(
              onClick = { onPlayGuestOffline(selectedGuestRole) },
              enabled = !isLoading,
              border = BorderStroke(1.5.dp, BrassAmber.copy(alpha = 0.8f)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("guest_offline_play_button")
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, tint = BrassAmber)
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "لعب كضيف الآن (${selectedGuestRole.arabicLabel})",
                color = WarmSand,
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
private fun FeatureChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
  Row(
    modifier = Modifier
      .background(SlateCharcoal.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
      .border(1.dp, BrassAmber.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(icon, contentDescription = null, tint = BrassAmber, modifier = Modifier.size(16.dp))
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = WarmSand)
  }
}
