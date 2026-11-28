package app.cityweather

import android.app.WallpaperManager
import android.content.SharedPreferences
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder

class CityWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = CityEngine()

    inner class CityEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val renderer = SceneRenderer()
        private val tilt = TiltSensor(this@CityWallpaperService)
        private var cfg: Config = Prefs.load(this@CityWallpaperService)
        private val handler = Handler(Looper.getMainLooper())
        private val t0 = System.nanoTime()
        private var visible = false
        private var xOff = 0f
        private var lastTap = 0L

        private val frame = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) handler.postDelayed(this, 1000L / cfg.fps.coerceAtLeast(1))
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Prefs.sp(this@CityWallpaperService).registerOnSharedPreferenceChangeListener(this)
            setTouchEventsEnabled(cfg.touch)
        }

        override fun onDestroy() {
            Prefs.sp(this@CityWallpaperService).unregisterOnSharedPreferenceChangeListener(this)
            handler.removeCallbacks(frame)
            tilt.stop()
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
            cfg = Prefs.load(this@CityWallpaperService)
            setTouchEventsEnabled(cfg.touch)
            if (visible) updateTilt()
        }

        private fun updateTilt() {
            if (cfg.tilt) tilt.start() else tilt.stop()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(frame)
            if (visible) {
                cfg = Prefs.load(this@CityWallpaperService)
                updateTilt()
                handler.post(frame)
            } else {
                tilt.stop()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (visible) drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            tilt.stop()
            super.onSurfaceDestroyed(holder)
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float,
            xPixelOffset: Int, yPixelOffset: Int
        ) {
            xOff = xOffset
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (cfg.touch && event.actionMasked == MotionEvent.ACTION_DOWN) tap(event.x, event.y)
        }

        override fun onCommand(
            action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean
        ): Bundle? {
            if (cfg.touch && action == WallpaperManager.COMMAND_TAP) tap(x.toFloat(), y.toFloat())
            return null
        }

        private fun tap(x: Float, y: Float) {
            val now = System.currentTimeMillis()
            if (now - lastTap < 200) return
            lastTap = now
            renderer.burst(x, y)
        }

        private fun drawFrame() {
            if (cfg.live) WeatherRepo.refreshIfNeeded(this@CityWallpaperService, cfg.cityIndex)
            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = holder.surface.lockHardwareCanvas()
                if (c != null) {
                    val t = (System.nanoTime() - t0) / 1_000_000_000f
                    renderer.draw(c, c.width, c.height, t, cfg, xOff, tilt.x, tilt.y)
                }
            } catch (_: Exception) {
            } finally {
                if (c != null) {
                    try {
                        holder.surface.unlockCanvasAndPost(c)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}
