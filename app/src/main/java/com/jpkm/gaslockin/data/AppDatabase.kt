package com.jpkm.gaslockin.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CourseEntity::class,
        MaterialEntity::class,
        UnitEntity::class,
        AttemptEntity::class,
        CalibrationRecordEntity::class,
        KnowledgeMapEntryEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun unitDao(): UnitDao
    abstract fun attemptDao(): AttemptDao
    abstract fun calibrationDao(): CalibrationDao
    abstract fun knowledgeMapDao(): KnowledgeMapDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `units` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `code` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sourceReference` TEXT NOT NULL,
                        `pastPaperWeight` INTEGER,
                        `weightBasis` TEXT,
                        `isConfirmed` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `attempts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `runId` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `unitId` INTEGER NOT NULL,
                        `unitCode` TEXT NOT NULL,
                        `unitName` TEXT NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `format` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `optionsJson` TEXT,
                        `correctAnswer` TEXT NOT NULL,
                        `acceptableAnswersJson` TEXT,
                        `rubric` TEXT NOT NULL,
                        `sourceReference` TEXT NOT NULL,
                        `isValidated` INTEGER NOT NULL,
                        `validationNote` TEXT NOT NULL,
                        `seed` TEXT NOT NULL,
                        `timeLimitSeconds` INTEGER NOT NULL,
                        `studentAnswer` TEXT,
                        `confidenceBeforeAnswer` INTEGER,
                        `isCorrect` INTEGER,
                        `scoreFraction` REAL,
                        `graderFeedback` TEXT,
                        `elapsedSeconds` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `completedAtMillis` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calibration_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `runId` TEXT NOT NULL,
                        `predictedScore` INTEGER NOT NULL,
                        `actualScore` INTEGER NOT NULL,
                        `calibrationGap` INTEGER NOT NULL,
                        `averageConfidence` REAL NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `knowledge_map_entries` (
                        `unitId` INTEGER NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `unitCode` TEXT NOT NULL,
                        `unitName` TEXT NOT NULL,
                        `masteryStatus` TEXT NOT NULL,
                        `diagnosticAccuracy` REAL,
                        `mcqAccuracy` REAL,
                        `fillBlankAccuracy` REAL,
                        `shortAnswerAccuracy` REAL,
                        `attemptCount` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`unitId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gas_lockin.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
