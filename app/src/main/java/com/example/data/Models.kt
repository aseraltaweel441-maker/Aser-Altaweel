package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CombatRole(val arabicLabel: String, val englishLabel: String, val subtitleAr: String) {
  INFANTRY("قائد مشاة", "Infantry Squad", "فرقة من ١٠ جنود + خنادق ومتاريس"),
  TANK("قائد دبابات", "Armor Tank", "دبابة قتالية بمدفع ورشاش محوري"),
  NAVY("قائد بحرية", "Naval Destroyer", "مدمرة بحرية لقصف الساحل والسفن"),
  AIR("قائد طيران", "Fighter-Bomber", "طائرة مقاتلة لقصف البر والبحر");

  companion object {
    fun safeFrom(raw: String?): CombatRole =
      entries.firstOrNull { it.name == raw } ?: INFANTRY
  }
}

enum class TeamFaction(val arabicLabel: String) {
  ALLIES("الحلفاء"),
  AXIS("المحور");

  fun opposite(): TeamFaction = if (this == ALLIES) AXIS else ALLIES

  companion object {
    fun safeFrom(raw: String?): TeamFaction =
      entries.firstOrNull { it.name == raw } ?: ALLIES
  }
}

enum class MatchMode(val arabicLabel: String) {
  SOLO("سولو ضد البوتات"),
  MULTIPLAYER("مولتي بلاير (10v10)");

  companion object {
    fun safeFrom(raw: String?): MatchMode =
      entries.firstOrNull { it.name == raw } ?: SOLO
  }
}

enum class CommandRank(val arabicLabel: String) {
  FIELD_COMMANDER("قائد عام (توجيه لاعبين + بوتات)"),
  SQUAD_LEADER("قائد فرقة ميداني");

  companion object {
    fun safeFrom(raw: String?): CommandRank =
      entries.firstOrNull { it.name == raw } ?: SQUAD_LEADER
  }
}

enum class SquadSoldierClass(val arabicLabel: String, val shortCode: String) {
  SNIPER("قناص", "SNP"),
  HEAVY_MG("رشاش ثقيل", "HMG"),
  LIGHT_MG("رشاش خفيف", "LMG"),
  ENGINEER("مهندس", "ENG"),
  TRENCH_DIGGER("حافر خنادق", "DIG"),
  BARRICADE_BUILDER("باني متاريس", "BLD")
}

enum class SquadOrderType(val arabicLabel: String) {
  ATTACK_ZONE("هجوم على المنطقة"),
  DEFEND_ZONE("دفاع عن المنطقة"),
  ATTACK_ENEMY_COMMANDER("هجوم على قائد العدو"),
  DIG_TRENCH("احفر خندق هنا"),
  BUILD_BARRICADE("ابني متراس هنا"),
  FOLLOW_ME("اتبعني"),
  HOLD_POSITION("ثبات وتغطية"),
  REPAIR_SUPPORT("إصلاح ودعم الدبابة");

  companion object {
    fun safeFrom(raw: String?): SquadOrderType =
      entries.firstOrNull { it.name == raw } ?: FOLLOW_ME
  }
}

enum class SpyTrait(val arabicHint: String) {
  MISMATCHED_BOOTS("حذاؤه مختلف عن حذاء الفرقة"),
  MISMATCHED_UNIFORM("سترته بلون مخالف للفرقة"),
  MISMATCHED_GEAR("عتاده وحقيبته غير مطابقة"),
  EXTRA_ACCESSORY("يرتدي شارة وقطعة إضافية مريبة"),
  ENEMY_WEAPON("يحمل سلاحاً من أسلحة العدو")
}

enum class CaptureZoneId(val arabicLabel: String, val worldX: Float, val worldZ: Float) {
  NONE("لا يوجد", 0f, 0f),
  A("المنطقة A (الشاطئ)", -28f, 18f),
  B("المنطقة B (البلدة الوسطى)", 0f, 34f),
  C("المنطقة C (التلال المحصنة)", 28f, 44f);

  companion object {
    fun safeFrom(raw: String?): CaptureZoneId =
      entries.firstOrNull { it.name == raw } ?: NONE
  }
}

enum class DeploymentSpawnPoint(
  val arabicLabel: String,
  val team: TeamFaction,
  val role: CombatRole,
  val worldX: Float,
  val worldZ: Float,
  val initialYaw: Float,
) {
  ALLIES_RUNWAY("مدرج الحلفاء الغربي (إقلاع)", TeamFaction.ALLIES, CombatRole.AIR, -58f, 14f, 0f),
  AXIS_RUNWAY("مدرج المحور الشرقي (إقلاع)", TeamFaction.AXIS, CombatRole.AIR, 58f, 66f, 180f),
  ALLIES_TANK_BEACH("إنزال الدبابات — الشاطئ", TeamFaction.ALLIES, CombatRole.TANK, -16f, 10f, 0f),
  ALLIES_TANK_FLANK("دعم الدبابات — الجسر", TeamFaction.ALLIES, CombatRole.TANK, 14f, 14f, -12f),
  AXIS_TANK_NORTH("لواء الدبابات — التلال", TeamFaction.AXIS, CombatRole.TANK, 18f, 64f, 180f),
  AXIS_TANK_WEST("كمين الدبابات — الغرب", TeamFaction.AXIS, CombatRole.TANK, -22f, 60f, 165f),
  ALLIES_INF_WEST("شاطئ الإنزال (غرب A)", TeamFaction.ALLIES, CombatRole.INFANTRY, -24f, 8f, 0f),
  ALLIES_INF_CENTER("خط الاشتباك الأوسط", TeamFaction.ALLIES, CombatRole.INFANTRY, -2f, 12f, 0f),
  AXIS_INF_CENTER("البلدة المحصنة B", TeamFaction.AXIS, CombatRole.INFANTRY, 2f, 56f, 180f),
  AXIS_INF_EAST("مرتفعات C الشرقية", TeamFaction.AXIS, CombatRole.INFANTRY, 28f, 60f, 180f),
  ALLIES_NAVY_WEST("ميناء الحلفاء البحري", TeamFaction.ALLIES, CombatRole.NAVY, -30f, -32f, 15f),
  AXIS_NAVY_EAST("أسطول المحور البحري", TeamFaction.AXIS, CombatRole.NAVY, 30f, -58f, 190f);

  companion object {
    fun optionsFor(team: TeamFaction, role: CombatRole): List<DeploymentSpawnPoint> =
      entries.filter { it.team == team && it.role == role }
  }
}

enum class WeaponType(
  val arabicName: String,
  val fireIntervalSec: Float,
  val damage: Int,
  val projectileSpeed: Float,
  val spread: Float,
  val range: Float,
  val zoomFov: Float,
  val explosiveRadius: Float = 0f,
) {
  ASSAULT_SMG("رشاش خفيف تكتيكي", 0.12f, 22, 95f, 0.025f, 95f, 58f),
  SNIPER_RIFLE("بندقية قنص بعيدة المدى", 0.85f, 88, 150f, 0.002f, 165f, 24f),
  HEAVY_MG("رشاش ثقيل (HMG)", 0.085f, 26, 105f, 0.032f, 115f, 52f),
  AT_ROCKET("قاذف مضاد للدروع", 1.7f, 130, 68f, 0.008f, 120f, 50f, 6.5f),
  TRENCH_SHOVEL("مجرفة حفر الخنادق", 0.7f, 40, 20f, 0f, 5f, 65f),
  BARRICADE_KIT("عدة بناء المتاريس", 0.7f, 0, 20f, 0f, 5f, 65f),
  TANK_CANNON("مدفع الدبابة 75mm", 1.8f, 150, 92f, 0.005f, 175f, 36f, 8.5f),
  TANK_COAX_MG("رشاش الدبابة المحوري", 0.09f, 24, 105f, 0.022f, 120f, 55f),
  NAVAL_BATTERY("مدفعية المدمرة الثقيلة", 2.1f, 185, 84f, 0.01f, 230f, 38f, 12f),
  NAVAL_AA_GUN("مدفع مضاد للطائرات والسفن", 0.11f, 30, 125f, 0.024f, 195f, 52f),
  AIR_AUTOCANNON("رشاش الطائرة 20mm", 0.09f, 34, 145f, 0.02f, 210f, 64f),
  AIR_BOMB("قنبلة جوية ثقيلة", 2.3f, 210, 48f, 0.01f, 220f, 68f, 14f)
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val callsign: String = "قائد الميدان",
  val preferredRole: String = CombatRole.INFANTRY.name,
  val matchesPlayed: Long = 0L,
  val wins: Long = 0L,
  val kills: Long = 0L,
  val trenchesDug: Long = 0L,
  val barricadesBuilt: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchRoom(
  @DocumentId val id: String = "",
  val hostUid: String = "",
  val title: String = "",
  val mode: String = MatchMode.MULTIPLAYER.name,
  val status: String = "LOBBY",
  val maxPlayers: Long = 20L,
  val alliesTickets: Long = 250L,
  val axisTickets: Long = 250L,
  val zoneAOwner: String = "NEUTRAL",
  val zoneBOwner: String = "NEUTRAL",
  val zoneCOwner: String = "NEUTRAL",
  val winnerTeam: String = "NONE",
  val playerCount: Long = 1L,
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchParticipant(
  @DocumentId val id: String = "",
  val userId: String = "",
  val callsign: String = "",
  val team: String = TeamFaction.ALLIES.name,
  val role: String = CombatRole.INFANTRY.name,
  val commandRank: String = CommandRank.SQUAD_LEADER.name,
  val posX: Double = 0.0,
  val posY: Double = 2.0,
  val posZ: Double = 0.0,
  val yaw: Double = 0.0,
  val pitch: Double = 0.0,
  val hp: Long = 100L,
  val alive: Boolean = true,
  val kills: Long = 0L,
  val matchMode: String = MatchMode.MULTIPLAYER.name,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TacticalOrder(
  @DocumentId val id: String = "",
  val userId: String = "",
  val issuerCallsign: String = "",
  val team: String = TeamFaction.ALLIES.name,
  val orderType: String = SquadOrderType.FOLLOW_ME.name,
  val targetZone: String = CaptureZoneId.NONE.name,
  val targetX: Double = 0.0,
  val targetZ: Double = 0.0,
  val matchMode: String = MatchMode.MULTIPLAYER.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Fortification(
  @DocumentId val id: String = "",
  val userId: String = "",
  val team: String = TeamFaction.ALLIES.name,
  val fortType: String = "TRENCH",
  val gridX: Long = 0L,
  val gridZ: Long = 0L,
  val yaw: Double = 0.0,
  val hp: Long = 250L,
  val matchMode: String = MatchMode.MULTIPLAYER.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
)
