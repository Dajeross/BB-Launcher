package com.bbchin.launcher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity(), BBKeyboardView.Listener {

    private lateinit var root: LinearLayout
    private lateinit var viewport: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var batteryText: TextView
    private lateinit var badge: TextView
    private lateinit var hubHeader: TextView
    private lateinit var hubStrip: LinearLayout
    private lateinit var grid: RecyclerView
    private lateinit var results: RecyclerView
    private lateinit var search: EditText
    private lateinit var menuBtn: TextView
    private lateinit var chin: FrameLayout
    private lateinit var keyboard: BBKeyboardView

    private var apps: List<AppEntry> = emptyList()
    private var replyTarget: HubItem? = null

    private val cyan = Color.parseColor("#00D8FF")
    private val gray = Color.parseColor("#9A9AA0")
    private val red = Color.parseColor("#E51937")

    private val appAdapter = AppAdapter(
        onClick = { app ->
            AppLauncher.launch(this, app.pkg)
            clearSearch()
        },
        onLong = { app ->
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                )
            } catch (_: Exception) {
            }
        }
    )
    private val resultAdapter = ResultAdapter()
    private val hubListener: () -> Unit = { renderHub() }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = loadApps()
    }
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i != null) updateBattery(i)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        setContentView(R.layout.activity_main)

        root = findViewById(R.id.root)
        viewport = findViewById(R.id.viewport)
        topBar = findViewById(R.id.topBar)
        batteryText = findViewById(R.id.battery)
        badge = findViewById(R.id.badge)
        hubHeader = findViewById(R.id.hubHeader)
        hubStrip = findViewById(R.id.hubStrip)
        grid = findViewById(R.id.grid)
        results = findViewById(R.id.results)
        search = findViewById(R.id.search)
        menuBtn = findViewById(R.id.menuBtn)
        chin = findViewById(R.id.chin)

        keyboard = BBKeyboardView(this)
        keyboard.listener = this
        chin.addView(keyboard, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        grid.layoutManager = GridLayoutManager(this, 4)
        grid.adapter = appAdapter
        results.layoutManager = LinearLayoutManager(this)
        results.adapter = resultAdapter

        applyGeometry(Metrics.get(this))
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
            val bars = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val g = Metrics.get(this)
            applyGeometry(ScreenGeometry(g.width, g.height, bars.top, bars.bottom))
            ins
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = onQuery(s?.toString() ?: "")
        })
        search.setOnEditorActionListener { _, _, event ->
            if (event == null || event.action == KeyEvent.ACTION_DOWN) handleEnter()
            true
        }
        menuBtn.setOnClickListener { showMenu() }

        Prefs.seedDefaults(this)
        loadApps()

        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1)
        }

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(pkgReceiver, f)

        if (!Prefs.getBool(this, Prefs.K_ONBOARDED, false)) {
            Prefs.setBool(this, Prefs.K_ONBOARDED, true)
            startActivity(Intent(this, SetupActivity::class.java))
        }
    }

    private fun applyGeometry(g: ScreenGeometry) {
        viewport.layoutParams.height = g.viewportBottom
        viewport.requestLayout()
        topBar.layoutParams.height = maxOf(g.topInset, dp(28))
        topBar.requestLayout()
        keyboard.bottomInset = g.bottomInset
    }

    override fun onStart() {
        super.onStart()
        Hub.addListener(hubListener)
        val sticky = registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (sticky != null) updateBattery(sticky)
        renderHub()
    }

    override fun onStop() {
        super.onStop()
        Hub.removeListener(hubListener)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        applyKeyboardMode()
        renderHub()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyKeyboardMode()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        cancelReply()
        clearSearch()
        grid.scrollToPosition(0)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (replyTarget != null || search.text.isNotEmpty()) {
            cancelReply()
            clearSearch()
        }
    }

    private fun applyKeyboardMode() {
        val builtin = Prefs.builtinKeyboard(this)
        keyboard.visibility = if (builtin) View.VISIBLE else View.GONE
        search.showSoftInputOnFocus = !builtin
        window.setSoftInputMode(
            (if (builtin) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            else WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE) or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        )
        val ctrl = WindowCompat.getInsetsController(window, search)
        search.requestFocus()
        if (builtin) {
            ctrl.hide(WindowInsetsCompat.Type.ime())
        } else {
            search.post { ctrl.show(WindowInsetsCompat.Type.ime()) }
        }
    }

    private fun loadApps() {
        Thread {
            val list = AppRepo.load(this)
            runOnUiThread {
                apps = list
                appAdapter.submit(list)
                onQuery(search.text.toString())
            }
        }.start()
    }

    private fun updateBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0) level * 100 / scale else 0
        batteryText.text = (if (charging) "⚡" else "") + pct + "%"
        batteryText.setTextColor(if (pct <= 15 && !charging) red else Color.WHITE)
    }

    // ---------- Hub ----------

    private fun renderHub() {
        hubStrip.removeAllViews()
        val items = Hub.items
        badge.text = items.size.toString()
        badge.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        val rt = replyTarget
        if (rt != null && items.none { it.key == rt.key }) cancelReply()

        if (!Hub.isEnabled(this)) {
            hubStrip.addView(simpleRow("Tap to enable notification access for the Hub") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            })
            return
        }
        if (items.isEmpty()) {
            hubStrip.addView(simpleRow("Hub is clear") {})
            return
        }
        items.take(3).forEach { hubStrip.addView(hubRow(it)) }
    }

    private fun rowParams() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(4) }

    private fun simpleRow(text: String, onClick: () -> Unit): View = TextView(this).apply {
        this.text = text
        setTextColor(gray)
        textSize = 12f
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        layoutParams = rowParams()
        setOnClickListener { onClick() }
    }

    private fun iconBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 16f
        setTextColor(cyan)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { onClick() }
    }

    private fun hubRow(item: HubItem): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(10), dp(4), dp(2), dp(4))
            layoutParams = rowParams()
            setOnClickListener {
                try { item.content?.send() } catch (_: Exception) {}
            }
        }
        val bar = View(this).apply {
            setBackgroundColor(if (replyTarget?.key == item.key) red else cyan)
            layoutParams = LinearLayout.LayoutParams(dp(3), dp(30)).apply { marginEnd = dp(8) }
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        }
        col.addView(TextView(this).apply {
            text = if (item.title.isEmpty()) item.app else item.app + " · " + item.title
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        col.addView(TextView(this).apply {
            text = item.text
            setTextColor(gray)
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        row.addView(bar)
        row.addView(col)
        if (item.replyAction != null) row.addView(iconBtn("↩") { startReply(item) })
        row.addView(iconBtn("✕") { Hub.dismiss(item) })
        return row
    }

    private fun startReply(item: HubItem) {
        replyTarget = item
        search.setText("")
        search.hint = "Reply to ${item.app}…  (Enter sends)"
        search.requestFocus()
        renderHub()
    }

    private fun cancelReply() {
        if (replyTarget == null) return
        replyTarget = null
        search.hint = getString(R.string.search_hint)
        search.setText("")
        renderHub()
    }

    // ---------- Search ----------

    private fun clearSearch() {
        search.setText("")
    }

    private fun onQuery(q: String) {
        if (replyTarget != null) return
        if (q.isBlank()) {
            results.visibility = View.GONE
            grid.visibility = View.VISIBLE
            return
        }
        grid.visibility = View.GONE
        results.visibility = View.VISIBLE
        resultAdapter.submit(buildResults(q.trim()))
    }

    private fun buildResults(q: String): List<SearchResult> {
        val ql = q.lowercase()
        val out = mutableListOf<SearchResult>()

        apps.filter { it.label.lowercase().contains(ql) }
            .sortedBy { !it.label.lowercase().startsWith(ql) }
            .take(6)
            .forEach { app ->
                out += SearchResult(app.label, "App", app.icon) {
                    AppLauncher.launch(this, app.pkg)
                    clearSearch()
                }
            }

        out += contactResults(q)

        if (ql.length >= 3 && ql.all { it.isDigit() || it == '+' || it == ' ' || it == '-' }) {
            val num = q.replace(" ", "")
            out += SearchResult("Call $q", "Quick action", null) {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))))
                clearSearch()
            }
            out += SearchResult("Text $q", "Quick action", null) {
                startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))))
                clearSearch()
            }
        }

        out += SearchResult("Search the web for \"$q\"", "Quick action", null) {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {}
            clearSearch()
        }
        return out
    }

    private fun contactResults(q: String): List<SearchResult> {
        if (q.length < 2) return emptyList()
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = mutableListOf<SearchResult>()
        val seenPhone = HashSet<String>()
        val seenMail = HashSet<String>()
        try {
            contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
                Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$q%"),
                Phone.DISPLAY_NAME + " ASC"
            )?.use { c ->
                while (c.moveToNext() && seenPhone.size < 4) {
                    val name = c.getString(0) ?: continue
                    val num = c.getString(1) ?: continue
                    if (!seenPhone.add(name)) continue
                    out += SearchResult("Text $name", num, null) {
                        startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))))
                        clearSearch()
                    }
                    out += SearchResult("Call $name", num, null) {
                        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))))
                        clearSearch()
                    }
                }
            }
            contentResolver.query(
                Email.CONTENT_URI,
                arrayOf(Email.DISPLAY_NAME, Email.ADDRESS),
                Email.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$q%"),
                Email.DISPLAY_NAME + " ASC"
            )?.use { c ->
                while (c.moveToNext() && seenMail.size < 3) {
                    val name = c.getString(0) ?: continue
                    val addr = c.getString(1) ?: continue
                    if (!seenMail.add(name)) continue
                    out += SearchResult("Email $name", addr, null) {
                        startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$addr")))
                        clearSearch()
                    }
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun handleEnter() {
        val t = search.text.toString().trim()
        val rt = replyTarget
        if (rt != null) {
            if (t.isNotEmpty()) {
                val ok = Hub.reply(this, rt, t)
                Toast.makeText(this, if (ok) "Reply sent" else "Reply failed", Toast.LENGTH_SHORT).show()
                cancelReply()
            }
            return
        }
        if (t.isEmpty()) return
        resultAdapter.first()?.onClick?.invoke()
    }

    // ---------- Menu ----------

    private fun showMenu() {
        val pm = PopupMenu(this, menuBtn)
        pm.menu.add(0, 1, 0, "Speed keys")
        pm.menu.add(0, 2, 1, "Setup & permissions")
        pm.menu.add(
            0, 3, 2,
            if (Prefs.builtinKeyboard(this)) "Use Gboard on home" else "Use built-in BB keyboard on home"
        )
        pm.menu.add(0, 4, 3, "Set as default Home app")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> startActivity(Intent(this, SpeedKeysActivity::class.java))
                2 -> startActivity(Intent(this, SetupActivity::class.java))
                3 -> {
                    Prefs.setBool(this, Prefs.K_BUILTIN, !Prefs.builtinKeyboard(this))
                    applyKeyboardMode()
                }
                4 -> startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
            true
        }
        pm.show()
    }

    // ---------- Keyboard (built-in BB keyboard + hardware keys) ----------

    override fun onText(s: String) {
        val e = search.text
        val a = minOf(search.selectionStart, search.selectionEnd).coerceAtLeast(0)
        val b = maxOf(search.selectionStart, search.selectionEnd).coerceAtLeast(0)
        e.replace(a, b, s)
    }

    override fun onBackspace() {
        val e = search.text
        val a = minOf(search.selectionStart, search.selectionEnd).coerceAtLeast(0)
        val b = maxOf(search.selectionStart, search.selectionEnd).coerceAtLeast(0)
        if (a != b) e.delete(a, b) else if (a > 0) e.delete(a - 1, a)
    }

    override fun onEnter() = handleEnter()

    override fun onLongLetter(c: Char): Boolean {
        val pkg = Prefs.getSpeedKey(this, c) ?: return false
        AppLauncher.launch(this, pkg)
        clearSearch()
        return true
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val code = e.keyCode
        if (code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z &&
            e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 1
        ) {
            val ch = 'A' + (code - KeyEvent.KEYCODE_A)
            val pkg = Prefs.getSpeedKey(this, ch)
            if (pkg != null) {
                val t = search.text
                if (t.isNotEmpty() && t[t.length - 1].uppercaseChar() == ch) t.delete(t.length - 1, t.length)
                AppLauncher.launch(this, pkg)
                clearSearch()
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        onQuery(search.text.toString())
    }
}
