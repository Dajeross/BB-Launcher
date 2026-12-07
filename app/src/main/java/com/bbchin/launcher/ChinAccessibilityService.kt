package com.bbchin.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout

class ChinAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: ChinAccessibilityService? = null

        fun isEnabled(ctx: Context): Boolean {
            val s = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return s.contains(ctx.packageName + "/")
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = Runnable { refresh() }
    private var overlay: FrameLayout? = null
    private var keyboard: BBKeyboardView? = null

    private val kbListener = object : BBKeyboardView.Listener {
        override fun onText(s: String) = insertText(s)
        override fun onBackspace() = deleteBack()
        override fun onEnter() = pressEnter()
        override fun onLongLetter(c: Char): Boolean {
            val pkg = Prefs.getSpeedKey(this@ChinAccessibilityService, c) ?: return false
            AppLauncher.launch(this@ChinAccessibilityService, pkg)
            return true
        }
    }

    override fun onServiceConnected() {
        instance = this
        try {
            softKeyboardController.setShowMode(SHOW_MODE_AUTO)
        } catch (_: Throwable) {
        }
        scheduleRefresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = scheduleRefresh()

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        hideOverlay()
        instance = null
        return super.onUnbind(intent)
    }

    fun scheduleRefresh() {
        handler.removeCallbacks(refreshRunnable)
        handler.postDelayed(refreshRunnable, 250)
    }

    private fun imePackage(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')

    private fun refresh() {
        if (!Prefs.overlayEnabled(this) || !Settings.canDrawOverlays(this)) {
            hideOverlay()
            return
        }
        val pkg = rootInActiveWindow?.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") {
            hideOverlay()
            return
        }
        if (pkg == imePackage()) return

        if (Prefs.gboardFirst(this)) {
            val imeVisible = try {
                windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
            } catch (_: Exception) {
                false
            }
            if (imeVisible) hideOverlay() else showOverlay()
        } else {
            showOverlay()
        }
    }

    private fun showOverlay() {
        if (overlay != null) return
        val g = Metrics.get(this)
        val kb = BBKeyboardView(this)
        kb.bottomInset = g.bottomInset
        kb.listener = kbListener
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.BLACK)
        frame.addView(kb, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            g.chinHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        )
        lp.gravity = Gravity.BOTTOM
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(frame, lp)
            overlay = frame
            keyboard = kb
        } catch (_: Exception) {
        }
    }

    private fun hideOverlay() {
        val o = overlay ?: return
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(o)
        } catch (_: Exception) {
        }
        overlay = null
        keyboard = null
    }

    private fun focusedInput(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        return root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findEditable(root)
    }

    private fun findEditable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isEditable && n.isFocused) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            val r = findEditable(c)
            if (r != null) return r
        }
        return null
    }

    private fun currentText(node: AccessibilityNodeInfo): String =
        if (node.isShowingHintText) "" else node.text?.toString() ?: ""

    private fun setNodeText(node: AccessibilityNodeInfo, text: String, caret: Int) {
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        val sel = Bundle()
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret)
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
    }

    private fun insertText(s: String) {
        val node = focusedInput() ?: return
        val cur = currentText(node)
        var st = node.textSelectionStart
        var en = node.textSelectionEnd
        if (st < 0 || en < 0) {
            st = cur.length
            en = cur.length
        }
        val a = minOf(st, en).coerceIn(0, cur.length)
        val b = maxOf(st, en).coerceIn(0, cur.length)
        setNodeText(node, cur.substring(0, a) + s + cur.substring(b), a + s.length)
    }

    private fun deleteBack() {
        val node = focusedInput() ?: return
        if (node.isShowingHintText) return
        val cur = currentText(node)
        var st = node.textSelectionStart
        var en = node.textSelectionEnd
        if (st < 0 || en < 0) {
            st = cur.length
            en = cur.length
        }
        val a = minOf(st, en).coerceIn(0, cur.length)
        val b = maxOf(st, en).coerceIn(0, cur.length)
        if (a != b) {
            setNodeText(node, cur.substring(0, a) + cur.substring(b), a)
        } else if (a > 0) {
            setNodeText(node, cur.substring(0, a - 1) + cur.substring(a), a - 1)
        }
    }

    private fun pressEnter() {
        val node = focusedInput() ?: return
        val ok = node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        if (!ok && node.isMultiLine) insertText("\n")
    }
}
