package com.parkar.app.di

import android.content.Context
import androidx.room.Room
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.parkar.app.data.ParkArDatabase
import com.parkar.app.data.ParkingSpotDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Tells Hilt how to build objects we don't own (Room, Google Play services). */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ParkArDatabase =
        Room.databaseBuilder(context, ParkArDatabase::class.java, "parkar.db").build()

    @Provides
    fun provideParkingSpotDao(db: ParkArDatabase): ParkingSpotDao = db.parkingSpotDao()

    @Provides
    @Singleton
    fun provideFusedLocationClient(@ApplicationContext context: Context): FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
}
