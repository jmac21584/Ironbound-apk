package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "run_saves")
data class RunSaveEntity(
    @PrimaryKey val mode: String, // "PILGRIM" or "IRONCLAD"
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
    val unlockedSkillsCsv: String = "",
    val strength: Int,
    val agility: Int,
    val endurance: Int,
    val shardsEarned: Int,
    val enemiesSlain: Int,
    val score: Int,
    val updatedAt: Long
)

@Entity(tableName = "run_items")
data class ItemEntity(
    @PrimaryKey val id: String,
    val mode: String,
    val name: String,
    val slot: String,
    val rarity: String,
    val weaponArchetype: String?,
    val consumableKind: String?,
    val enchantment: String,
    val slashStat: Float,
    val pierceStat: Float,
    val crushStat: Float,
    val impact: Float,
    val weight: Float,
    val blockArcDeg: Float,
    val durability: Float,
    val maxDurability: Float,
    val reqStr: Int,
    val reqAgi: Int,
    val reqEnd: Int,
    val valueShards: Int,
    val isEquipped: Boolean
)

@Entity(tableName = "meta_upgrades")
data class MetaUpgradeEntity(
    @PrimaryKey val upgradeType: String,
    val level: Int
)

@Entity(tableName = "player_meta")
data class PlayerMetaEntity(
    @PrimaryKey val id: Int = 1,
    val bankedShards: Int = 0,
    val totalPilgrimRuns: Int = 0,
    val totalIroncladRuns: Int = 0,
    val bestIroncladDepth: Int = 0,
    val bestPilgrimDepth: Int = 0
)

@Entity(tableName = "fallen_heroes")
data class FallenHeroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val heroName: String,
    val mode: String,
    val depthReached: Int,
    val enemiesSlain: Int,
    val score: Int,
    val causeOfDeath: String,
    val weaponName: String,
    val timestamp: Long
)
