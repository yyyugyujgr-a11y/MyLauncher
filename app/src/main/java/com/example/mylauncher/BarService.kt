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
    private var barView: FrameLayout? = null
    private var barLp: WindowManager.LayoutParams? = null
    private var barBg: LinearLayout? = null
    private var ring: MainActivity.Ring? = null
    private var titleView: TextView? = null
    private var panel: View? = null
    private var panelShown = false
    private var barAdded = false
    private var ctrl: MediaController? = null
    private var lastAlpha = -1
    private var lastKey = "-"
    private var lastProg = -1f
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
        hidePanel()
        removeBar()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (packageManager.getLaunchIntentForPackage(pkg) == null) return
        push(pkg)
        if (panelShown) hidePanel()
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
        val on = pr().getInt("barOn", 1) == 1
        if (on && !barAdded) addBar()
        else if (!on && barAdded) removeBar()
        if (!barAdded) return
        val l = barLp
        val v = barView
        if (l != null && v != null) {
            val y = dp(pr().getInt("barLift", 52))
            if (l.y != y) {
                l.y = y
                wm?.updateViewLayout(v, l)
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
    }

    private fun addBar() {
        val w = wm ?: return
        if (barView == null) buildBar()
        val v = barView ?: return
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
        barLp = l
        lastAlpha = -1
        try {
            w.addView(v, l)
            barAdded = true
        } catch (e: Exception) {
            barAdded = false
        }
    }

    private fun removeBar() {
        try {
            val v = barView
            if (v != null && barAdded) wm?.removeView(v)
        } catch (e: Exception) {
        }
        barAdded = false
    }

    private fun togglePlay() {
        val c = ctrl ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
            c.transportControls.pause()
        } else {
            c.transportControls.play()
        }
    }

    private fun attachGestures(v: View) {
        var sx = 0f
        var sy = 0f
        v.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                sx = ev.rawX
                sy = ev.rawY
            } else if (ev.actionMasked == MotionEvent.ACTION_UP) {
                val dx = ev.rawX - sx
                val dy = ev.rawY - sy
                val t = dp(24)
                if (Math.abs(dy) > t && Math.abs(dy) > Math.abs(dx)) {
                    if (dy < 0) showPanel() else hidePanel()
                } else if (Math.abs(dx) > t) {
                    hidePanel()
                    if (dx > 0) performGlobalAction(GLOBAL_ACTION_BACK)
                    else performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                } else {
                    hidePanel()
                    performGlobalAction(GLOBAL_ACTION_HOME)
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
        attachGestures(bar)
        barBg = bar

        val r = MainActivity.Ring(this)
        r.setOnClickListener { togglePlay() }
        r.visibility = View.GONE
        bar.addView(r, LinearLayout.LayoutParams(dp(44), dp(44)))
        ring = r

        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 12f
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(dp(8), dp(8), dp(8), dp(8))
        t.text = "اسحب للأعلى لعرض التطبيقات"
        attachGestures(t)
        bar.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleView = t

        val pill = FrameLayout(this)
        val inner = View(this)
        val ig = GradientDrawable()
        ig.setColor(Color.parseColor("#CCFFFFFF"))
        ig.cornerRadius = dp(3).toFloat()
        inner.background = ig
        val ilp = FrameLayout.LayoutParams(dp(36), dp(5))
        ilp.gravity = Gravity.CENTER
        pill.addView(inner, ilp)
        attachGestures(pill)
        val plp = LinearLayout.LayoutParams(dp(70), dp(40))
        plp.setMargins(dp(6), 0, 0, 0)
        bar.addView(pill, plp)

        box.addView(bar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        barView = box
    }

    private fun buildPanel(): View {
        val box = FrameLayout(this)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.setPadding(dp(12), 0, dp(12), 0)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.setPadding(dp(10), dp(12), dp(10), dp(12))
        val g = GradientDrawable()
        g.setColor(Color.argb(Math.min(255, 90 + pr().getInt("glassA", 70)), 25, 28, 38))
        g.cornerRadius = dp(26).toFloat()
        g.setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        row.background = g

        val s = pr().getString("recent", "") ?: ""
        var n = 0
        for (pkg in s.split(",")) {
            if (pkg.isEmpty() || pkg == packageName) continue
            var icon: android.graphics.drawable.Drawable? = null
            var label = ""
            try {
                icon = packageManager.getApplicationIcon(pkg)
                label = packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
            }
            if (icon == null) continue
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER_HORIZONTAL
            val iv = ImageView(this)
            iv.setImageDrawable(icon)
            item.addView(iv, LinearLayout.LayoutParams(dp(48), dp(48)))
            val tv = TextView(this)
            tv.setTextColor(Color.WHITE)
            tv.textSize = 10f
            tv.maxLines = 1
            tv.gravity = Gravity.CENTER
            tv.ellipsize = TextUtils.TruncateAt.END
            tv.text = label
            item.addView(tv, LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT))
            item.setOnClickListener {
                val i = packageManager.getLaunchIntentForPackage(pkg)
                hidePanel()
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                }
            }
            val lp = LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(2), 0, dp(2), 0)
            row.addView(item, lp)
            n++
            if (n >= 5) break
        }
        if (n == 0) {
            val tv = TextView(this)
            tv.setTextColor(Color.WHITE)
            tv.textSize = 13f
            tv.text = "لا توجد تطبيقات حديثة"
            row.addView(tv)
        }
        val flp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        flp.gravity = Gravity.CENTER_HORIZONTAL
        box.addView(row, flp)
        box.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_OUTSIDE) hidePanel()
            false
        }
        return box
    }

    private fun showPanel() {
        if (panelShown) return
        val w = wm ?: return
        val p = buildPanel()
        val l = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        )
        l.gravity = Gravity.BOTTOM
        l.y = dp(pr().getInt("barLift", 52)) + dp(72)
        try {
            w.addView(p, l)
            panel = p
            panelShown = true
            p.alpha = 0f
            p.translationY = dp(40).toFloat()
            p.animate().alpha(1f).translationY(0f).setDuration(160).start()
        } catch (e: Exception) {
            panelShown = false
        }
    }

    private fun hidePanel() {
        val p = panel ?: return
        if (!panelShown) return
        panelShown = false
        panel = null
        p.animate().alpha(0f).translationY(dp(40).toFloat()).setDuration(130)
            .withEndAction {
                try {
                    wm?.removeView(p)
                } catch (e: Exception) {
                }
            }.start()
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
            if (lastKey != "") {
                lastKey = ""
                r.visibility = View.GONE
                t.text = "اسحب للأعلى لعرض التطبيقات"
            }
            return
        }
        r.visibility = View.VISIBLE
        val md = c.metadata
        val title = listOfNotNull(
            md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        ).joinToString(" - ")
        val key = title + "|" + c.packageName
        if (key != lastKey) {
            lastKey = key
            r.bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            t.text = if (title.isEmpty()) "اسحب للأعلى لعرض التطبيقات" else title
            r.invalidate()
        }
        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val ps = c.playbackState
        var prog = 0f
        if (ps != null && dur > 0) {
            var pos = ps.position
            if (ps.state == PlaybackState.STATE_PLAYING) {
                pos += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) *
                    ps.playbackSpeed).toLong()
            }
            prog = (pos.toFloat() / dur).coerceIn(0f, 1f)
        }
        if (Math.abs(prog - lastProg) > 0.002f) {
            lastProg = prog
            r.progress = prog
            r.invalidate()
        }
    }
}
