package com.example.depthwall.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

class TiltController(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val rotMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private var initialized = false
    private var basePitch = 0f
    private var baseRoll = 0f

    @Volatile var smoothX = 0f; private set
    @Volatile var smoothY = 0f; private set

    fun start() {
        initialized = false
        rotSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
        SensorManager.getOrientation(rotMatrix, orientation)

        val pitch = orientation[1]
        val roll = orientation[2]

        if (!initialized) {
            basePitch = pitch
            baseRoll = roll
            initialized = true
        }

        basePitch += (pitch - basePitch) * 0.015f
        baseRoll += (roll - baseRoll) * 0.015f

        val targetX = ((roll - baseRoll) * 2.2f).coerceIn(-1f, 1f)
        val targetY = ((pitch - basePitch) * 2.2f).coerceIn(-1f, 1f)

        smoothX += (targetX - smoothX) * 0.12f
        smoothY += (targetY - smoothY) * 0.12f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
