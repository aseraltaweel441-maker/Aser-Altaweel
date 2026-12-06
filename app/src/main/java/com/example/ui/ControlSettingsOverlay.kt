package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ControlSettings
import com.example.data.GyroMode
import com.example.data.HudControlId
import com.example.ui.theme.AxisCrimson
import com.example.ui.theme.BorderOlive
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.HudTranslucent
import com.example.ui.theme.MutedKhaki
import com.example.ui.theme.OliveDrab
import com.example.ui.theme.SlateCharcoal
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarmSand
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlSettingsDialog(
  settings: ControlSettings,
  gyroAvailable: Boolean,
  onSettingsChanged: (ControlSettings) -> Unit,
  onOpenLayoutEditor: () -> Unit,
  onDismiss: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xC80D120F))
      .clickable(onClick = onDismiss)
      .safeDrawingPadding()
      .padding(16.dp),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      color = SlateSurface,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier
        .widthIn(max = 500.dp)
        .fillMaxWidth()
        .border(1.5.dp, BrassAmber.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {}
        )
    ) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = BrassAmber)
            Text(
              text = "إعدادات التحكم والحساسية",
              style = MaterialTheme.typography.titleLarge,
              color = BrassAmber
            )
          }
          Surface(
            color = if (gyroAvailable) SuccessGreen.copy(alpha = 0.2f) else SlateSurfaceElevated,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.border(1.dp, if (gyroAvailable) SuccessGreen else BorderOlive, RoundedCornerShape(8.dp))
          ) {
            Text(
              text = if (gyroAvailable) "جيروسكوب متاح" else "بدون مستشعر جيروسكوب",
              color = if (gyroAvailable) SuccessGreen else MutedKhaki,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }

        // 1. Touch Look Sensitivity
        SensitivitySliderRow(
          title = "حساسية الالتفاف والكاميرا",
          value = settings.lookSensitivity,
          range = 0.3f..2.5f,
          testTagName = "slider_look_sensitivity",
          onValueChange = { onSettingsChanged(settings.copy(lookSensitivity = it)) }
        )

        // 2. Scoped / Sniper Sensitivity
        SensitivitySliderRow(
          title = "حساسية المنظار والقنص",
          value = settings.scopeSensitivity,
          range = 0.2f..2.0f,
          testTagName = "slider_scope_sensitivity",
          onValueChange = { onSettingsChanged(settings.copy(scopeSensitivity = it)) }
        )

        // 3. Gyroscope Mode & Sensitivity
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(SlateSurfaceElevated, RoundedCornerShape(12.dp))
            .border(1.dp, BorderOlive, RoundedCornerShape(12.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = BrassAmber, modifier = Modifier.size(18.dp))
            Text(
              text = "نظام الجيروسكوب (التوجيه بتحريك الهاتف)",
              style = MaterialTheme.typography.titleSmall,
              color = WarmSand,
              fontWeight = FontWeight.Bold
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            GyroMode.entries.forEach { mode ->
              val selected = settings.gyroMode == mode
              Surface(
                color = if (selected) BrassAmber else SlateCharcoal,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                  .height(48.dp)
                  .border(1.dp, if (selected) BrassAmber else BorderOlive, RoundedCornerShape(8.dp))
                  .clickable { onSettingsChanged(settings.copy(gyroMode = mode)) }
                  .testTag("gyro_mode_${mode.name.lowercase()}")
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                  Text(
                    text = mode.arabicLabel,
                    color = if (selected) SlateCharcoal else WarmSand,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }

          SensitivitySliderRow(
            title = "حساسية الجيروسكوب",
            value = settings.gyroSensitivity,
            range = 0.2f..2.8f,
            testTagName = "slider_gyro_sensitivity",
            onValueChange = { onSettingsChanged(settings.copy(gyroSensitivity = it)) }
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "عكس محور الجيروسكوب العمودي",
              color = WarmSand,
              style = MaterialTheme.typography.bodyMedium
            )
            Switch(
              checked = settings.invertGyroY,
              onCheckedChange = { onSettingsChanged(settings.copy(invertGyroY = it)) },
              colors = SwitchDefaults.colors(checkedThumbColor = SlateCharcoal, checkedTrackColor = BrassAmber),
              modifier = Modifier.testTag("switch_invert_gyro")
            )
          }
        }

        // 4. Button Size Scale
        SensitivitySliderRow(
          title = "حجم أزرار وكريات التحكم",
          value = settings.buttonScale,
          range = 0.8f..1.35f,
          testTagName = "slider_button_scale",
          onValueChange = { onSettingsChanged(settings.copy(buttonScale = it)) }
        )

        // 5. Open Draggable HUD Finger-Position Customizer
        Button(
          onClick = onOpenLayoutEditor,
          colors = ButtonDefaults.buttonColors(containerColor = OliveDrab, contentColor = WarmSand),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .border(1.dp, BrassAmber, RoundedCornerShape(12.dp))
            .testTag("open_hud_editor_button")
        ) {
          Icon(Icons.Default.OpenWith, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("تخصيص مواضع الأصابع (تحريك الكريات)", fontWeight = FontWeight.Bold)
        }

        // Footer actions
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = { onSettingsChanged(ControlSettings()) },
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("reset_all_settings_button")
          ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = MutedKhaki)
            Spacer(modifier = Modifier.width(4.dp))
            Text("افتراضي", color = MutedKhaki)
          }
          Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
            modifier = Modifier
              .weight(1.4f)
              .height(48.dp)
              .testTag("close_settings_button")
          ) {
            Icon(Icons.Default.Check, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("تم", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun SensitivitySliderRow(
  title: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  testTagName: String,
  onValueChange: (Float) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(text = title, color = WarmSand, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
      Text(
        text = "${(value * 100f).roundToInt()}%",
        color = BrassAmber,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold
      )
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = BrassAmber,
        activeTrackColor = BrassAmber,
        inactiveTrackColor = BorderOlive
      ),
      modifier = Modifier.testTag(testTagName)
    )
  }
}

@Composable
fun HudLayoutEditorOverlay(
  initialSettings: ControlSettings,
  onSave: (ControlSettings) -> Unit,
  onCancel: () -> Unit,
) {
  var draft by remember(initialSettings) { mutableStateOf(initialSettings) }
  val density = LocalDensity.current

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xDA0F1411))
      .safeDrawingPadding()
      .navigationBarsPadding()
  ) {
    // Tactical alignment grid
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stepX = size.width / 8f
      val stepY = size.height / 6f
      for (i in 1..7) {
        drawLine(BorderOlive.copy(alpha = 0.28f), Offset(stepX * i, 0f), Offset(stepX * i, size.height), strokeWidth = 1f)
      }
      for (j in 1..5) {
        drawLine(BorderOlive.copy(alpha = 0.28f), Offset(0f, stepY * j), Offset(size.width, stepY * j), strokeWidth = 1f)
      }
    }

    // Top control bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .align(Alignment.TopCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      OutlinedButton(
        onClick = { draft = draft.withDefaultLayout() },
        modifier = Modifier
          .height(48.dp)
          .testTag("reset_hud_layout_button")
      ) {
        Icon(Icons.Default.RestartAlt, contentDescription = null, tint = WarmSand)
        Spacer(modifier = Modifier.width(4.dp))
        Text("إرجاع الافتراضي", color = WarmSand, fontSize = 12.sp)
      }

      Surface(
        color = HudTranslucent,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, BrassAmber.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
      ) {
        Text(
          text = "اسحب الكريات لموضع أصابعك",
          color = BrassAmber,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onCancel,
          modifier = Modifier.height(48.dp)
        ) {
          Text("إلغاء", color = MutedKhaki, fontSize = 12.sp)
        }
        Button(
          onClick = { onSave(draft) },
          colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = SlateCharcoal),
          modifier = Modifier
            .height(48.dp)
            .testTag("save_hud_layout_button")
        ) {
          Icon(Icons.Default.Check, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text("حفظ", fontWeight = FontWeight.Bold)
        }
      }
    }

    // Draggable finger-position circles
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val widthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
      val heightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
      val scale = draft.buttonScale

      HudControlId.entries.forEach { controlId ->
        val baseSizeDp = when (controlId) {
          HudControlId.JOYSTICK -> 116.dp * scale
          HudControlId.FIRE -> 76.dp * scale
          else -> (48.dp * scale).coerceAtLeast(48.dp)
        }
        val pt = draft.positionOf(controlId)
        val xDp = (maxWidth * pt.xFrac - baseSizeDp / 2f).coerceIn(0.dp, maxWidth - baseSizeDp)
        val yDp = (maxHeight * pt.yFrac - baseSizeDp / 2f).coerceIn(70.dp, maxHeight - baseSizeDp)

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .offset(x = xDp, y = yDp)
            .pointerInput(controlId, widthPx, heightPx) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                val cur = draft.positionOf(controlId)
                val nx = cur.xFrac + dragAmount.x / widthPx
                val ny = cur.yFrac + dragAmount.y / heightPx
                draft = draft.withPosition(controlId, nx, ny)
              }
            }
            .testTag("drag_control_${controlId.name.lowercase()}")
        ) {
          Box(
            modifier = Modifier
              .size(baseSizeDp)
              .clip(CircleShape)
              .background(
                if (controlId == HudControlId.FIRE) AxisCrimson.copy(alpha = 0.72f)
                else HudTranslucent
              )
              .border(2.dp, BrassAmber, CircleShape),
            contentAlignment = Alignment.Center
          ) {
            when (controlId) {
              HudControlId.JOYSTICK -> Text("حركة", color = WarmSand, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              HudControlId.FIRE -> Icon(Icons.Default.MyLocation, contentDescription = controlId.arabicLabel, tint = WarmSand, modifier = Modifier.size(30.dp))
              HudControlId.SCOPE -> Icon(Icons.Default.CenterFocusStrong, contentDescription = controlId.arabicLabel, tint = WarmSand)
              HudControlId.CROUCH -> Text("انحناء", color = WarmSand, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              HudControlId.SWITCH_WEAPON -> Icon(Icons.Default.SwapHoriz, contentDescription = controlId.arabicLabel, tint = WarmSand)
              HudControlId.ORDERS_TOGGLE -> Icon(Icons.Default.Campaign, contentDescription = controlId.arabicLabel, tint = WarmSand)
            }
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = controlId.arabicLabel,
            color = BrassAmber,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
              .background(SlateCharcoal.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
              .padding(horizontal = 4.dp, vertical = 1.dp)
          )
        }
      }
    }
  }
}
