package com.example.game

import com.example.data.ConsumableKind
import com.example.data.EnchantmentType
import com.example.data.GameMode
import com.example.data.GearItem
import com.example.data.ItemRarity
import com.example.data.ItemSlot
import com.example.data.WeaponArchetype
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

object LootGenerator {

    private val heroPrefixes = listOf(
        "Aldric", "Maren", "Vael", "Orson", "Sera", "Torin", "Bram", "Isolde", "Corwin", "Haldor"
    )
    private val heroTitles = listOf(
        "the Penitent", "of Ashenford", "Ironheel", "the Watchman", "Redcloak", "of Duskwell", "the Oathbound"
    )

    fun randomHeroName(rng: Random = Random.Default): String =
        "${heroPrefixes.random(rng)} ${heroTitles.random(rng)}"

    fun generateStarterKit(mode: GameMode, startingSteelRank: Int): List<GearItem> {
        val rng = Random(System.nanoTime())
        val bonusRarity = if (mode == GameMode.PILGRIM && startingSteelRank > 0) {
            val roll = rng.nextFloat()
            when {
                startingSteelRank >= 3 && roll < 0.30f -> ItemRarity.EPIC
                roll < startingSteelRank * 0.24f -> ItemRarity.UNCOMMON
                else -> ItemRarity.COMMON
            }
        } else {
            ItemRarity.COMMON
        }

        val sword = buildWeapon(
            archetype = WeaponArchetype.ARMING_SWORD,
            rarity = bonusRarity,
            depth = 1,
            rng = rng,
            forceEnchant = false,
            isEquipped = true
        ).let {
            if (mode == GameMode.IRONCLAD) it.copy(durability = 72f, maxDurability = 100f) else it
        }

        val shield = buildShield(
            tier = 0,
            rarity = ItemRarity.COMMON,
            depth = 1,
            rng = rng,
            isEquipped = true
        )

        val chest = buildArmor(
            slot = ItemSlot.CHEST,
            tier = 0,
            rarity = ItemRarity.COMMON,
            depth = 1,
            rng = rng,
            isEquipped = true
        )

        val bandage = makeConsumable(ConsumableKind.BANDAGE)
        val whetstone = makeConsumable(ConsumableKind.WHETSTONE)

        return if (mode == GameMode.PILGRIM) {
            listOf(sword, shield, chest, bandage, makeConsumable(ConsumableKind.BANDAGE), whetstone)
        } else {
            listOf(sword, shield, chest, bandage)
        }
    }

    fun generateDrop(
        depth: Int,
        mode: GameMode,
        isBoss: Boolean = false,
        enemyTier: EnemyTier = EnemyTier.STANDARD,
        rng: Random = Random.Default
    ): GearItem {
        val consumableChance = when {
            isBoss -> 0f
            enemyTier == EnemyTier.ELITE -> 0.08f
            enemyTier == EnemyTier.VETERAN -> 0.16f
            else -> 0.24f
        }
        val roll = rng.nextFloat()
        if (roll < consumableChance) {
            val cRoll = rng.nextFloat()
            val kind = when {
                cRoll < 0.44f -> ConsumableKind.BANDAGE
                cRoll < 0.74f -> ConsumableKind.WHETSTONE
                else -> ConsumableKind.EMBER_FLASK
            }
            return makeConsumable(kind)
        }

        val effectiveDepth = depth + enemyTier.lootDepthBonus
        val rarity = rollRarity(effectiveDepth, mode, isBoss, enemyTier, rng)
        val forceEnchant = enemyTier == EnemyTier.ELITE && rarity.ordinal >= ItemRarity.EPIC.ordinal && rng.nextFloat() < 0.8f
        val slotRoll = rng.nextFloat()
        return when {
            slotRoll < 0.42f -> {
                val pool = WeaponArchetype.entries.filter {
                    when {
                        effectiveDepth <= 1 -> it != WeaponArchetype.WARHAMMER && it != WeaponArchetype.HALBERD
                        effectiveDepth <= 2 -> it != WeaponArchetype.WARHAMMER
                        else -> true
                    }
                }
                buildWeapon(pool.random(rng), rarity, effectiveDepth, rng, forceEnchant = isBoss || forceEnchant)
            }
            slotRoll < 0.59f -> {
                val tier = (effectiveDepth - 1 + rng.nextInt(0, 2)).coerceIn(0, 2)
                buildShield(tier, rarity, effectiveDepth, rng, forceEnchant = isBoss || forceEnchant)
            }
            slotRoll < 0.73f -> {
                val tier = ((effectiveDepth - 1) / 2 + rng.nextInt(0, 2)).coerceIn(0, 3)
                buildArmor(ItemSlot.HELM, tier, rarity, effectiveDepth, rng, forceEnchant = isBoss || forceEnchant)
            }
            slotRoll < 0.88f -> {
                val tier = ((effectiveDepth - 1) / 2 + rng.nextInt(0, 2)).coerceIn(0, 4)
                buildArmor(ItemSlot.CHEST, tier, rarity, effectiveDepth, rng, forceEnchant = isBoss || forceEnchant)
            }
            else -> {
                val tier = ((effectiveDepth - 1) / 2 + rng.nextInt(0, 2)).coerceIn(0, 3)
                buildArmor(ItemSlot.GREAVES, tier, rarity, effectiveDepth, rng, forceEnchant = isBoss || forceEnchant)
            }
        }
    }

    /**
     * Generates lucrative high-level trophy loot when a floor boss is slain:
     * - Guaranteed primary trophy scaled at depth + 2 (weapon or armor/shield, never a consumable)
     * - Very high chance (92%+) of Rare/Heirloom/Reliquary rarity and powerful Enchantment
     * - 65% chance of a second high-level complementary gear drop (opposite category)
     */
    fun generateBossTrophyDrops(
        depth: Int,
        mode: GameMode,
        rng: Random = Random.Default
    ): List<GearItem> {
        val boostedDepth = depth + 2 + (if (mode == GameMode.IRONCLAD) 1 else 0)
        val primaryIsWeapon = rng.nextBoolean()
        val primary = buildBossGearPiece(primaryIsWeapon, boostedDepth, mode, rng, guaranteedHigh = true)
        val drops = mutableListOf(primary)

        if (rng.nextFloat() < 0.65f) {
            val secondary = buildBossGearPiece(!primaryIsWeapon, boostedDepth - 1, mode, rng, guaranteedHigh = false)
            drops.add(secondary)
        }
        return drops
    }

    /**
     * Generates elevated-rarity drops for Secret Room caches & Puzzle Room Runic Vaults:
     * - Zero Common junk — always Uncommon, Epic, or Superior!
     * - Puzzle Vaults roll slightly stronger Superior & Enchantment odds than Secret caches.
     * - Strictly preserves the rule: LEGENDARY weapons ONLY drop from floor bosses.
     */
    fun generateTreasureDrops(
        depth: Int,
        mode: GameMode,
        isPuzzleVault: Boolean,
        rng: Random = Random.Default
    ): List<GearItem> {
        val effectiveDepth = depth + (if (isPuzzleVault) 2 else 1) + (if (mode == GameMode.IRONCLAD) 1 else 0)
        val itemCount = 2
        val drops = mutableListOf<GearItem>()
        repeat(itemCount) { idx ->
            val roll = rng.nextFloat() + ((depth - 1) * 0.03f).coerceAtMost(0.14f) + (if (mode == GameMode.IRONCLAD) 0.05f else 0f)
            val rarity = if (isPuzzleVault) {
                when {
                    roll >= 0.62f -> ItemRarity.SUPERIOR  // ~38%+ Superior on floor 1!
                    roll >= 0.16f -> ItemRarity.EPIC      // ~46% Epic
                    else -> ItemRarity.UNCOMMON           // ~16% Uncommon
                }
            } else {
                when {
                    roll >= 0.70f -> ItemRarity.SUPERIOR  // ~30%+ Superior on floor 1!
                    roll >= 0.22f -> ItemRarity.EPIC      // ~48% Epic
                    else -> ItemRarity.UNCOMMON           // ~22% Uncommon
                }
            }
            val enchantChance = when (rarity) {
                ItemRarity.SUPERIOR -> if (isPuzzleVault) 0.85f else 0.75f
                ItemRarity.EPIC -> if (isPuzzleVault) 0.65f else 0.55f
                else -> if (isPuzzleVault) 0.35f else 0.25f
            }
            val forceEnchant = rng.nextFloat() < enchantChance

            // Ensure variety: if two drops, favor mixing weapon & armor/shield
            val slotRoll = if (idx == 0) rng.nextFloat() else {
                val firstWasWeapon = drops.first().slot == ItemSlot.WEAPON
                if (firstWasWeapon) 0.55f + rng.nextFloat() * 0.45f else rng.nextFloat() * 0.42f
            }
            val gear = when {
                slotRoll < 0.42f -> {
                    val pool = WeaponArchetype.entries.filter {
                        when {
                            effectiveDepth <= 1 -> it != WeaponArchetype.WARHAMMER && it != WeaponArchetype.HALBERD
                            effectiveDepth <= 2 -> it != WeaponArchetype.WARHAMMER
                            else -> true
                        }
                    }
                    buildWeapon(pool.random(rng), rarity, effectiveDepth, rng, forceEnchant = forceEnchant)
                }
                slotRoll < 0.60f -> {
                    val tier = (effectiveDepth - 1 + rng.nextInt(0, 2)).coerceIn(1, 2)
                    buildShield(tier, rarity, effectiveDepth, rng, forceEnchant = forceEnchant)
                }
                slotRoll < 0.74f -> {
                    val tier = ((effectiveDepth - 1) / 2 + 1).coerceIn(1, 3)
                    buildArmor(ItemSlot.HELM, tier, rarity, effectiveDepth, rng, forceEnchant = forceEnchant)
                }
                slotRoll < 0.89f -> {
                    val tier = ((effectiveDepth - 1) / 2 + 1).coerceIn(1, 4)
                    buildArmor(ItemSlot.CHEST, tier, rarity, effectiveDepth, rng, forceEnchant = forceEnchant)
                }
                else -> {
                    val tier = ((effectiveDepth - 1) / 2 + 1).coerceIn(1, 3)
                    buildArmor(ItemSlot.GREAVES, tier, rarity, effectiveDepth, rng, forceEnchant = forceEnchant)
                }
            }
            drops.add(gear)
        }
        return drops
    }

    private fun buildBossGearPiece(
        isWeapon: Boolean,
        boostedDepth: Int,
        mode: GameMode,
        rng: Random,
        guaranteedHigh: Boolean
    ): GearItem {
        val rarityRoll = rng.nextFloat() + (boostedDepth * 0.045f) + (if (mode == GameMode.IRONCLAD) 0.06f else 0f)
        // Strict rule: ONLY floor bosses can drop LEGENDARY items, and strictly WEAPONS!
        val rarity = if (isWeapon) {
            when {
                rarityRoll >= 0.90f -> ItemRarity.LEGENDARY
                rarityRoll >= 0.56f -> ItemRarity.SUPERIOR
                guaranteedHigh || rarityRoll >= 0.24f -> ItemRarity.EPIC
                else -> ItemRarity.UNCOMMON
            }
        } else {
            // Armor and shields cap at SUPERIOR (Legendary is exclusive to boss weapons)
            when {
                rarityRoll >= 0.58f -> ItemRarity.SUPERIOR
                guaranteedHigh || rarityRoll >= 0.26f -> ItemRarity.EPIC
                else -> ItemRarity.UNCOMMON
            }
        }
        val forceEnchant = rarity == ItemRarity.LEGENDARY || guaranteedHigh || rng.nextFloat() < 0.85f

        val baseItem = if (isWeapon) {
            val highWeapons = listOf(
                WeaponArchetype.LONGSWORD,
                WeaponArchetype.HALBERD,
                WeaponArchetype.WARHAMMER,
                WeaponArchetype.WAR_AXE,
                WeaponArchetype.SPEAR,
                WeaponArchetype.MACE
            )
            buildWeapon(highWeapons.random(rng), rarity, boostedDepth, rng, forceEnchant = forceEnchant)
        } else {
            val armorRoll = rng.nextFloat()
            when {
                armorRoll < 0.26f -> {
                    val tier = (boostedDepth - 1).coerceIn(1, 2)
                    buildShield(tier, rarity, boostedDepth, rng, forceEnchant = forceEnchant)
                }
                armorRoll < 0.52f -> {
                    val tier = (boostedDepth / 2 + 1).coerceIn(2, 3)
                    buildArmor(ItemSlot.HELM, tier, rarity, boostedDepth, rng, forceEnchant = forceEnchant)
                }
                armorRoll < 0.82f -> {
                    val tier = (boostedDepth / 2 + 2).coerceIn(2, 4)
                    buildArmor(ItemSlot.CHEST, tier, rarity, boostedDepth, rng, forceEnchant = forceEnchant)
                }
                else -> {
                    val tier = (boostedDepth / 2 + 1).coerceIn(2, 3)
                    buildArmor(ItemSlot.GREAVES, tier, rarity, boostedDepth, rng, forceEnchant = forceEnchant)
                }
            }
        }

        // Boss trophies carry elevated skill mastery scaling (higher requirements + stronger impact/durability)
        val powerBoost = when (rarity) {
            ItemRarity.LEGENDARY -> 1.18f
            ItemRarity.SUPERIOR -> 1.12f
            else -> 1.06f
        }
        return baseItem.copy(
            slashStat = if (baseItem.slot == ItemSlot.WEAPON) (baseItem.slashStat * powerBoost).roundToInt().toFloat()
            else (baseItem.slashStat * powerBoost).coerceAtMost(0.48f),
            pierceStat = if (baseItem.slot == ItemSlot.WEAPON) (baseItem.pierceStat * powerBoost).roundToInt().toFloat()
            else (baseItem.pierceStat * powerBoost).coerceAtMost(0.45f),
            crushStat = if (baseItem.slot == ItemSlot.WEAPON) (baseItem.crushStat * powerBoost).roundToInt().toFloat()
            else (baseItem.crushStat * powerBoost).coerceAtMost(0.36f),
            impact = if (baseItem.slot == ItemSlot.WEAPON) baseItem.impact * 1.14f else baseItem.impact,
            maxDurability = (baseItem.maxDurability * 1.15f).roundToInt().toFloat(),
            durability = (baseItem.maxDurability * 1.15f).roundToInt().toFloat(),
            reqStr = baseItem.reqStr + (if (guaranteedHigh && rarity.ordinal >= ItemRarity.SUPERIOR.ordinal) 1 else 0),
            reqEnd = baseItem.reqEnd + (if (guaranteedHigh && baseItem.slot != ItemSlot.WEAPON && rarity.ordinal >= ItemRarity.SUPERIOR.ordinal) 1 else 0),
            valueShards = (baseItem.valueShards * 1.35f).roundToInt()
        )
    }

    /**
     * Strictly decreasing drop rates from Common -> Uncommon -> Epic -> Superior.
     * Stronger enemy tiers shift odds upward; Legendary NEVER rolls here (exclusive to boss weapons).
     */
    private fun rollRarity(
        depth: Int,
        mode: GameMode,
        isBoss: Boolean,
        enemyTier: EnemyTier,
        rng: Random
    ): ItemRarity {
        val depthShift = ((depth - 1) * 0.032f).coerceAtMost(0.16f)
        val chestShift = if (isBoss) 0.22f else 0f
        val modeShift = if (mode == GameMode.PILGRIM) 0.03f else 0f
        val v = rng.nextFloat() + depthShift + chestShift + modeShift + enemyTier.rarityLuckBonus
        return when {
            v >= 0.95f -> ItemRarity.SUPERIOR   // rarest non-boss drop (~5% base, much higher on Elite!)
            v >= 0.81f -> ItemRarity.EPIC       // (~14% base)
            v >= 0.52f -> ItemRarity.UNCOMMON   // (~29% base)
            else -> ItemRarity.COMMON           // (~52% base, most common)
        }
    }

    private fun rollEnchantment(rarity: ItemRarity, force: Boolean, rng: Random): EnchantmentType {
        if (!force && rng.nextFloat() > rarity.enchantChance) return EnchantmentType.NONE
        val pool = EnchantmentType.entries.filter { it != EnchantmentType.NONE }
        return pool.random(rng)
    }

    private fun buildWeapon(
        archetype: WeaponArchetype,
        rarity: ItemRarity,
        depth: Int,
        rng: Random,
        forceEnchant: Boolean = false,
        isEquipped: Boolean = false
    ): GearItem {
        val enchant = rollEnchantment(rarity, forceEnchant, rng)
        val depthScale = 1f + (depth - 1) * 0.14f
        val baseDmg = (18f + archetype.mass * 7.5f) * rarity.statMult * depthScale * rng.nextFloatRange(0.92f, 1.08f)
        val bonusCrush = if (enchant == EnchantmentType.EMBER_TEMPERED) 6f else 0f
        val maxDur = (78f + rarity.ordinal * 26f + archetype.mass * 8f).roundToInt().toFloat()
        val startDur = maxDur

        val reqBonus = when (rarity) {
            ItemRarity.LEGENDARY -> 3
            ItemRarity.SUPERIOR -> 2
            ItemRarity.EPIC -> 1
            else -> 0
        } + (depth - 1) / 3

        val prefix = when {
            rarity == ItemRarity.LEGENDARY && enchant != EnchantmentType.NONE -> "Legendary ${enchant.label}"
            enchant != EnchantmentType.NONE -> enchant.label
            else -> rarity.label
        }

        return GearItem(
            id = UUID.randomUUID().toString(),
            name = "$prefix ${archetype.label}",
            slot = ItemSlot.WEAPON,
            rarity = rarity,
            weaponArchetype = archetype,
            enchantment = enchant,
            slashStat = (baseDmg * archetype.slashRatio).roundToInt().toFloat(),
            pierceStat = (baseDmg * archetype.pierceRatio).roundToInt().toFloat(),
            crushStat = (baseDmg * archetype.crushRatio + bonusCrush).roundToInt().toFloat(),
            impact = archetype.impactForce * (0.9f + rarity.ordinal * 0.08f) *
                (if (enchant == EnchantmentType.BLIGHT_EDGED) 1.35f else 1f),
            weight = (archetype.mass * 2.1f).roundToInt() / 1f,
            durability = startDur,
            maxDurability = maxDur,
            reqStr = archetype.reqStrBase + reqBonus,
            reqAgi = (archetype.reqAgiBase + (if (enchant == EnchantmentType.SURE_BALANCED) -1 else reqBonus / 2)).coerceAtLeast(1),
            reqEnd = archetype.reqEndBase + reqBonus / 2,
            valueShards = (8 + rarity.ordinal * 9 + depth * 3 + (if (enchant != EnchantmentType.NONE) 10 else 0)),
            isEquipped = isEquipped
        )
    }

    private fun buildShield(
        tier: Int,
        rarity: ItemRarity,
        depth: Int,
        rng: Random,
        forceEnchant: Boolean = false,
        isEquipped: Boolean = false
    ): GearItem {
        val enchant = rollEnchantment(rarity, forceEnchant, rng)
        val (baseName, weight, blockArc, baseDur, reqStr, reqEnd) = when (tier) {
            0 -> ShieldSpec("Buckler", 2.2f, 92f, 70f, 1, 1)
            1 -> ShieldSpec("Heater Shield", 4.4f, 128f, 105f, 2, 2)
            else -> ShieldSpec("Tower Shield", 7.2f, 162f, 145f, 4, 3)
        }
        val maxDur = (baseDur * (0.85f + rarity.ordinal * 0.2f)).roundToInt().toFloat()
        val mit = (0.14f + tier * 0.06f) * rarity.statMult * (1f + (depth - 1) * 0.04f)
        val prefix = if (enchant != EnchantmentType.NONE) enchant.label else rarity.label
        return GearItem(
            id = UUID.randomUUID().toString(),
            name = "$prefix $baseName",
            slot = ItemSlot.SHIELD,
            rarity = rarity,
            enchantment = enchant,
            slashStat = mit.coerceAtMost(0.45f),
            pierceStat = (mit * 0.95f).coerceAtMost(0.42f),
            crushStat = (mit * 0.78f).coerceAtMost(0.36f),
            weight = weight,
            blockArcDeg = blockArc,
            durability = maxDur,
            maxDurability = maxDur,
            reqStr = reqStr + (if (rarity.ordinal >= ItemRarity.EPIC.ordinal) 1 else 0),
            reqAgi = 1,
            reqEnd = reqEnd + (if (rarity.ordinal >= ItemRarity.SUPERIOR.ordinal) 1 else 0),
            valueShards = 7 + tier * 6 + rarity.ordinal * 8 + (if (enchant != EnchantmentType.NONE) 9 else 0),
            isEquipped = isEquipped
        )
    }

    private fun buildArmor(
        slot: ItemSlot,
        tier: Int,
        rarity: ItemRarity,
        depth: Int,
        rng: Random,
        forceEnchant: Boolean = false,
        isEquipped: Boolean = false
    ): GearItem {
        val enchant = rollEnchantment(rarity, forceEnchant, rng)
        val spec = when (slot) {
            ItemSlot.HELM -> when (tier) {
                0 -> ArmorSpec("Padded Coif", 1.5f, 0.05f, 0.03f, 0.07f, 55f, 1, 1)
                1 -> ArmorSpec("Kettle Helm", 2.8f, 0.11f, 0.09f, 0.06f, 82f, 2, 1)
                2 -> ArmorSpec("Sallet", 3.6f, 0.15f, 0.13f, 0.09f, 108f, 3, 2)
                else -> ArmorSpec("Great Helm", 4.8f, 0.19f, 0.18f, 0.12f, 130f, 4, 3)
            }
            ItemSlot.CHEST -> when (tier) {
                0 -> ArmorSpec("Cloth Gambeson", 3.0f, 0.10f, 0.06f, 0.12f, 75f, 1, 1)
                1 -> ArmorSpec("Boiled Leather", 4.2f, 0.14f, 0.10f, 0.10f, 90f, 2, 1)
                2 -> ArmorSpec("Chain Hauberk", 6.8f, 0.24f, 0.16f, 0.11f, 120f, 3, 2)
                3 -> ArmorSpec("Brigandine", 8.2f, 0.28f, 0.22f, 0.16f, 138f, 4, 3)
                else -> ArmorSpec("Steel Cuirass", 10.6f, 0.36f, 0.32f, 0.19f, 165f, 5, 4)
            }
            else -> when (tier) {
                0 -> ArmorSpec("Wool Chausses", 1.4f, 0.05f, 0.03f, 0.06f, 55f, 1, 1)
                1 -> ArmorSpec("Leather Greaves", 2.4f, 0.09f, 0.06f, 0.07f, 78f, 1, 2)
                2 -> ArmorSpec("Mail Leggings", 3.9f, 0.14f, 0.11f, 0.08f, 102f, 2, 2)
                else -> ArmorSpec("Plate Greaves", 5.2f, 0.18f, 0.15f, 0.12f, 126f, 3, 3)
            }
        }
        val scale = rarity.statMult * (1f + (depth - 1) * 0.04f)
        val maxDur = (spec.baseDur * (0.85f + rarity.ordinal * 0.18f)).roundToInt().toFloat()
        val prefix = if (enchant != EnchantmentType.NONE) enchant.label else rarity.label
        return GearItem(
            id = UUID.randomUUID().toString(),
            name = "$prefix ${spec.name}",
            slot = slot,
            rarity = rarity,
            enchantment = enchant,
            slashStat = (spec.slash * scale).coerceAtMost(0.45f),
            pierceStat = (spec.pierce * scale).coerceAtMost(0.42f),
            crushStat = (spec.crush * scale).coerceAtMost(0.32f),
            weight = spec.weight,
            durability = maxDur,
            maxDurability = maxDur,
            reqStr = spec.reqStr + (if (rarity.ordinal >= ItemRarity.SUPERIOR.ordinal) 1 else 0),
            reqAgi = 1,
            reqEnd = spec.reqEnd + (if (rarity.ordinal >= ItemRarity.EPIC.ordinal) 1 else 0),
            valueShards = 6 + tier * 5 + rarity.ordinal * 8 + (if (enchant != EnchantmentType.NONE) 9 else 0),
            isEquipped = isEquipped
        )
    }

    fun makeConsumable(kind: ConsumableKind): GearItem = GearItem(
        id = UUID.randomUUID().toString(),
        name = kind.label,
        slot = ItemSlot.CONSUMABLE,
        rarity = if (kind == ConsumableKind.EMBER_FLASK) ItemRarity.UNCOMMON else ItemRarity.COMMON,
        consumableKind = kind,
        weight = 0.5f,
        durability = 1f,
        maxDurability = 1f,
        valueShards = if (kind == ConsumableKind.EMBER_FLASK) 12 else 6
    )

    private data class ShieldSpec(
        val name: String,
        val weight: Float,
        val blockArc: Float,
        val baseDur: Float,
        val reqStr: Int,
        val reqEnd: Int
    )

    private data class ArmorSpec(
        val name: String,
        val weight: Float,
        val slash: Float,
        val pierce: Float,
        val crush: Float,
        val baseDur: Float,
        val reqStr: Int,
        val reqEnd: Int
    )

    private fun Random.nextFloatRange(min: Float, max: Float): Float = min + nextFloat() * (max - min)
}
