package com.videosplitter.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.videosplitter.core.JobStatus

class Converters {
    @TypeConverter fun statusToString(s: JobStatus): String = s.name
    @TypeConverter fun stringToStatus(s: String): JobStatus = JobStatus.valueOf(s)
    @TypeConverter fun kindToString(k: JobKind): String = k.name
    @TypeConverter fun stringToKind(s: String): JobKind = JobKind.valueOf(s)
    @TypeConverter fun modeToString(m: ModeType): String = m.name
    @TypeConverter fun stringToMode(s: String): ModeType = ModeType.valueOf(s)
    @TypeConverter fun statusKindToString(k: StatusItemKind): String = k.name
    @TypeConverter fun stringToStatusKind(s: String): StatusItemKind = StatusItemKind.valueOf(s)
}

@Database(entities = [ExportJobEntity::class, ClipEntity::class, StatusItemEntity::class], version = 4, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exportDao(): ExportDao

    companion object {
        /** v2: status sequence items + status type / schedule on each folder. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE jobs ADD COLUMN statusType TEXT NOT NULL DEFAULT 'WHATSAPP'")
                db.execSQL("ALTER TABLE jobs ADD COLUMN scheduledAt INTEGER")
                db.execSQL("ALTER TABLE jobs ADD COLUMN hiddenClipIds TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS status_items (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "jobId INTEGER NOT NULL, sortOrder INTEGER NOT NULL, kind TEXT NOT NULL, " +
                        "clipId INTEGER, uri TEXT, text TEXT NOT NULL, title TEXT NOT NULL, " +
                        "durationUs INTEGER NOT NULL, sizeBytes INTEGER NOT NULL, createdAt INTEGER NOT NULL, " +
                        "FOREIGN KEY(jobId) REFERENCES jobs(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_status_items_jobId ON status_items (jobId)")
            }
        }

        /** v3: parts deleted on the timeline before exporting. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE jobs ADD COLUMN excludedClips TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v4: photo/video inserted between cut parts. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE jobs ADD COLUMN insertions TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "video_splitter.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
