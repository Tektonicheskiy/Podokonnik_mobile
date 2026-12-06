package com.snowsill.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class SnowView(context: Context) : View(context) {

    private class Flake(var x: Float, var y: Float, var vy: Float, var size: Float, var phase: Float)
    private class Surface(val rect: RectF, val pile: FloatArray)

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rnd = Random()
    private val flakes = ArrayList<Flake>()
    private val clumps = ArrayList<Flake>()
    private var surfaces = ArrayList<Surface>()
    private val step = 5f * density
    private val maxPile = 9f * density
    private val prefs = context.getSharedPreferences("snow", Context.MODE_PRIVATE)
    private val loc = IntArray(2)

    private var last = System.nanoTime()
    private var time = 0f
    private var prefTimer = 1f
    private var seenVersion = -1
    private var seenActive = false
    private var w = 0
    private var h = 0

    private var targetCount = 150
    private var baseWind = 0f
    private var gust = true
    private var pilesOn = true
    private var windNow = 0f

    private fun loadPrefs() {
        targetCount = prefs.getInt("density", 150).coerceIn(20, 400)
        baseWind = prefs.getInt("wind", 0).toFloat()
        gust = prefs.getBoolean("gust", true)
        pilesOn = prefs.getBoolean("piles", true)
    }

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw
        h = nh
        flakes.clear()
        clumps.clear()
        surfaces = ArrayList()
        seenVersion = -1
    }

    private fun newFlake(anywhere: Boolean): Flake {
        val size = (1 + rnd.nextInt(3)) * density
        return Flake(
            x = rnd.nextFloat() * (w + 100) - 50,
            y = if (anywhere) rnd.nextFloat() * h else -rnd.nextFloat() * 60f,
            vy = (40f + rnd.nextFloat() * 60f) * density * (0.6f + size / density * 0.3f),
            size = size,
            phase = rnd.nextFloat() * 6.28f
        )
    }

    private fun pileArray(r: RectF) = FloatArray(max(1, (r.width() / step).toInt()))

    private fun same(a: RectF, b: RectF): Boolean {
        val tol = 6f * density
        return abs(a.left - b.left) < tol && abs(a.top - b.top) < tol &&
            abs(a.width() - b.width()) < tol
    }

    private fun shed(s: Surface) {
        for (i in s.pile.indices) {
            if (s.pile[i] > 2f * density && clumps.size < 80 && rnd.nextFloat() < 0.5f) {
                clumps.add(
                    Flake(
                        s.rect.left + i * step,
                        s.rect.top - s.pile[i],
                        40f * density,
                        min(4f * density, max(2f * density, s.pile[i] * 0.5f)),
                        rnd.nextFloat() * 6.28f
                    )
                )
            }
        }
    }

    private fun rebuildSurfaces() {
        getLocationOnScreen(loc)
        val newRects = ArrayList<RectF>()

        if (SnowBus.active) {
            for (r in SnowBus.rects) {
                newRects.add(
                    RectF(
                        (r.left - loc[0]).toFloat(), (r.top - loc[1]).toFloat(),
                        (r.right - loc[0]).toFloat(), (r.bottom - loc[1]).toFloat()
                    )
                )
            }
        } else {
            val cols = 4
            val rows = 5
            val cellW = w / cols.toFloat()
            val icon = cellW * 0.55f
            val top0 = h * 0.10f
            val rowH = h * 0.13f
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val cx = cellW * (c + 0.5f)
                    val top = top0 + r * rowH
                    newRects.add(RectF(cx - icon / 2, top, cx + icon / 2, top + icon))
                }
            }
            for (c in 0 until cols) {
                val cx = cellW * (c + 0.5f)
                val top = h * 0.88f
                newRects.add(RectF(cx - icon / 2, top, cx + icon / 2, top + icon))
            }
        }

        val nav = rootWindowInsets?.stableInsetBottom ?: 0
        newRects.add(RectF(0f, (h - nav).toFloat(), w.toFloat(), (h - nav).toFloat() + 4f))

        val result = ArrayList<Surface>()
        val used = BooleanArray(surfaces.size)
        for (nr in newRects) {
            if (nr.width() < step * 2) continue
            var found = -1
            for (i in surfaces.indices) {
                if (!used[i] && same(surfaces[i].rect, nr)) {
                    found = i
                    break
                }
            }
            val pile = pileArray(nr)
            if (found >= 0) {
                used[found] = true
                val old = surfaces[found].pile
                System.arraycopy(old, 0, pile, 0, min(old.size, pile.size))
            }
            result.add(Surface(nr, pile))
        }
        for (i in surfaces.indices) {
            if (!used[i]) shed(surfaces[i])
        }
        surfaces = result
    }

    private fun land(f: Flake, s: Surface) {
        val col = ((f.x - s.rect.left) / step).toInt()
        if (col !in s.pile.indices) return
        val add = 0.35f * f.size
        s.pile[col] = min(maxPile, s.pile[col] + add)
        for (nb in intArrayOf(col - 1, col + 1)) {
            if (nb in s.pile.indices && s.pile[nb] < s.pile[col] - 2f * density) {
                s.pile[nb] = min(maxPile, s.pile[nb] + add * 0.5f)
            }
        }
    }

    private fun stepFlake(f: Flake, dt: Float): Boolean {
        val oldY = f.y
        f.y += f.vy * dt
        f.x += (sin(time * 1.5f + f.phase) * 18f * density + windNow) * dt
        if (pilesOn && f.y > 0) {
            for (s in surfaces) {
                val r = s.rect
                if (f.x >= r.left && f.x <= r.right) {
                    val col = ((f.x - r.left) / step).toInt().coerceIn(0, s.pile.size - 1)
                    val top = r.top - s.pile[col]
                    if (oldY <= top && top <= f.y + 1) {
                        land(f, s)
                        return true
                    }
                }
            }
        }
        return f.y > h + 10 || f.x < -80 || f.x > w + 80
    }

    private fun update(dt: Float) {
        time += dt
        prefTimer += dt
        if (prefTimer >= 1f) {
            prefTimer = 0f
            loadPrefs()
        }
        if (SnowBus.version != seenVersion || SnowBus.active != seenActive) {
            seenVersion = SnowBus.version
            seenActive = SnowBus.active
            rebuildSurfaces()
        }

        val gustTerm = if (gust) 35f * sin(time * 0.4f) + 15f * sin(time * 1.3f) else 0f
        windNow = (baseWind + gustTerm) * density

        while (flakes.size < targetCount) flakes.add(newFlake(flakes.isEmpty() || rnd.nextBoolean()))
        while (flakes.size > targetCount) flakes.removeAt(flakes.size - 1)

        for (i in flakes.indices) {
            if (stepFlake(flakes[i], dt)) flakes[i] = newFlake(false)
        }
        var i = clumps.size - 1
        while (i >= 0) {
            if (stepFlake(clumps[i], dt)) clumps.removeAt(i)
            i--
        }
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = min((now - last) / 1_000_000_000f, 0.05f)
        last = now
        if (w > 0 && h > 0) update(dt)

        if (pilesOn) {
            for (s in surfaces) {
                val r = s.rect
                for (i in s.pile.indices) {
                    if (s.pile[i] >= 1f) {
                        val x = r.left + i * step
                        canvas.drawRect(x, r.top - s.pile[i], x + step, r.top + 2f, paint)
                    }
                }
            }
        }
        for (f in flakes) {
            if (f.y > -5) canvas.drawCircle(f.x, f.y, f.size, paint)
        }
        for (f in clumps) {
            canvas.drawCircle(f.x, f.y, f.size, paint)
        }
        postInvalidateOnAnimation()
    }
}
