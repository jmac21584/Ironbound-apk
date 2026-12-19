package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.EnchantBalanced
import com.example.ui.theme.EnchantBlight
import com.example.ui.theme.EnchantEmber
import com.example.ui.theme.EnchantSanguine
import com.example.ui.theme.EnchantWarden
import com.example.ui.theme.RarityCommon
import com.example.ui.theme.RarityEpic
import com.example.ui.theme.RarityLegendary
import com.example.ui.theme.RaritySuperior
import com.example.ui.theme.RarityUncommon

enum class GameMode(val label: String, val isPermadeath: Boolean) {
    PILGRIM("Pilgrim", false),
    IRONCLAD("Ironclad", true)
}

enum class ItemSlot(val label: String) {
    WEAPON("Weapon"),
    SHIELD("Shield"),
    HELM("Helm"),
    CHEST("Chest"),
    GREAVES("Greaves"),
    CONSUMABLE("Supply")
}

enum class WeaponArchetype(
    val label: String,
    val length: Float,
    val mass: Float,
    val balance: Float,
    val sweetSpotMin: Float,
    val sweetSpotMax: Float,
    val slashRatio: Float,
    val pierceRatio: Float,
    val crushRatio: Float,
    val impactForce: Float,
    val reqStrBase: Int,
    val reqAgiBase: Int,
    val reqEndBase: Int
) {
    DAGGER("Dagger", 34f, 0.9f, 1.35f, 0.55f, 0.98f, 0.35f, 0.60f, 0.05f, 0.45f, 1, 3, 1),
    ARMING_SWORD("Arming Sword", 56f, 1.6f, 1.05f, 0.62f, 0.95f, 0.65f, 0.25f, 0.10f, 0.80f, 2, 2, 1),
    MACE("Flanged Mace", 50f, 2.3f, 0.78f, 0.68f, 1.0f, 0.05f, 0.15f, 0.80f, 1.35f, 3, 1, 2),
    WAR_AXE("Bearded Axe", 54f, 2.2f, 0.82f, 0.66f, 0.98f, 0.70f, 0.05f, 0.25f, 1.25f, 3, 1, 2),
    SPEAR("Ash Spear", 76f, 1.9f, 0.95f, 0.74f, 1.0f, 0.15f, 0.75f, 0.10f, 0.90f, 2, 3, 2),
    LONGSWORD("Longsword", 68f, 2.1f, 0.96f, 0.64f, 0.96f, 0.62f, 0.28f, 0.10f, 1.05f, 3, 3, 2),
    HALBERD("Halberd", 84f, 3.1f, 0.68f, 0.70f, 1.0f, 0.45f, 0.30f, 0.25f, 1.55f, 4, 2, 3),
    WARHAMMER("Warhammer", 64f, 3.4f, 0.62f, 0.72f, 1.0f, 0.0f, 0.25f, 0.75f, 1.85f, 5, 1, 4)
}

enum class ItemRarity(
    val label: String,
    val color: Color,
    val statMult: Float,
    val enchantChance: Float
) {
    COMMON("Common", RarityCommon, 1.0f, 0.04f),
    UNCOMMON("Uncommon", RarityUncommon, 1.18f, 0.25f),
    EPIC("Epic", RarityEpic, 1.40f, 0.72f),
    SUPERIOR("Superior", RaritySuperior, 1.66f, 0.95f),
    LEGENDARY("Legendary", RarityLegendary, 2.02f, 1.0f)
}

enum class EnchantmentType(val label: String, val shortDesc: String, val color: Color) {
    NONE("", "", Color.Transparent),
    EMBER_TEMPERED("Ember-Tempered", "+6 crush & searing spark on sweet-spot", EnchantEmber),
    WARDENS_IRON("Warden's Iron", "-40% wear & stronger parry shock", EnchantWarden),
    SURE_BALANCED("Sure-Balanced", "+22% swing recovery & agility ease", EnchantBalanced),
    BLIGHT_EDGED("Blight-Edged", "+35% posture break on hits", EnchantBlight),
    SANGUINE_BRASS("Sanguine Brass", "Restores 3 HP on heavy strikes", EnchantSanguine)
}

enum class ConsumableKind(val label: String, val desc: String) {
    BANDAGE("Linen Bandage", "Restores 35 Vitality"),
    EMBER_FLASK("Ember Flask", "Restores 70 Vitality & 40 Stamina"),
    WHETSTONE("Whetstone", "Repairs equipped gear by 45% durability")
}

data class GearItem(
    val id: String,
    val name: String,
    val slot: ItemSlot,
    val rarity: ItemRarity,
    val weaponArchetype: WeaponArchetype? = null,
    val consumableKind: ConsumableKind? = null,
    val enchantment: EnchantmentType = EnchantmentType.NONE,
    val slashStat: Float = 0f,     // weapon damage or armor mitigation
    val pierceStat: Float = 0f,
    val crushStat: Float = 0f,
    val impact: Float = 0f,
    val weight: Float = 1f,
    val blockArcDeg: Float = 0f,   // shield block cone
    val durability: Float = 100f,
    val maxDurability: Float = 100f,
    val reqStr: Int = 1,
    val reqAgi: Int = 1,
    val reqEnd: Int = 1,
    val valueShards: Int = 5,
    val isEquipped: Boolean = false
) {
    val durabilityRatio: Float get() = if (maxDurability <= 0f) 0f else (durability / maxDurability).coerceIn(0f, 1f)
    val isBroken: Boolean get() = slot != ItemSlot.CONSUMABLE && durability <= 0.1f
    val totalOffense: Float get() = slashStat + pierceStat + crushStat

    fun meetsRequirements(str: Int, agi: Int, end: Int): Boolean =
        str >= reqStr && agi >= reqAgi && end >= reqEnd

    fun requirementPenalty(str: Int, agi: Int, end: Int): Float {
        val deficit = (reqStr - str).coerceAtLeast(0) +
            (reqAgi - agi).coerceAtLeast(0) +
            (reqEnd - end).coerceAtLeast(0)
        return (deficit * 0.14f).coerceAtMost(0.55f)
    }

    fun effectiveMultiplier(str: Int, agi: Int, end: Int): Float {
        val durFactor = when {
            isBroken -> 0.42f
            durabilityRatio < 0.25f -> 0.72f
            durabilityRatio < 0.55f -> 0.88f
            else -> 1f
        }
        return durFactor * (1f - requirementPenalty(str, agi, end) * 0.45f)
    }
}

enum class MetaUpgradeType(
    val title: String,
    val description: String,
    val maxLevel: Int,
    val baseCost: Int,
    val costStep: Int
) {
    VITALITY_GRIT("Iron Grit", "+15 max Vitality per rank", 6, 18, 16),
    MARTIAL_POISE("Martial Poise", "+12 max Stamina & +10% balance recovery", 5, 20, 18),
    STARTING_STEEL("Tempered Start", "Higher chance of Uncommon/Epic starter gear", 4, 25, 25),
    ANVIL_MASTERY("Anvil Mastery", "Repairs restore more & cost fewer shards", 4, 16, 16),
    SHARD_TITHE("Ember Tithe", "+20% Ember Shards salvaged & dropped", 5, 22, 20)
}

data class FallenHeroRecord(
    val id: Long = 0,
    val heroName: String,
    val mode: GameMode,
    val depthReached: Int,
    val enemiesSlain: Int,
    val score: Int,
    val causeOfDeath: String,
    val weaponName: String,
    val timestamp: Long
)

enum class SkillBranch(val label: String, val accentColor: Color) {
    VANGUARD("Vanguard", Color(0xFFD14F5A)),
    DUELIST("Duelist", Color(0xFFF2B665)),
    BULWARK("Bulwark", Color(0xFF7CB86F))
}

enum class SkillNode(
    val branch: SkillBranch,
    val tier: Int,
    val title: String,
    val shortLabel: String,
    val desc: String,
    val isActiveSkill: Boolean,
    val cooldownSec: Float = 0f,
    val staminaCost: Float = 0f,
    val prerequisite: SkillNode? = null
) {
    // Vanguard Branch — Brute Offense & Whirlwind Cleave
    IRON_EDGE(
        branch = SkillBranch.VANGUARD, tier = 1,
        title = "Serrated Might", shortLabel = "Might",
        desc = "+16% melee damage and +14% impact force.",
        isActiveSkill = false
    ),
    WHIRLWIND_CLEAVE(
        branch = SkillBranch.VANGUARD, tier = 2,
        title = "Whirlwind", shortLabel = "SPIN",
        desc = "New Attack: 360° spinning cleave hitting all nearby foes.",
        isActiveSkill = true, cooldownSec = 5.5f, staminaCost = 20f,
        prerequisite = IRON_EDGE
    ),
    BLOOD_FRENZY(
        branch = SkillBranch.VANGUARD, tier = 3,
        title = "Executioner's Toll", shortLabel = "Toll",
        desc = "Kills heal 12 HP; +24% damage vs staggered or downed foes.",
        isActiveSkill = false,
        prerequisite = WHIRLWIND_CLEAVE
    ),

    // Duelist Branch — Speed, Mobility & Breaker Lunge
    FLEET_FOOT(
        branch = SkillBranch.DUELIST, tier = 1,
        title = "Quickstep", shortLabel = "Quick",
        desc = "+15% attack speed and -18% stamina cost on swings & dashes.",
        isActiveSkill = false
    ),
    VAULTING_LUNGE(
        branch = SkillBranch.DUELIST, tier = 2,
        title = "Breaker Lunge", shortLabel = "LUNGE",
        desc = "New Attack: Pierce forward with high poise break & stagger.",
        isActiveSkill = true, cooldownSec = 4.5f, staminaCost = 18f,
        prerequisite = FLEET_FOOT
    ),
    KEEN_TIMING(
        branch = SkillBranch.DUELIST, tier = 3,
        title = "Master's Edge", shortLabel = "Edge",
        desc = "Sweet-spot strikes deal +28% damage & cut skill cooldowns by 1s.",
        isActiveSkill = false,
        prerequisite = VAULTING_LUNGE
    ),

    // Bulwark Branch — Vitality, Posture & Earth Shatter Slam
    STALWART_FRAME(
        branch = SkillBranch.BULWARK, tier = 1,
        title = "Iron Guard", shortLabel = "Guard",
        desc = "+25 Max Vitality, +25 Max Balance, and -12% damage taken.",
        isActiveSkill = false
    ),
    EARTH_SHATTER(
        branch = SkillBranch.BULWARK, tier = 2,
        title = "Ground Slam", shortLabel = "SLAM",
        desc = "New Attack: Shockwave slam knocking down all enemies around you.",
        isActiveSkill = true, cooldownSec = 7.0f, staminaCost = 24f,
        prerequisite = STALWART_FRAME
    ),
    UNBREAKABLE_OATH(
        branch = SkillBranch.BULWARK, tier = 3,
        title = "Iron Will", shortLabel = "Will",
        desc = "Parries heal 10 HP & 22 Stamina; +35% balance recovery.",
        isActiveSkill = false,
        prerequisite = EARTH_SHATTER
    );

    companion object {
        fun activeSkills(): List<SkillNode> = entries.filter { it.isActiveSkill }
        fun byBranch(branch: SkillBranch): List<SkillNode> = entries.filter { it.branch == branch }.sortedBy { it.tier }
    }
}

data class RunSnapshot(
    val mode: GameMode,
    val heroName: String,
    val floorSeed: Long,
    val depth: Int,
    val hp: Float,
    val maxHp: Float,
    val stamina: Float,
    val maxStamina: Float,
    val xp: Int,
    val level: Int,
    val statPoints: Int,
    val skillPoints: Int = 0,
    val unlockedSkills: Set<SkillNode> = emptySet(),
    val strength: Int,
    val agility: Int,
    val endurance: Int,
    val shardsEarned: Int,
    val enemiesSlain: Int,
    val score: Int,
    val items: List<GearItem>
)
