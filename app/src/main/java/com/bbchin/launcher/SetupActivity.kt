package com.bbchin.launcher

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class SetupActivity : AppCompatActivity() {

    private val cyan = Color.parseColor("#00D8FF")
    private val gray = Color.parseColor("#9A9AA0")
    private val green = Color.parseColor("#3DDC84")
    private val red = Color.parseColor("#E51937")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }

    override fun onResume() {
        super.onResume()
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.BLACK)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        scroll.addView(col)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, ins ->
            val b = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            ins
        }
        build(col)
        setContentView(scroll)
    }

    private fun build(col: LinearLayout) {
        col.addView(title("SETUP"))
        col.addView(body("Sideloaded apps may need \"Allow restricted settings\" first: Settings → Apps → this app → ⋮ menu."))

        col.addView(heading("1. Permissions & services"))
        col.addView(step("Default Home app", null, "Open") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        })
        col.addView(step("Notification access (Hub strip)", Hub.isEnabled(this), "Open") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        col.addView(step("Accessibility service (Chin keyboard)", ChinAccessibilityService.isEnabled(this), "Open") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        col.addView(step("Display over other apps", Settings.canDrawOverlays(this), "Open") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        val contactsOk = checkSelfPermission(Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        col.addView(step("Contacts (search)", contactsOk, "Grant") {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
        })
        col.addView(step("Developer options", null, "Open") {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } catch (_: Exception) {
                Toast.makeText(this, "Enable Developer options first (tap Build number 7 times)", Toast.LENGTH_LONG).show()
            }
        })

        col.addView(heading("2. Behaviour"))
        col.addView(toggle("Chin keyboard overlay inside other apps", Prefs.K_OVERLAY, Prefs.overlayEnabled(this)))
        col.addView(toggle("Gboard first, chin only when Gboard is blocked", Prefs.K_GBOARD_FIRST, Prefs.gboardFirst(this)))
        col.addView(toggle("Built-in BB keyboard on home screen", Prefs.K_BUILTIN, Prefs.builtinKeyboard(this)))
        col.addView(toggle("Launch apps in top viewport (freeform)", Prefs.K_FREEFORM, Prefs.freeform(this)))

        col.addView(heading("3. Phone-only ADB setup (no PC)"))
        col.addView(body("Freeform launching and screen cropping need shell-level access. Lines starting with 'adb shell' work in Termux. If you use Shizuku's rish instead, run what follows 'adb shell' via: rish -c \"…\""))
        col.addView(body("A. Developer options → Wireless debugging → ON (connect to Wi-Fi first)."))
        col.addView(body("B. Install Termux, then run:"))
        col.addView(cmd("pkg install android-tools"))
        col.addView(body("C. Wireless debugging → Pair device with pairing code. Use the pairing PORT and code shown there:"))
        col.addView(cmd("adb pair localhost:PORT"))
        col.addView(body("D. Back on the Wireless debugging screen, use the (different) connect PORT shown under the device IP:"))
        col.addView(cmd("adb connect localhost:PORT"))
        col.addView(body("E. Enable freeform windows (then reboot):"))
        col.addView(cmd("adb shell settings put global development_settings_enabled 1"))
        col.addView(cmd("adb shell settings put global enable_freeform_support 1"))
        col.addView(cmd("adb shell settings put global force_resizable_activities 1"))
        col.addView(cmd("adb shell reboot"))
        col.addView(body("F. Optional OS-level crop of the whole display to the top 60% (Pixel 9a). Gboard will then sit inside the cropped area:"))
        col.addView(cmd("adb shell wm size 1080x1454"))
        col.addView(cmd("adb shell wm density 420"))
        col.addView(body("Undo the crop:"))
        col.addView(cmd("adb shell wm size reset"))
        col.addView(cmd("adb shell wm density reset"))
        col.addView(body("Also available in Developer options: 'Enable freeform windows' and 'Force activities to be resizable'."))
    }

    private fun title(t: String) = TextView(this).apply {
        text = t
        textSize = 22f
        setTextColor(cyan)
        setTypeface(typeface, Typeface.BOLD)
    }

    private fun heading(t: String) = TextView(this).apply {
        text = t
        textSize = 16f
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(8))
    }

    private fun body(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        setTextColor(gray)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun step(label: String, ok: Boolean?, action: String, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(12), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        val mark = when (ok) {
            true -> "✓ "
            false -> "✗ "
            null -> ""
        }
        row.addView(TextView(this).apply {
            text = mark + label
            textSize = 14f
            setTextColor(when (ok) { true -> green; false -> red; null -> Color.WHITE })
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        })
        row.addView(Button(this).apply {
            text = action
            setOnClickListener { onClick() }
        })
        return row
    }

    private fun toggle(label: String, key: String, value: Boolean): View {
        val sw = SwitchCompat(this)
        sw.text = label
        sw.isChecked = value
        sw.textSize = 14f
        sw.setTextColor(Color.WHITE)
        sw.setBackgroundResource(R.drawable.bg_card)
        sw.setPadding(dp(12), dp(10), dp(12), dp(10))
        sw.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) }
        sw.setOnCheckedChangeListener { _, v ->
            Prefs.setBool(this, key, v)
            ChinAccessibilityService.instance?.scheduleRefresh()
        }
        return sw
    }

    private fun cmd(text: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(10), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        row.addView(TextView(this).apply {
            this.text = text
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(cyan)
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        })
        row.addView(Button(this).apply {
            this.text = "Copy"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("command", text))
                Toast.makeText(this@SetupActivity, "Copied", Toast.LENGTH_SHORT).show()
            }
        })
        return row
    }
}
