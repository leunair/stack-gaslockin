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
        KnowledgeMapEntryEntity::class,
        PlanEntity::class,
        PlanDayEntity::class,
        SessionContractEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun unitDao(): UnitDao
    abstract fun attemptDao(): AttemptDao
    abstract fun calibrationDao(): CalibrationDao
    abstract fun knowledgeMapDao(): KnowledgeMapDao
    abstract fun studyPlanDao(): StudyPlanDao
    abstract fun sessionContractDao(): SessionContractDao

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

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_plans` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `generatedAtMillis` INTEGER NOT NULL,
                        `examDateUtcMillis` INTEGER NOT NULL,
                        `daysUntilExam` INTEGER NOT NULL,
                        `dailyStudyHours` REAL NOT NULL,
                        `hoursAvailable` REAL NOT NULL,
                        `hoursRequiredFullDepth` REAL NOT NULL,
                        `compressedBestCaseHours` REAL NOT NULL,
                        `compressedUpperHours` REAL NOT NULL,
                        `fitVerdict` TEXT NOT NULL,
                        `deliveryMode` TEXT NOT NULL,
                        `recommendationNote` TEXT NOT NULL,
                        `totalUnits` INTEGER NOT NULL,
                        `plannedUnitsCount` INTEGER NOT NULL,
                        `pendingUnitsCount` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `plan_days` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `planId` INTEGER NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `dayOffsetFromExam` INTEGER NOT NULL,
                        `studyDateUtcMillis` INTEGER NOT NULL,
                        `dayLabel` TEXT NOT NULL,
                        `unitId` INTEGER,
                        `unitCode` TEXT NOT NULL,
                        `unitName` TEXT NOT NULL,
                        `priorityRank` INTEGER NOT NULL,
                        `treatment` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `completionTask` TEXT NOT NULL,
                        `plannedMinutes` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `courseId` INTEGER NOT NULL,
                        `unitId` INTEGER NOT NULL,
                        `unitCode` TEXT NOT NULL,
                        `unitName` TEXT NOT NULL,
                        `planDayId` INTEGER,
                        `targetSummary` TEXT NOT NULL,
                        `plannedStartMillis` INTEGER NOT NULL,
                        `plannedEndMillis` INTEGER NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `examPointCost` INTEGER NOT NULL,
                        `costBasis` TEXT NOT NULL,
                        `isForceMode` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `exitReason` TEXT,
                        `endedAtMillis` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL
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
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
