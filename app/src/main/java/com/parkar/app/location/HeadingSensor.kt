package com.parkar.app.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** One compass reading. [magneticHeadingDeg]: where the top of the phone points (0 = magnetic north). */
data class HeadingReading(
    val magneticHeadingDeg: Float,
    /** True when Android reports low magnetometer accuracy: ask the user to move the phone in an "8". */
    val needsCalibration: Boolean,
)

/** Device heading from the rotation vector sensor (fusion of accelerometer + gyroscope + magnetometer). */
@Singleton
class HeadingSensor @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    /** False on phones without a compass: the UI then shows a text direction instead of an arrow. */
    val isAvailable: Boolean get() = rotationSensor != null

    /**
     * @param upright false = phone held flat (2D compass screen): heading of the top of the phone.
     *                true  = phone held upright (AR screens): heading of the direction the back camera looks.
     */
    fun headingUpdates(upright: Boolean = false): Flow<HeadingReading> = callbackFlow {
        val sensor = rotationSensor
        val manager = sensorManager
        if (sensor == null || manager == null) {
            close()
            return@callbackFlow
        }
        val rotationMatrix = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        var smoothed: Float? = null
        var lowAccuracy = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Some devices send 5 values; older Android versions only accept the first 4.
                val values = if (event.values.size > 4) event.values.copyOf(4) else event.values
                SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                if (upright) {
                    // Android docs: "camera along the Y axis, for augmented reality" -> remap X, Z.
                    SensorManager.remapCoordinateSystem(
                        rotationMatrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped,
                    )
                    SensorManager.getOrientation(remapped, orientation)
                } else {
                    SensorManager.getOrientation(rotationMatrix, orientation)
                }
                val azimuth = GeoMath.normalize(Math.toDegrees(orientation[0].toDouble()).toFloat())
                val filtered = GeoMath.smoothAngle(smoothed, azimuth, alpha = 0.15f)
                smoothed = filtered
                trySend(HeadingReading(filtered, lowAccuracy))
            }

            override fun onAccuracyChanged(s: Sensor, accuracy: Int) {
                lowAccuracy = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { manager.unregisterListener(listener) }
    }
}
