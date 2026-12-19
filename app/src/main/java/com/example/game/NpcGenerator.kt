package com.example.game

import com.example.data.ConsumableKind
import com.example.data.GameMode
import com.example.data.GearItem
import com.example.data.ItemRarity
import com.example.data.ItemSlot
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Procedural generator for rare wandering dungeon NPCs:
 * - Wandering Trader (sells weapons, shields, armor; buys extra loot for Shards)
 * - Apothecary / Potion Dealer (sells bandages, ember flasks, whetstones; buys extra loot)
 */
object NpcGenerator {

    private const val TRADER_SPAWN_CHANCE = 0.28f
    private const val APOTHECARY_SPAWN_CHANCE = 0.26f

    private val traderNames = listOf(
        "Oswin", "Bera", "Milo", "Garrick", "Henrik", "Sabine", "Tamsin", "Corvo", "Dagna", "Jorah"
    )
    private val traderTitles = listOf(
        "the Peddler", "Ironpack", "Coinbiter", "Chainwright", "the Delver", "Ash-Merchant", "of Coldbridge"
    )
    private val traderGreetings = listOf(
        "\"Steel and leather, pulled straight off quieter men.\"",
        "\"Heavy pack? Turn dead iron into Ember Shards.\"",
        "\"No refunds below ground, friend. Look sharp.\"",
        "\"Better gear beats bravery down in these pits.\""
    )

    private val dealerNames = listOf(
        "Veyla", "Old Thorne", "Mireille", "Brother Soot", "Irma", "Silas", "Nyra", "Gideon", "Elspeth", "Fenn"
    )
    private val dealerTitles = listOf(
        "Rootbrewer", "Ashvial", "the Tonic-Keeper", "Leech-Wife", "of the Red Flask", "Wound-Stitcher", "Ember-Mixer"
    )
    private val dealerGreetings = listOf(
        "\"Tinctures for torn flesh, oils for dull steel.\"",
        "\"Still breathing? Good — let's keep it that way.\"",
        "\"Bitter going down, sweeter than bleeding out.\"",
        "\"Trade me spare iron and I'll spare you a flask.\""
    )

    fun maybeSpawnNpcs(
        eligibleRooms: List<FloorRect>,
        existingProps: List<WorldProp>,
        depth: Int,
        mode: GameMode,
        rng: Random
    ): List<DungeonNpc> {
        if (eligibleRooms.isEmpty()) return emptyList()
        val result = mutableListOf<DungeonNpc>()
        val usedRoomIds = mutableSetOf<String>()

        if (rng.nextFloat() < TRADER_SPAWN_CHANCE) {
            val room = eligibleRooms.shuffled(rng).firstOrNull { it.roomId !in usedRoomIds }
            if (room != null) {
                val pos = pickClearPosition(room, existingProps, result)
                if (pos != null) {
                    usedRoomIds.add(room.roomId)
                    result.add(createTrader(pos.x, pos.y, depth, mode, rng))
                }
            }
        }

        if (rng.nextFloat() < APOTHECARY_SPAWN_CHANCE) {
            val room = eligibleRooms.shuffled(rng).firstOrNull { it.roomId !in usedRoomIds }
            if (room != null) {
                val pos = pickClearPosition(room, existingProps, result)
                if (pos != null) {
                    usedRoomIds.add(room.roomId)
                    result.add(createPotionDealer(pos.x, pos.y, depth, mode, rng))
                }
            }
        }

        return result
    }

    private fun pickClearPosition(
        room: FloorRect,
        existingProps: List<WorldProp>,
        existingNpcs: List<DungeonNpc>
    ): Vec2? {
        val candidates = listOf(
            Vec2(room.x + 68f, room.y + 68f),
            Vec2(room.x + room.w - 68f, room.y + 68f),
            Vec2(room.x + 68f, room.y + room.h - 68f),
            Vec2(room.x + room.w - 68f, room.y + room.h - 68f),
            Vec2(room.x + room.w * 0.5f, room.y + 68f),
            Vec2(room.x + room.w * 0.5f, room.y + room.h - 68f)
        )
        return candidates.firstOrNull { pt ->
            existingProps.none { (Vec2(it.x, it.y) - pt).length() < 46f } &&
                existingNpcs.none { (Vec2(it.x, it.y) - pt).length() < 60f }
        }
    }

    private fun createTrader(
        x: Float,
        y: Float,
        depth: Int,
        mode: GameMode,
        rng: Random
    ): DungeonNpc {
        val stock = mutableListOf<GearItem>()
        val prices = mutableMapOf<String, Int>()
        val count = rng.nextInt(3, 5)
        repeat(count) {
            // Trader stocks quality gear (Common/Uncommon/Epic/Superior — never Legendary, boss-only!)
            var item = LootGenerator.generateDrop(
                depth = depth + 1,
                mode = mode,
                isBoss = false,
                enemyTier = if (rng.nextFloat() < 0.35f) EnemyTier.ELITE else EnemyTier.VETERAN,
                rng = rng
            )
            var tries = 0
            while (item.slot == ItemSlot.CONSUMABLE && tries < 5) {
                item = LootGenerator.generateDrop(
                    depth = depth + 1,
                    mode = mode,
                    isBoss = false,
                    enemyTier = EnemyTier.VETERAN,
                    rng = rng
                )
                tries++
            }
            val price = computeBuyPrice(item, isPotionDealer = false)
            stock.add(item)
            prices[item.id] = price
        }
        return DungeonNpc(
            id = "npc_trader_${UUID.randomUUID()}",
            name = "${traderNames.random(rng)} ${traderTitles.random(rng)}",
            title = "Wandering Trader",
            greeting = traderGreetings.random(rng),
            kind = NpcKind.TRADER,
            x = x,
            y = y,
            stock = stock,
            stockPrices = prices,
            buybackRate = 0.78f
        )
    }

    private fun createPotionDealer(
        x: Float,
        y: Float,
        depth: Int,
        mode: GameMode,
        rng: Random
    ): DungeonNpc {
        val stock = mutableListOf<GearItem>()
        val prices = mutableMapOf<String, Int>()

        // Always stocks reliable potions & supplies
        val essentials = listOf(
            ConsumableKind.BANDAGE,
            ConsumableKind.BANDAGE,
            ConsumableKind.EMBER_FLASK,
            ConsumableKind.WHETSTONE
        )
        essentials.forEach { kind ->
            val item = LootGenerator.makeConsumable(kind)
            stock.add(item)
            prices[item.id] = computeBuyPrice(item, isPotionDealer = true)
        }
        // Bonus extra Ember Flask on deeper floors
        if (depth >= 2 || rng.nextFloat() < 0.55f) {
            val bonusFlask = LootGenerator.makeConsumable(ConsumableKind.EMBER_FLASK)
            stock.add(bonusFlask)
            prices[bonusFlask.id] = computeBuyPrice(bonusFlask, isPotionDealer = true)
        }
        // Slight chance of stocking an enchanted curiosity!
        if (rng.nextFloat() < 0.35f) {
            val curio = LootGenerator.generateDrop(depth, mode, isBoss = false, enemyTier = EnemyTier.VETERAN, rng = rng)
            if (curio.slot != ItemSlot.CONSUMABLE) {
                stock.add(curio)
                prices[curio.id] = computeBuyPrice(curio, isPotionDealer = true)
            }
        }

        return DungeonNpc(
            id = "npc_dealer_${UUID.randomUUID()}",
            name = "${dealerNames.random(rng)} ${dealerTitles.random(rng)}",
            title = "Apothecary",
            greeting = dealerGreetings.random(rng),
            kind = NpcKind.POTION_DEALER,
            x = x,
            y = y,
            stock = stock,
            stockPrices = prices,
            buybackRate = 0.68f
        )
    }

    fun computeBuyPrice(item: GearItem, isPotionDealer: Boolean): Int {
        if (item.slot == ItemSlot.CONSUMABLE) {
            val base = when (item.consumableKind) {
                ConsumableKind.BANDAGE -> 10
                ConsumableKind.WHETSTONE -> 12
                ConsumableKind.EMBER_FLASK -> 20
                null -> 10
            }
            return if (isPotionDealer) base else (base * 1.25f).roundToInt()
        }
        val rarityMult = when (item.rarity) {
            ItemRarity.COMMON -> 1.15f
            ItemRarity.UNCOMMON -> 1.35f
            ItemRarity.EPIC -> 1.65f
            ItemRarity.SUPERIOR -> 2.0f
            ItemRarity.LEGENDARY -> 2.5f
        }
        return (item.valueShards * rarityMult * (if (isPotionDealer) 1.1f else 1.0f)).roundToInt().coerceAtLeast(10)
    }

    fun computeSellPrice(item: GearItem, npc: DungeonNpc): Int {
        val bonus = if (npc.kind == NpcKind.POTION_DEALER && item.slot == ItemSlot.CONSUMABLE) 1.15f else 1.0f
        return (item.valueShards * npc.buybackRate * bonus).roundToInt().coerceAtLeast(3)
    }
}
