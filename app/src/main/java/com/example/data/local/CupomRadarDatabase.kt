package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.DealEntity
import com.example.data.model.ScanLogEntity
import com.example.data.model.WatchlistAlertEntity

@Database(
    entities = [
        DealEntity::class,
        WatchlistAlertEntity::class,
        ScanLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class CupomRadarDatabase : RoomDatabase() {
    abstract fun dealDao(): DealDao

    companion object {
        @Volatile
        private var INSTANCE: CupomRadarDatabase? = null

        fun getInstance(context: Context): CupomRadarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CupomRadarDatabase::class.java,
                    "cupom_radar.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
