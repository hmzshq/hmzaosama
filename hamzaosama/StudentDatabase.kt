package com.example.hamzaosama

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

@Database(entities = [StudentData::class, StudentTracking::class], version = 3, exportSchema = false)
@TypeConverters(StudentDatabase.Converters::class)
abstract class StudentDatabase : RoomDatabase() {
    abstract fun studentDataDao(): StudentDataDao
    abstract fun studentTrackingDao(): StudentTrackingDao

    class Converters {
        @androidx.room.TypeConverter
        fun fromMap(value: Map<String, String>?): String {
            return Gson().toJson(value)
        }
        @androidx.room.TypeConverter
        fun toMap(value: String?): Map<String, String> {
            if (value == null) return emptyMap()
            val type = object : TypeToken<Map<String, String>>() {}.type
            return Gson().fromJson(value, type)
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: StudentDatabase? = null

        fun getDatabase(context: Context): StudentDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    StudentDatabase::class.java,
                    "student_database"
                )
                .fallbackToDestructiveMigration() // For development - recreates DB on schema changes
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
} 