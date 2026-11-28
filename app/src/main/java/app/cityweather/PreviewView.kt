package app.cityweather

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.view.MotionEvent
import android.view.View

class PreviewView(ctx: Context) : View(ctx) {
    var cfg: Config = Prefs.load(ctx)
    private val renderer = SceneRenderer()
    private val t0 = System.nanoTime()
    private val clip = Path()
    private var running = false
    private val tilt = TiltSensor(ctx)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        if (cfg.tilt) tilt.start()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        running = false
        tilt.stop()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        running = visibility == VISIBLE
        if (running) {
            if (cfg.tilt) tilt.start()
            invalidate()
        } else {
            tilt.stop()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        if (cfg.live) WeatherRepo.refreshIfNeeded(context, cfg.cityIndex)
        if (cfg.tilt) tilt.start() else tilt.stop()
        clip.reset()
        val r = 28f * resources.displayMetrics.density
        clip.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        renderer.draw(canvas, width, height, (System.nanoTime() - t0) / 1_000_000_000f, cfg, 0f, tilt.x, tilt.y)
        if (running) postInvalidateDelayed(33)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN && cfg.touch) {
            renderer.burst(e.x, e.y)
            return true
        }
        return super.onTouchEvent(e)
    }
}
