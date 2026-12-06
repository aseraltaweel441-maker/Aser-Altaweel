package com.example.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import kotlin.math.abs

class GyroscopeController(
  context: Context,
  private val onGyroAngularDelta: (yawRad: Float, pitchRad: Float) -> Unit,
) : SensorEventListener {

  private val appContext = context.applicationContext
  private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
  private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

  val isAvailable: Boolean get() = gyroSensor != null

  private var lastTimestampNs = 0L
  private var registered = false

  fun start() {
    if (registered || gyroSensor == null || sensorManager == null) return
    lastTimestampNs = 0L
    registered = sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
  }

  fun stop() {
    if (!registered || sensorManager == null) return
    sensorManager.unregisterListener(this)
    registered = false
    lastTimestampNs = 0L
  }

  override fun onSensorChanged(event: SensorEvent) {
    if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
    val ts = event.timestamp
    if (lastTimestampNs == 0L) {
      lastTimestampNs = ts
      return
    }
    val dt = ((ts - lastTimestampNs) / 1_000_000_000.0f).coerceIn(0f, 0.05f)
    lastTimestampNs = ts
    if (dt <= 0f) return

    val wx = event.values[0]
    val wy = event.values[1]

    val rotation = currentDisplayRotation()
    val (yawRate, pitchRate) = when (rotation) {
      Surface.ROTATION_90 -> Pair(wx, -wy)
      Surface.ROTATION_180 -> Pair(-wy, -wx)
      Surface.ROTATION_270 -> Pair(-wx, wy)
      else -> Pair(wy, wx)
    }

    val filteredYaw = if (abs(yawRate) > DEADZONE_RAD_PER_SEC) yawRate else 0f
    val filteredPitch = if (abs(pitchRate) > DEADZONE_RAD_PER_SEC) pitchRate else 0f
    if (filteredYaw != 0f || filteredPitch != 0f) {
      onGyroAngularDelta(filteredYaw * dt, filteredPitch * dt)
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  @Suppress("DEPRECATION")
  private fun currentDisplayRotation(): Int {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val dm = appContext.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
        dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
      } else {
        windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
      }
    } catch (_: Throwable) {
      Surface.ROTATION_0
    }
  }

  companion object {
    private const val DEADZONE_RAD_PER_SEC = 0.015f
  }
}
