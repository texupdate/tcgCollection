package com.texupdate.tcgcollectionoffline.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CollectionEntity::class, CardEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TcgDatabase : RoomDatabase() {
    abstract fun tcgDao(): TcgDao

    companion object {
        @Volatile
        private var INSTANCE: TcgDatabase? = null

        fun getInstance(context: Context): TcgDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TcgDatabase::class.java,
                    "tcg_offline.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
