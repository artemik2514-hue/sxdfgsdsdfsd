package com.example.clockwallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.math.min

/** Предпросмотр в пропорциях экрана телефона. */
class PreviewView(ctx: Context) : View(ctx) {
    var bg: Bitmap? = null
    var cut: Bitmap? = null
    var clockSize = 0.4f
    var clockY = 0.04f
    var stacked = true
    var clockAlpha = 1f
    var color = Color.WHITE
    var font = "sans-serif"
    var bold = true
    var glass = false
    var design = 0

    override fun onMeasure(ws: Int, hs: Int) {
        val dm = resources.displayMetrics
        val a = dm.heightPixels / dm.widthPixels.toFloat()
        val aw = MeasureSpec.getSize(ws)
        val ah = MeasureSpec.getSize(hs)
        val w = min(aw.toFloat(), ah / a).toInt()
        setMeasuredDimension(w, (w * a).toInt())
    }

    override fun onDraw(c: Canvas) = Renderer.draw(c, width, height, bg, cut, clockSize, clockY, stacked, clockAlpha, color, font, bold, glass, design)
}

class MainActivity : ComponentActivity() {
    private lateinit var paintView: PaintView
    private lateinit var preview: PreviewView
    private lateinit var step1: LinearLayout
    private lateinit var step2: LinearLayout

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { loadPhoto(it) }
    }

    private fun loadPhoto(uri: Uri) {
        val src = ImageDecoder.createSource(contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val big = maxOf(info.size.width, info.size.height)
            if (big > 2200) dec.setTargetSampleSize(big / 1500 + 1)
        }
        paintView.setPhoto(bmp)
    }

    private fun onChange(f: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) = f(p)
        override fun onStartTrackingTouch(s: SeekBar?) {}
        override fun onStopTrackingTouch(s: SeekBar?) {}
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val d = resources.displayMetrics.density
        fun btn(t: String, w: Float = 1f, f: (Button) -> Unit) = Button(this).apply {
            text = t; isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, -2, w)
            setOnClickListener { f(this) }
        }
        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, (8 * d).toInt(), 0, 0) }

        paintView = PaintView(this)
        preview = PreviewView(this)

        // ---------- Шаг 1: выделение ----------
        val row1 = LinearLayout(this).apply {
            addView(btn("Выбрать фото") { pick.launch("image/*") })
            addView(btn("Кисть") { b ->
                paintView.erase = !paintView.erase
                b.text = if (paintView.erase) "Ластик" else "Кисть"
            })
            addView(btn("Сброс") { paintView.clearMask() })
        }
        val brush = SeekBar(this).apply {
            max = 100; progress = 30
            setOnSeekBarChangeListener(onChange { paintView.brushScreen = (6 + it) * d })
        }
        paintView.brushScreen = 36 * d
        step1 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(row1)
            addView(label("Закрась персонажа пальцем. Два пальца — масштаб и сдвиг. Размер кисти:"))
            addView(brush)
            addView(paintView, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Button(context).apply {
                text = "Далее"
                setOnClickListener {
                    if (paintView.photo == null) {
                        Toast.makeText(context, "Сначала выбери фото", Toast.LENGTH_SHORT).show()
                    } else {
                        preview.bg = paintView.photo
                        preview.cut = paintView.makeCutout()
                        preview.invalidate()
                        step1.visibility = View.GONE; step2.visibility = View.VISIBLE
                    }
                }
            })
        }

        // ---------- Шаг 2: часы ----------
        val sizeBar = SeekBar(this).apply {
            max = 100; progress = 40
            setOnSeekBarChangeListener(onChange { preview.clockSize = it / 100f; preview.invalidate() })
        }
        val posBar = SeekBar(this).apply {
            max = 100; progress = 6
            setOnSeekBarChangeListener(onChange { preview.clockY = it / 100f * 0.7f; preview.invalidate() })
        }
        val alphaLabel = label("Прозрачность часов: 0%")
        val alphaBar = SeekBar(this).apply {
            max = 95; progress = 0
            setOnSeekBarChangeListener(onChange {
                preview.clockAlpha = 1f - it / 100f
                alphaLabel.text = "Прозрачность часов: $it%"
                preview.invalidate()
            })
        }

        // --- стиль «стеклянные» ---
        val glassSwitch = Switch(this).apply {
            text = "Стеклянные часы (как liquid glass)"; isChecked = false
            setOnCheckedChangeListener { _, v -> preview.glass = v; preview.invalidate() }
        }

        // --- шрифт ---
        val fontSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                context, android.R.layout.simple_spinner_dropdown_item,
                Renderer.fonts.map { it.first }
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    preview.font = Renderer.fonts[pos].second; preview.invalidate()
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        val boldSwitch = Switch(this).apply {
            text = "Жирный"; isChecked = true
            setOnCheckedChangeListener { _, v -> preview.bold = v; preview.invalidate() }
        }

        // --- цвет: готовые цвета + ползунок оттенка ---
        val swatches = LinearLayout(this)
        val presets = intArrayOf(
            Color.WHITE, Color.BLACK, 0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFE600.toInt(),
            0xFF34C759.toInt(), 0xFF00E5FF.toInt(), 0xFF2979FF.toInt(), 0xFFAA00FF.toInt(), 0xFFFF4081.toInt()
        )
        val sz = (34 * d).toInt()
        for (col in presets) {
            swatches.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    setStroke((2 * d).toInt(), Color.GRAY)
                }
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { setMargins(0, 0, (6 * d).toInt(), 0) }
                setOnClickListener { preview.color = col; preview.invalidate() }
            })
        }
        val hueBar = SeekBar(this).apply {
            max = 360; progress = 0
            val hues = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) }
            progressDrawable = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, hues).apply {
                cornerRadius = 6 * d
                setSize(-1, (10 * d).toInt())
            }
            setOnSeekBarChangeListener(onChange {
                preview.color = Color.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f))
                preview.invalidate()
            })
        }

        preview.clockY = 0.06f * 0.7f
        preview.clockSize = 0.4f
        val sw = Switch(this).apply {
            text = "Часы в столбик (часы над минутами)"; isChecked = true
            setOnCheckedChangeListener { _, v -> preview.stacked = v; preview.invalidate() }
        }
        val fontBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Шрифт")); addView(fontSpinner); addView(boldSwitch)
        }
        val designSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, Renderer.designs)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    preview.design = pos
                    fontBox.visibility = if (pos == 0) View.VISIBLE else View.GONE   // шрифт — только у классических
                    sw.visibility = if (pos == 2) View.GONE else View.VISIBLE        // «в столбик» — не для стрелочных
                    preview.invalidate()
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(preview, LinearLayout.LayoutParams(-2, (resources.displayMetrics.heightPixels * 0.45f).toInt())
                .apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(label("Размер часов")); addView(sizeBar)
            addView(label("Положение по вертикали")); addView(posBar)
            addView(alphaLabel); addView(alphaBar)
            addView(label("Дизайн часов")); addView(designSpinner)
            addView(glassSwitch)
            addView(fontBox)
            addView(label("Цвет часов"))
            addView(HorizontalScrollView(context).apply { addView(swatches) })
            addView(label("Свой оттенок")); addView(hueBar)
            addView(sw)
        }
        step2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(ScrollView(context).apply { addView(controls) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(LinearLayout(context).apply {
                addView(btn("Назад") { step2.visibility = View.GONE; step1.visibility = View.VISIBLE })
                addView(btn("Установить обои", 2f) { install() })
            })
        }

        setContentView(FrameLayout(this).apply {
            setPadding((12 * d).toInt(), (36 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
            addView(step1, FrameLayout.LayoutParams(-1, -1))
            addView(step2, FrameLayout.LayoutParams(-1, -1))
        })
    }

    private fun install() {
        Store.bgFile(this).outputStream().use { preview.bg!!.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        Store.cutFile(this).outputStream().use { preview.cut!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Store.prefs(this).edit()
            .putFloat("size", preview.clockSize).putFloat("y", preview.clockY)
            .putBoolean("stacked", preview.stacked)
            .putFloat("alpha", preview.clockAlpha)
            .putInt("color", preview.color)
            .putString("font", preview.font)
            .putBoolean("bold", preview.bold)
            .putBoolean("glass", preview.glass)
            .putInt("design", preview.design).apply()
        startActivity(
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this, ClockWallpaperService::class.java)
            )
        )
    }
}
