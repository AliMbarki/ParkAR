package com.parkar.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ParkingSpotDao {

    /** Emits the active spot (or null) every time the table changes. */
    @Query("SELECT * FROM parking_spots WHERE isActive = 1 ORDER BY savedAt DESC LIMIT 1")
    abstract fun observeActive(): Flow<ParkingSpot?>

    @Query("SELECT * FROM parking_spots ORDER BY savedAt DESC")
    abstract fun observeHistory(): Flow<List<ParkingSpot>>

    @Insert
    abstract suspend fun insert(spot: ParkingSpot): Long

    @Query("UPDATE parking_spots SET isActive = 0 WHERE isActive = 1")
    abstract suspend fun deactivateAll()

    /** Atomically makes [spot] the only active spot. Old spots stay in the history. */
    @Transaction
    open suspend fun replaceActive(spot: ParkingSpot): Long {
        deactivateAll()
        return insert(spot.copy(id = 0, isActive = true))
    }
}
