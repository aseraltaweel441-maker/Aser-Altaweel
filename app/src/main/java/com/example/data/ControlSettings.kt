package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class GyroMode(val arabicLabel: String) {
  OFF("إيقاف"),
  SCOPE_ONLY("مع المنظار فقط"),
  ALWAYS_ON("مفعل دائماً");

  companion object {
    fun safeFrom(raw: String?): GyroMode =
      entries.firstOrNull { it.name == raw } ?: SCOPE_ONLY
  }
}

enum class HudControlId(val arabicLabel: String, val defaultX: Float, val defaultY: Float) {
  JOYSTICK("عصا الحركة", 0.14f, 0.78f),
  FIRE("زر الإطلاق", 0.88f, 0.78f),
  SCOPE("المنظار", 0.76f, 0.63f),
  CROUCH("انحناء", 0.89f, 0.59f),
  SWITCH_WEAPON("تبديل سلاح", 0.66f, 0.69f),
  ORDERS_TOGGLE("الأوامر", 0.75f, 0.82f),
}

data class HudControlPoint(
  val xFrac: Float,
  val yFrac: Float,
)

data class ControlSettings(
  val lookSensitivity: Float = 1.0f,
  val scopeSensitivity: Float = 0.7f,
  val gyroMode: GyroMode = GyroMode.SCOPE_ONLY,
  val gyroSensitivity: Float = 1.0f,
  val invertGyroY: Boolean = false,
  val buttonScale: Float = 1.0f,
  val joystickPos: HudControlPoint = HudControlPoint(HudControlId.JOYSTICK.defaultX, HudControlId.JOYSTICK.defaultY),
  val firePos: HudControlPoint = HudControlPoint(HudControlId.FIRE.defaultX, HudControlId.FIRE.defaultY),
  val scopePos: HudControlPoint = HudControlPoint(HudControlId.SCOPE.defaultX, HudControlId.SCOPE.defaultY),
  val crouchPos: HudControlPoint = HudControlPoint(HudControlId.CROUCH.defaultX, HudControlId.CROUCH.defaultY),
  val switchWeaponPos: HudControlPoint = HudControlPoint(HudControlId.SWITCH_WEAPON.defaultX, HudControlId.SWITCH_WEAPON.defaultY),
  val ordersTogglePos: HudControlPoint = HudControlPoint(HudControlId.ORDERS_TOGGLE.defaultX, HudControlId.ORDERS_TOGGLE.defaultY),
) {
  fun positionOf(id: HudControlId): HudControlPoint = when (id) {
    HudControlId.JOYSTICK -> joystickPos
    HudControlId.FIRE -> firePos
    HudControlId.SCOPE -> scopePos
    HudControlId.CROUCH -> crouchPos
    HudControlId.SWITCH_WEAPON -> switchWeaponPos
    HudControlId.ORDERS_TOGGLE -> ordersTogglePos
  }

  fun withPosition(id: HudControlId, xFrac: Float, yFrac: Float): ControlSettings {
    val pt = HudControlPoint(xFrac.coerceIn(0.07f, 0.93f), yFrac.coerceIn(0.18f, 0.91f))
    return when (id) {
      HudControlId.JOYSTICK -> copy(joystickPos = pt)
      HudControlId.FIRE -> copy(firePos = pt)
      HudControlId.SCOPE -> copy(scopePos = pt)
      HudControlId.CROUCH -> copy(crouchPos = pt)
      HudControlId.SWITCH_WEAPON -> copy(switchWeaponPos = pt)
      HudControlId.ORDERS_TOGGLE -> copy(ordersTogglePos = pt)
    }
  }

  fun withDefaultLayout(): ControlSettings = copy(
    buttonScale = 1.0f,
    joystickPos = HudControlPoint(HudControlId.JOYSTICK.defaultX, HudControlId.JOYSTICK.defaultY),
    firePos = HudControlPoint(HudControlId.FIRE.defaultX, HudControlId.FIRE.defaultY),
    scopePos = HudControlPoint(HudControlId.SCOPE.defaultX, HudControlId.SCOPE.defaultY),
    crouchPos = HudControlPoint(HudControlId.CROUCH.defaultX, HudControlId.CROUCH.defaultY),
    switchWeaponPos = HudControlPoint(HudControlId.SWITCH_WEAPON.defaultX, HudControlId.SWITCH_WEAPON.defaultY),
    ordersTogglePos = HudControlPoint(HudControlId.ORDERS_TOGGLE.defaultX, HudControlId.ORDERS_TOGGLE.defaultY),
  )
}

private val Context.controlSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "frontline_control_settings"
)

class ControlSettingsStore(context: Context) {
  private val dataStore = context.applicationContext.controlSettingsDataStore

  val settingsFlow: Flow<ControlSettings> = dataStore.data.map { prefs ->
    ControlSettings(
      lookSensitivity = (prefs[KEY_LOOK_SENS] ?: 1.0f).coerceIn(0.3f, 2.5f),
      scopeSensitivity = (prefs[KEY_SCOPE_SENS] ?: 0.7f).coerceIn(0.2f, 2.0f),
      gyroMode = GyroMode.safeFrom(prefs[KEY_GYRO_MODE]),
      gyroSensitivity = (prefs[KEY_GYRO_SENS] ?: 1.0f).coerceIn(0.2f, 2.8f),
      invertGyroY = prefs[KEY_INVERT_GYRO_Y] ?: false,
      buttonScale = (prefs[KEY_BUTTON_SCALE] ?: 1.0f).coerceIn(0.8f, 1.35f),
      joystickPos = readPt(prefs, KEY_JOY_X, KEY_JOY_Y, HudControlId.JOYSTICK),
      firePos = readPt(prefs, KEY_FIRE_X, KEY_FIRE_Y, HudControlId.FIRE),
      scopePos = readPt(prefs, KEY_SCOPE_X, KEY_SCOPE_Y, HudControlId.SCOPE),
      crouchPos = readPt(prefs, KEY_CROUCH_X, KEY_CROUCH_Y, HudControlId.CROUCH),
      switchWeaponPos = readPt(prefs, KEY_SWITCH_X, KEY_SWITCH_Y, HudControlId.SWITCH_WEAPON),
      ordersTogglePos = readPt(prefs, KEY_ORDERS_X, KEY_ORDERS_Y, HudControlId.ORDERS_TOGGLE),
    )
  }

  suspend fun saveSettings(settings: ControlSettings) {
    dataStore.edit { prefs ->
      prefs[KEY_LOOK_SENS] = settings.lookSensitivity.coerceIn(0.3f, 2.5f)
      prefs[KEY_SCOPE_SENS] = settings.scopeSensitivity.coerceIn(0.2f, 2.0f)
      prefs[KEY_GYRO_MODE] = settings.gyroMode.name
      prefs[KEY_GYRO_SENS] = settings.gyroSensitivity.coerceIn(0.2f, 2.8f)
      prefs[KEY_INVERT_GYRO_Y] = settings.invertGyroY
      prefs[KEY_BUTTON_SCALE] = settings.buttonScale.coerceIn(0.8f, 1.35f)
      writePt(prefs, KEY_JOY_X, KEY_JOY_Y, settings.joystickPos)
      writePt(prefs, KEY_FIRE_X, KEY_FIRE_Y, settings.firePos)
      writePt(prefs, KEY_SCOPE_X, KEY_SCOPE_Y, settings.scopePos)
      writePt(prefs, KEY_CROUCH_X, KEY_CROUCH_Y, settings.crouchPos)
      writePt(prefs, KEY_SWITCH_X, KEY_SWITCH_Y, settings.switchWeaponPos)
      writePt(prefs, KEY_ORDERS_X, KEY_ORDERS_Y, settings.ordersTogglePos)
    }
  }

  private fun readPt(
    prefs: Preferences,
    kx: Preferences.Key<Float>,
    ky: Preferences.Key<Float>,
    id: HudControlId,
  ): HudControlPoint = HudControlPoint(
    xFrac = (prefs[kx] ?: id.defaultX).coerceIn(0.07f, 0.93f),
    yFrac = (prefs[ky] ?: id.defaultY).coerceIn(0.18f, 0.91f),
  )

  private fun writePt(
    prefs: androidx.datastore.preferences.core.MutablePreferences,
    kx: Preferences.Key<Float>,
    ky: Preferences.Key<Float>,
    pt: HudControlPoint,
  ) {
    prefs[kx] = pt.xFrac.coerceIn(0.07f, 0.93f)
    prefs[ky] = pt.yFrac.coerceIn(0.18f, 0.91f)
  }

  companion object {
    private val KEY_LOOK_SENS = floatPreferencesKey("look_sensitivity")
    private val KEY_SCOPE_SENS = floatPreferencesKey("scope_sensitivity")
    private val KEY_GYRO_MODE = stringPreferencesKey("gyro_mode")
    private val KEY_GYRO_SENS = floatPreferencesKey("gyro_sensitivity")
    private val KEY_INVERT_GYRO_Y = booleanPreferencesKey("invert_gyro_y")
    private val KEY_BUTTON_SCALE = floatPreferencesKey("button_scale")
    private val KEY_JOY_X = floatPreferencesKey("joy_x")
    private val KEY_JOY_Y = floatPreferencesKey("joy_y")
    private val KEY_FIRE_X = floatPreferencesKey("fire_x")
    private val KEY_FIRE_Y = floatPreferencesKey("fire_y")
    private val KEY_SCOPE_X = floatPreferencesKey("scope_x")
    private val KEY_SCOPE_Y = floatPreferencesKey("scope_y")
    private val KEY_CROUCH_X = floatPreferencesKey("crouch_x")
    private val KEY_CROUCH_Y = floatPreferencesKey("crouch_y")
    private val KEY_SWITCH_X = floatPreferencesKey("switch_x")
    private val KEY_SWITCH_Y = floatPreferencesKey("switch_y")
    private val KEY_ORDERS_X = floatPreferencesKey("orders_x")
    private val KEY_ORDERS_Y = floatPreferencesKey("orders_y")
  }
}
