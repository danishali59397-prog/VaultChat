package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [ContactEntity::class, MessageEntity::class, StatusUpdateEntity::class, RelayBlobEntity::class],
  version = 3,
  exportSchema = false
)
abstract class VaultDatabase : RoomDatabase() {
  abstract fun vaultDao(): VaultDao

  companion object {
    @Volatile
    private var INSTANCE: VaultDatabase? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN isViewOnce INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE messages ADD COLUMN isConsumed INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE messages ADD COLUMN soundEmojiId TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN stickerId TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN waveformSamples TEXT DEFAULT NULL")
      }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE contacts ADD COLUMN isHidden INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE contacts ADD COLUMN encryptedDraft TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN replyToMessageId TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN replyPreviewEncrypted TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN reactions TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE messages ADD COLUMN isStarred INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE messages ADD COLUMN scheduledFor INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN isScheduledPending INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `status_updates` (
            `id` TEXT NOT NULL,
            `authorVaultId` TEXT NOT NULL,
            `encryptedAlias` TEXT NOT NULL,
            `encryptedText` TEXT NOT NULL,
            `accentKey` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            `isMine` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    fun getInstance(context: Context): VaultDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          VaultDatabase::class.java,
          "vaultchat_encrypted.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
