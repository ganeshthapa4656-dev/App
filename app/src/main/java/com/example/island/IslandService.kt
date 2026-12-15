package com.example.island

import android.animation.ValueAnimator
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class IslandService : Service() {

    companion object {
        @Volatile var instance: IslandService? = null
    }

    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var pill: LinearLayout
    private lateinit var icon: ImageView
    private lateinit var textBox: LinearLayout
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var lp: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private val collapseRunnable = Runnable { collapse() }
    private var anim: ValueAnimator? = null
    private var attached = false
    private var expanded = false
    private var sticky = false          // true while a call is ringing / active
    private var callCb: TelephonyCallback? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("cfg", MODE_PRIVATE)
    private fun idleSize() = dp(prefs().getInt("size", 28))
    private fun yOff() = dp(prefs().getInt("y", 2))

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onCreate() {
        super.onCreate()
        instance = this
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        buildView()
        registerCalls()
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        anim?.cancel()
        if (attached) wm.removeView(root)
        attached = false
        val tm = getSystemService(TelephonyManager::class.java)
        callCb?.let { tm.unregisterTelephonyCallback(it) }
        super.onDestroy()
    }

    private fun startAsForeground() {
        val ch = "island"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ch, "Island", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, ch)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Island is running")
            .build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun buildView() {
        root = FrameLayout(this)

        pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(16), 0)
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = 1000f
            }
            setOnClickListener { if (expanded && !sticky) collapse() }
        }

        icon = ImageView(this).apply { visibility = View.GONE }
        pill.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))

        title = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 14f
            setTypeface(null, Typeface.BOLD)
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
        }
        body = TextView(this).apply {
            setTextColor(0xFFAAAAAA.toInt()); textSize = 12f
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
        }
        textBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(title); addView(body)
        }
        pill.addView(textBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(10)
        })

        val s = idleSize()
        root.addView(pill, FrameLayout.LayoutParams(s, s, Gravity.CENTER_HORIZONTAL or Gravity.TOP))

        lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = yOff()
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        wm.addView(root, lp)
        attached = true
    }

    private fun registerCalls() {
        if (checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        val cb = CallCb()
        getSystemService(TelephonyManager::class.java).registerTelephonyCallback(mainExecutor, cb)
        callCb = cb
    }

    private inner class CallCb : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            when (state) {
                TelephonyManager.CALL_STATE_RINGING -> { sticky = true; show("Incoming call", "Ringing…", null, 0, true) }
                TelephonyManager.CALL_STATE_OFFHOOK -> { sticky = true; show("On call", "Call in progress", null, 0, true) }
                else -> { sticky = false; collapse() }
            }
        }
    }

    fun show(t: String, b: String, ic: Drawable?, ms: Long, persist: Boolean = false) {
        handler.post {
            if (!attached) return@post
            if (sticky && !persist) return@post
            handler.removeCallbacks(collapseRunnable)
            title.text = t
            body.text = b
            body.visibility = if (b.isEmpty()) View.GONE else View.VISIBLE
            if (ic != null) { icon.setImageDrawable(ic); icon.visibility = View.VISIBLE }
            else icon.visibility = View.GONE
            textBox.visibility = View.VISIBLE
            val maxW = resources.displayMetrics.widthPixels - dp(24)
            animateTo(minOf(dp(340), maxW), dp(64))
            expanded = true
            if (!persist) handler.postDelayed(collapseRunnable, ms)
        }
    }

    fun collapse() {
        handler.post {
            if (!attached) return@post
            handler.removeCallbacks(collapseRunnable)
            textBox.visibility = View.GONE
            icon.visibility = View.GONE
            animateTo(idleSize(), idleSize())
            expanded = false
        }
    }

    fun applyConfig() {
        handler.post {
            if (!attached) return@post
            lp.y = yOff()
            wm.updateViewLayout(root, lp)
            if (!expanded) {
                val p = pill.layoutParams
                p.width = idleSize(); p.height = idleSize()
                pill.layoutParams = p
            }
        }
    }

    private fun animateTo(tw: Int, th: Int) {
        anim?.cancel()
        val sw = pill.layoutParams.width
        val sh = pill.layoutParams.height
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380
            interpolator = OvershootInterpolator(0.9f)
            addUpdateListener {
                val f = it.animatedValue as Float
                val p = pill.layoutParams
                p.width = (sw + (tw - sw) * f).toInt().coerceAtLeast(idleSize())
                p.height = (sh + (th - sh) * f).toInt().coerceAtLeast(idleSize())
                pill.layoutParams = p
            }
            start()
        }
    }
}
