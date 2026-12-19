package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface IronboundDao {
    @Query("SELECT * FROM run_saves WHERE mode = :mode LIMIT 1")
    fun observeRunSave(mode: String): Flow<RunSaveEntity?>

    @Query("SELECT * FROM run_saves")
    fun observeAllRunSaves(): Flow<List<RunSaveEntity>>

    @Query("SELECT * FROM run_saves WHERE mode = :mode LIMIT 1")
    suspend fun getRunSave(mode: String): RunSaveEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRunSave(save: RunSaveEntity)

    @Query("DELETE FROM run_saves WHERE mode = :mode")
    suspend fun deleteRunSave(mode: String)

    @Query("SELECT * FROM run_items WHERE mode = :mode")
    suspend fun getItemsForMode(mode: String): List<ItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ItemEntity>)

    @Query("DELETE FROM run_items WHERE mode = :mode")
    suspend fun deleteItemsForMode(mode: String)

    @Transaction
    suspend fun replaceRunAndItems(save: RunSaveEntity, items: List<ItemEntity>) {
        upsertRunSave(save)
        deleteItemsForMode(save.mode)
        if (items.isNotEmpty()) {
            insertItems(items)
        }
    }

    @Transaction
    suspend fun wipeRun(mode: String) {
        deleteItemsForMode(mode)
        deleteRunSave(mode)
    }

    @Query("SELECT * FROM meta_upgrades")
    fun observeMetaUpgrades(): Flow<List<MetaUpgradeEntity>>

    @Query("SELECT * FROM meta_upgrades")
    suspend fun getMetaUpgrades(): List<MetaUpgradeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetaUpgrade(upgrade: MetaUpgradeEntity)

    @Query("SELECT * FROM player_meta WHERE id = 1 LIMIT 1")
    fun observePlayerMeta(): Flow<PlayerMetaEntity?>

    @Query("SELECT * FROM player_meta WHERE id = 1 LIMIT 1")
    suspend fun getPlayerMeta(): PlayerMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayerMeta(meta: PlayerMetaEntity)

    @Query("SELECT * FROM fallen_heroes ORDER BY depthReached DESC, score DESC, timestamp DESC LIMIT 50")
    fun observeFallenHeroes(): Flow<List<FallenHeroEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFallenHero(hero: FallenHeroEntity)

    @Transaction
    suspend fun recordIroncladPermadeath(hero: FallenHeroEntity, meta: PlayerMetaEntity) {
        insertFallenHero(hero)
        upsertPlayerMeta(meta)
        deleteItemsForMode(GameMode.IRONCLAD.name)
        deleteRunSave(GameMode.IRONCLAD.name)
    }
}
