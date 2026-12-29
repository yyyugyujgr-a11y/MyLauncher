// VERSION 17
package com.example.mylauncher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    class AppItem(val label: String, val icon: Drawable, val pkg: String)
    class Holder(val icon: ImageView, val label: TextView, val badge: TextView)

    private var allApps: List<AppItem> = emptyList()
    private var apps: List<AppItem> = emptyList()
    private lateinit var search: EditText
    private var adapterRef: BaseAdapter? = null
    private var sig = ""

    private lateinit var mediaBar: LinearLayout
    private lateinit var mediaTitle: TextView
    private var ctrl: MediaController? = null
    private var notifBox: LinearLayout? = null
    private var battText: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updateMedia()
            updateBattery()
            handler.postDelayed(this, 1500)
        }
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
        val p = getSharedPreferences("p", Context.MODE_PRIVATE)
        return "" + p.getInt("cols", 5) + "," + p.getInt("iconDp", 48) + "," +
            p.getInt("shape", 0) + "," + p.getInt("dim", Color.parseColor("#66000000")) + "," +
            p.getInt("bgMode", 0) + "," + p.getInt("bgColor", Color.BLACK) + "," +
            p.getLong("bgStamp", 0L) + "," + p.getInt("notifStyle", 1) + "," +
            p.getInt("notifCount", 3) + "," + p.getInt("musicStyle", 1) + "," +
            p.getInt("clockOn", 0) + "," + p.getInt("batOn", 0)
    }

    private fun updateMedia() {
        if (!::mediaBar.isInitialized) return
        if (!notifEnabled()) {
            mediaBar.visibility = View.GONE
            return
        }
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val list = msm.getActiveSessions(ComponentName(this, NotifService::class.java))
            val c = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: list.firstOrNull()
            ctrl = c
            if (c == null) {
                mediaBar.visibility = View.GONE
            } else {
                val t = c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                val a = c.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                val text = listOfNotNull(t, a).joinToString(" - ")
                mediaTitle.text = if (text.isEmpty()) c.packageName else text
                mediaBar.visibility = View.VISIBLE
            }
        } catch (e: Exception) {
            mediaBar.visibility = View.GONE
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

    private fun cardBg(radius: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(Color.parseColor("#44FFFFFF"))
        g.cornerRadius = dp(radius).toFloat()
        return g
    }

    private fun updateNotifs() {
        val box = notifBox ?: return
        box.removeAllViews()
        val p = getSharedPreferences("p", Context.MODE_PRIVATE)
        val style = p.getInt("notifStyle", 1)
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
            tv.setOnClickListener {
                startActivity(Intent(this, NotificationsActivity::class.java))
            }
            box.addView(tv, lp)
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

    private fun mediaButton(text: String, action: () -> Unit): TextView {
        val b = TextView(this)
        b.text = text
        b.textSize = 22f
        b.setTextColor(Color.WHITE)
        b.gravity = Gravity.CENTER
        b.setPadding(dp(14), dp(4), dp(14), dp(4))
        b.setOnClickListener { action() }
        return b
    }

    private fun topButton(text: String, action: () -> Unit): TextView {
        val b = TextView(this)
        b.text = text
        b.textSize = 24f
        b.setTextColor(Color.WHITE)
        b.gravity = Gravity.CENTER
        b.setPadding(dp(10), dp(4), dp(6), dp(4))
        b.setOnClickListener { action() }
        return b
    }
        override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        val prefs = getSharedPreferences("p", Context.MODE_PRIVATE)
        val cols = prefs.getInt("cols", 5)
        val iconDp = prefs.getInt("iconDp", 48)
        val shape = prefs.getInt("shape", 0)
        val dim = prefs.getInt("dim", Color.parseColor("#66000000"))
        val bgMode = prefs.getInt("bgMode", 0)
        val bgColor = prefs.getInt("bgColor", Color.BLACK)
        val musicStyle = prefs.getInt("musicStyle", 1)
        val clockOn = prefs.getInt("clockOn", 0) == 1
        val batOn = prefs.getInt("batOn", 0) == 1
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
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(dim)
        root.setPadding(
            dp(8),
            barSize("status_bar_height") + dp(12),
            dp(8),
            barSize("navigation_bar_height") + dp(12)
        )
        outer.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val topRow = LinearLayout(this)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL

        search = EditText(this)
        search.hint = "بحث عن تطبيق"
        search.setHintTextColor(Color.LTGRAY)
        search.setTextColor(Color.WHITE)
        search.textSize = 14f
        search.setSingleLine(true)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#33FFFFFF"))
        bg.cornerRadius = dp(24).toFloat()
        search.background = bg
        search.setPadding(dp(16), dp(8), dp(16), dp(8))
        topRow.addView(search, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(topButton("🔔") {
            startActivity(Intent(this, NotificationsActivity::class.java))
        })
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

        val grid = GridView(this)
        grid.numColumns = cols
        grid.selector = ColorDrawable(Color.TRANSPARENT)
        grid.isVerticalScrollBarEnabled = false
        root.addView(grid, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        mediaBar = LinearLayout(this)
        mediaBar.visibility = View.GONE
        val mbg = GradientDrawable()
        mbg.setColor(Color.parseColor("#55FFFFFF"))
        mbg.cornerRadius = dp(if (musicStyle == 2) 28 else 24).toFloat()
        mediaBar.background = mbg
        mediaTitle = TextView(this)
        mediaTitle.setTextColor(Color.WHITE)
        mediaTitle.ellipsize = TextUtils.TruncateAt.END
        val prevB = mediaButton("⏮") { ctrl?.transportControls?.skipToPrevious() }
        val playB = mediaButton("⏯") {
            val c = ctrl
            if (c != null) {
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING)
                    c.transportControls.pause()
                else c.transportControls.play()
            }
        }
        val nextB = mediaButton("⏭") { ctrl?.transportControls?.skipToNext() }
        if (musicStyle == 2) {
            mediaBar.orientation = LinearLayout.VERTICAL
            mediaBar.gravity = Gravity.CENTER_HORIZONTAL
            mediaBar.setPadding(dp(20), dp(16), dp(20), dp(10))
            mediaTitle.textSize = 17f
            mediaTitle.maxLines = 2
            mediaTitle.gravity = Gravity.CENTER
            mediaBar.addView(mediaTitle, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val br = LinearLayout(this)
            br.gravity = Gravity.CENTER
            br.addView(prevB)
            br.addView(playB)
            br.addView(nextB)
            mediaBar.addView(br, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            mediaBar.orientation = LinearLayout.HORIZONTAL
            mediaBar.gravity = Gravity.CENTER_VERTICAL
            mediaBar.setPadding(dp(16), dp(6), dp(8), dp(6))
            mediaTitle.textSize = 13f
            mediaTitle.maxLines = 1
            mediaBar.addView(mediaTitle, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            mediaBar.addView(prevB)
            mediaBar.addView(playB)
            mediaBar.addView(nextB)
        }
        if (musicStyle != 0) {
            val mp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            mp.setMargins(dp(8), dp(8), dp(8), 0)
            root.addView(mediaBar, mp)
        }
            override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        val prefs = getSharedPreferences("p", Context.MODE_PRIVATE)
        val cols = prefs.getInt("cols", 5)
        val iconDp = prefs.getInt("iconDp", 48)
        val shape = prefs.getInt("shape", 0)
        val dim = prefs.getInt("dim", Color.parseColor("#66000000"))
        val bgMode = prefs.getInt("bgMode", 0)
        val bgColor = prefs.getInt("bgColor", Color.BLACK)
        val musicStyle = prefs.getInt("musicStyle", 1)
        val clockOn = prefs.getInt("clockOn", 0) == 1
        val batOn = prefs.getInt("batOn", 0) == 1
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
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(dim)
        root.setPadding(
            dp(8),
            barSize("status_bar_height") + dp(12),
            dp(8),
            barSize("navigation_bar_height") + dp(12)
        )
        outer.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val topRow = LinearLayout(this)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL

        search = EditText(this)
        search.hint = "بحث عن تطبيق"
        search.setHintTextColor(Color.LTGRAY)
        search.setTextColor(Color.WHITE)
        search.textSize = 14f
        search.setSingleLine(true)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#33FFFFFF"))
        bg.cornerRadius = dp(24).toFloat()
        search.background = bg
        search.setPadding(dp(16), dp(8), dp(16), dp(8))
        topRow.addView(search, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(topButton("🔔") {
            startActivity(Intent(this, NotificationsActivity::class.java))
        })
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

        val grid = GridView(this)
        grid.numColumns = cols
        grid.selector = ColorDrawable(Color.TRANSPARENT)
        grid.isVerticalScrollBarEnabled = false
        root.addView(grid, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        mediaBar = LinearLayout(this)
        mediaBar.visibility = View.GONE
        val mbg = GradientDrawable()
        mbg.setColor(Color.parseColor("#55FFFFFF"))
        mbg.cornerRadius = dp(if (musicStyle == 2) 28 else 24).toFloat()
        mediaBar.background = mbg
        mediaTitle = TextView(this)
        mediaTitle.setTextColor(Color.WHITE)
        mediaTitle.ellipsize = TextUtils.TruncateAt.END
        val prevB = mediaButton("⏮") { ctrl?.transportControls?.skipToPrevious() }
        val playB = mediaButton("⏯") {
            val c = ctrl
            if (c != null) {
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING)
                    c.transportControls.pause()
                else c.transportControls.play()
            }
        }
        val nextB = mediaButton("⏭") { ctrl?.transportControls?.skipToNext() }
        if (musicStyle == 2) {
            mediaBar.orientation = LinearLayout.VERTICAL
            mediaBar.gravity = Gravity.CENTER_HORIZONTAL
            mediaBar.setPadding(dp(20), dp(16), dp(20), dp(10))
            mediaTitle.textSize = 17f
            mediaTitle.maxLines = 2
            mediaTitle.gravity = Gravity.CENTER
            mediaBar.addView(mediaTitle, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val br = LinearLayout(this)
            br.gravity = Gravity.CENTER
            br.addView(prevB)
            br.addView(playB)
            br.addView(nextB)
            mediaBar.addView(br, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            mediaBar.orientation = LinearLayout.HORIZONTAL
            mediaBar.gravity = Gravity.CENTER_VERTICAL
            mediaBar.setPadding(dp(16), dp(6), dp(8), dp(6))
            mediaTitle.textSize = 13f
            mediaTitle.maxLines = 1
            mediaBar.addView(mediaTitle, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            mediaBar.addView(prevB)
            mediaBar.addView(playB)
            mediaBar.addView(nextB)
        }
        if (musicStyle != 0) {
            val mp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            mp.setMargins(dp(8), dp(8), dp(8), 0)
            root.addView(mediaBar, mp)
        }

        setContentView(outer)
        
        val adapter = object : BaseAdapter() {
            override fun getCount() = apps.size
            override fun getItem(p: Int) = apps[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, v: View?, parent: ViewGroup): View {
                val view: View
                val h: Holder
                if (v == null) {
                    val box = LinearLayout(this@MainActivity)
                    box.orientation = LinearLayout.VERTICAL
                    box.gravity = Gravity.CENTER_HORIZONTAL
                    box.setPadding(0, dp(10), 0, dp(10))

                    val frame = FrameLayout(this@MainActivity)
                    val icon = ImageView(this@MainActivity)
                    if (shape != 0) {
                        icon.scaleType = ImageView.ScaleType.CENTER_CROP
                        icon.outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                if (shape == 1) {
                                    outline.setOval(0, 0, view.width, view.height)
                                } else {
                                    outline.setRoundRect(0, 0, view.width, view.height,
                                        view.width * 0.28f)
                                }
                            }
                        }
                        icon.clipToOutline = true
                    }
                    frame.addView(icon, FrameLayout.LayoutParams(dp(iconDp), dp(iconDp)))
                    val badge = TextView(this@MainActivity)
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
                    badge.visibility = View.GONE
                    val bl = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT)
                    bl.gravity = Gravity.TOP or Gravity.END
                    frame.addView(badge, bl)
                    box.addView(frame, LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)))

                    val label = TextView(this@MainActivity)
                    label.setTextColor(Color.WHITE)
                    label.textSize = 11f
                    label.gravity = Gravity.CENTER
                    label.maxLines = 1
                    label.ellipsize = TextUtils.TruncateAt.END
                    label.setPadding(dp(2), dp(4), dp(2), 0)
                    label.setShadowLayer(4f, 0f, 0f, Color.BLACK)
                    box.addView(label)
                    h = Holder(icon, label, badge)
                    box.tag = h
                    view = box
                } else {
                    view = v
                    h = v.tag as Holder
                }
                val item = apps[p]
                h.icon.setImageDrawable(item.icon)
                h.label.text = item.label
                val n = NotifService.counts[item.pkg] ?: 0
                if (n > 0) {
                    h.badge.text = n.toString()
                    h.badge.visibility = View.VISIBLE
                } else {
                    h.badge.visibility = View.GONE
                }
                return view
            }
        }
        grid.adapter = adapter
        adapterRef = adapter

        grid.setOnItemClickListener { _, _, p, _ ->
            val i = packageManager.getLaunchIntentForPackage(apps[p].pkg)
            if (i != null) startActivity(i)
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                apps = if (q.isEmpty()) allApps
                else allApps.filter { it.label.lowercase().contains(q) }
                adapter.notifyDataSetChanged()
            }
        })

        NotifService.onChange = {
            runOnUiThread {
                adapter.notifyDataSetChanged()
                updateNotifs()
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
                apps = list
                adapter.notifyDataSetChanged()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        if (sig.isNotEmpty() && sig != prefSig()) {
            recreate()
            return
        }
        if (::search.isInitialized) search.setText("")
        adapterRef?.notifyDataSetChanged()
        updateNotifs()
        updateBattery()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onBackPressed() {}
        }
        

        
