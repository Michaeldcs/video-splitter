package com.videosplitter.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.videosplitter.core.JobStatus

class Converters {
    @TypeConverter fun statusToString(s: JobStatus): String = s.name
    @TypeConverter fun stringToStatus(s: String): JobStatus = JobStatus.valueOf(s)
    @TypeConverter fun kindToString(k: JobKind): String = k.name
    @TypeConverter fun stringToKind(s: String): JobKind = JobKind.valueOf(s)
    @TypeConverter fun modeToString(m: ModeType): String = m.name
    @TypeConverter fun stringToMode(s: String): ModeType = ModeType.valueOf(s)
}

@Database(entities = [ExportJobEntity::class, ClipEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exportDao(): ExportDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "video_splitter.db").build()
    }
}
