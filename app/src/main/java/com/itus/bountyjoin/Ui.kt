package com.itus.bountyjoin

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.widget.TextView

/** Same dark, friendly colours on the home screen and in the floating panel. */
object Palette {
    val BG = 0xFF0A1328.toInt()
    val PANEL = 0xFF111F3D.toInt()
    val EDGE = 0xFF1E3A6B.toInt()
    val ACCENT = 0xFF3B82F6.toInt()
    val TEXT = 0xFFDBE7FF.toInt()
    val MUTED = 0xFF7F93B8.toInt()
    val GOLD = 0xFFFFD666.toInt()
    val OK = 0xFF7EE2A8.toInt()
    val BAD = 0xFFFF8DA1.toInt()
    val STOP = 0xFFE0566F.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.box(color: Int, radius: Int = 10): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

fun Context.text(t: String, size: Float, color: Int = Palette.TEXT, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

/** True when the Bounty Join tap service is switched on. */
fun accessibilityOn(context: Context): Boolean {
    if (TapService.instance != null) return true
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    return enabled.contains(context.packageName + "/")
}

/** Thrown when scanning has to stop with a message for the user. */
class Stop(message: String) : Exception(message)
