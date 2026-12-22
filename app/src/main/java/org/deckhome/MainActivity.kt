package org.deckhome

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private data class Tile(val key: String, val title: String, val hint: String)

    private val tiles = listOf(
        Tile("steam", "Play Steam", "Choose DroidDeck"),
        Tile("desktop", "Linux desktop", "DroidDeck or Termux:X11"),
        Tile("vr", "SteamVR", "Steam Link, streams from a PC"),
        Tile("stores", "GOG and Epic", "DroidDeck or GameNative"),
        Tile("xbox", "Xbox", "Xbox app or a cloud gaming browser")
    )
    private val prefs by lazy { getSharedPreferences("apps", MODE_PRIVATE) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        draw()
    }

    override fun onResume() {
        super.onResume()
        draw()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }

    // As the home app, Back / B has nowhere to go.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun box(color: String, stroke: Boolean) = GradientDrawable().apply {
        setColor(Color.parseColor(color))
        cornerRadius = dp(12).toFloat()
        if (stroke) setStroke(dp(4), Color.parseColor("#FFB23E"))
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 18f
        setTextColor(Color.WHITE)
        gravity = Gravity.BOTTOM or Gravity.START
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), box("#344060", true))
            addState(intArrayOf(android.R.attr.state_pressed), box("#344060", true))
            addState(intArrayOf(), box("#232838", false))
        }
        setOnClickListener { action() }
    }

    private fun draw() {
        val focusedTag = currentFocus?.tag
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(16))
            setBackgroundColor(Color.parseColor("#12141C"))
        }
        root.addView(TextView(this).apply {
            text = "DeckHome\nA: open    Y or hold: change app"
            textSize = 18f
            setTextColor(Color.WHITE)
        })
        val cards = tiles.map { t ->
            val pkg = prefs.getString(t.key, null)
            val name = pkg?.let { p -> apps().firstOrNull { it.second == p }?.first }
            button("${t.title}\n${name ?: t.hint}") { open(t) }.apply {
                tag = t.key
                setOnLongClickListener { pick(t); true }
            }
        } + listOf(
            button("All apps") { pick(null) },
            button("Setup guide") { setup() },
            button("Android settings") { safeStart(Intent(Settings.ACTION_SETTINGS)) }
        )
        cards.chunked(4).forEach { group ->
            val row = LinearLayout(this)
            group.forEach { card ->
                row.addView(card, LinearLayout.LayoutParams(0, dp(120), 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
            }
            root.addView(row)
        }
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root) })
        (root.findViewWithTag<View>(focusedTag ?: "steam"))?.requestFocus()
    }

    override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
        val tile = tiles.firstOrNull { it.key == currentFocus?.tag }
        if (code == KeyEvent.KEYCODE_BUTTON_Y && tile != null) { pick(tile); return true }
        return super.onKeyDown(code, event)
    }

    /** Installed launchable apps as (name, package). */
    private fun apps(): List<Pair<String, String>> {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(query, 0)
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }
            .filter { it.second != packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    private fun open(tile: Tile) {
        val intent = prefs.getString(tile.key, null)?.let { packageManager.getLaunchIntentForPackage(it) }
        if (intent == null) pick(tile) else safeStart(intent)
    }

    /** With a tile, assigns an app to it. Without one, just launches. */
    private fun pick(tile: Tile?) {
        val list = apps()
        AlertDialog.Builder(this)
            .setTitle(tile?.let { "Choose the app for ${it.title}" } ?: "All apps")
            .setItems(list.map { it.first }.toTypedArray()) { _, i ->
                if (tile == null) packageManager.getLaunchIntentForPackage(list[i].second)?.let { safeStart(it) }
                else { prefs.edit().putString(tile.key, list[i].second).apply(); draw() }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun safeStart(intent: Intent) {
        try { startActivity(intent) } catch (e: Exception) {
            Toast.makeText(this, "Couldn't open that on this device. Look for it in Android settings.", Toast.LENGTH_LONG).show()
        }
    }

    private fun setup() {
        val steps = listOf(
            "1. Check your device" to {
                info("A Snapdragon chip with Adreno graphics works best. Other chips are experimental in DroidDeck. Not every game runs, and anti-cheat games often fail.")
            },
            "2. Install your gaming apps" to {
                info("Get DroidDeck only from its official GitHub (Droid-Deck organization). Sign in to Steam inside it. Then assign it to Play Steam here. For VR, install Steam Link on a supported headset and run SteamVR on a PC.")
            },
            "3. Make DeckHome your home app" to { safeStart(Intent(Settings.ACTION_HOME_SETTINGS)) },
            "4. Let games run without battery limits" to {
                safeStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            },
            "5. If games or Linux close by themselves" to {
                info("Enable Developer options (tap Build number 7 times in About phone). On Android 14 or later, turn on “Disable child process restrictions” if your device shows it. This can increase battery use.")
            },
            "Open Developer options" to { safeStart(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
        )
        AlertDialog.Builder(this).setTitle("Setup guide")
            .setItems(steps.map { it.first }.toTypedArray()) { _, i -> steps[i].second() }
            .setNegativeButton("Done", null).show()
    }

    private fun info(message: String) {
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("Back to setup") { _, _ -> setup() }.show()
    }
}
