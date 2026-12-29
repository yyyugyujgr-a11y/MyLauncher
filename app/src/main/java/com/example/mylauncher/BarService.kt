package com.example.mylauncher

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.GestureDetector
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
    private var pill: View? = null
    private var ring: MainActivity.Ring? = null
    private var titleView: TextView? = null
    private var lastKey = "-"
    private var lastProg = -1f
    private var panel: View? = null
    private var panelShown = false
    private var barAdded = false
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

    private fun barH(): Int {
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val h = if (id > 0) resources.getDimensionPixelSize(id) else 0
        return Math.max(h, dp(48))
    }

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
        val a = pr().getInt("glassA", 70)
        if (a != lastAlpha) {
            lastAlpha = a
            val g = GradientDrawable()
            g.setColor(Color.argb(Math.min(255, 150 + a), 14, 16, 24))
            barView?.background = g
        }
        updateMedia()
    }

    private fun updateMedia() {
        val c = currentCtrl()
        val r = ring ?: return
        val t = titleView ?: return
        if (c == null) {
            if (lastKey != "") {
                lastKey = ""
                r.visibility = View.GONE
                t.text = "اسحب للأعلى أو اضغط مرتين"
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
            t.text = if (title.isEmpty()) "اسحب للأعلى أو اضغط مرتين" else title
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

    private fun addBar() {
        val w = wm ?: return
        if (barView == null) buildBar()
        val v = barView ?: return
        val l = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        l.gravity = Gravity.BOTTOM
        l.y = 0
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

    private fun grow(on: Boolean) {
        val p = pill ?: return
        p.animate()
            .scaleX(if (on) 1.3f else 1f)
            .scaleY(if (on) 1.8f else 1f)
            .setDuration(120)
            .start()
    }

    private fun buildBar() {
        val box = FrameLayout(this)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(14), 0, dp(14), 0)

        val left = LinearLayout(this)
        left.orientation = LinearLayout.HORIZONTAL
        left.gravity = Gravity.CENTER_VERTICAL
        val r = MainActivity.Ring(this)
        r.visibility = View.GONE
        val rl = LinearLayout.LayoutParams(dp(32), dp(32))
        rl.setMargins(0, 0, dp(8), 0)
        left.addView(r, rl)
        ring = r
        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 11f
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.text = "اسحب للأعلى أو اضغط مرتين"
        left.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleView = t
        row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        val p = View(this)
        val g = GradientDrawable()
        g.setColor(Color.parseColor("#E6EBF2"))
        g.cornerRadius = dp(3).toFloat()
        p.background = g
        val plp = LinearLayout.LayoutParams(dp(90), dp(5))
        row.addView(p, plp)
        pill = p

        row.addView(View(this), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        box.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barH()))
        val line = View(this)
        line.setBackgroundColor(Color.parseColor("#22FFFFFF"))
        val ll = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        ll.gravity = Gravity.TOP
        box.addView(line, ll)

        val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                hidePanel()
                performGlobalAction(GLOBAL_ACTION_HOME)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (panelShown) hidePanel() else showPanel()
                return true
            }
        })
        var sx = 0f
        var sy = 0f
        box.setOnTouchListener { _, ev ->
            gd.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                sx = ev.rawX
                sy = ev.rawY
                grow(true)
            } else if (ev.actionMasked == MotionEvent.ACTION_UP) {
                grow(false)
                val dx = ev.rawX - sx
                val dy = ev.rawY - sy
                if (dy < -dp(30) && Math.abs(dy) > Math.abs(dx)) {
                    showPanel()
                } else if (dx > dp(40) && Math.abs(dx) > Math.abs(dy)) {
                    hidePanel()
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            } else if (ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                grow(false)
            }
            true
        }
        barView = box
    }

    private class Icon(ctx: Context, var kind: Int) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val s = 9f * d
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            val path = Path()
            if (kind == 0) {
                c.drawRect(cx - s, cy - s, cx - s + 2.5f * d, cy + s, p)
                path.moveTo(cx + s, cy - s)
                path.lineTo(cx - s + 4f * d, cy)
                path.lineTo(cx + s, cy + s)
                path.close()
                c.drawPath(path, p)
            } else if (kind == 1) {
                c.drawRect(cx + s - 2.5f * d, cy - s, cx + s, cy + s, p)
                path.moveTo(cx - s, cy - s)
                path.lineTo(cx + s - 4f * d, cy)
                path.lineTo(cx - s, cy + s)
                path.close()
                c.drawPath(path, p)
            } else if (kind == 2) {
                path.moveTo(cx - s * 0.7f, cy - s)
                path.lineTo(cx + s, cy)
                path.lineTo(cx - s * 0.7f, cy + s)
                path.close()
                c.drawPath(path, p)
            } else {
                c.drawRect(cx - s * 0.7f, cy - s, cx - s * 0.2f, cy + s, p)
                c.drawRect(cx + s * 0.2f, cy - s, cx + s * 0.7f, cy + s, p)
            }
        }
    }

    private fun currentCtrl(): MediaController? {
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val list = msm.getActiveSessions(ComponentName(this, NotifService::class.java))
            return list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: list.firstOrNull()
        } catch (e: Exception) {
            return null
        }
    }

    private fun musicRow(c: MediaController): LinearLayout {
        val md = c.metadata
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, 0, 0, dp(12))

        val r = MainActivity.Ring(this)
        r.bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = c.playbackState?.position ?: 0L
        r.progress = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        row.addView(r, LinearLayout.LayoutParams(dp(46), dp(46)))

        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 13f
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(dp(10), 0, dp(10), 0)
        t.text = listOfNotNull(
            md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        ).joinToString(" - ")
        row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        val prev = Icon(this, 0)
        val play = Icon(this, if (playing) 3 else 2)
        val next = Icon(this, 1)
        prev.setOnClickListener { c.transportControls.skipToPrevious() }
        next.setOnClickListener { c.transportControls.skipToNext() }
        play.setOnClickListener {
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
                c.transportControls.pause()
                play.kind = 2
            } else {
                c.transportControls.play()
                play.kind = 3
            }
            play.invalidate()
        }
        row.addView(prev, LinearLayout.LayoutParams(dp(44), dp(44)))
        row.addView(play, LinearLayout.LayoutParams(dp(44), dp(44)))
        row.addView(next, LinearLayout.LayoutParams(dp(44), dp(44)))
        return row
    }

    private fun appsRow(): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        val s = pr().getString("recent", "") ?: ""
        var n = 0
        for (pkg in s.split(",")) {
            if (pkg.isEmpty() || pkg == packageName) continue
            var icon: Drawable? = null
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
        return row
    }

    private fun buildPanel(): View {
        val box = FrameLayout(this)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.setPadding(dp(12), 0, dp(12), 0)
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(14), dp(14), dp(12))
        val g = GradientDrawable()
        g.setColor(Color.argb(Math.min(255, 110 + pr().getInt("glassA", 70)), 22, 25, 34))
        g.cornerRadius = dp(24).toFloat()
        g.setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        card.background = g

        val c = currentCtrl()
        if (c != null) card.addView(musicRow(c))
        card.addView(appsRow())

        val flp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        box.addView(card, flp)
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
        l.y = barH() + dp(8)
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
}
