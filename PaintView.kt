package com.example.clockwallpaper

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

/** Ручное выделение: один палец — кисть/ластик, два пальца — масштаб и перемещение. */
class PaintView(ctx: Context) : View(ctx) {
    var photo: Bitmap? = null
        private set
    private var mask: Bitmap? = null
    private var maskCanvas: Canvas? = null
    var erase = false
    var brushScreen = 30f            // толщина кисти в пикселях экрана

    private val m = Matrix()
    private val inv = Matrix()
    private val maskPaint = Paint().apply { alpha = 130 }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.RED
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var drawing = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastCx = 0f
    private var lastCy = 0f

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            m.postScale(d.scaleFactor, d.scaleFactor, d.focusX, d.focusY)
            invalidate(); return true
        }
    })

    fun setPhoto(b: Bitmap) {
        photo = b
        mask = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        maskCanvas = Canvas(mask!!)
        fit(); invalidate()
    }

    fun clearMask() { mask?.eraseColor(Color.TRANSPARENT); invalidate() }

    private fun fit() {
        val b = photo ?: return
        if (width == 0) return
        val s = minOf(width / b.width.toFloat(), height / b.height.toFloat())
        m.setScale(s, s)
        m.postTranslate((width - b.width * s) / 2f, (height - b.height * s) / 2f)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { fit() }

    /** Фото с прозрачностью везде, кроме выделенного. */
    fun makeCutout(): Bitmap {
        val p = photo!!
        val out = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(p, 0f, 0f, null)
        val dst = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        c.drawBitmap(mask!!, 0f, 0f, dst)
        return out
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.DKGRAY)
        photo?.let { c.drawBitmap(it, m, bmpPaint) }
        mask?.let { c.drawBitmap(it, m, maskPaint) }
    }

    private fun scale(): Float { val v = FloatArray(9); m.getValues(v); return v[Matrix.MSCALE_X] }

    private fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) {
        val mc = maskCanvas ?: return
        m.invert(inv)
        val pts = floatArrayOf(x1, y1, x2, y2)
        inv.mapPoints(pts)
        strokePaint.strokeWidth = brushScreen / scale()
        strokePaint.xfermode =
            if (erase) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null
        mc.drawLine(pts[0], pts[1], pts[2], pts[3], strokePaint)
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (photo == null) return true
        scaler.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawing = true; lastX = e.x; lastY = e.y
                stroke(e.x, e.y, e.x, e.y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                drawing = false
                lastCx = (e.getX(0) + e.getX(1)) / 2; lastCy = (e.getY(0) + e.getY(1)) / 2
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val cx = (e.getX(0) + e.getX(1)) / 2
                    val cy = (e.getY(0) + e.getY(1)) / 2
                    m.postTranslate(cx - lastCx, cy - lastCy)
                    lastCx = cx; lastCy = cy; invalidate()
                } else if (drawing) {
                    stroke(lastX, lastY, e.x, e.y); lastX = e.x; lastY = e.y
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // оставшийся палец не рисует, пока не отпустишь всё
                drawing = false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drawing = false
        }
        return true
    }
}
