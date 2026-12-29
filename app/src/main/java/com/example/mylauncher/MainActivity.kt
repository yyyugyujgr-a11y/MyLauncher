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
                card.orientation = LinearLa
