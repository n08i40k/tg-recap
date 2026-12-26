package ru.n08i40k.recap.ui.player

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

internal class TiltSensor(context: Context) : SensorEventListener {
    private companion object {
        const val SMOOTHING = 0.12f
        const val FULL_TILT = 0.5f
    }

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    var tilt = 0f
        private set

    fun start() {
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return

        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val sideways = -event.values[0] / SensorManager.GRAVITY_EARTH
        val target = (sideways / FULL_TILT).coerceIn(-1f, 1f)

        tilt += (target - tilt) * SMOOTHING
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
