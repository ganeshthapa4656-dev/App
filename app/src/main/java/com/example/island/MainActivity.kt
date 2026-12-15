package com.example.island

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private lateinit var status: TextView
    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(20), d(56), d(20), d(24))
        }
        col.addView(TextView(this).apply { text = "Island"; textSize = 28f })
        status = TextView(this).apply { textSize = 14f; setPadding(0, d(8), 0, d(16)) }
        col.addView(status)

        fun button(label: String, onClick: () -> Unit) {
            col.addView(Button(this).apply { text = label; setOnClickListener { onClick() } })
        }

        button("1. Allow display over other apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button("2. Allow notification access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button("3. Allow phone state (for calls)") {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        button("Start Island") {
            startForegroundService(Intent(this, IslandService::class.java))
            col.postDelayed({ refresh() }, 500)
        }
        button("Stop Island") {
            stopService(Intent(this, IslandService::class.java))
            col.postDelayed({ refresh() }, 500)
        }
        button("Test notification") {
            IslandService.instance?.show("Island", "This is a test notification", null, 3500)
        }

        fun slider(label: String, key: String, max: Int, def: Int) {
            val tv = TextView(this).apply { setPadding(0, d(16), 0, 0) }
            fun upd(v: Int) { tv.text = "$label: $v dp" }
            val cur = prefs.getInt(key, def)
            upd(cur)
            col.addView(tv)
            col.addView(SeekBar(this).apply {
                this.max = max
                progress = cur
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                        upd(p)
                        prefs.edit().putInt(key, p).apply()
                        IslandService.instance?.applyConfig()
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
            })
        }
        slider("Idle pill size (match your camera hole)", "size", 48, 28)
        slider("Vertical position", "y", 40, 2)

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() { super.onResume(); refresh() }
    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(c, p, r); refresh()
    }

    private fun refresh() {
        val overlay = Settings.canDrawOverlays(this)
        val listener = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        val phone = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val running = IslandService.instance != null
        fun m(b: Boolean) = if (b) "✅" else "❌"
        status.text = "${m(overlay)} Overlay permission\n${m(listener)} Notification access\n" +
            "${m(phone)} Phone state\n${m(running)} Island running\n\n" +
            "After granting phone state, tap Stop then Start so call detection registers."
    }
}
