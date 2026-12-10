package com.example.depthwall.engine

import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class LightState(
    val dirX: Float, val dirY: Float, val dirZ: Float,
    val colorR: Float, val colorG: Float, val colorB: Float,
    val ambientR: Float, val ambientG: Float, val ambientB: Float,
    val intensity: Float
)

object SolarLightCalculator {
    fun compute(hourOverride: Float? = null): LightState {
        val now = LocalTime.now()
        val hour = (hourOverride ?: (now.hour + now.minute / 60f + now.second / 3600f))
            .coerceIn(0f, 24f)

        val isDay = hour in 5.5f..18.5f
        return if (isDay) {
            val t = ((hour - 5.5f) / 13.0f).coerceIn(0f, 1f)
            val angle = t * PI.toFloat()
            val elevation = sin(angle)

            val dirX = -cos(angle)
            val dirY = elevation * 0.85f
            val dirZ = 0.45f + elevation * 0.35f

            LightState(
                dirX = dirX, dirY = dirY, dirZ = dirZ,
                colorR = 1.00f,
                colorG = lerp(0.48f, 0.96f, elevation),
                colorB = lerp(0.22f, 0.90f, elevation),
                ambientR = lerp(0.30f, 0.55f, elevation),
                ambientG = lerp(0.22f, 0.58f, elevation),
                ambientB = lerp(0.28f, 0.65f, elevation),
                intensity = lerp(0.75f, 1.15f, elevation)
            )
        } else {
            val nightProgress = if (hour >= 18.5f) (hour - 18.5f) / 11.0f else (hour + 5.5f) / 11.0f
            val angle = nightProgress.coerceIn(0f, 1f) * PI.toFloat()

            LightState(
                dirX = -cos(angle) * 0.7f,
                dirY = sin(angle) * 0.7f + 0.2f,
                dirZ = 0.6f,
                colorR = 0.55f, colorG = 0.70f, colorB = 1.00f,
                ambientR = 0.14f, ambientG = 0.18f, ambientB = 0.28f,
                intensity = 0.55f
            )
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)
}
