package com.example.clockwallpaper

import android.content.*
import android.graphics.Bitmap
import android.graphics.Color
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat

class ClockWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = E()

    inner class E : Engine() {
        private var bg: Bitmap? = null
        private var cut: Bitmap? = null
        private var stamp = 0L
        private val tick = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) = draw()
        }

        override fun onCreate(h: SurfaceHolder) {
            super.onCreate(h)
            ContextCompat.registerReceiver(
                this@ClockWallpaperService, tick, IntentFilter(Intent.ACTION_TIME_TICK),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        override fun onDestroy() {
            this@ClockWallpaperService.unregisterReceiver(tick)
            super.onDestroy()
        }

        private fun reload() {
            val f = Store.cutFile(this@ClockWallpaperService)
            if (f.lastModified() != stamp) {
                stamp = f.lastModified()
                bg = Store.load(Store.bgFile(this@ClockWallpaperService))
                cut = Store.load(f)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) { reload(); draw() }
        }

        override fun onSurfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {
            super.onSurfaceChanged(h, f, w, hh); reload(); draw()
        }

        private fun draw() {
            val holder = surfaceHolder
            val c = holder.lockCanvas() ?: return
            try {
                val p = Store.prefs(this@ClockWallpaperService)
                Renderer.draw(
                    c, c.width, c.height, bg, cut,
                    p.getFloat("size", 0.4f), p.getFloat("y", 0.04f), p.getBoolean("stacked", true),
                    p.getFloat("alpha", 1f),
                    p.getInt("color", Color.WHITE),
                    p.getString("font", "sans-serif") ?: "sans-serif",
                    p.getBoolean("bold", true),
                    p.getBoolean("glass", false),
                    p.getInt("design", 0)
                )
            } finally {
                holder.unlockCanvasAndPost(c)
            }
        }
    }
}
