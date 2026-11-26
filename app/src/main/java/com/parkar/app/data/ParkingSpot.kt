package com.parkar.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved parking spot. We keep every spot (history) but only one has [isActive] = true.
 *
 * Times are epoch milliseconds. Indoor fields ([pillarId], [parkingId], [isIndoor]) are filled
 * from week 3 when the user scans a pillar marker.
 */
@Entity(tableName = "parking_spots")
data class ParkingSpot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    /** GPS accuracy radius in meters at the moment of saving. */
    val horizontalAccuracy: Float,
    val savedAt: Long,
    val photoPath: String? = null,
    val note: String? = null,
    val plate: String? = null,
    val level: String? = null,
    val pillarId: String? = null,
    val parkingId: String? = null,
    val paidUntil: Long? = null,
    val isIndoor: Boolean = false,
    val isActive: Boolean = true,
)
