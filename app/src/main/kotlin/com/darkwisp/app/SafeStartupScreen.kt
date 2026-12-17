package com.darkwisp.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Native recovery surface: no Compose, NavHost, feed or account ViewModels. */
internal fun MainActivity.showSafeStartupScreen() {
    val dark = getSharedPreferences("wisp_settings", Context.MODE_PRIVATE)
        .getBoolean("dark_theme", true)
    val ivory = Color.rgb(245, 240, 230)
    val ebony = Color.rgb(41, 43, 42)
    val accent = Color.rgb(184, 115, 79)
    val foreground = if (dark) ivory else ebony
    val background = if (dark) ebony else ivory
    val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(24), dp(32), dp(24), dp(32))
    }
    val scroll = ScrollView(this).apply {
        isFillViewport = true
        setBackgroundColor(background)
        addView(column, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
        val system = insets.getInsets(WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout())
        view.setPadding(system.left, system.top, system.right, system.bottom)
        insets
    }
    fun addText(value: CharSequence, size: Float, bold: Boolean = false) {
        val label = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(foreground)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(12))
        }
        column.addView(label, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    fun addButton(label: Int, primary: Boolean = false, enabled: Boolean = true, action: () -> Unit) {
        val button = Button(this).apply {
            setText(label)
            isAllCaps = false
            isEnabled = enabled
            minHeight = dp(48)
            if (primary) {
                backgroundTintList = ColorStateList.valueOf(accent)
                setTextColor(Color.BLACK)
            } else {
                backgroundTintList = ColorStateList.valueOf(if (dark) Color.rgb(60, 62, 60) else Color.rgb(222, 216, 204))
                setTextColor(foreground)
            }
            setOnClickListener { action() }
        }
        column.addView(button, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
    }
    addText(getString(R.string.app_name), 20f, true)
    addText(getString(R.string.safe_start_title), 26f, true)
    addText(getString(if (SafeStartupGuard.isPreviewTest(this)) R.string.safe_start_test_message
        else R.string.safe_start_message), 16f)
    addButton(R.string.safe_start_retry, primary = true) {
        if (SafeStartupGuard.requestNormalRetry(this)) {
            // Reset only the task/intent, not app storage or accounts.
            startActivity(Intent(this, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        } else {
            Toast.makeText(this, R.string.safe_start_retry_failed, Toast.LENGTH_LONG).show()
        }
    }
    addButton(R.string.safe_start_copy, enabled = CrashHandler.hasCrashLog(this)) {
        runCatching {
            val report = CrashHandler.getCrashLog(this)
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.crash_report_title), report))
            Toast.makeText(this, R.string.crash_report_copied, Toast.LENGTH_SHORT).show()
        }
    }
    addButton(R.string.safe_start_close) { finishAndRemoveTask() }
    setContentView(scroll)
    ViewCompat.requestApplyInsets(scroll)
}
