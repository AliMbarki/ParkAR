package com.parkar.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [ParkingSpot::class], version = 1, exportSchema = false)
abstract class ParkArDatabase : RoomDatabase() {
    abstract fun parkingSpotDao(): ParkingSpotDao
}
