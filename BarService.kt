package com.example.mylauncher

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class BarService : AccessibilityService() {
    private var wm: WindowManager? = null
    private var holder: FrameLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var barBg: LinearLayout? = null
    private var ring: MainActivity.Ring? = null
    private var titleView: TextView? = null
    private var recentBox: LinearLayout? = null
    private var ctrl: MediaController? = null
    private var added = false
    private var homeFg = true
    private var recentSig = "x"
    private var artKey = ""
    private var lastAlpha = -1
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            try {
                refresh()
            } catch (e: Exception) {
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun pr() = getSharedPreferences("p", Context.MODE_PRIVATE)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(tick)
        removeBar()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) {
            homeFg = true
            return
        }
        if (packageManager.getLaunchIntentForPackage(pkg) == null) return
        homeFg = false
        push(pkg)
    }

    private fun push(pkg: String) {
        val p = pr()
        val cur = (p.getString("recent", "") ?: "").split(",").filter { it.isNotEmpty() }
        if (cur.isNotEmpty() && cur[0] == pkg) return
        val nw = ArrayList<String>()
        nw.add(pkg)
        for (x in cur) if (x != pkg) nw.add(x)
        p.edit().putString("recent", nw.take(8).joinToString(",")).apply()
    }

    private fun refresh() {
        val on = pr().getInt("barOn", 0) == 1
        val show = on && !homeFg
        if (show && !added) addBar()
        else if (!show && added) removeBar()
        if (!added) return
        val l = lp
        val h = holder
        if (l != null && h != null) {
            val y = dp(pr().getInt("barLift", 52))
            if (l.y != y) {
                l.y = y
                wm?.updateViewLayout(h, l)
            }
        }
        val a = pr().getInt("glassA", 70)
        if (a != lastAlpha) {
            lastAlpha = a
            val g = GradientDrawable()
            g.setColor(Color.argb(Math.min(255, 60 + a), 25, 28, 38))
            g.cornerRadius = dp(26).toFloat()
            g.setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            barBg?.background = g
        }
        updateMedia()
        updateRecents()
    }

    private fun addBar() {
        val w = wm ?: return
        if (holder == null) buildBar()
        val h = holder ?: return
        val l = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        l.gravity = Gravity.BOTTOM
        l.y = dp(pr().getInt("barLift", 52))
        lp = l
        lastAlpha = -1
        try {
            w.addView(h, l)
            added = true
        } catch (e: Exception) {
            added = false
        }
    }

    private fun removeBar() {
        try {
            val h = holder
            if (h != null && added) wm?.removeView(h)
        } catch (e: Exception) {
        }
        added = false
    }

    private fun togglePlay() {
        val c = ctrl ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
            c.transportControls.pause()
        } else {
            c.transportControls.play()
        }
    }

    private fun coverTouch(v: View) {
        var x0 = 0f
        var y0 = 0f
        var t0 = 0L
        v.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.x
                    y0 = ev.y
                    t0 = SystemClock.elapsedRealtime()
                }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - x0
                    val dy = ev.y - y0
                    val dt = SystemClock.elapsedRealtime() - t0
                    if (Math.abs(dx) > dp(40) && Math.abs(dx) > Math.abs(dy)) {
                        if (dx < 0) ctrl?.transportControls?.skipToNext()
                        else ctrl?.transportControls?.skipToPrevious()
                    } else if (Math.abs(dx) < dp(12) && Math.abs(dy) < dp(12)) {
                        if (dt > 600) {
                            val pkg = ctrl?.packageName
                            if (pkg != null) {
                                val i = packageManager.getLaunchIntentForPackage(pkg)
                                if (i != null) {
                                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    startActivity(i)
                                }
                            }
                        } else {
                            togglePlay()
                        }
                    }
                }
            }
            true
        }
    }

    private fun pillTouch(v: View) {
        var x0 = 0f
        var y0 = 0f
        v.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.x
                    y0 = ev.y
                }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - x0
                    val dy = ev.y - y0
                    if (dy < -dp(24) && Math.abs(dy) > Math.abs(dx)) {
                        performGlobalAction(GLOBAL_ACTION_RECENTS)
                    } else if (dx > dp(24) && Math.abs(dx) > Math.abs(dy)) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    } else if (dx < -dp(24) && Math.abs(dx) > Math.abs(dy)) {
                        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                    } else if (Math.abs(dx) < dp(12) && Math.abs(dy) < dp(12)) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                }
            }
            true
        }
    }

    private fun buildBar() {
        val box = FrameLayout(this)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.setPadding(dp(12), 0, dp(12), 0)
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(10), dp(8), dp(10), dp(8))
        barBg = bar

        val r = MainActivity.Ring(this)
        coverTouch(r)
        bar.addView(r, LinearLayout.LayoutParams(dp(44), dp(44)))
        ring = r

        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 12f
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(dp(8), 0, dp(8), 0)
        bar.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleView = t

        val rb = LinearLayout(this)
        rb.orientation = LinearLayout.HORIZONTAL
        rb.gravity = Gravity.CENTER_VERTICAL
        bar.addView(rb)
        recentBox = rb

        val pill = FrameLayout(this)
        val inner = View(this)
        val ig = GradientDrawable()
        ig.setColor(Color.parseColor("#CCFFFFFF"))
        ig.cornerRadius = dp(3).toFloat()
        inner.background = ig
        val ilp = FrameLayout.LayoutParams(dp(36), dp(5))
        ilp.gravity = Gravity.CENTER
        pill.addView(inner, ilp)
        pillTouch(pill)
        val plp = LinearLayout.LayoutParams(dp(70), dp(40))
        plp.setMargins(dp(6), 0, 0, 0)
        bar.addView(pill, plp)

        box.addView(bar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        holder = box
    }

    private fun updateMedia() {
        var c: MediaController? = null
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val list = msm.getActiveSessions(ComponentName(this, NotifService::class.java))
            c = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: list.firstOrNull()
        } catch (e: Exception) {
            c = null
        }
        ctrl = c
        val r = ring ?: return
        val t = titleView ?: return
        if (c == null) {
            r.visibility = View.GONE
            t.text = ""
            artKey = ""
            return
        }
        r.visibility = View.VISIBLE
        val md = c.metadata
        val key = (md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "") + "|" + c.packageName
        if (key != artKey) {
            artKey = key
            r.bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        }
        t.text = listOfNotNull(
            md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        ).joinToString(" - ")
        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val ps = c.playbackState
        if (ps != null && dur > 0) {
            var pos = ps.position
            if (ps.state == PlaybackState.STATE_PLAYING) {
                pos += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) *
                    ps.playbackSpeed).toLong()
            }
            r.progress = (pos.toFloat() / dur).coerceIn(0f, 1f)
        } else {
            r.progress = 0f
        }
    }

    private fun updateRecents() {
        val s = pr().getString("recent", "") ?: ""
        if (s == recentSig) return
        recentSig = s
        val rb = recentBox ?: return
        rb.removeAllViews()
        var n = 0
        for (pkg in s.split(",")) {
            if (pkg.isEmpty() || pkg == packageName) continue
            val iv = ImageView(this)
            try {
                iv.setImageDrawable(packageManager.getApplicationIcon(pkg))
            } catch (e: Exception) {
                continue
            }
            iv.setOnClickListener {
                val i = packageManager.getLaunchIntentForPackage(pkg)
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                }
            }
            val l = LinearLayout.LayoutParams(dp(32), dp(32))
            l.setMargins(dp(4), 0, dp(4), 0)
            rb.addView(iv, l)
            n++
            if (n >= 3) break
        }
    }
}
