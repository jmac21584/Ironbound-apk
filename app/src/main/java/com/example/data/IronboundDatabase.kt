package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RunSaveEntity::class,
        ItemEntity::class,
        MetaUpgradeEntity::class,
        PlayerMetaEntity::class,
        FallenHeroEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class IronboundDatabase : RoomDatabase() {
    abstract fun dao(): IronboundDao

    companion object {
        @Volatile
        private var INSTANCE: IronboundDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE run_saves ADD COLUMN skillPoints INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE run_saves ADD COLUMN unlockedSkillsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): IronboundDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IronboundDatabase::class.java,
                    "ironbound.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
