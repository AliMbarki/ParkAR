package com.parkar.app.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Haptic feedback while walking back to the car:
 * a short pulse every 2 s when > 50 m away, faster as you get closer, every 0.5 s under 10 m,
 * and one long pulse on arrival. Reused by the AR screens in weeks 2-4.
 */
@Singleton
class ProximityVibrator @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    val isAvailable: Boolean get() = vibrator?.hasVibrator() == true

    fun shortPulse() = vibrate(60)
    fun arrivalPulse() = vibrate(800)

    /** "This is your car!": three quick pulses. */
    fun successPattern() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120, 80, 300), -1)) }
    }

    private fun vibrate(durationMs: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    /**
     * Runs until the coroutine is cancelled (screen paused): pulses at a rate that depends on the
     * distance given by [distance], one long pulse when [arrived] becomes true.
     */
    suspend fun runProximityLoop(
        distance: () -> Double?,
        arrived: () -> Boolean,
        enabled: () -> Boolean,
    ) {
        var arrivalPulseDone = false
        while (currentCoroutineContext().isActive) {
            val d = distance()
            if (d == null || !enabled()) {
                delay(500)
                continue
            }
            if (arrived()) {
                if (!arrivalPulseDone) arrivalPulse()
                arrivalPulseDone = true
                delay(1_000)
                continue
            }
            arrivalPulseDone = false
            shortPulse()
            delay(pulseIntervalMs(d))
        }
    }

    companion object {
        /** Under this distance we consider the user has reached the car. */
        const val ARRIVAL_DISTANCE_M = 5.0
        private const val FAR_M = 50.0
        private const val NEAR_M = 10.0
        private const val FAR_INTERVAL_MS = 2_000L
        private const val NEAR_INTERVAL_MS = 500L

        /** Time between two pulses: 2 s beyond 50 m, 0.5 s under 10 m, linear in between. */
        fun pulseIntervalMs(distanceM: Double): Long = when {
            distanceM >= FAR_M -> FAR_INTERVAL_MS
            distanceM <= NEAR_M -> NEAR_INTERVAL_MS
            else -> {
                val t = (distanceM - NEAR_M) / (FAR_M - NEAR_M)
                (NEAR_INTERVAL_MS + t * (FAR_INTERVAL_MS - NEAR_INTERVAL_MS)).toLong()
            }
        }
    }
}
