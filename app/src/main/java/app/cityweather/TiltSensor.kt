package app.cityweather

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/** Legge l'inclinazione del telefono (accelerometro) per l'effetto parallasse "finto 3D". */
class TiltSensor(ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val acc: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    @Volatile var x = 0f
    @Volatile var y = 0f
    private var running = false

    fun start() {
        if (running || acc == null) return
        sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME)
        running = true
    }

    fun stop() {
        if (!running) return
        sm.unregisterListener(this)
        running = false
        x = 0f
        y = 0f
    }

    override fun onSensorChanged(e: SensorEvent) {
        val tx = (e.values[0] / 5f).coerceIn(-1f, 1f)
        val ty = ((e.values[1] - 7f) / 4f).coerceIn(-1f, 1f)
        x += (tx - x) * 0.08f
        y += (ty - y) * 0.08f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
