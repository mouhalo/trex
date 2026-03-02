package com.rex.transactions.data.local.database

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import com.rex.transactions.data.local.database.dao.CaptureHistoryDao
import com.rex.transactions.data.local.database.dao.CaptureSessionDao
import com.rex.transactions.data.local.database.dao.SettingsDao
import com.rex.transactions.data.local.database.dao.TransactionDao
import com.rex.transactions.data.local.database.entities.CaptureHistoryEntity
import com.rex.transactions.data.local.database.entities.CaptureSessionEntity
import com.rex.transactions.data.local.database.entities.SettingsEntity
import com.rex.transactions.data.local.database.entities.TransactionEntity

/**
 * Room Database for TREX application
 */
@Database(
    entities = [
        TransactionEntity::class,
        SettingsEntity::class,
        CaptureHistoryEntity::class,
        CaptureSessionEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class RexDatabase : RoomDatabase() {
    
    abstract fun transactionDao(): TransactionDao
    abstract fun settingsDao(): SettingsDao
    abstract fun captureHistoryDao(): CaptureHistoryDao
    abstract fun captureSessionDao(): CaptureSessionDao
    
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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

        /**
         * Migration from version 2 to 3 - Add capture_history and capture_sessions tables
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS capture_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        transaction_reference TEXT NOT NULL,
                        amount REAL NOT NULL,
                        transaction_date TEXT NOT NULL,
                        direction TEXT NOT NULL,
                        recipient TEXT,
                        capture_session_id TEXT NOT NULL,
                        captured_at TEXT NOT NULL,
                        page_index INTEGER NOT NULL
                    )
                """.trimIndent())
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_capture_history_transaction_reference ON capture_history(transaction_reference)")
                database.execSQL("CREATE INDEX IF NOT EXISTS idx_capture_quick_match ON capture_history(amount, transaction_date)")
                database.execSQL("CREATE INDEX IF NOT EXISTS idx_capture_session ON capture_history(capture_session_id)")
                database.execSQL("CREATE INDEX IF NOT EXISTS idx_capture_date_range ON capture_history(transaction_date)")

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS capture_sessions (
                        id TEXT PRIMARY KEY NOT NULL,
                        started_at TEXT NOT NULL,
                        ended_at TEXT,
                        first_transaction_date TEXT,
                        last_transaction_date TEXT,
                        transactions_found INTEGER NOT NULL DEFAULT 0,
                        transactions_new INTEGER NOT NULL DEFAULT 0,
                        transactions_skipped INTEGER NOT NULL DEFAULT 0,
                        pages_scrolled INTEGER NOT NULL DEFAULT 0,
                        status TEXT NOT NULL DEFAULT 'IN_PROGRESS'
                    )
                """.trimIndent())
            }
        }
    }
}
