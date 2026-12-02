package com.example.clockwallpaper

import android.content.Context
import android.graphics.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.min

object Store {
    fun prefs(c: Context) = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)
    fun bgFile(c: Context) = File(c.filesDir, "bg.jpg")
    fun cutFile(c: Context) = File(c.filesDir, "cut.png")
    fun load(f: File): Bitmap? = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
}

/** Общая отрисовка: фон -> часы -> вырезанный персонаж поверх. */
object Renderer {
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private var fontKey = ""

    /** Доступные шрифты (для классического дизайна): название -> системное семейство. */
    val fonts = listOf(
        "Обычный" to "sans-serif",
        "Тонкий" to "sans-serif-thin",
        "Лёгкий" to "sans-serif-light",
        "Средний" to "sans-serif-medium",
        "Узкий" to "sans-serif-condensed",
        "С засечками" to "serif",
        "Моноширинный" to "monospace",
        "Рукописный" to "cursive",
        "Casual" to "casual"
    )

    /** Дизайны часов: 0 — классические (оригинал), 1 — электронные, 2 — стрелочные. */
    val designs = listOf("Классические", "Электронные", "Стрелочные")

    private val bp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)

    // --- «стеклянный» стиль ---
    private val shadowP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shapeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val glossP = Paint()
    private var blurSrc: Bitmap? = null
    private var blurred: Bitmap? = null

    /** Сильно размытая уменьшенная копия фона (кэшируется). */
    private fun blurOf(bg: Bitmap): Bitmap {
        if (blurSrc === bg && blurred != null) return blurred!!
        val a = Bitmap.createScaledBitmap(bg, max(1, bg.width / 6), max(1, bg.height / 6), true)
        val b = Bitmap.createScaledBitmap(a, max(1, a.width / 4), max(1, a.height / 4), true)
        if (a !== bg) a.recycle()
        blurSrc = bg; blurred = b
        return b
    }

    // ---------------------------------------------------------------- формы часов

    private fun timeLines(stacked: Boolean): List<String> {
        val now = Date()
        val loc = Locale.getDefault()
        return if (stacked)
            listOf(SimpleDateFormat("HH", loc).format(now), SimpleDateFormat("mm", loc).format(now))
        else listOf(SimpleDateFormat("HH:mm", loc).format(now))
    }

    /** Классические: обычный текст (как в оригинале). */
    private fun classicShape(w: Int, h: Int, ts: Float, y: Float, stacked: Boolean,
                             font: String, bold: Boolean): Path {
        val key = "$font|$bold"
        if (key != fontKey) {
            fontKey = key
            tp.typeface = Typeface.create(font, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val lines = timeLines(stacked)
        tp.textSize = ts
        val maxW = lines.maxOf { tp.measureText(it) }
        if (maxW > w * 0.95f) tp.textSize *= w * 0.95f / maxW
        val path = Path()
        val tmp = Path()
        var base = y * h - tp.ascent()
        for (l in lines) {
            val x = (w - tp.measureText(l)) / 2f
            tmp.rewind()
            tp.getTextPath(l, 0, l.length, x, base, tmp)
            path.addPath(tmp)
            base += tp.textSize * 0.9f
        }
        return path
    }

    private val segs = arrayOf("abcdef", "bc", "abdeg", "abcdg", "bcfg", "acdfg", "acdefg", "abc", "abcdefg", "abcdfg")

    private fun hSeg(p: Path, xl: Float, xr: Float, yc: Float, t: Float) {
        p.moveTo(xl, yc); p.lineTo(xl + t / 2, yc - t / 2); p.lineTo(xr - t / 2, yc - t / 2)
        p.lineTo(xr, yc); p.lineTo(xr - t / 2, yc + t / 2); p.lineTo(xl + t / 2, yc + t / 2); p.close()
    }

    private fun vSeg(p: Path, xc: Float, yt: Float, yb: Float, t: Float) {
        p.moveTo(xc, yt); p.lineTo(xc + t / 2, yt + t / 2); p.lineTo(xc + t / 2, yb - t / 2)
        p.lineTo(xc, yb); p.lineTo(xc - t / 2, yb - t / 2); p.lineTo(xc - t / 2, yt + t / 2); p.close()
    }

    private fun digit(p: Path, d: Int, x0: Float, y0: Float, dw: Float, dh: Float, t: Float) {
        val gd = t * 0.12f
        val s = segs[d]
        val xl = x0 + t / 2 + gd
        val xr = x0 + dw - t / 2 - gd
        val ym = y0 + dh / 2
        if ('a' in s) hSeg(p, xl, xr, y0 + t / 2, t)
        if ('g' in s) hSeg(p, xl, xr, ym, t)
        if ('d' in s) hSeg(p, xl, xr, y0 + dh - t / 2, t)
        if ('f' in s) vSeg(p, x0 + t / 2, y0 + t / 2, ym - gd, t)
        if ('b' in s) vSeg(p, x0 + dw - t / 2, y0 + t / 2, ym - gd, t)
        if ('e' in s) vSeg(p, x0 + t / 2, ym + gd, y0 + dh - t / 2, t)
        if ('c' in s) vSeg(p, x0 + dw - t / 2, ym + gd, y0 + dh - t / 2, t)
    }

    /** Электронные: семисегментные цифры. */
    private fun digitalShape(w: Int, h: Int, ts: Float, y: Float, stacked: Boolean): Path {
        val lines = timeLines(stacked)
        var dh = ts * 0.8f
        val ratio = 0.56f
        val rowW = if (stacked) dh * (2 * ratio + 0.13f)
        else dh * (4 * ratio + 4 * 0.13f + 0.21f)
        if (rowW > w * 0.9f) dh *= w * 0.9f / rowW
        val dw = dh * ratio
        val t = dh * 0.13f
        val gd = dh * 0.13f
        val p = Path()
        var y0 = y * h
        for (l in lines) {
            val width = l.sumOf { if (it == ':') (t * 1.6f + 2 * gd).toDouble() else (dw + gd).toDouble() }
                .toFloat() - gd
            var x = (w - width) / 2f
            for (ch in l) {
                if (ch == ':') {
                    val cx = x + gd + t * 0.8f
                    p.addRect(cx - t * 0.55f, y0 + dh * 0.28f - t * 0.55f, cx + t * 0.55f, y0 + dh * 0.28f + t * 0.55f, Path.Direction.CW)
                    p.addRect(cx - t * 0.55f, y0 + dh * 0.72f - t * 0.55f, cx + t * 0.55f, y0 + dh * 0.72f + t * 0.55f, Path.Direction.CW)
                    x += t * 1.6f + 2 * gd
                } else {
                    digit(p, ch - '0', x, y0, dw, dh, t)
                    x += dw + gd
                }
            }
            y0 += dh * 1.22f
        }
        return p
    }

    private fun rotated(p: Path, deg: Float, cx: Float, cy: Float): Path {
        p.transform(Matrix().apply { setRotate(deg, cx, cy) })
        return p
    }

    /** Стрелочные: кольцо, 12 меток, часовая и минутная стрелки. */
    private fun analogShape(w: Int, h: Int, ts: Float, y: Float): Path {
        val d = min(ts * 2.2f, w * 0.9f)
        val r = d / 2f
        val cx = w / 2f
        val cy = y * h + r
        val p = Path().apply { fillType = Path.FillType.EVEN_ODD }
        val rt = r * 0.025f
        p.addOval(RectF(cx - r, cy - r, cx + r, cy + r), Path.Direction.CW)
        p.addOval(RectF(cx - r + rt, cy - r + rt, cx + r - rt, cy + r - rt), Path.Direction.CW)
        for (i in 0 until 12) {
            val big = i % 3 == 0
            val tw = r * (if (big) 0.045f else 0.025f)
            val from = cy - r * 0.93f
            val to = cy - r * (if (big) 0.78f else 0.85f)
            val tick = Path().apply { addRoundRect(RectF(cx - tw / 2, from, cx + tw / 2, to), tw / 2, tw / 2, Path.Direction.CW) }
            p.addPath(rotated(tick, i * 30f, cx, cy))
        }
        val cal = Calendar.getInstance()
        val mins = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
        val hours = (cal.get(Calendar.HOUR) % 12) + mins / 60f
        fun hand(len: Float, wd: Float, tail: Float, deg: Float) {
            val hp = Path().apply {
                addRoundRect(RectF(cx - wd / 2, cy - len, cx + wd / 2, cy + tail), wd / 2, wd / 2, Path.Direction.CW)
            }
            p.addPath(rotated(hp, deg, cx, cy))
        }
        hand(r * 0.50f, r * 0.075f, r * 0.08f, hours * 30f)
        hand(r * 0.76f, r * 0.05f, r * 0.10f, mins * 6f)
        p.addCircle(cx, cy, r * 0.06f, Path.Direction.CW)
        return p
    }

    // ---------------------------------------------------------------- стекло

    /**
     * Liquid glass: внутри формы — размытый и слегка «увеличенный» фон (преломление),
     * лёгкий оттенок выбранного цвета, блик сверху, светлая кромка и мягкая тень.
     */
    private fun drawGlass(c: Canvas, w: Int, h: Int, path: Path, rect: RectF, ts: Float,
                          bg: Bitmap?, m: Matrix?, color: Int, alpha: Float) {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        val top = rect.top
        val bottom = rect.bottom
        val cx = rect.centerX()
        val cy = rect.centerY()

        // 1. мягкая тень вокруг формы
        shadowP.color = Color.argb((60 * alpha).toInt(), 0, 0, 0)
        shadowP.setShadowLayer(ts * 0.07f, 0f, ts * 0.035f, Color.argb((110 * alpha).toInt(), 0, 0, 0))
        c.drawPath(path, shadowP)

        // 2. стекло: слой, который потом обрезается по форме
        val sc = c.saveLayerAlpha(0f, 0f, w.toFloat(), h.toFloat(), a)
        if (bg != null && m != null) {
            val bl = blurOf(bg)
            val k = bg.width / bl.width.toFloat()
            val mm = Matrix().apply {
                setScale(k, k)
                postConcat(m)
                postScale(1.07f, 1.07f, cx, cy)   // «линза»: фон внутри формы чуть увеличен
            }
            c.drawBitmap(bl, mm, bp)
            c.drawColor(Color.argb(28, 255, 255, 255))      // молочная вуаль
        } else {
            c.drawColor(Color.argb(70, 255, 255, 255))
        }
        c.drawColor(Color.argb(60, Color.red(color), Color.green(color), Color.blue(color)))
        glossP.shader = LinearGradient(
            0f, top, 0f, bottom,
            intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(55, 255, 255, 255)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, top, w.toFloat(), bottom, glossP)
        c.drawPath(path, shapeP)
        c.restoreToCount(sc)

        // 3. светлая кромка: ярче сверху-слева, слабее в середине, снова ярче снизу
        edgeP.strokeWidth = max(1.5f, ts * 0.016f)
        edgeP.shader = LinearGradient(
            w * 0.25f, top, w * 0.75f, bottom,
            intArrayOf(Color.argb(240, 255, 255, 255), Color.argb(50, 255, 255, 255), Color.argb(170, 255, 255, 255)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        edgeP.alpha = a
        c.drawPath(path, edgeP)
    }

    /**
     * size, y: 0..1. y — положение верха часов (доля высоты). alpha: 0..1 — непрозрачность.
     * design: 0 — классические, 1 — электронные, 2 — стрелочные.
     */
    fun draw(c: Canvas, w: Int, h: Int, bg: Bitmap?, cut: Bitmap?,
             size: Float, y: Float, stacked: Boolean, alpha: Float = 1f,
             color: Int = Color.WHITE, font: String = "sans-serif", bold: Boolean = true,
             glass: Boolean = false, design: Int = 0) {
        c.drawColor(Color.BLACK)
        var m: Matrix? = null
        if (bg != null) {
            val s = max(w / bg.width.toFloat(), h / bg.height.toFloat())
            m = Matrix().apply {
                setScale(s, s)
                postTranslate((w - bg.width * s) / 2f, (h - bg.height * s) / 2f)
            }
            c.drawBitmap(bg, m, bp)
        }
        val ts = h * (0.06f + size * 0.30f)
        val path = when (design) {
            1 -> digitalShape(w, h, ts, y, stacked)
            2 -> analogShape(w, h, ts, y)
            else -> classicShape(w, h, ts, y, stacked, font, bold)
        }
        val rect = RectF()
        path.computeBounds(rect, true)

        if (glass) {
            drawGlass(c, w, h, path, rect, ts, bg, m, color, alpha)
        } else {
            fillP.color = color
            fillP.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
            c.drawPath(path, fillP)
        }
        if (cut != null && m != null) c.drawBitmap(cut, m, bp)
    }
}
