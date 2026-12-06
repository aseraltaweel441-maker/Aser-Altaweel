package com.example.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class BattleSoundEffect {
  RIFLE_SHOT,
  SNIPER_SHOT,
  CANNON_BOOM,
  EXPLOSION,
  SHOVEL_DIG,
  BARRICADE_BUILD,
  HIT_MARKER,
  DAMAGE_IMPACT,
  SPY_ALERT,
  RADIO_CHIRP,
}

enum class BattleVoiceLine(val arabicText: String, val urgent: Boolean) {
  ORDER_ATTACK("تقدموا! اهجموا على المنطقة الآن، لا تترددوا!", true),
  ORDER_DEFEND("تمركزوا في مواقعكم! دافعوا عن المنطقة ولا تتراجعوا!", true),
  ORDER_ATTACK_COMMANDER("الهدف قائد العدو! اقتحموا موقعه واقضوا عليه فوراً!", true),
  ORDER_DIG_TRENCH("احفروا الخندق بسرعة واحتموا داخله!", true),
  ORDER_BUILD_BARRICADE("ابنوا المتاريس الدفاعية الآن!", true),
  ORDER_FOLLOW("الفرقة! اتبعوني بتشكيل قتالي!", true),
  ORDER_HOLD("ثبات في المواقع، غطوا الجبهة بالنيران!", true),
  ORDER_REPAIR("أيها المهندسون، أصلحوا الدبابة فوراً!", true),
  SQUAD_MAN_DOWN("لقد سقط واحد من جنودنا! انتبهوا وغطوا النيران!", false),
  ENEMY_COMMANDER_DOWN("ممتاز! لقد سقط قائد العدو!", true),
  SPY_SPOTTED_KILLED("أحسنت! تم كشف وقتل الجاسوس الخائن!", true),
  SPY_INFILTRATED("تحذير! تسلل جاسوس متنكر بين صفوفنا، افحصوا الجنود!", false),
  SPY_SABOTAGE("انتبهوا! الجاسوس المخترق هاجم الفرقة!", true),
  ZONE_CAPTURED("سيطرنا على المنطقة! واصلوا التقدم ولا تترددوا!", false),
  ZONE_LOST("احذروا! لقد خسرنا المنطقة، استعيدوها فوراً!", false),
  VICTORY("انتصرنا! النصر حليفنا أيها الأبطال!", true),
  DEFEAT("انتهت المعركة، استعدوا للجولة القادمة!", true),
}

class BattleAudioEngine(context: Context) {
  private val appContext = context.applicationContext
  private val executor = Executors.newFixedThreadPool(4)
  private val samples = ConcurrentHashMap<BattleSoundEffect, ShortArray>()
  private val released = AtomicBoolean(false)

  @Volatile
  var isMuted: Boolean = false
    set(value) {
      field = value
      if (value) {
        try {
          tts?.stop()
        } catch (_: Throwable) {
        }
      }
    }

  private var tts: TextToSpeech? = null
  @Volatile
  private var ttsReady = false
  private var lastVoiceMs = 0L
  private var lastExplosionMs = 0L
  private var lastHitMs = 0L

  init {
    executor.execute {
      try {
        samples[BattleSoundEffect.RIFLE_SHOT] = synthRifle()
        samples[BattleSoundEffect.SNIPER_SHOT] = synthSniper()
        samples[BattleSoundEffect.CANNON_BOOM] = synthCannon()
        samples[BattleSoundEffect.EXPLOSION] = synthExplosion()
        samples[BattleSoundEffect.SHOVEL_DIG] = synthShovel()
        samples[BattleSoundEffect.BARRICADE_BUILD] = synthBarricade()
        samples[BattleSoundEffect.HIT_MARKER] = synthHitMarker()
        samples[BattleSoundEffect.DAMAGE_IMPACT] = synthDamageImpact()
        samples[BattleSoundEffect.SPY_ALERT] = synthSpyAlert()
        samples[BattleSoundEffect.RADIO_CHIRP] = synthRadioChirp()
      } catch (_: Throwable) {
      }
    }

    try {
      tts = TextToSpeech(appContext) { status ->
        if (status == TextToSpeech.SUCCESS && !released.get()) {
          val engine = tts ?: return@TextToSpeech
          val locales = listOf(
            Locale.forLanguageTag("ar-SA"),
            Locale.forLanguageTag("ar-EG"),
            Locale.forLanguageTag("ar"),
          )
          for (loc in locales) {
            val res = engine.setLanguage(loc)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
              break
            }
          }
          engine.setSpeechRate(1.08f)
          engine.setPitch(0.95f)
          ttsReady = true
        }
      }
    } catch (_: Throwable) {
      ttsReady = false
    }
  }

  fun playSfx(effect: BattleSoundEffect, volume: Float = 0.85f) {
    if (isMuted || released.get()) return
    val now = System.currentTimeMillis()
    if (effect == BattleSoundEffect.EXPLOSION) {
      if (now - lastExplosionMs < 180L) return
      lastExplosionMs = now
    } else if (effect == BattleSoundEffect.HIT_MARKER) {
      if (now - lastHitMs < 80L) return
      lastHitMs = now
    }

    val pcm = samples[effect] ?: return
    if (!executor.isShutdown) {
      try {
        executor.execute {
          if (isMuted || released.get()) return@execute
          playPcm(pcm, volume.coerceIn(0.1f, 1.0f))
        }
      } catch (_: Throwable) {
      }
    }
  }

  fun speakVoice(line: BattleVoiceLine) {
    if (isMuted || released.get()) return
    val now = System.currentTimeMillis()
    if (!line.urgent && now - lastVoiceMs < 3800L) return
    if (line.urgent && now - lastVoiceMs < 900L) return
    lastVoiceMs = now

    playSfx(BattleSoundEffect.RADIO_CHIRP, 0.5f)
    val engine = tts
    if (ttsReady && engine != null) {
      try {
        val mode = if (line.urgent) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(line.arabicText, mode, null, "voice_${line.name}_$now")
      } catch (_: Throwable) {
      }
    }
  }

  fun shutdown() {
    if (!released.compareAndSet(false, true)) return
    try {
      tts?.stop()
      tts?.shutdown()
    } catch (_: Throwable) {
    }
    tts = null
    executor.shutdownNow()
  }

  private fun playPcm(pcm: ShortArray, volume: Float) {
    var track: AudioTrack? = null
    try {
      val byteCount = pcm.size * 2
      track = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(byteCount)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

      track.write(pcm, 0, pcm.size)
      track.setVolume(volume)
      track.play()
      val durationMs = (pcm.size * 1000L / SAMPLE_RATE) + 45L
      Thread.sleep(durationMs)
    } catch (_: Throwable) {
    } finally {
      try {
        track?.stop()
        track?.release()
      } catch (_: Throwable) {
      }
    }
  }

  private fun synthRifle(): ShortArray {
    val count = (SAMPLE_RATE * 0.13f).toInt()
    val out = ShortArray(count)
    val rng = Random(101)
    var low = 0f
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val freq = 175f * exp(-t * 36f) + 55f
      val punch = sin(2.0 * PI * freq * t).toFloat() * exp(-t * 28f)
      val noise = (rng.nextFloat() * 2f - 1f)
      low = low * 0.45f + noise * 0.55f
      val sample = (punch * 0.55f + low * exp(-t * 30f) * 0.75f).coerceIn(-1f, 1f)
      out[i] = (sample * 24000f).toInt().toShort()
    }
    return out
  }

  private fun synthSniper(): ShortArray {
    val count = (SAMPLE_RATE * 0.25f).toInt()
    val out = ShortArray(count)
    val rng = Random(202)
    var low = 0f
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val whip = sin(2.0 * PI * (680f * exp(-t * 24f) + 95f) * t).toFloat() * exp(-t * 18f)
      val noise = (rng.nextFloat() * 2f - 1f)
      low = low * 0.35f + noise * 0.65f
      val tail = low * exp(-t * 14f)
      val sample = (whip * 0.6f + tail * 0.85f).coerceIn(-1f, 1f)
      out[i] = (sample * 26000f).toInt().toShort()
    }
    return out
  }

  private fun synthCannon(): ShortArray {
    val count = (SAMPLE_RATE * 0.40f).toInt()
    val out = ShortArray(count)
    val rng = Random(303)
    var lp = 0f
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val sub = sin(2.0 * PI * (120f * exp(-t * 10f) + 34f) * t).toFloat() * exp(-t * 6.5f)
      val noise = rng.nextFloat() * 2f - 1f
      lp = lp * 0.80f + noise * 0.20f
      val sample = (sub * 0.82f + lp * exp(-t * 7.5f) * 0.65f).coerceIn(-1f, 1f)
      out[i] = (sample * 28000f).toInt().toShort()
    }
    return out
  }

  private fun synthExplosion(): ShortArray {
    val count = (SAMPLE_RATE * 0.56f).toInt()
    val out = ShortArray(count)
    val rng = Random(404)
    var lp = 0f
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val sub = sin(2.0 * PI * (92f * exp(-t * 7f) + 28f) * t).toFloat() * exp(-t * 4.8f)
      val noise = rng.nextFloat() * 2f - 1f
      lp = lp * 0.78f + noise * 0.22f
      val rumble = lp * exp(-t * 5.2f)
      val sample = (sub * 0.7f + rumble * 0.9f).coerceIn(-1f, 1f)
      out[i] = (sample * 29000f).toInt().toShort()
    }
    return out
  }

  private fun synthShovel(): ShortArray {
    val count = (SAMPLE_RATE * 0.17f).toInt()
    val out = ShortArray(count)
    val rng = Random(505)
    var prev = 0f
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val raw = rng.nextFloat() * 2f - 1f
      val hp = raw - prev * 0.6f
      prev = raw
      val env = exp(-t * 16f)
      val sample = (hp * env * 0.65f).coerceIn(-1f, 1f)
      out[i] = (sample * 19000f).toInt().toShort()
    }
    return out
  }

  private fun synthBarricade(): ShortArray {
    val count = (SAMPLE_RATE * 0.14f).toInt()
    val out = ShortArray(count)
    val rng = Random(606)
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val thud = sin(2.0 * PI * (145f * exp(-t * 14f) + 65f) * t).toFloat() * exp(-t * 18f)
      val grit = (rng.nextFloat() * 2f - 1f) * exp(-t * 28f) * 0.28f
      val sample = (thud * 0.8f + grit).coerceIn(-1f, 1f)
      out[i] = (sample * 20000f).toInt().toShort()
    }
    return out
  }

  private fun synthHitMarker(): ShortArray {
    val count = (SAMPLE_RATE * 0.055f).toInt()
    val out = ShortArray(count)
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val ping = sin(2.0 * PI * 1880.0 * t).toFloat() * exp(-t * 75f)
      out[i] = (ping * 16000f).toInt().toShort()
    }
    return out
  }

  private fun synthDamageImpact(): ShortArray {
    val count = (SAMPLE_RATE * 0.16f).toInt()
    val out = ShortArray(count)
    val rng = Random(707)
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val thud = sin(2.0 * PI * (110f * exp(-t * 12f) + 42f) * t).toFloat() * exp(-t * 15f)
      val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 22f) * 0.35f
      out[i] = ((thud * 0.75f + noise).coerceIn(-1f, 1f) * 22000f).toInt().toShort()
    }
    return out
  }

  private fun synthSpyAlert(): ShortArray {
    val count = (SAMPLE_RATE * 0.26f).toInt()
    val out = ShortArray(count)
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val freq = if (t < 0.12f) 880.0 else 1180.0
      val env = if (t < 0.12f) exp(-t * 14f) else exp(-(t - 0.12f) * 14f)
      val tone = sin(2.0 * PI * freq * t).toFloat() * env * 0.7f
      out[i] = (tone * 18000f).toInt().toShort()
    }
    return out
  }

  private fun synthRadioChirp(): ShortArray {
    val count = (SAMPLE_RATE * 0.065f).toInt()
    val out = ShortArray(count)
    val rng = Random(808)
    for (i in 0 until count) {
      val t = i.toFloat() / SAMPLE_RATE
      val tone = sin(2.0 * PI * 1420.0 * t).toFloat() * exp(-t * 32f) * 0.55f
      val staticTail = (rng.nextFloat() * 2f - 1f) * 0.12f * exp(-t * 25f)
      out[i] = ((tone + staticTail).coerceIn(-1f, 1f) * 14000f).toInt().toShort()
    }
    return out
  }

  companion object {
    private const val SAMPLE_RATE = 22050
  }
}
