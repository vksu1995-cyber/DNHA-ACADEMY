package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.DatasetImportHistory
import com.example.data.model.TeamMember
import com.example.data.model.TransportHelpDeskContact
import com.example.data.model.UserAccount
import com.example.data.model.VehicleDatasetBackup
import com.example.data.model.VehicleRecord
import com.example.data.util.MasterDatasetValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        VehicleRecord::class,
        UserAccount::class,
        TransportHelpDeskContact::class,
        TeamMember::class,
        VehicleDatasetBackup::class,
        DatasetImportHistory::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun vehicleDao(): VehicleDao
    abstract fun userDao(): UserDao
    abstract fun transportHelpDeskDao(): TransportHelpDeskDao
    abstract fun teamMemberDao(): TeamMemberDao
    abstract fun masterDatasetDao(): MasterDatasetDao

    companion object {
        private const val MASTER_DATASET_PREFS = "dnha_master_dataset_prefs"
        private const val KEY_ACTIVE_DATASET_VERSION = "active_dataset_version"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun ensureColumnExists(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            columnDef: String
        ) {
            try {
                db.query("PRAGMA table_info($table)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    if (nameIndex != -1) {
                        while (cursor.moveToNext()) {
                            if (cursor.getString(nameIndex).equals(column, ignoreCase = true)) {
                                return
                            }
                        }
                    }
                }
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $columnDef")
            } catch (_: Exception) {}
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumnExists(db, "user_accounts", "showTransportHelpDesk", "INTEGER NOT NULL DEFAULT 0")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS transport_help_desk (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyName TEXT NOT NULL,
                        supervisorName TEXT NOT NULL,
                        supervisorMobile TEXT NOT NULL,
                        officeMobile TEXT NOT NULL,
                        officeInchargeName TEXT NOT NULL,
                        officeInchargeMobile TEXT NOT NULL,
                        additionalContactType TEXT NOT NULL,
                        additionalContactName TEXT NOT NULL,
                        additionalContactMobile TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumnExists(db, "user_accounts", "showAiAssistant", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumnExists(db, "user_accounts", "showHamburgerMenu", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "user_accounts", "showAllTeamMembers", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "user_accounts", "showHelpMenu", "INTEGER NOT NULL DEFAULT 0")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS team_members (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sNo TEXT NOT NULL,
                        teamMemberNumber TEXT NOT NULL,
                        teamMemberName TEXT NOT NULL,
                        contactNumber TEXT NOT NULL,
                        gender TEXT NOT NULL,
                        department TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_team_members_sNo ON team_members(sNo)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_team_members_teamMemberNumber ON team_members(teamMemberNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_team_members_teamMemberName ON team_members(teamMemberName)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_team_members_contactNumber ON team_members(contactNumber)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumnExists(db, "vehicle_records", "vehicleCategory", "TEXT NOT NULL DEFAULT ''")
                ensureColumnExists(db, "vehicle_records", "sourceBlock", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "vehicle_records", "needsReview", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "vehicle_records", "reviewNotes", "TEXT NOT NULL DEFAULT ''")
                ensureColumnExists(db, "vehicle_records", "sourceFileName", "TEXT NOT NULL DEFAULT 'TMS VEH VIKAS 1.pdf'")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS vehicle_backups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        sourceLabel TEXT NOT NULL,
                        recordCount INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        verifiedReadable INTEGER NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS import_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        importedAt INTEGER NOT NULL,
                        sourceFileName TEXT NOT NULL,
                        operationType TEXT NOT NULL,
                        totalExtracted INTEGER NOT NULL,
                        totalImported INTEGER NOT NULL,
                        verifiedCount INTEGER NOT NULL,
                        incompleteCount INTEGER NOT NULL,
                        duplicateCount INTEGER NOT NULL,
                        reviewRequiredCount INTEGER NOT NULL,
                        skippedCount INTEGER NOT NULL,
                        blockCountsSummary TEXT NOT NULL,
                        categoryCountsSummary TEXT NOT NULL,
                        pageCoverage TEXT NOT NULL,
                        backupId INTEGER,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumnExists(db, "vehicle_records", "cloudDocId", "TEXT NOT NULL DEFAULT ''")
                ensureColumnExists(db, "transport_help_desk", "cloudDocId", "TEXT NOT NULL DEFAULT ''")
                ensureColumnExists(db, "team_members", "cloudDocId", "TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val instance = Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    "dnha_academy_vehicle.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .fallbackToDestructiveMigration()
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.let { database ->
                                    // Preserve & seed default users (Admin & Denso)
                                    database.userDao().insertUsers(InitialDataSeeder.getDefaultUsers())
                                    // Seed verified TMS VEH VIKAS 1.pdf master vehicle dataset
                                    seedOrReplaceOfficialMasterDataset(appContext, database, isFreshCreate = true)
                                    // Seed initial Help Desk contacts
                                    database.transportHelpDeskDao().insertContacts(InitialDataSeeder.getDefaultHelpDeskContacts())
                                }
                            }
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            // Ensure columns exist on open if migrating from existing installations
                            ensureColumnExists(db, "user_accounts", "showAiAssistant", "INTEGER NOT NULL DEFAULT 0")
                            ensureColumnExists(db, "user_accounts", "showHamburgerMenu", "INTEGER NOT NULL DEFAULT 0")
                            ensureColumnExists(db, "user_accounts", "showAllTeamMembers", "INTEGER NOT NULL DEFAULT 0")
                            ensureColumnExists(db, "user_accounts", "showHelpMenu", "INTEGER NOT NULL DEFAULT 0")
                            ensureColumnExists(db, "vehicle_records", "vehicleCategory", "TEXT NOT NULL DEFAULT ''")
                            ensureColumnExists(db, "vehicle_records", "sourceBlock", "INTEGER NOT NULL DEFAULT 0")
                            ensureColumnExists(db, "vehicle_records", "needsReview", "INTEGER NOT NULL DEFAULT 0")
                            ensureColumnExists(db, "vehicle_records", "reviewNotes", "TEXT NOT NULL DEFAULT ''")
                            ensureColumnExists(db, "vehicle_records", "sourceFileName", "TEXT NOT NULL DEFAULT 'TMS VEH VIKAS 1.pdf'")
                            ensureColumnExists(db, "vehicle_records", "cloudDocId", "TEXT NOT NULL DEFAULT ''")
                            ensureColumnExists(db, "transport_help_desk", "cloudDocId", "TEXT NOT NULL DEFAULT ''")
                            ensureColumnExists(db, "team_members", "cloudDocId", "TEXT NOT NULL DEFAULT ''")

                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.let { database ->
                                    // Ensure Admin & Denso users exist (never overwrite existing credentials/permissions)
                                    InitialDataSeeder.getDefaultUsers().forEach { user ->
                                        val existing = database.userDao().getUserById(user.userId)
                                        if (existing == null) {
                                            database.userDao().insertUser(user)
                                        }
                                    }

                                    // Safe one-time transactional master replacement for existing installations
                                    // upgrading to TMS VEH VIKAS 1.pdf (with full verified backup before replacement)
                                    val prefs = appContext.getSharedPreferences(MASTER_DATASET_PREFS, Context.MODE_PRIVATE)
                                    val activeVersion = prefs.getString(KEY_ACTIVE_DATASET_VERSION, null)
                                    if (activeVersion != TmsVehVikas1MasterData.DATASET_VERSION_ID ||
                                        database.vehicleDao().getRecordCount() == 0
                                    ) {
                                        seedOrReplaceOfficialMasterDataset(appContext, database, isFreshCreate = false)
                                    }

                                    // If help desk table is empty, seed records
                                    if (database.transportHelpDeskDao().getCount() == 0) {
                                        database.transportHelpDeskDao().insertContacts(InitialDataSeeder.getDefaultHelpDeskContacts())
                                    }

                                    // Ensure team member repository seeds if empty
                                    if (database.teamMemberDao().getCount() == 0) {
                                        com.example.data.repository.TeamMemberRepository(
                                            database.teamMemberDao(),
                                            appContext
                                        ).ensureSeeded()
                                    }
                                }
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }

        /**
         * Performs a safe, verified, transactional master replacement with the official
         * TMS VEH VIKAS 1.pdf dataset. Automatically backs up and verifies any pre-existing
         * records before replacing them, and rolls back automatically on any mismatch.
         */
        private suspend fun seedOrReplaceOfficialMasterDataset(
            appContext: Context,
            database: AppDatabase,
            isFreshCreate: Boolean
        ) {
            val prefs = appContext.getSharedPreferences(MASTER_DATASET_PREFS, Context.MODE_PRIVATE)
            if (!isFreshCreate &&
                prefs.getString(KEY_ACTIVE_DATASET_VERSION, null) == TmsVehVikas1MasterData.DATASET_VERSION_ID &&
                database.vehicleDao().getRecordCount() > 0
            ) {
                return
            }

            val stagedRecords = TmsVehVikas1MasterData.getAllRecords()
            val validation = MasterDatasetValidator.validateStagingDataset(
                records = stagedRecords,
                sourceFileName = TmsVehVikas1MasterData.SOURCE_FILE_NAME,
                emptyRowsSkipped = TmsVehVikas1MasterData.EMPTY_PAGE_ONLY_ROWS_SKIPPED
            )
            if (!validation.isReadyForReplacement) return

            try {
                val existing = database.vehicleDao().getAllRecords()
                var backupId: Long? = null

                if (existing.isNotEmpty()) {
                    val backupJson = MasterDatasetValidator.serializeRecordsToJson(existing)
                    val verifiedDecoded = MasterDatasetValidator.deserializeRecordsFromJson(backupJson)
                    if (verifiedDecoded.size != existing.size) {
                        // Backup verification failed — abort replacement to keep existing data safe
                        return
                    }
                    backupId = database.masterDatasetDao().insertBackup(
                        VehicleDatasetBackup(
                            sourceLabel = "Pre-Replacement Master Backup (${existing.size} records)",
                            recordCount = existing.size,
                            payloadJson = backupJson,
                            verifiedReadable = true
                        )
                    )
                }

                database.withTransaction {
                    database.vehicleDao().deleteAllRecords()
                    database.vehicleDao().insertRecords(stagedRecords)
                    val persisted = database.vehicleDao().getAllRecords()
                    val (verifiedOk, reason) = MasterDatasetValidator.verifyPersistedMatchesStaging(
                        staging = stagedRecords,
                        persisted = persisted
                    )
                    if (!verifiedOk) {
                        throw IllegalStateException("Post-import verification failed: $reason")
                    }
                }

                database.masterDatasetDao().insertImportHistory(
                    DatasetImportHistory(
                        sourceFileName = TmsVehVikas1MasterData.SOURCE_FILE_NAME,
                        operationType = if (existing.isEmpty()) "INITIAL_SEED" else "REPLACE",
                        totalExtracted = validation.totalExtracted,
                        totalImported = stagedRecords.size,
                        verifiedCount = stagedRecords.size,
                        incompleteCount = validation.incompleteRecords.size,
                        duplicateCount = validation.duplicateRecordsTotalMatches,
                        reviewRequiredCount = validation.manualReviewRecords.size,
                        skippedCount = validation.emptyRowsSkipped,
                        blockCountsSummary = validation.blockCountsSummary,
                        categoryCountsSummary = validation.categoryCountsSummary,
                        pageCoverage = validation.pageCoverageSummary,
                        backupId = backupId,
                        status = "COMPLETED",
                        notes = "Verified 6-block PDF replacement (${stagedRecords.size} records, Pages 1–155)."
                    )
                )

                prefs.edit()
                    .putString(KEY_ACTIVE_DATASET_VERSION, TmsVehVikas1MasterData.DATASET_VERSION_ID)
                    .apply()
            } catch (_: Exception) {
                // Room withTransaction automatically rolled back any partial write; old data stays safe.
            }
        }
    }
}
