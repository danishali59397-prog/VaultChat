package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [ContactEntity::class, MessageEntity::class, StatusUpdateEntity::class, RelayBlobEntity::class],
  version = 8,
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

    private val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE contacts ADD COLUMN isAccepted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE contacts ADD COLUMN isMutual INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE status_updates ADD COLUMN wrappedKeyEnvelope TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE status_updates ADD COLUMN privacyMode TEXT NOT NULL DEFAULT 'only_contacts'")
        db.execSQL("ALTER TABLE status_updates ADD COLUMN encryptedAudienceIds TEXT DEFAULT NULL")
      }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE messages ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
      }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN isQueuedOffline INTEGER NOT NULL DEFAULT 0")
      }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE contacts ADD COLUMN vibrationPattern TEXT NOT NULL DEFAULT 'DEFAULT'")
        db.execSQL("ALTER TABLE contacts ADD COLUMN encryptedBucketList TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE messages ADD COLUMN isSilent INTEGER NOT NULL DEFAULT 0")
      }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE contacts ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
      }
    }

    fun getInstance(context: Context): VaultDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          VaultDatabase::class.java,
          "vaultchat_encrypted.db"
        ).addMigrations(
          MIGRATION_1_2,
          MIGRATION_2_3,
          MIGRATION_3_4,
          MIGRATION_4_5,
          MIGRATION_5_6,
          MIGRATION_6_7,
          MIGRATION_7_8
        )
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
