package com.bbchin.launcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.widget.Toast

object AppLauncher {
    private const val WINDOWING_MODE_FREEFORM = 5

    fun launch(ctx: Context, pkg: String) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(ctx, "App not found", Toast.LENGTH_SHORT).show()
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Prefs.freeform(ctx)) {
            try {
                val g = Metrics.get(ctx)
                val opts = ActivityOptions.makeBasic()
                opts.setLaunchBounds(g.launchBounds)
                try {
                    val m = ActivityOptions::class.java.getMethod(
                        "setLaunchWindowingMode", Int::class.javaPrimitiveType
                    )
                    m.invoke(opts, WINDOWING_MODE_FREEFORM)
                } catch (_: Throwable) {
                    // hidden API may be blocked; launch bounds alone still apply on freeform-enabled systems
                }
                ctx.startActivity(intent, opts.toBundle())
                return
            } catch (_: Exception) {
            }
        }
        try {
            ctx.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(ctx, "Could not launch app", Toast.LENGTH_SHORT).show()
        }
    }
}
