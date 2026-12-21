package app.cityweather

import android.app.WallpaperManager
import android.content.SharedPreferences
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import app.cityweather.weather.WeatherRepo

class CityWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = CityEngine()

    inner class CityEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val renderer = SceneRenderer()
        private var cfg: Config = Prefs.load(this@CityWallpaperService)
        private val choreographer = Choreographer.getInstance()
        private var lastDrawNs = 0L
        private val t0 = System.nanoTime()
        private var visible = false
        private var lastTap = 0L

        // Ciclo agganciato al vsync: il vecchio postDelayed(16 ms) partiva dopo
        // la fine del disegno e non era allineato allo schermo, quindi i frame
        // perdevano il vsync e si restava intorno ai 50 fps. Qui si disegna solo
        // sul vsync, ogni 1/fps secondi (a 120 Hz: un vsync su due per 60 fps).
        private val frameCb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!visible) return
                val interval = 1_000_000_000L / cfg.fps.coerceAtLeast(1)
                if (lastDrawNs == 0L || frameTimeNanos - lastDrawNs >= interval * 9 / 10) {
                    lastDrawNs = frameTimeNanos
                    drawFrame(frameTimeNanos)
                }
                choreographer.postFrameCallback(this)
            }
        }

        private fun startLoop() {
            choreographer.removeFrameCallback(frameCb)
            lastDrawNs = 0L
            choreographer.postFrameCallback(frameCb)
        }

        private fun stopLoop() {
            choreographer.removeFrameCallback(frameCb)
        }

        // Dice al sistema che il contenuto è a fps fissi: su schermi a 120 Hz
        // sceglie un multiplo esatto (60 fps = un frame ogni 2 refresh).
        private fun applyFrameRate() {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    val sf = surfaceHolder.surface
                    if (sf != null && sf.isValid) {
                        sf.setFrameRate(cfg.fps.toFloat(), Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
                    }
                } catch (_: Exception) {
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Prefs.sp(this@CityWallpaperService).registerOnSharedPreferenceChangeListener(this)
            setTouchEventsEnabled(cfg.touch)
        }

        override fun onDestroy() {
            Prefs.sp(this@CityWallpaperService).unregisterOnSharedPreferenceChangeListener(this)
            stopLoop()
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
            cfg = Prefs.load(this@CityWallpaperService)
            setTouchEventsEnabled(cfg.touch)
            applyFrameRate()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            stopLoop()
            if (visible) {
                cfg = Prefs.load(this@CityWallpaperService)
                applyFrameRate()
                startLoop()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            applyFrameRate()
            if (visible) drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            stopLoop()
            super.onSurfaceDestroyed(holder)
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

        private fun drawFrame(nowNs: Long = System.nanoTime()) {
            if (cfg.live) WeatherRepo.refreshIfNeeded(this@CityWallpaperService, cfg)
            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = holder.surface.lockHardwareCanvas()
                if (c != null) {
                    val t = (nowNs - t0) / 1_000_000_000f
                    renderer.draw(c, c.width, c.height, t, cfg)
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
