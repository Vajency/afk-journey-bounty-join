package com.itus.bountyjoin

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private const val REQ_CAPTURE = 42

/** Home screen: what the app needs, which bounties to grab, and the Start button. */
class MainActivity : Activity() {

    private val prefs by lazy { Prefs(this) }
    private lateinit var overlayState: TextView
    private lateinit var tapState: TextView
    private lateinit var startButton: TextView
    private val boxes = HashMap<String, CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Palette.BG
        window.navigationBarColor = Palette.BG
        buildUi()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() {
        super.onResume()
        refreshStates()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun button(label: String, color: Int, onTap: () -> Unit): TextView =
        text(label, 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = box(color, 8)
            setOnClickListener { onTap() }
        }

    private fun card(title: String, body: String, state: TextView?, action: TextView?): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box(Palette.PANEL, 12).apply { setStroke(dp(2), Palette.EDGE) }
            setPadding(dp(14), dp(12), dp(14), dp(14))
        }
        card.addView(text(title, 15f, Palette.TEXT, true))
        card.addView(text(body, 12f, Palette.MUTED).apply { setPadding(0, dp(3), 0, dp(4)) })
        if (state != null) card.addView(state)
        if (action != null) {
            card.addView(
                action,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(8) },
            )
        }
        return card
    }

    private fun buildUi() {
        val side = if (resources.configuration.screenWidthDp > 600) dp(60) else dp(18)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side, dp(24), side, dp(24))
        }

        column.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                background = box(Palette.EDGE, 18)
                setPadding(dp(12), dp(12), dp(12), dp(12))
            },
            LinearLayout.LayoutParams(dp(76), dp(76)).apply { gravity = Gravity.CENTER_HORIZONTAL },
        )
        column.addView(text("Bounty Join", 24f, Palette.TEXT, true).apply { gravity = Gravity.CENTER })
        column.addView(
            text("AFK Journey - auto-join rare bounties", 12f, Palette.MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(16))
            },
        )

        overlayState = text("", 12f, Palette.MUTED)
        tapState = text("", 12f, Palette.MUTED)
        startButton = button("Start scanning", Palette.ACCENT) { startScanning() }

        column.addView(
            card(
                "1. Show over the game",
                "The floating panel lets you tick bounties and start or stop while the game is open. " +
                    "Android asks for this once.",
                overlayState,
                button("Allow the floating panel", Palette.EDGE) {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                    )
                },
            ),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) },
        )

        column.addView(
            card(
                "2. Tap control (accessibility)",
                "The app uses the accessibility service for one thing only: tapping Join and Ready where " +
                    "it found them. It does not read text and does not watch the screen with this service.",
                tapState,
                button("Open accessibility settings", Palette.EDGE) {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
            ),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) },
        )

        column.addView(
            card(
                "3. Screen capture",
                "The app reads the screen to find the bounty labels and the Ready button, about 5 times a " +
                    "second. Android asks you to allow capture each time you press Start. Nothing leaves " +
                    "your phone.",
                null,
                startButton,
            ),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) },
        )

        val bountyCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box(Palette.PANEL, 12).apply { setStroke(dp(2), Palette.EDGE) }
            setPadding(dp(14), dp(12), dp(14), dp(14))
        }
        bountyCard.addView(text("Bounties to grab", 15f, Palette.TEXT, true))
        bountyCard.addView(
            text("Tick the bounties the app should join. Unticked tiers are never tapped.", 12f, Palette.MUTED)
                .apply { setPadding(0, dp(3), 0, dp(6)) },
        )

        val grid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Tiers.all.forEachIndexed { index, tier ->
            val ready = Tiers.hasImage(this, tier)
            val box = CheckBox(this).apply {
                text = if (ready) tier.label else tier.label + " (waiting for an image)"
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(if (ready) Palette.TEXT else Palette.MUTED)
                buttonTintList = ColorStateList.valueOf(Palette.ACCENT)
                isChecked = ready && prefs.isOn(tier.id)
                isEnabled = ready
                setOnCheckedChangeListener { _, checked ->
                    prefs.setOn(tier.id, checked)
                    refreshStates()
                }
            }
            boxes[tier.id] = box
            (if (index % 2 == 0) left else right).addView(box)
        }
        grid.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        grid.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bountyCard.addView(grid)
        column.addView(
            bountyCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) },
        )

        column.addView(
            card(
                "How to use it",
                "1. Open AFK Journey in landscape and go to Chat > Team Recruitment.\n" +
                    "2. Press Start scanning and allow screen capture.\n" +
                    "3. The panel appears. Press Start in the panel. The game keeps the list scrolling by itself.\n" +
                    "4. The app taps Join on a ticked bounty, taps Ready in the party lobby, then leaves the " +
                    "fight alone. It goes back to watching when the lobby closes.",
                null,
                null,
            ),
        )

        column.addView(
            text(
                "Unofficial helper, made for fun. Automating the game may break its rules, so use it at your " +
                    "own risk. AFK Journey belongs to its publisher.",
                11f,
                Palette.MUTED,
            ).apply { setPadding(dp(2), dp(12), dp(2), 0) },
        )

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Palette.BG)
            addView(column)
        })
        refreshStates()
    }

    private fun refreshStates() {
        if (!::overlayState.isInitialized) return
        val overlay = Settings.canDrawOverlays(this)
        overlayState.text = if (overlay) "Allowed" else "Not allowed yet"
        overlayState.setTextColor(if (overlay) Palette.OK else Palette.BAD)

        val tap = accessibilityOn(this)
        tapState.text = if (tap) "On" else "Off"
        tapState.setTextColor(if (tap) Palette.OK else Palette.BAD)

        startButton.alpha = if (overlay && tap) 1f else 0.5f
        for (tier in Tiers.all) {
            val box = boxes[tier.id] ?: continue
            if (box.isEnabled) box.isChecked = prefs.isOn(tier.id)
        }
    }

    private fun startScanning() {
        if (!Settings.canDrawOverlays(this)) {
            refreshStates()
            say("Allow the floating panel first.")
            return
        }
        if (!accessibilityOn(this)) {
            refreshStates()
            say("Turn on Bounty Join in accessibility settings first.")
            return
        }
        if (OverlayService.running) {
            moveTaskToBack(true)
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    private fun say(message: String) {
        AlertDialog.Builder(this)
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE && resultCode == RESULT_OK && data != null) {
            val intent = Intent(this, OverlayService::class.java)
                .putExtra("code", resultCode)
                .putExtra("data", data)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            moveTaskToBack(true)
        }
    }
}
