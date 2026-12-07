package com.bbchin.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.WindowInsets
import android.view.WindowManager

data class AppEntry(val label: String, val pkg: String, val icon: Drawable)

object AppRepo {
    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val infos = pm.queryIntentActivities(intent, 0)
        return infos
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }
}

data class ScreenGeometry(val width: Int, val height: Int, val topInset: Int, val bottomInset: Int) {
    val viewportBottom: Int get() = (height * Metrics.VIEWPORT_RATIO).toInt()
    val chinHeight: Int get() = height - viewportBottom
    val launchBounds: Rect get() = Rect(0, topInset, width, viewportBottom)
}

object Metrics {
    /** Top workspace share of the screen. 0.60 on a 1080x2424 Pixel 9a = ~1454 px. */
    const val VIEWPORT_RATIO = 0.60f

    fun get(ctx: Context): ScreenGeometry {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val m = wm.currentWindowMetrics
        val b = m.bounds
        val ins = m.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        )
        return ScreenGeometry(b.width(), b.height(), ins.top, ins.bottom)
    }
}

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("bbchin", Context.MODE_PRIVATE)

    fun getSpeedKey(c: Context, ch: Char): String? = sp(c).getString("sk_" + ch.uppercaseChar(), null)

    fun setSpeedKey(c: Context, ch: Char, pkg: String?) {
        val key = "sk_" + ch.uppercaseChar()
        val e = sp(c).edit()
        if (pkg == null) e.remove(key) else e.putString(key, pkg)
        e.apply()
    }

    fun getBool(c: Context, key: String, def: Boolean) = sp(c).getBoolean(key, def)
    fun setBool(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()

    const val K_OVERLAY = "overlay"
    const val K_GBOARD_FIRST = "gboard_first"
    const val K_BUILTIN = "builtin"
    const val K_FREEFORM = "freeform"
    const val K_ONBOARDED = "onboarded"

    fun overlayEnabled(c: Context) = getBool(c, K_OVERLAY, true)
    fun gboardFirst(c: Context) = getBool(c, K_GBOARD_FIRST, false)
    fun builtinKeyboard(c: Context) = getBool(c, K_BUILTIN, false)
    fun freeform(c: Context) = getBool(c, K_FREEFORM, true)

    fun seedDefaults(c: Context) {
        val s = sp(c)
        if (s.getBoolean("seeded", false)) return
        val defaults = mapOf(
            'W' to "com.whatsapp",
            'C' to "com.google.android.GoogleCamera",
            'M' to "com.google.android.apps.messaging",
            'P' to "com.google.android.apps.photos",
            'G' to "com.google.android.gm",
            'B' to "com.android.chrome"
        )
        val e = s.edit()
        for ((ch, pkg) in defaults) {
            if (c.packageManager.getLaunchIntentForPackage(pkg) != null) e.putString("sk_$ch", pkg)
        }
        e.putBoolean("seeded", true).apply()
    }
}
