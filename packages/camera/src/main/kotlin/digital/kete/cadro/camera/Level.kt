package digital.kete.cadro.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlin.math.abs
import kotlin.math.atan2

/** How much the phone leans to one side, in degrees. Null when it lies flat, looking down, or has no sensor. */
fun leaning(context: Context): Flow<Float?> = callbackFlow {
    val sensors = context.getSystemService(SensorManager::class.java)
    val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val (x, y, z) = event.values
            trySend(if (abs(z) > 7.5f) null else Math.toDegrees(atan2(-x, y).toDouble()).toFloat())
        }
        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
    trySend(null)
    if (sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    awaitClose { sensors.unregisterListener(listener) }
}.conflate()
