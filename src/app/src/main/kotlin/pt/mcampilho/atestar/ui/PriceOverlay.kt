package pt.mcampilho.atestar.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.view.MotionEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

data class Pin(val id: Int, val lat: Double, val lon: Double, val label: String, val color: Int, val priceMilli: Int)

object PinColors {
    /** Green (cheapest) to red (most expensive) relative to the visible prices. */
    fun colorFor(priceMilli: Int, min: Int, max: Int): Int {
        val t = if (max > min) (priceMilli - min).toFloat() / (max - min) else 0f
        return Color.HSVToColor(floatArrayOf(120f * (1f - t), 0.75f, 0.70f))
    }
}

/** Draws price bubbles directly on the canvas: light, fast, and no marker images needed. */
class PriceOverlay(density: Float) : Overlay() {
    var pins: List<Pin> = emptyList()
    var selectedId: Int? = null
    var origin: GeoPoint? = null
    var onTap: (Int) -> Unit = {}

    private val d = density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 2f * density }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 13f * density; isFakeBoldText = true; textAlign = Paint.Align.CENTER
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val drawn = ArrayList<Pair<Int, RectF>>()
    private val pt = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val proj = mapView.projection
        drawn.clear()
        val w = mapView.width.toFloat()
        val h = mapView.height.toFloat()
        // Declutter: selected pin first, then cheapest first; skip bubbles that would overlap one already placed.
        val ordered = pins.sortedWith(compareBy({ it.id != selectedId }, { it.priceMilli }))
        for (pin in ordered) {
            proj.toPixels(GeoPoint(pin.lat, pin.lon), pt)
            val x = pt.x.toFloat()
            val y = pt.y.toFloat()
            if (x < -60 * d || x > w + 60 * d || y < -40 * d || y > h + 40 * d) continue
            val half = text.measureText(pin.label) / 2 + 7 * d
            val top = y - 26 * d
            val rect = RectF(x - half, top, x + half, top + 22 * d)
            val sel = pin.id == selectedId
            if (sel) { rect.inset(-3 * d, -3 * d) }
            if (!sel && drawn.any { RectF.intersects(it.second, rect) }) continue
            fill.color = pin.color
            canvas.drawRoundRect(rect, 8 * d, 8 * d, fill)
            canvas.drawRoundRect(rect, 8 * d, 8 * d, stroke)
            canvas.drawText(pin.label, x, rect.centerY() + text.textSize / 3, text)
            drawn += pin.id to rect
        }
        // "You are here" last, so the price bubbles never hide it.
        origin?.let {
            proj.toPixels(it, pt)
            val x = pt.x.toFloat()
            val y = pt.y.toFloat()
            dot.color = Color.argb(70, 33, 150, 243); canvas.drawCircle(x, y, 22f * d, dot)
            dot.color = Color.rgb(33, 150, 243); canvas.drawCircle(x, y, 9f * d, dot)
            canvas.drawCircle(x, y, 9f * d, stroke)
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val hit = drawn.lastOrNull { it.second.contains(e.x, e.y) } ?: return false
        onTap(hit.first)
        return true
    }
}

