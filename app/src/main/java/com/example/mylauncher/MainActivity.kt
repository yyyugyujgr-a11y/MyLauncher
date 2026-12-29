// VERSION 31
package com.example.mylauncher

import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.app.WallpaperManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextClock
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

class MainActivity : Activity() {
    class AppItem(val label: String, val icon: Drawable, val pkg: String)

    class Ring(ctx: Context) : View(ctx) {
        var bmp: Bitmap? = null
            set(v) {
                field = v
                invalidate()
            }
        var progress = 0f
            set(v) {
                field = v
                invalidate()
            }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r1 = RectF()
        private val r2 = RectF()

        override fun onDraw(c: Canvas) {
            val s = Math.min(width, height).toFloat()
            val st = s * 0.07f
            r2.set(st / 2, st / 2, s - st / 2, s - st / 2)
            r1.set(st * 1.8f, st * 1.8f, s - st * 1.8f, s - st * 1.8f)
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#33FFFFFF")
            c.drawOval(r1, p)
            val b = bmp
            if (b != null) {
                val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val m = Matrix()
                val sc = Math.max(r1.width() / b.width, r1.height() / b.height)
                m.setScale(sc, sc)
                m.postTranslate(
                    r1.left - (b.width * sc - r1.width()) / 2,
                    r1.top - (b.height * sc - r1.height()) / 2
                )
                sh.setLocalMatrix(m)
                p.shader = sh
                c.drawOval(r1, p)
                p.shader = null
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = st
            p.color = Color.parseColor("#44FFFFFF")
            c.drawOval(r2, p)
            p.color = Color.WHITE
            p.strokeCap = Paint.Cap.ROUND
            c.drawArc(r2, -90f, 360f * progress, false, p)
        }
    }

    class Glass(ctx: Context) : LinearLayout(ctx) {
        var onSwipeUp: (() -> Unit)? = null
        var onSwipeDown: (() -> Unit)? = null
        private var x0 = 0f
        private var y0 = 0f
        private var fired = false

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = e.x
                    y0 = e.y
                    fired = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.y - y0
                    val dx = e.x - x0
                    if (!fired && Math.abs(dy) > 60 && Math.abs(dy) > Math.abs(dx) * 1.5f) {
                        fired = true
                        if (dy < 0) onSwipeUp?.invoke() else onSwipeDown?.invoke()
                        return true
                    }
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            return true
        }
    }

    private class Parser(val s: String) {
        var i = 0

        fun parse(): Double {
            val v = expr()
            skip()
            if (i != s.length) throw RuntimeException()
            return v
        }

        fun skip() {
            while (i < s.length && s[i] == ' ') i++
        }

        fun expr(): Double {
            var v = term()
            while (true) {
                skip()
                val c = if (i < s.length) s[i] else ' '
                if (c == '+') {
                    i++
                    v += term()
                } else if (c == '-') {
                    i++
                    v -= term()
                } else break
            }
            return v
        }

        fun term(): Double {
            var v = factor()
            while (true) {
                skip()
                val c = if (i < s.length) s[i] else ' '
                if (c == '*') {
                    i++
                    v *= factor()
                } else if (c == '/') {
                    i++
                    v /= factor()
                } else break
            }
            return v
        }

        fun factor(): Double {
            skip()
            if (i < s.length && s[i] == '-') {
                i++
                return -factor()
            }
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                skip()
                if (i < s.length && s[i] == ')') i++ else throw RuntimeException()
                return v
            }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (st == i) throw RuntimeException()
            return s.substring(st, i).toDouble()
        }
    }

    private var allApps: List<AppItem> = emptyList()
    private var shown: List<AppItem> = emptyList()
    private lateinit var search: EditText
    private lateinit var pager: HorizontalScrollView
    private lateinit var pagesBox: LinearLayout
    private lateinit var dots: LinearLayout
    private lateinit var calcCard: TextView
    private lateinit var webCard: TextView
    private var sig = ""
    private var ctrl: MediaController? = null
    private var notifBox: LinearLayout? = null
    private var battText: TextView? = null
    private var artView: ImageView? = null
    private var artKey = ""
    private var overlay: FrameLayout? = null
    private var panelList: LinearLayout? = null
    private val badgeViews = ArrayList<Pair<String, TextView>>()
    private var page = 0
    private var pageCount = 1
    private var torchOn = false
    private var torchBtn: TextView? = null

    private lateinit var dock: Glass
    private lateinit var dockBig: LinearLayout
    private lateinit var bigMedia: LinearLayout
    private lateinit var ring: Ring
    private lateinit var dockTitle: TextView
    private lateinit var bigCover: ImageView
    private lateinit var bigTitle: TextView
    private lateinit var bigProg: ProgressBar
    private lateinit var smallRecent: LinearLayout
    private lateinit var bigRecent: LinearLayout
    private lateinit var bigSuggest: LinearLayout
    private lateinit var suggestLabel: TextView
    private var expanded = false
    private var hasMedia = false
    private var curDuration = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updateMedia()
            updateBattery()
            handler.postDelayed(this, 1000)
        }
    }

    private fun pr() = getSharedPreferences("p", Context.MODE_PRIVATE)

    private fun applyImmersive() {
        var f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (pr().getInt("hideNav", 0) == 1) {
            f = f or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        window.decorView.systemUiVisibility = f
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun barSize(name: String): Int {
        val id = resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun notifEnabled(): Boolean {
        val s = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return s != null && s.contains(packageName)
    }

    private fun prefSig(): String {
        val p = pr()
        val keys = arrayOf(
            "cols", "iconDp", "shape", "dim", "bgMode", "bgColor", "notifStyle",
            "notifCount", "musicStyle", "clockOn", "batOn", "musicBg", "recentOn", "glassA", "hideNav"
        )
        val sb = StringBuilder()
        for (k in keys) sb.append(p.all[k]).append(',')
        sb.append(p.getLong("bgStamp", 0L)).append(',').append(p.getString("hidden", ""))
        return sb.toString()
    }

    private fun glassColor(): Int = Color.argb(pr().getInt("glassA", 70), 255, 255, 255)

    private fun glassBg(radius: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(glassColor())
        g.cornerRadius = dp(radius).toFloat()
        g.setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        return g
    }

    private fun cardBg(radius: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(glassColor())
        g.cornerRadius = dp(radius).toFloat()
        return g
    }

    private val slideHandler = Handler(Looper.getMainLooper())
    private var slideRunnable: Runnable? = null

    private fun zoomView(v: View) {
        val an = android.animation.ValueAnimator.ofFloat(1f, 1.1f)
        an.duration = 9500
        an.addUpdateListener {
            val f = it.animatedValue as Float
            v.scaleX = f
            v.scaleY = f
        }
        an.start()
    }

    private fun startSlideshow(outer: FrameLayout) {
        val files = File(filesDir, "bgs").listFiles()
            ?.filter { it.name.endsWith(".jpg") }?.sortedBy { it.name } ?: return
        if (files.isEmpty()) return
        val a = ImageView(this)
        val b = ImageView(this)
        for (v in listOf(a, b)) {
            v.scaleType = ImageView.ScaleType.CENTER_CROP
            outer.addView(v, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        b.alpha = 0f
        a.setImageBitmap(BitmapFactory.decodeFile(files[0].path))
        zoomView(a)
        var idx = 0
        var front = a
        var back = b
        val r = object : Runnable {
            override fun run() {
                if (files.size > 1) {
                    idx = (idx + 1) % files.size
                    val bmp = BitmapFactory.decodeFile(files[idx].path)
                    if (bmp != null) {
                        back.setImageBitmap(bmp)
                        back.scaleX = 1f
                        back.scaleY = 1f
                        back.animate().alpha(1f).setDuration(1500).start()
                        front.animate().alpha(0f).setDuration(1500).start()
                        zoomView(back)
                        val t = front
                        front = back
                        back = t
                    }
                }
                slideHandler.postDelayed(this, 8000)
            }
        }
        slideRunnable = r
        slideHandler.postDelayed(r, 8000)
    }

    override fun onDestroy() {
        super.onDestroy()
        slideRunnable?.let { slideHandler.removeCallbacks(it) }
    }

    private fun setLockWall(bmp: Bitmap) {
        Thread {
            try {
                FileOutputStream(File(filesDir, "lock_preview.jpg")).use {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, it)
                }
                WallpaperManager.getInstance(this).setBitmap(
                    bmp, null, true, WallpaperManager.FLAG_LOCK)
            } catch (e: Exception) {
            }
        }.start()
    }

    private fun setArt(c: MediaController?) {
        if (c == null) {
            if (artKey.isNotEmpty()) {
                artKey = ""
                artView?.visibility = View.GONE
                ring.bmp = null
                bigCover.setImageDrawable(null)
                if (pr().getInt("lockArt", 0) == 1) {
                    Thread { LockDesigner.apply(this, null, null) }.start()
                }
            }
            return
        }
        val md = c.metadata
        val key = (md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "") + "|" + c.packageName
        if (key == artKey) return
        artKey = key
        val bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        ring.bmp = bmp
        bigCover.setImageBitmap(bmp)
        if (bmp == null) {
            artView?.visibility = View.GONE
        } else {
            artView?.setImageBitmap(bmp)
            artView?.visibility = View.VISIBLE
        }
        if (pr().getInt("lockArt", 0) == 1) {
            val lt = listOfNotNull(
                md?.getString(MediaMetadata.METADATA_KEY_TITLE),
                md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ).joinToString(" - ")
            Thread { LockDesigner.apply(this, bmp, lt) }.start()
        }
    }

    private fun closePanel() {
        overlay?.visibility = View.GONE
    }

    private fun togglePanel() {
        val o = overlay ?: return
        if (o.visibility == View.VISIBLE) {
            closePanel()
        } else {
            fillPanel()
            o.visibility = View.VISIBLE
        }
    }

    private fun tile(emoji: String, name: String, action: () -> Unit): LinearLayout {
        val t = LinearLayout(this)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(10), dp(4), dp(8))
        t.background = cardBg(16)
        val e = TextView(this)
        e.text = emoji
        e.textSize = 22f
        e.gravity = Gravity.CENTER
        val n = TextView(this)
        n.text = name
        n.textSize = 11f
        n.setTextColor(Color.WHITE)
        n.gravity = Gravity.CENTER
        n.maxLines = 1
        t.addView(e)
        t.addView(n)
        t.setOnClickListener { action() }
        return t
    }

    private fun openPanelIntent(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: Exception) {
        }
        closePanel()
    }

    private fun addTiles(box: LinearLayout) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val tiles = listOf(
            tile("🔦", "مصباح") { toggleTorch() },
            tile("📶", "إنترنت") { openPanelIntent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) },
            tile("🔵", "بلوتوث") { openPanelIntent(Settings.ACTION_BLUETOOTH_SETTINGS) },
            tile("🔊", "الصوت") { openPanelIntent(Settings.Panel.ACTION_VOLUME) },
            tile("☀", "الشاشة") { openPanelIntent(Settings.ACTION_DISPLAY_SETTINGS) },
            tile("✈", "الطيران") { openPanelIntent(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
        )
        for (t in tiles) {
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(3), 0, dp(3), 0)
            row.addView(t, lp)
        }
        val rp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rp.setMargins(0, 0, 0, dp(10))
        box.addView(row, rp)
    }

    private fun fillPanel() {
        val box = panelList ?: return
        box.removeAllViews()
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(8), dp(4), dp(8), dp(8))
        val ht = TextView(this)
        ht.text = "الإشعارات"
        ht.setTextColor(Color.WHITE)
        ht.textSize = 17f
        ht.setTypeface(null, Typeface.BOLD)
        head.addView(ht, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val clr = TextView(this)
        clr.text = "مسح الكل"
        clr.setTextColor(Color.parseColor("#6FA2FF"))
        clr.textSize = 13f
        clr.setPadding(dp(8), dp(4), dp(8), dp(4))
        clr.setOnClickListener {
            try {
                NotifService.instance?.cancelAllNotifications()
            } catch (e: Exception) {
            }
        }
        head.addView(clr)
        box.addView(head)
        addTiles(box)
        val list = NotifService.items
        if (!notifEnabled() || list.isEmpty()) {
            val e = TextView(this)
            e.text = if (!notifEnabled()) "فعّل صلاحية الإشعارات من ⚙" else "لا توجد إشعارات"
            e.setTextColor(Color.LTGRAY)
            e.textSize = 14f
            e.gravity = Gravity.CENTER
            e.setPadding(dp(8), dp(24), dp(8), dp(24))
            box.addView(e)
            return
        }
        for (n in list.take(20)) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(12), dp(10), dp(8), dp(10))
            row.background = cardBg(16)
            val ic = ImageView(this)
            try {
                ic.setImageDrawable(packageManager.getApplicationIcon(n.pkg))
            } catch (e: Exception) {
            }
            row.addView(ic, LinearLayout.LayoutParams(dp(36), dp(36)))
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(dp(10), 0, dp(10), 0)
            val t1 = TextView(this)
            t1.text = n.title
            t1.setTextColor(Color.WHITE)
            t1.textSize = 14f
            t1.setTypeface(null, Typeface.BOLD)
            t1.maxLines = 1
            t1.ellipsize = TextUtils.TruncateAt.END
            col.addView(t1)
            if (n.text.isNotEmpty()) {
                val t2 = TextView(this)
                t2.text = n.text
                t2.setTextColor(Color.parseColor("#DDDDDD"))
                t2.textSize = 12f
                t2.maxLines = 2
                t2.ellipsize = TextUtils.TruncateAt.END
                col.addView(t2)
            }
            row.addView(col, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val x = TextView(this)
            x.text = "✕"
            x.setTextColor(Color.LTGRAY)
            x.textSize = 16f
            x.setPadding(dp(10), dp(6), dp(10), dp(6))
            x.setOnClickListener {
                try {
                    NotifService.instance?.cancelNotification(n.key)
                } catch (e: Exception) {
                }
            }
            row.addView(x)
            row.setOnClickListener {
                try {
                    n.intent?.send()
                } catch (e: Exception) {
                }
                closePanel()
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 0, 0, dp(6))
            box.addView(row, lp)
        }
    }

    private fun togglePlay() {
        val c = ctrl ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
            c.transportControls.pause()
        } else {
            c.transportControls.play()
        }
    }

    private fun openPlayer() {
        val pkg = ctrl?.packageName ?: return
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) startActivity(i)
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
                        if (dt > 600) openPlayer() else togglePlay()
                    }
                }
            }
            true
        }
    }

    private fun updateMedia() {
        if (!::dock.isInitialized) return
        dock.visibility = if (System.currentTimeMillis() - pr().getLong("barBeat", 0L) < 4000L)
            View.GONE else View.VISIBLE
        var c: MediaController? = null
        if (pr().getInt("musicStyle", 1) != 0 && notifEnabled()) {
            try {
                val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val list = msm.getActiveSessions(ComponentName(this, NotifService::class.java))
                c = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    ?: list.firstOrNull()
            } catch (e: Exception) {
                c = null
            }
        }
        ctrl = c
        setArt(c)
        hasMedia = c != null
        ring.visibility = if (hasMedia) View.VISIBLE else View.GONE
        bigMedia.visibility = if (hasMedia) View.VISIBLE else View.GONE
        if (c == null) {
            dockTitle.text = "اسحب للأعلى ⌃"
            curDuration = 0L
            return
        }
        val t = c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val a = c.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        val text = listOfNotNull(t, a).joinToString(" - ")
        val shownText = if (text.isEmpty()) c.packageName else text
        dockTitle.text = shownText
        bigTitle.text = shownText
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        curDuration = dur
        val ps = c.playbackState
        if (ps != null && dur > 0) {
            var pos = ps.position
            if (ps.state == PlaybackState.STATE_PLAYING) {
                pos += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) *
                    ps.playbackSpeed).toLong()
            }
            val f = (pos.toFloat() / dur).coerceIn(0f, 1f)
            ring.progress = f
            bigProg.progress = (f * 1000).toInt()
        } else {
            ring.progress = 0f
            bigProg.progress = 0
        }
    }

    private fun updateBattery() {
        val tv = battText ?: return
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val chg = st == BatteryManager.BATTERY_STATUS_CHARGING ||
            st == BatteryManager.BATTERY_STATUS_FULL
        if (lvl >= 0 && sc > 0) {
            tv.text = (if (chg) "⚡ " else "🔋 ") + (lvl * 100 / sc) + "%"
        }
    }

    private fun hasUsage(): Boolean {
        return try {
            val ao = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = ao.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    private fun pushRecent(pkg: String) {
        val p = pr()
        val cur = (p.getString("recent", "") ?: "").split(",").filter { it.isNotEmpty() }
        val nw = ArrayList<String>()
        nw.add(pkg)
        for (x in cur) if (x != pkg) nw.add(x)
        p.edit().putString("recent", nw.take(8).joinToString(",")).apply()
    }

    private fun bucket(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 6

    private fun countUse(pkg: String) {
        val k = "u_" + pkg + "_" + bucket()
        val p = pr()
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply()
    }

    private fun suggestions(): List<String> {
        val p = pr()
        val b = bucket()
        return allApps
            .map { Pair(it.pkg, p.getInt("u_" + it.pkg + "_" + b, 0)) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(5)
            .map { it.first }
    }

    private fun launchPkg(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) {
            pushRecent(pkg)
            countUse(pkg)
            startActivity(i)
        }
    }

    private fun recentPkgs(): List<String> {
        val out = ArrayList<String>()
        if (hasUsage()) {
            try {
                val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val now = System.currentTimeMillis()
                val st = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY, now - 3 * 86400000L, now)
                if (st != null) {
                    for (u in st.sortedByDescending { it.lastTimeUsed }) {
                        if (u.lastTimeUsed > 0 && u.packageName != packageName &&
                            !out.contains(u.packageName) &&
                            packageManager.getLaunchIntentForPackage(u.packageName) != null
                        ) out.add(u.packageName)
                        if (out.size >= 8) break
                    }
                }
            } catch (e: Exception) {
            }
        }
        if (out.isEmpty()) {
            for (x in (pr().getString("recent", "") ?: "").split(",")) {
                if (x.isNotEmpty() && x != packageName &&
                    packageManager.getLaunchIntentForPackage(x) != null) out.add(x)
            }
        }
        return out
    }

    private fun addIcon(box: LinearLayout, pkg: String, size: Int) {
        val iv = ImageView(this)
        try {
            iv.setImageDrawable(packageManager.getApplicationIcon(pkg))
        } catch (e: Exception) {
            return
        }
        iv.setOnClickListener { launchPkg(pkg) }
        val lp = LinearLayout.LayoutParams(dp(size), dp(size))
        lp.setMargins(dp(5), 0, dp(5), 0)
        box.addView(iv, lp)
    }

    private fun updateRecents() {
        if (!::dock.isInitialized) return
        smallRecent.removeAllViews()
        bigRecent.removeAllViews()
        bigSuggest.removeAllViews()
        if (pr().getInt("recentOn", 1) == 1) {
            val list = recentPkgs()
            for (pkg in list.take(4)) addIcon(smallRecent, pkg, 36)
            for (pkg in list) addIcon(bigRecent, pkg, 46)
        }
        val sg = suggestions()
        for (pkg in sg) addIcon(bigSuggest, pkg, 46)
        val vis = if (sg.isEmpty()) View.GONE else View.VISIBLE
        suggestLabel.visibility = vis
        (bigSuggest.parent as View).visibility = vis
    }

    private fun setExpanded(v: Boolean) {
        expanded = v
        dockBig.visibility = if (v) View.VISIBLE else View.GONE
        if (v) updateRecents()
    }

    private fun lbl(t: String): TextView {
        val x = TextView(this)
        x.text = t
        x.setTextColor(Color.parseColor("#CCFFFFFF"))
        x.textSize = 12f
        x.setPadding(dp(6), dp(10), dp(6), dp(4))
        return x
    }

    private fun buildDock(outer: FrameLayout, nav: Int) {
        val d = Glass(this)
        d.orientation = LinearLayout.VERTICAL
        d.background = glassBg(28)
        d.setPadding(dp(12), dp(8), dp(12), dp(10))
        d.onSwipeUp = { setExpanded(true) }
        d.onSwipeDown = { setExpanded(false) }
        dock = d

        val handle = View(this)
        val hg = GradientDrawable()
        hg.setColor(Color.parseColor("#88FFFFFF"))
        hg.cornerRadius = dp(2).toFloat()
        handle.background = hg
        val hl = LinearLayout.LayoutParams(dp(40), dp(4))
        hl.gravity = Gravity.CENTER_HORIZONTAL
        hl.setMargins(0, 0, 0, dp(8))
        d.addView(handle, hl)

        val big = LinearLayout(this)
        big.orientation = LinearLayout.VERTICAL
        big.visibility = View.GONE
        dockBig = big

        val bm = LinearLayout(this)
        bm.orientation = LinearLayout.VERTICAL
        bm.gravity = Gravity.CENTER_HORIZONTAL
        bigMedia = bm
        bigCover = ImageView(this)
        bigCover.scaleType = ImageView.ScaleType.CENTER_CROP
        bigCover.setBackgroundColor(Color.parseColor("#33FFFFFF"))
        bigCover.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(22).toFloat())
            }
        }
        bigCover.clipToOutline = true
        coverTouch(bigCover)
        bm.addView(bigCover, LinearLayout.LayoutParams(dp(170), dp(170)))
        bigTitle = TextView(this)
        bigTitle.setTextColor(Color.WHITE)
        bigTitle.textSize = 16f
        bigTitle.maxLines = 2
        bigTitle.gravity = Gravity.CENTER
        val btp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        btp.setMargins(0, dp(10), 0, dp(4))
        bm.addView(bigTitle, btp)
        bigProg = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bigProg.max = 1000
        bigProg.progressTintList = ColorStateList.valueOf(Color.WHITE)
        bigProg.setOnTouchListener { v, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_UP && curDuration > 0 && v.width > 0) {
                val f = (ev.x / v.width).coerceIn(0f, 1f)
                ctrl?.transportControls?.seekTo((f * curDuration).toLong())
            }
            true
        }
        bm.addView(bigProg, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(20)))
        big.addView(bm, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        suggestLabel = lbl("مقترح الآن")
        big.addView(suggestLabel)
        val sh = HorizontalScrollView(this)
        sh.isHorizontalScrollBarEnabled = false
        bigSuggest = LinearLayout(this)
        bigSuggest.orientation = LinearLayout.HORIZONTAL
        sh.addView(bigSuggest)
        big.addView(sh)
        big.addView(lbl("التطبيقات الأخيرة"))
        val rh = HorizontalScrollView(this)
        rh.isHorizontalScrollBarEnabled = false
        bigRecent = LinearLayout(this)
        bigRecent.orientation = LinearLayout.HORIZONTAL
        rh.addView(bigRecent)
        big.addView(rh)
        big.setPadding(0, 0, 0, dp(8))
        d.addView(big)

        val sm = LinearLayout(this)
        sm.orientation = LinearLayout.HORIZONTAL
        sm.gravity = Gravity.CENTER_VERTICAL
        sm.setOnClickListener { setExpanded(!expanded) }
        ring = Ring(this)
        coverTouch(ring)
        sm.addView(ring, LinearLayout.LayoutParams(dp(52), dp(52)))
        dockTitle = TextView(this)
        dockTitle.setTextColor(Color.WHITE)
        dockTitle.textSize = 13f
        dockTitle.maxLines = 1
        dockTitle.ellipsize = TextUtils.TruncateAt.END
        dockTitle.setPadding(dp(10), 0, dp(10), 0)
        sm.addView(dockTitle, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        smallRecent = LinearLayout(this)
        smallRecent.orientation = LinearLayout.HORIZONTAL
        smallRecent.gravity = Gravity.CENTER_VERTICAL
        sm.addView(smallRecent)
        d.addView(sm, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.BOTTOM
        lp.setMargins(dp(10), 0, dp(10), nav + dp(8))
        if (pr().getInt("musicStyle", 1) == 0 && pr().getInt("recentOn", 1) == 0) {
            d.visibility = View.GONE
        }
        outer.addView(d, lp)
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var id: String? = null
            for (x in cm.cameraIdList) {
                val f = cm.getCameraCharacteristics(x).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)
                if (f == true) {
                    id = x
                    break
                }
            }
            if (id != null) {
                torchOn = !torchOn
                cm.setTorchMode(id, torchOn)
                torchBtn?.alpha = if (torchOn) 1f else 0.6f
            }
        } catch (e: Exception) {
        }
    }

    private fun hiddenSet(): MutableSet<String> {
        val s = pr().getString("hidden", "") ?: ""
        return s.split(",").filter { it.isNotEmpty() }.toMutableSet()
    }

    private fun appMenu(item: AppItem) {
        val names = arrayOf("إخفاء من الشاشة", "معلومات التطبيق")
        AlertDialog.Builder(this).setTitle(item.label).setItems(names) { _, w ->
            if (w == 0) {
                val set = hiddenSet()
                set.add(item.pkg)
                pr().edit().putString("hidden", set.joinToString(",")).apply()
                sig = prefSig()
                applyFilter()
            } else {
                val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                i.data = Uri.parse("package:" + item.pkg)
                startActivity(i)
            }
        }.show()
    }

    private fun makeCell(item: AppItem): View {
        val iconDp = pr().getInt("iconDp", 48)
        val shape = pr().getInt("shape", 0)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(0, dp(8), 0, 0)
        val frame = FrameLayout(this)
        val icon = ImageView(this)
        icon.setImageDrawable(item.icon)
        if (shape != 0) {
            icon.scaleType = ImageView.ScaleType.CENTER_CROP
            icon.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    if (shape == 1) {
                        outline.setOval(0, 0, view.width, view.height)
                    } else {
                        outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.28f)
                    }
                }
            }
            icon.clipToOutline = true
        }
        frame.addView(icon, FrameLayout.LayoutParams(dp(iconDp), dp(iconDp)))
        val badge = TextView(this)
        badge.setTextColor(Color.WHITE)
        badge.textSize = 10f
        badge.gravity = Gravity.CENTER
        val bb = GradientDrawable()
        bb.setColor(Color.RED)
        bb.cornerRadius = dp(10).toFloat()
        badge.background = bb
        badge.minWidth = dp(18)
        badge.minHeight = dp(18)
        badge.setPadding(dp(4), 0, dp(4), 0)
        val n = NotifService.counts[item.pkg] ?: 0
        if (n > 0) {
            badge.text = n.toString()
            badge.visibility = View.VISIBLE
        } else {
            badge.visibility = View.GONE
        }
        val bl = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        bl.gravity = Gravity.TOP or Gravity.END
        frame.addView(badge, bl)
        box.addView(frame, LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)))
        val label = TextView(this)
        label.text = item.label
        label.setTextColor(Color.WHITE)
        label.textSize = 11f
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.setPadding(dp(2), dp(4), dp(2), 0)
        label.setShadowLayer(4f, 0f, 0f, Color.BLACK)
        box.addView(label)
        box.setOnClickListener { launchPkg(item.pkg) }
        box.setOnLongClickListener {
            appMenu(item)
            true
        }
        badgeViews.add(Pair(item.pkg, badge))
        return box
    }

    private fun buildDots() {
        dots.removeAllViews()
        if (pageCount <= 1) return
        for (i in 0 until pageCount) {
            val d = View(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(if (i == page) Color.WHITE else Color.parseColor("#66FFFFFF"))
            d.background = g
            val lp = LinearLayout.LayoutParams(dp(7), dp(7))
            lp.setMargins(dp(4), 0, dp(4), 0)
            dots.addView(d, lp)
        }
    }

    private fun goPage(t: Int) {
        page = t
        pager.smoothScrollTo(t * pager.width, 0)
        buildDots()
    }

    private fun buildPages(list: List<AppItem>) {
        if (!::pager.isInitialized) return
        val w = pager.width
        val h = pager.height
        if (w <= 0 || h <= 0) return
        val cols = pr().getInt("cols", 5)
        val iconDp = pr().getInt("iconDp", 48)
        val cellH = dp(iconDp) + dp(42)
        val rows = Math.max(1, h / cellH)
        val perPage = cols * rows
        pagesBox.removeAllViews()
        badgeViews.clear()
        pageCount = Math.max(1, (list.size + perPage - 1) / perPage)
        if (page > pageCount - 1) page = pageCount - 1
        for (pi in 0 until pageCount) {
            val pg = LinearLayout(this)
            pg.orientation = LinearLayout.VERTICAL
            for (r in 0 until rows) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                for (cc in 0 until cols) {
                    val idx = pi * perPage + r * cols + cc
                    if (idx < list.size) {
                        row.addView(makeCell(list[idx]), LinearLayout.LayoutParams(0, cellH, 1f))
                    } else {
                        row.addView(View(this), LinearLayout.LayoutParams(0, cellH, 1f))
                    }
                }
                pg.addView(row, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, cellH))
            }
            pagesBox.addView(pg, LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        buildDots()
        pager.scrollTo(page * w, 0)
    }

    private fun evalMath(q: String): String? {
        if (!Regex("^[0-9+\\-*/(). ]+$").containsMatchIn(q)) return null
        if (!Regex("[0-9]").containsMatchIn(q) || !Regex("[+\\-*/]").containsMatchIn(q)) return null
        return try {
            val r = Parser(q).parse()
            if (r.isNaN() || r.isInfinite()) null
            else if (r == Math.floor(r) && Math.abs(r) < 1e15) r.toLong().toString()
            else r.toString()
        } catch (e: Exception) {
            null
        }
    }

    private fun applyFilter() {
        val q = if (::search.isInitialized) search.text.toString().trim() else ""
        val hidden = hiddenSet()
        val low = q.lowercase()
        shown = if (low.isEmpty()) allApps.filter { !hidden.contains(it.pkg) }
        else allApps.filter { it.label.lowercase().contains(low) }
        if (::calcCard.isInitialized) {
            val m = if (q.isEmpty()) null else evalMath(q)
            calcCard.visibility = if (m != null) View.VISIBLE else View.GONE
            if (m != null) calcCard.text = "= " + m
            webCard.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
            webCard.text = "🔎 بحث في الويب: " + q
        }
        buildPages(shown)
    }

    private fun updateNotifs() {
        val box = notifBox ?: return
        box.removeAllViews()
        val p = pr()
        val style = p.getInt("notifStyle", 3)
        val count = p.getInt("notifCount", 3)
        val list = NotifService.items
        if (style == 0 || list.isEmpty() || !notifEnabled()) {
            box.visibility = View.GONE
            return
        }
        box.visibility = View.VISIBLE
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, 0, 0, dp(6))
        if (style == 1) {
            val n = list[0]
            val tv = TextView(this)
            var s = n.title
            if (n.text.isNotEmpty()) s += " · " + n.text
            if (list.size > 1) s += "   (+" + (list.size - 1) + ")"
            tv.text = s
            tv.setTextColor(Color.WHITE)
            tv.textSize = 13f
            tv.maxLines = 1
            tv.ellipsize = TextUtils.TruncateAt.END
            tv.setPadding(dp(16), dp(10), dp(16), dp(10))
            tv.background = cardBg(20)
            tv.setOnClickListener { togglePanel() }
            box.addView(tv, lp)
        } else if (style == 3) {
            for (n in list.take(count)) {
                val tv = TextView(this)
                tv.text = "• " + n.title + (if (n.text.isNotEmpty()) ": " + n.text else "")
                tv.setTextColor(Color.WHITE)
                tv.textSize = 14f
                tv.maxLines = 2
                tv.ellipsize = TextUtils.TruncateAt.END
                tv.setShadowLayer(6f, 0f, 0f, Color.BLACK)
                tv.setPadding(dp(8), dp(4), dp(8), dp(4))
                tv.setOnClickListener {
                    try {
                        n.intent?.send()
                    } catch (e: Exception) {
                    }
                }
                box.addView(tv, lp)
            }
        } else {
            for (n in list.take(count)) {
                val card = LinearLayout(this)
                card.orientation = LinearLayout.VERTICAL
                card.setPadding(dp(16), dp(10), dp(16), dp(10))
                card.background = cardBg(18)
                val t1 = TextView(this)
                t1.text = n.title
                t1.setTextColor(Color.WHITE)
                t1.textSize = 14f
                t1.setTypeface(null, Typeface.BOLD)
                t1.maxLines = 1
                t1.ellipsize = TextUtils.TruncateAt.END
                val t2 = TextView(this)
                t2.text = n.text
                t2.setTextColor(Color.parseColor("#DDDDDD"))
                t2.textSize = 12f
                t2.maxLines = 2
                t2.ellipsize = TextUtils.TruncateAt.END
                card.addView(t1)
                if (n.text.isNotEmpty()) card.addView(t2)
                card.setOnClickListener {
                    try {
                        n.intent?.send()
                    } catch (e: Exception) {
                    }
                }
                box.addView(card, lp)
            }
        }
    }

    private fun topButton(text: String, action: () -> Unit): TextView {
        val b = TextView(this)
        b.text = text
        b.textSize = 22f
        b.setTextColor(Color.WHITE)
        b.gravity = Gravity.CENTER
        b.setPadding(dp(9), dp(4), dp(5), dp(4))
        b.setOnClickListener { action() }
        return b
    }

    private fun infoCard(): TextView {
        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 15f
        t.setPadding(dp(16), dp(10), dp(16), dp(10))
        t.background = cardBg(18)
        t.visibility = View.GONE
        return t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        applyImmersive()

        val prefs = pr()
        val dim = prefs.getInt("dim", Color.parseColor("#66000000"))
        val bgMode = prefs.getInt("bgMode", 0)
        val bgColor = prefs.getInt("bgColor", Color.BLACK)
        val clockOn = prefs.getInt("clockOn", 0) == 1
        val batOn = prefs.getInt("batOn", 0) == 1
        val nav = if (prefs.getInt("hideNav", 0) == 1) 0 else barSize("navigation_bar_height")
        sig = prefSig()

        val outer = FrameLayout(this)
        if (bgMode == 1) {
            outer.setBackgroundColor(Color.BLACK)
            val f = File(filesDir, "bg.jpg")
            if (f.exists()) {
                val bmp = BitmapFactory.decodeFile(f.path)
                if (bmp != null) {
                    val iv = ImageView(this)
                    iv.scaleType = ImageView.ScaleType.CENTER_CROP
                    iv.setImageBitmap(bmp)
                    outer.addView(iv, FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT))
                }
            }
        } else if (bgMode == 2) {
            outer.setBackgroundColor(bgColor)
        } else if (bgMode == 3) {
            outer.setBackgroundColor(Color.BLACK)
            startSlideshow(outer)
        }

        if (prefs.getInt("musicBg", 0) == 1) {
            val av = ImageView(this)
            av.scaleType = ImageView.ScaleType.CENTER_CROP
            av.setColorFilter(Color.argb(110, 0, 0, 0))
            av.visibility = View.GONE
            outer.addView(av, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            artView = av
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(dim)
        root.setPadding(dp(8), barSize("status_bar_height") + dp(12), dp(8), nav + dp(104))
        outer.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val topRow = LinearLayout(this)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL
        search = EditText(this)
        search.hint = "بحث أو عملية حسابية"
        search.setHintTextColor(Color.LTGRAY)
        search.setTextColor(Color.WHITE)
        search.textSize = 14f
        search.setSingleLine(true)
        search.background = glassBg(24)
        search.setPadding(dp(16), dp(8), dp(16), dp(8))
        topRow.addView(search, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(topButton("🔔") { togglePanel() })
        topRow.addView(topButton("⚙") {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        val tp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        tp.setMargins(dp(8), dp(12), dp(8), dp(8))
        root.addView(topRow, tp)

        if (clockOn || batOn) {
            val info = LinearLayout(this)
            info.orientation = LinearLayout.HORIZONTAL
            info.gravity = Gravity.CENTER_VERTICAL
            info.setPadding(dp(16), dp(8), dp(16), dp(8))
            if (clockOn) {
                val col = LinearLayout(this)
                col.orientation = LinearLayout.VERTICAL
                val tc = TextClock(this)
                tc.format24Hour = "HH:mm"
                tc.format12Hour = "HH:mm"
                tc.textSize = 34f
                tc.setTextColor(Color.WHITE)
                val dc = TextClock(this)
                dc.format24Hour = "EEEE d MMMM"
                dc.format12Hour = "EEEE d MMMM"
                dc.textSize = 13f
                dc.setTextColor(Color.parseColor("#DDDDDD"))
                col.addView(tc)
                col.addView(dc)
                info.addView(col, LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            } else {
                info.addView(View(this), LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            if (batOn) {
                val bt = TextView(this)
                bt.textSize = 16f
                bt.setTextColor(Color.WHITE)
                battText = bt
                info.addView(bt)
            }
            val ip = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            ip.setMargins(dp(8), 0, dp(8), dp(4))
            root.addView(info, ip)
        }

        val nb = LinearLayout(this)
        nb.orientation = LinearLayout.VERTICAL
        nb.visibility = View.GONE
        notifBox = nb
        val nbp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        nbp.setMargins(dp(8), dp(4), dp(8), dp(4))
        root.addView(nb, nbp)

        calcCard = infoCard()
        webCard = infoCard()
        webCard.textSize = 13f
        webCard.setOnClickListener {
            val q = search.text.toString().trim()
            if (q.isNotEmpty()) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
                } catch (e: Exception) {
                }
            }
        }
        val cp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        cp.setMargins(dp(8), dp(2), dp(8), dp(4))
        root.addView(calcCard, cp)
        root.addView(webCard, cp)

        pager = HorizontalScrollView(this)
        pager.isHorizontalScrollBarEnabled = false
        pager.overScrollMode = View.OVER_SCROLL_NEVER
        pager.layoutDirection = View.LAYOUT_DIRECTION_LTR
        pagesBox = LinearLayout(this)
        pagesBox.orientation = LinearLayout.HORIZONTAL
        pager.addView(pagesBox, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(pager, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        var downX = 0f
        var downY = 0f
        var startPage = 0
        pager.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startPage = Math.round(pager.scrollX.toFloat() / Math.max(1, pager.width))
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = ev.rawX - downX
                    var target = startPage
                    if (dx < -dp(60)) target = startPage + 1
                    else if (dx > dp(60)) target = startPage - 1
                    target = target.coerceIn(0, pageCount - 1)
                    v.post { goPage(target) }
                    val dy = ev.rawY - downY
                    if (ev.actionMasked == MotionEvent.ACTION_UP && dy > dp(110) &&
                        dy > Math.abs(dx) * 1.5f) {
                        v.post {
                            if (overlay?.visibility != View.VISIBLE) togglePanel()
                        }
                    }
                }
            }
            false
        }
        pager.setOnScrollChangeListener { _, sx, _, _, _ ->
            val pg = Math.round(sx.toFloat() / Math.max(1, pager.width))
            if (pg != page && pg >= 0 && pg < pageCount) {
                page = pg
                buildDots()
            }
        }
        pager.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob ->
            if (r - l != orr - ol || b - t != ob - ot) pager.post { buildPages(shown) }
        }

        dots = LinearLayout(this)
        dots.orientation = LinearLayout.HORIZONTAL
        dots.gravity = Gravity.CENTER
        dots.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.addView(dots, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(18)))

        buildDock(outer, nav)

        val ov = FrameLayout(this)
        ov.setBackgroundColor(Color.parseColor("#88000000"))
        ov.visibility = View.GONE
        ov.setOnClickListener { closePanel() }
        val pbg = GradientDrawable()
        pbg.setColor(Color.parseColor("#F2181B22"))
        pbg.cornerRadius = dp(22).toFloat()
        val pscroll = android.widget.ScrollView(this)
        pscroll.background = pbg
        pscroll.setPadding(dp(10), dp(10), dp(10), dp(10))
        pscroll.setOnClickListener { }
        val pl = LinearLayout(this)
        pl.orientation = LinearLayout.VERTICAL
        pscroll.addView(pl)
        panelList = pl
        val plp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        plp.setMargins(dp(12), barSize("status_bar_height") + dp(64), dp(12), dp(90))
        ov.addView(pscroll, plp)
        outer.addView(ov, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlay = ov

        setContentView(outer)

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                page = 0
                applyFilter()
            }
        })

        NotifService.onChange = {
            runOnUiThread {
                for (pair in badgeViews) {
                    val n = NotifService.counts[pair.first] ?: 0
                    if (n > 0) {
                        pair.second.text = n.toString()
                        pair.second.visibility = View.VISIBLE
                    } else {
                        pair.second.visibility = View.GONE
                    }
                }
                updateNotifs()
                if (overlay?.visibility == View.VISIBLE) fillPanel()
            }
        }

        if (!notifEnabled() && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        Thread {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = packageManager.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    AppItem(
                        it.loadLabel(packageManager).toString(),
                        it.loadIcon(packageManager),
                        it.activityInfo.packageName
                    )
                }
                .sortedBy { it.label.lowercase() }
            runOnUiThread {
                allApps = list
                applyFilter()
                updateRecents()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        if (sig.isNotEmpty() && sig != prefSig()) {
            recreate()
            return
        }
        if (::search.isInitialized && search.text.isNotEmpty()) search.setText("")
        setExpanded(false)
        updateNotifs()
        updateBattery()
        updateRecents()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        closePanel()
        handler.removeCallbacks(tick)
    }

    override fun onBackPressed() {
        if (expanded) setExpanded(false)
        closePanel()
    }
}

object LockDesigner {
    fun apply(ctx: Context, cover: Bitmap?, title: String?) {
        try {
            val dm = ctx.resources.displayMetrics
            val w = dm.widthPixels
            val h = dm.heightPixels
            val d = dm.density
            val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(result)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val f = File(ctx.filesDir, "lock_base.jpg")
            val base = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            if (base != null) {
                val sc = Math.max(w.toFloat() / base.width, h.toFloat() / base.height)
                val m = Matrix()
                m.setScale(sc, sc)
                m.postTranslate((w - base.width * sc) / 2, (h - base.height * sc) / 2)
                c.drawBitmap(base, m, p)
            } else {
                p.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    Color.parseColor("#0B1B3A"), Color.BLACK, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                p.shader = null
            }
            p.color = Color.argb(80, 0, 0, 0)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            if (cover != null || !title.isNullOrEmpty()) {
                val cardH = 104 * d
                val left = 20 * d
                val top = h - cardH - 150 * d
                val rect = RectF(left, top, w - left, top + cardH)
                p.color = Color.argb(70, 255, 255, 255)
                c.drawRoundRect(rect, 28 * d, 28 * d, p)
                var textLeft = rect.left + 16 * d
                if (cover != null) {
                    val s = 72 * d
                    val cr = RectF(
                        rect.left + 16 * d, rect.top + 16 * d,
                        rect.left + 16 * d + s, rect.top + 16 * d + s)
                    val sh = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    val m2 = Matrix()
                    val sc2 = Math.max(s / cover.width, s / cover.height)
                    m2.setScale(sc2, sc2)
                    m2.postTranslate(
                        cr.left - (cover.width * sc2 - s) / 2,
                        cr.top - (cover.height * sc2 - s) / 2)
                    sh.setLocalMatrix(m2)
                    p.shader = sh
                    c.drawRoundRect(cr, 18 * d, 18 * d, p)
                    p.shader = null
                    textLeft = cr.right + 14 * d
                }
                if (!title.isNullOrEmpty()) {
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
                    tp.color = Color.WHITE
                    tp.textSize = 16 * d
                    val tw = (rect.right - 16 * d - textLeft).toInt()
                    val lay = StaticLayout.Builder.obtain(title, 0, title.length, tp, tw)
                        .setMaxLines(2)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .build()
                    c.save()
                    c.translate(textLeft, rect.top + (cardH - lay.height) / 2)
                    lay.draw(c)
                    c.restore()
                }
            }
            FileOutputStream(File(ctx.filesDir, "lock_preview.jpg")).use {
                result.compress(Bitmap.CompressFormat.JPEG, 85, it)
            }
            WallpaperManager.getInstance(ctx).setBitmap(
                result, null, true, WallpaperManager.FLAG_LOCK)
        } catch (e: Exception) {
        }
    }
}
