package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GameRepository(private val dao: IronboundDao) {

    val allRunSaves: Flow<Map<GameMode, RunSaveEntity>> = dao.observeAllRunSaves().map { list ->
        list.mapNotNull { entity ->
            runCatching { GameMode.valueOf(entity.mode) to entity }.getOrNull()
        }.toMap()
    }

    val playerMeta: Flow<PlayerMetaEntity> = dao.observePlayerMeta().map {
        it ?: PlayerMetaEntity()
    }

    val metaUpgrades: Flow<Map<MetaUpgradeType, Int>> = dao.observeMetaUpgrades().map { list ->
        list.mapNotNull { entity ->
            runCatching { MetaUpgradeType.valueOf(entity.upgradeType) to entity.level }.getOrNull()
        }.toMap()
    }

    val fallenHeroes: Flow<List<FallenHeroRecord>> = dao.observeFallenHeroes().map { list ->
        list.map {
            FallenHeroRecord(
                id = it.id,
                heroName = it.heroName,
                mode = runCatching { GameMode.valueOf(it.mode) }.getOrDefault(GameMode.PILGRIM),
                depthReached = it.depthReached,
                enemiesSlain = it.enemiesSlain,
                score = it.score,
                causeOfDeath = it.causeOfDeath,
                weaponName = it.weaponName,
                timestamp = it.timestamp
            )
        }
    }

    suspend fun getMetaSnapshot(): Pair<PlayerMetaEntity, Map<MetaUpgradeType, Int>> {
        val meta = dao.getPlayerMeta() ?: PlayerMetaEntity()
        val upgrades = dao.getMetaUpgrades().mapNotNull { entity ->
            runCatching { MetaUpgradeType.valueOf(entity.upgradeType) to entity.level }.getOrNull()
        }.toMap()
        return meta to upgrades
    }

    suspend fun loadRun(mode: GameMode): RunSnapshot? {
        val save = dao.getRunSave(mode.name) ?: return null
        val items = dao.getItemsForMode(mode.name).map { it.toDomain() }
        return RunSnapshot(
            mode = mode,
            heroName = save.heroName,
            floorSeed = save.floorSeed,
            depth = save.depth,
            hp = save.hp,
            maxHp = save.maxHp,
            stamina = save.stamina,
            maxStamina = save.maxStamina,
            xp = save.xp,
            level = save.level,
            statPoints = save.statPoints,
            skillPoints = save.skillPoints,
            unlockedSkills = save.unlockedSkillsCsv
                .split(',')
                .mapNotNull { token -> token.trim().takeIf { it.isNotEmpty() }?.let { runCatching { SkillNode.valueOf(it) }.getOrNull() } }
                .toSet(),
            strength = save.strength,
            agility = save.agility,
            endurance = save.endurance,
            shardsEarned = save.shardsEarned,
            enemiesSlain = save.enemiesSlain,
            score = save.score,
            items = items
        )
    }

    suspend fun saveRun(snapshot: RunSnapshot) {
        val saveEntity = RunSaveEntity(
            mode = snapshot.mode.name,
            heroName = snapshot.heroName,
            floorSeed = snapshot.floorSeed,
            depth = snapshot.depth,
            hp = snapshot.hp,
            maxHp = snapshot.maxHp,
            stamina = snapshot.stamina,
            maxStamina = snapshot.maxStamina,
            xp = snapshot.xp,
            level = snapshot.level,
            statPoints = snapshot.statPoints,
            skillPoints = snapshot.skillPoints,
            unlockedSkillsCsv = snapshot.unlockedSkills.joinToString(",") { it.name },
            strength = snapshot.strength,
            agility = snapshot.agility,
            endurance = snapshot.endurance,
            shardsEarned = snapshot.shardsEarned,
            enemiesSlain = snapshot.enemiesSlain,
            score = snapshot.score,
            updatedAt = System.currentTimeMillis()
        )
        val itemEntities = snapshot.items.map { it.toEntity(snapshot.mode.name) }
        dao.replaceRunAndItems(saveEntity, itemEntities)
    }

    suspend fun handleDeath(snapshot: RunSnapshot, causeOfDeath: String) {
        val weaponName = snapshot.items.firstOrNull { it.isEquipped && it.slot == ItemSlot.WEAPON }?.name
            ?: "Bare Fists"
        val fallen = FallenHeroEntity(
            heroName = snapshot.heroName,
            mode = snapshot.mode.name,
            depthReached = snapshot.depth,
            enemiesSlain = snapshot.enemiesSlain,
            score = snapshot.score,
            causeOfDeath = causeOfDeath,
            weaponName = weaponName,
            timestamp = System.currentTimeMillis()
        )
        val currentMeta = dao.getPlayerMeta() ?: PlayerMetaEntity()

        if (snapshot.mode.isPermadeath) {
            val updatedMeta = currentMeta.copy(
                totalIroncladRuns = currentMeta.totalIroncladRuns + 1,
                bestIroncladDepth = maxOf(currentMeta.bestIroncladDepth, snapshot.depth)
            )
            dao.recordIroncladPermadeath(fallen, updatedMeta)
        } else {
            val updatedMeta = currentMeta.copy(
                bankedShards = currentMeta.bankedShards + snapshot.shardsEarned,
                totalPilgrimRuns = currentMeta.totalPilgrimRuns + 1,
                bestPilgrimDepth = maxOf(currentMeta.bestPilgrimDepth, snapshot.depth)
            )
            dao.insertFallenHero(fallen)
            dao.upsertPlayerMeta(updatedMeta)
            dao.wipeRun(GameMode.PILGRIM.name)
        }
    }

    suspend fun abandonRun(mode: GameMode) {
        dao.wipeRun(mode.name)
    }

    suspend fun purchaseUpgrade(type: MetaUpgradeType): Boolean {
        val meta = dao.getPlayerMeta() ?: PlayerMetaEntity()
        val upgrades = dao.getMetaUpgrades().associate { it.upgradeType to it.level }
        val currentLevel = upgrades[type.name] ?: 0
        if (currentLevel >= type.maxLevel) return false
        val cost = type.baseCost + currentLevel * type.costStep
        if (meta.bankedShards < cost) return false
        dao.upsertPlayerMeta(meta.copy(bankedShards = meta.bankedShards - cost))
        dao.upsertMetaUpgrade(MetaUpgradeEntity(type.name, currentLevel + 1))
        return true
    }

    suspend fun bankPilgrimShards(amount: Int) {
        if (amount <= 0) return
        val meta = dao.getPlayerMeta() ?: PlayerMetaEntity()
        dao.upsertPlayerMeta(meta.copy(bankedShards = meta.bankedShards + amount))
    }

    private fun ItemEntity.toDomain(): GearItem = GearItem(
        id = id,
        name = name,
        slot = runCatching { ItemSlot.valueOf(slot) }.getOrDefault(ItemSlot.WEAPON),
        rarity = when (rarity) {
            "RUSTED", "COMMON" -> ItemRarity.COMMON
            "TEMPERED", "UNCOMMON" -> ItemRarity.UNCOMMON
            "RARE", "EPIC" -> ItemRarity.EPIC
            "HEIRLOOM", "SUPERIOR" -> ItemRarity.SUPERIOR
            "RELIQUARY", "LEGENDARY" -> ItemRarity.LEGENDARY
            else -> runCatching { ItemRarity.valueOf(rarity) }.getOrDefault(ItemRarity.COMMON)
        },
        weaponArchetype = weaponArchetype?.let { runCatching { WeaponArchetype.valueOf(it) }.getOrNull() },
        consumableKind = consumableKind?.let { runCatching { ConsumableKind.valueOf(it) }.getOrNull() },
        enchantment = runCatching { EnchantmentType.valueOf(enchantment) }.getOrDefault(EnchantmentType.NONE),
        slashStat = slashStat,
        pierceStat = pierceStat,
        crushStat = crushStat,
        impact = impact,
        weight = weight,
        blockArcDeg = blockArcDeg,
        durability = durability,
        maxDurability = maxDurability,
        reqStr = reqStr,
        reqAgi = reqAgi,
        reqEnd = reqEnd,
        valueShards = valueShards,
        isEquipped = isEquipped
    )

    private fun GearItem.toEntity(modeName: String): ItemEntity = ItemEntity(
        id = id,
        mode = modeName,
        name = name,
        slot = slot.name,
        rarity = rarity.name,
        weaponArchetype = weaponArchetype?.name,
        consumableKind = consumableKind?.name,
        enchantment = enchantment.name,
        slashStat = slashStat,
        pierceStat = pierceStat,
        crushStat = crushStat,
        impact = impact,
        weight = weight,
        blockArcDeg = blockArcDeg,
        durability = durability,
        maxDurability = maxDurability,
        reqStr = reqStr,
        reqAgi = reqAgi,
        reqEnd = reqEnd,
        valueShards = valueShards,
        isEquipped = isEquipped
    )
}
