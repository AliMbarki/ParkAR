package com.parkar.app.data

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Single source of truth for parking spots. ViewModels talk to this, never to the DAO. */
@Singleton
class ParkingRepository @Inject constructor(
    private val dao: ParkingSpotDao,
) {
    val activeSpot: Flow<ParkingSpot?> = dao.observeActive()
    val history: Flow<List<ParkingSpot>> = dao.observeHistory()

    suspend fun saveAsActive(spot: ParkingSpot): Long = dao.replaceActive(spot)

    /** "Clear spot": the spot is kept in history but is no longer active. */
    suspend fun clearActive() = dao.deactivateAll()
}
