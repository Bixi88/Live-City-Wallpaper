package app.cityweather

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import app.cityweather.weather.WeatherRepo

class PreviewView(ctx: Context) : View(ctx) {
    var cfg: Config = Prefs.load(ctx)
    private val renderer = SceneRenderer()
    private val t0 = System.nanoTime()
    private val clip = Path()
    private var running = false
    private val choreo = Choreographer.getInstance()
    private var lastNs = 0L
    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val interval = 1_000_000_000L / cfg.fps.coerceAtLeast(1)
            if (lastNs == 0L || frameTimeNanos - lastNs >= interval * 9 / 10) {
                lastNs = frameTimeNanos
                invalidate()
            }
            choreo.postFrameCallback(this)
        }
    }

    private fun startLoop() {
        choreo.removeFrameCallback(frameCb)
        lastNs = 0L
        choreo.postFrameCallback(frameCb)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        invalidate()
        startLoop()
    }

    override fun onDetachedFromWindow() {
        running = false
        choreo.removeFrameCallback(frameCb)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        running = visibility == VISIBLE
        if (running) {
            invalidate()
            startLoop()
        } else {
            choreo.removeFrameCallback(frameCb)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        if (cfg.live) WeatherRepo.refreshIfNeeded(context, cfg)
        clip.reset()
        val r = 28f * resources.displayMetrics.density
        clip.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        renderer.draw(canvas, width, height, (System.nanoTime() - t0) / 1_000_000_000f, cfg)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN && cfg.touch) {
            renderer.burst(e.x, e.y)
            return true
        }
        return super.onTouchEvent(e)
    }
}
