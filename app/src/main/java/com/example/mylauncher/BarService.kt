package com.example.mylauncher

import android.accessibilityservice.AccessibilityService
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class BarService : AccessibilityService() {
    private var wm: WindowManager? = null
    private var strip: FrameLayout? = null
    private var capsule: LinearLayout? = null
    private var ring: MainActivity.Ring? = null
    private var titleView: TextView? = null
    private var panel: View? = null
    private var panelShown = false
    private var barAdded = false
    private var lastAlpha = -1
    private var expanded = false
    private var f = 0f
    private var anim: ValueAnimator? = null
    private var winLp: WindowManager.LayoutParams? = null
    private var capBg: GradientDrawable? = null
    private val collapseRun = Runnable { if (!panelShown) setExpanded(false) }
    private var lastKey = "-"
    private var lastProg = -1f
    private var pendingHome: Runnable? = null
    private var lastTapAt = 0L
    private var gameMode = false
    private var revealed = false
    private var lastDown = 0L
    private val gamePkgs = setOf(
        "com.tencent.ig", "com.pubg.imobile", "com.pubg.krmobile",
        "com.vng.pubgmobile", "com.rekoo.pubgm", "com.dts.freefireth",
        "com.dts.freefiremax", "com.activision.callofduty.shooter",
        "com.mobile.legends"
    )
    private val hideRun = Runnable {
        if (!panelShown) {
            revealed = false
            setExpanded(false)
            applyVisibility()
        }
    }
    private val hint = "اسحب للأعلى ⌃"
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
        addEdges()
    }

    override fun onInterrupt() {}

    private var edgeL: View? = null
    private var edgeR: View? = null

    private fun makeEdge(left: Boolean): View {
        val v = View(this)
        var sx = 0f
        var sy = 0f
        var done = false
        v.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = ev.rawX
                    sy = ev.rawY
                    done = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!done) {
                        val dx = if (left) ev.rawX - sx else sx - ev.rawX
                        val dy = Math.abs(ev.rawY - sy)
                        if (dx > dp(40) && dx > dy) {
                            done = true
                            hidePanel()
                            performGlobalAction(GLOBAL_ACTION_BACK)
                        }
                    }
                }
            }
            true
        }
        return v
    }

    private fun addEdges() {
        val w = wm ?: return
        if (edgeL != null) return
        val h = (resources.displayMetrics.heightPixels * 0.7f).toInt()
        for (left in listOf(true, false)) {
            val v = makeEdge(left)
            val l = WindowManager.LayoutParams(
                dp(24),
                h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            )
            l.gravity = (if (left) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
            try {
                w.addView(v, l)
                if (left) edgeL = v else edgeR = v
            } catch (e: Exception) {
            }
        }
    }

    private fun removeEdges() {
        try {
            edgeL?.let { wm?.removeView(it) }
        } catch (e: Exception) {
        }
        try {
            edgeR?.let { wm?.removeView(it) }
        } catch (e: Exception) {
        }
        edgeL = null
        edgeR = null
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(tick)
        hidePanel()
        removeBar()
        removeEdges()
    }

    private fun isGame(pkg: String): Boolean {
        if (pkg in gamePkgs) return true
        val extra = (pr().getString("gamePkgs", "") ?: "").split(",")
        if (pkg in extra) return true
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val cat = packageManager.getApplicationInfo(pkg, 0).category
                return cat == ApplicationInfo.CATEGORY_GAME
            } catch (e: Exception) {
            }
        }
        return false
    }

    private fun setGameMode(on: Boolean) {
        if (on == gameMode) return
        gameMode = on
        revealed = false
        handler.removeCallbacks(hideRun)
        if (on) {
            hidePanel()
            setExpanded(false)
            removeEdges()
        } else {
            addEdges()
        }
        applyVisibility()
    }

    private fun applyVisibility() {
        val s = strip ?: return
        val l = winLp ?: return
        val hidden = gameMode && !revealed
        s.alpha = if (hidden) 0f else 1f
        l.height = if (hidden) dp(14) else dp(48)
        if (barAdded) {
            try {
                wm?.updateViewLayout(s, l)
            } catch (e: Exception) {
            }
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) {
            setGameMode(false)
            return
        }
        if (packageManager.getLaunchIntentForPackage(pkg) == null) return
        setGameMode(isGame(pkg))
        if (panelShown) hidePanel()
    }

    private fun refresh() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val locked = km.isKeyguardLocked || !pm.isInteractive
        if (locked) {
            hidePanel()
            removeEdges()
        } else if (!gameMode) {
            addEdges()
        }
        val on = pr().getInt("barOn", 1) == 1 && !locked
        if (on && !barAdded) addBar()
        else if (!on && barAdded) removeBar()
        if (!barAdded) return
        pr().edit().putLong("barBeat", System.currentTimeMillis()).apply()
        val a = pr().getInt("glassA", 70)
        if (a != lastAlpha) {
            lastAlpha = a
            applyF()
        }
        updateMedia()
    }

    private fun addBar() {
        val w = wm ?: return
        if (strip == null) buildBar()
        val v = strip ?: return
        val l = WindowManager.LayoutParams(
            dp(120),
            dp(48),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        l.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        l.y = dp(pr().getInt("barLift", 4))
        winLp = l
        f = 0f
        expanded = false
        lastAlpha = -1
        try {
            w.addView(v, l)
            barAdded = true
            applyF()
            applyVisibility()
        } catch (e: Exception) {
            barAdded = false
        }
    }

    private fun removeBar() {
        try {
            val v = strip
            if (v != null && barAdded) wm?.removeView(v)
        } catch (e: Exception) {
        }
        barAdded = false
        handler.removeCallbacks(collapseRun)
        pr().edit().putLong("barBeat", 0L).apply()
    }

    private fun setExpanded(on: Boolean) {
        handler.removeCallbacks(collapseRun)
        if (on == expanded) return
        expanded = on
        anim?.cancel()
        val an = ValueAnimator.ofFloat(f, if (on) 1f else 0f)
        an.duration = 170
        an.addUpdateListener { v ->
            f = v.animatedValue as Float
            applyF()
        }
        an.start()
        anim = an
    }

    private fun scheduleCollapse() {
        handler.removeCallbacks(collapseRun)
        handler.postDelayed(collapseRun, 2500)
        if (gameMode && revealed) {
            handler.removeCallbacks(hideRun)
            handler.postDelayed(hideRun, 4000)
        }
    }

    private fun applyF() {
        val l = winLp ?: return
        val s = strip ?: return
        val c = capsule ?: return
        val a = pr().getInt("glassA", 70)
        l.width = dp(120) + ((dp(300) - dp(120)) * f).toInt()
        if (barAdded) {
            try {
                wm?.updateViewLayout(s, l)
            } catch (e: Exception) {
            }
        }
        val cl = c.layoutParams
        cl.height = dp(7) + ((dp(40) - dp(7)) * f).toInt()
        c.layoutParams = cl
        val c0 = Color.argb(215, 235, 238, 245)
        val c1 = Color.argb(Math.min(255, 150 + a), 22, 25, 34)
        val col = ArgbEvaluator().evaluate(f, c0, c1) as Int
        val g = capBg ?: GradientDrawable()
        g.setColor(col)
        g.cornerRadius = dp(22).toFloat()
        g.setStroke(dp(1), Color.argb((60 * f).toInt(), 255, 255, 255))
        capBg = g
        c.background = g
        for (i in 0 until c.childCount) c.getChildAt(i).alpha = f
    }

    private fun onTap() {
        val now = SystemClock.elapsedRealtime()
        val pend = pendingHome
        if (pend != null && now - lastTapAt < 300) {
            handler.removeCallbacks(pend)
            pendingHome = null
            if (panelShown) hidePanel() else showPanel()
            return
        }
        val r = Runnable {
            pendingHome = null
            hidePanel()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        pendingHome = r
        lastTapAt = now
        handler.postDelayed(r, 260)
    }

    private fun buildBar() {
        val box = FrameLayout(this)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR

        val cap = LinearLayout(this)
        cap.orientation = LinearLayout.HORIZONTAL
        cap.gravity = Gravity.CENTER_VERTICAL
        cap.setPadding(dp(10), 0, dp(14), 0)

        val r = MainActivity.Ring(this)
        r.visibility = View.GONE
        val rl = LinearLayout.LayoutParams(dp(30), dp(30))
        rl.setMargins(0, 0, dp(10), 0)
        cap.addView(r, rl)
        ring = r

        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 12f
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(dp(4), 0, dp(4), 0)
        t.text = hint
        cap.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleView = t

        cap.addView(Icon(this, 4), LinearLayout.LayoutParams(dp(24), dp(24)))
        capsule = cap

        val clp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(7))
        clp.gravity = Gravity.CENTER
        box.addView(cap, clp)

        var sx = 0f
        var sy = 0f
        box.setOnTouchListener { _, ev ->
            if (gameMode && !revealed) {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastDown < 400) {
                        lastDown = 0L
                        revealed = true
                        applyVisibility()
                        setExpanded(true)
                        scheduleCollapse()
                    } else {
                        lastDown = now
                    }
                }
                return@setOnTouchListener true
            }
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                sx = ev.rawX
                sy = ev.rawY
                setExpanded(true)
            } else if (ev.actionMasked == MotionEvent.ACTION_UP) {
                scheduleCollapse()
                val dx = ev.rawX - sx
                val dy = ev.rawY - sy
                if (dy < -dp(30) && Math.abs(dy) > Math.abs(dx)) {
                    showPanel()
                } else if (dx > dp(50) && Math.abs(dx) > Math.abs(dy)) {
                    hidePanel()
                    performGlobalAction(GLOBAL_ACTION_BACK)
                } else if (Math.abs(dx) < dp(16) && Math.abs(dy) < dp(16)) {
                    onTap()
                }
            } else if (ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                scheduleCollapse()
            }
            true
        }
        strip = box
    }

    private class Icon(ctx: Context, var kind: Int) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val s = 9f * d
            val path = Path()
            p.color = Color.WHITE
            if (kind == 4) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f * d
                p.strokeCap = Paint.Cap.ROUND
                p.strokeJoin = Paint.Join.ROUND
                path.moveTo(cx - s * 0.7f, cy + s * 0.3f)
                path.lineTo(cx, cy - s * 0.4f)
                path.lineTo(cx + s * 0.7f, cy + s * 0.3f)
                c.drawPath(path, p)
                return
            }
            p.style = Paint.Style.FILL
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

    private fun updateMedia() {
        val c = currentCtrl()
        val r = ring ?: return
        val t = titleView ?: return
        if (c == null) {
            if (lastKey != "") {
                lastKey = ""
                r.visibility = View.GONE
                t.text = hint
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
            t.text = if (title.isEmpty()) hint else title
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

    private fun musicCard(c: MediaController): LinearLayout {
        val md = c.metadata
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, 0, 0, dp(10))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val r = MainActivity.Ring(this)
        r.bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        top.addView(r, LinearLayout.LayoutParams(dp(56), dp(56)))

        val tc = LinearLayout(this)
        tc.orientation = LinearLayout.VERTICAL
        tc.setPadding(dp(12), 0, dp(8), 0)
        val t1 = TextView(this)
        t1.setTextColor(Color.WHITE)
        t1.textSize = 15f
        t1.maxLines = 1
        t1.ellipsize = TextUtils.TruncateAt.END
        t1.text = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: c.packageName
        tc.addView(t1)
        val t2 = TextView(this)
        t2.setTextColor(Color.parseColor("#B3FFFFFF"))
        t2.textSize = 12f
        t2.maxLines = 1
        t2.ellipsize = TextUtils.TruncateAt.END
        t2.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        tc.addView(t2)
        top.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(top)

        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = c.playbackState?.position ?: 0L
        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        pb.max = 1000
        pb.progress = if (dur > 0) ((pos.toFloat() / dur).coerceIn(0f, 1f) * 1000).toInt() else 0
        pb.progressTintList = ColorStateList.valueOf(Color.WHITE)
        val pl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4))
        pl.setMargins(0, dp(10), 0, dp(6))
        col.addView(pb, pl)

        val ctl = LinearLayout(this)
        ctl.orientation = LinearLayout.HORIZONTAL
        ctl.gravity = Gravity.CENTER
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
        ctl.addView(prev, LinearLayout.LayoutParams(dp(56), dp(44)))
        ctl.addView(play, LinearLayout.LayoutParams(dp(56), dp(44)))
        ctl.addView(next, LinearLayout.LayoutParams(dp(56), dp(44)))
        col.addView(ctl)
        return col
    }

    private fun buildPanel(): View {
        val box = FrameLayout(this)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.setPadding(dp(16), 0, dp(16), 0)
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(16), dp(16), dp(16), dp(12))
        val g = GradientDrawable()
        g.setColor(Color.argb(Math.min(255, 120 + pr().getInt("glassA", 70)), 20, 23, 32))
        g.cornerRadius = dp(26).toFloat()
        g.setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        card.background = g

        val c = currentCtrl()
        if (c != null) card.addView(musicCard(c))

        box.addView(card, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_OUTSIDE) hidePanel()
            false
        }
        return box
    }

    private fun showPanel() {
        if (panelShown) return
        if (currentCtrl() == null) return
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
        l.y = dp(pr().getInt("barLift", 4)) + dp(48) + dp(6)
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
        scheduleCollapse()
        p.animate().alpha(0f).translationY(dp(40).toFloat()).setDuration(130)
            .withEndAction {
                try {
                    wm?.removeView(p)
                } catch (e: Exception) {
                }
            }.start()
    }
}
