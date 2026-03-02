package com.rex.transactions.data.local.database

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import com.rex.transactions.data.local.database.dao.SettingsDao
import com.rex.transactions.data.local.database.dao.TransactionDao
import com.rex.transactions.data.local.database.entities.SettingsEntity
import com.rex.transactions.data.local.database.entities.TransactionEntity

/**
 * Room Database for TREX application
 */
@Database(
    entities = [
        TransactionEntity::class,
        SettingsEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class RexDatabase : RoomDatabase() {
    
    abstract fun transactionDao(): TransactionDao
    abstract fun settingsDao(): SettingsDao
    
    companion object {
        private const val DATABASE_NAME = "rex_database"
        
        @Volatile
        private var INSTANCE: RexDatabase? = null
        
        fun getDatabase(context: Context): RexDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    RexDatabase::class.java,
                    DATABASE_NAME
                )
                    .addCallback(DatabaseCallback())
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
        
        /**
         * Database callback to populate initial data
         */
        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                // Insert default settings on database creation
                db.execSQL("""
                    INSERT INTO settings (
                        id, capture_frequency, auto_scroll_delay, selected_senders,
                        openai_api_key, last_sync, theme, language,
                        notifications_enabled, auto_backup_enabled, export_format, wallet_packages
                    ) VALUES (
                        1, 300, 1350, '["Orange Money", "Wave", "Wari"]',
                        '', null, 'LIGHT', 'fr',
                        1, 0, 'JSON', '{"Wave":"com.wave.personal","OrangeMoney":"com.orange.money.android","Wari":"com.attijari.wari"}'
                    )
                """.trimIndent())
            }
        }
        
        /**
         * Migration from version 1 to 2 - Add wallet_packages to settings
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add wallet_packages column to settings table
                database.execSQL(
                    "ALTER TABLE settings ADD COLUMN wallet_packages TEXT NOT NULL DEFAULT '{\"Wave\":\"com.wave.personal\",\"OrangeMoney\":\"com.orange.money.android\",\"Wari\":\"com.attijari.wari\"}'"
                )
            }
        }
    }
}
