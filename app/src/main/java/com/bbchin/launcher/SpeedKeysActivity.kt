package com.bbchin.launcher

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class SpeedKeysActivity : AppCompatActivity() {

    private var apps: List<AppEntry> = emptyList()
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.BLACK)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        scroll.addView(list)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, ins ->
            val b = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            ins
        }
        setContentView(scroll)
        render()
        Thread {
            val l = AppRepo.load(this)
            runOnUiThread {
                apps = l
                render()
            }
        }.start()
    }

    private fun label(pkg: String?): String {
        if (pkg == null) return "Not assigned"
        return apps.firstOrNull { it.pkg == pkg }?.label ?: pkg
    }

    private fun render() {
        list.removeAllViews()
        list.addView(TextView(this).apply {
            text = "SPEED KEYS"
            setTextColor(Color.parseColor("#00D8FF"))
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
        })
        list.addView(TextView(this).apply {
            text = "Long-press a letter on the BB keyboard (or a hardware keyboard) while on the home screen to launch its app. Tap a row to assign."
            setTextColor(Color.parseColor("#9A9AA0"))
            textSize = 13f
            setPadding(0, dp(6), 0, dp(14))
        })
        for (c in 'A'..'Z') {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) }
                setOnClickListener { pick(c) }
            }
            row.addView(TextView(this).apply {
                text = c.toString()
                textSize = 22f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#00D8FF"))
                layoutParams = LinearLayout.LayoutParams(dp(40), WRAP_CONTENT)
            })
            val pkg = Prefs.getSpeedKey(this, c)
            row.addView(TextView(this).apply {
                text = label(pkg)
                textSize = 15f
                setTextColor(if (pkg == null) Color.parseColor("#9A9AA0") else Color.WHITE)
            })
            list.addView(row)
        }
    }

    private fun pick(c: Char) {
        if (apps.isEmpty()) return
        val names = arrayOf("— Clear —") + apps.map { it.label }
        AlertDialog.Builder(this)
            .setTitle("Long-press $c launches…")
            .setItems(names) { _, which ->
                if (which == 0) Prefs.setSpeedKey(this, c, null)
                else Prefs.setSpeedKey(this, c, apps[which - 1].pkg)
                render()
            }
            .show()
    }
}
