package com.example.mylauncher

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class NotificationsActivity : Activity() {

    private lateinit var list: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private var lastSize = -1
    private val tick = object : Runnable {
        override fun run() {
            if (NotifService.items.size != lastSize) rebuild()
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun appLabel(pkg: String): String {
        return try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    private fun rebuild() {
        list.removeAllViews()
        val items = NotifService.items
        lastSize = items.size
        if (items.isEmpty()) {
            val e = TextView(this)
            e.text = "لا توجد إشعارات"
            e.setTextColor(Color.LTGRAY)
            e.textSize = 15f
            e.gravity = Gravity.CENTER
            e.setPadding(0, dp(60), 0, 0)
            list.addView(e)
            return
        }
        for (it in items) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val g = GradientDrawable()
            g.setColor(Color.parseColor("#232834"))
            g.cornerRadius = dp(16).toFloat()
            row.background = g
            row.setPadding(dp(12), dp(10), dp(8), dp(10))

            val icon = ImageView(this)
            try {
                icon.setImageDrawable(packageManager.getApplicationIcon(it.pkg))
            } catch (e: Exception) {
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))

            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(dp(12), 0, dp(8), 0)

            val app = TextView(this)
            app.text = appLabel(it.pkg)
            app.setTextColor(Color.parseColor("#8FA3C8"))
            app.textSize = 11f
            col.addView(app)

            val t = TextView(this)
            t.text = it.title
            t.setTextColor(Color.WHITE)
            t.textSize = 14f
            t.setTypeface(null, Typeface.BOLD)
            t.maxLines = 1
            t.ellipsize = TextUtils.TruncateAt.END
            col.addView(t)

            val x = TextView(this)
            x.text = it.text
            x.setTextColor(Color.LTGRAY)
            x.textSize = 13f
            x.maxLines = 2
            x.ellipsize = TextUtils.TruncateAt.END
            col.addView(x)

            row.addView(col, LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val close = TextView(this)
            close.text = "✕"
            close.textSize = 18f
            close.setTextColor(Color.LTGRAY)
            close.setPadding(dp(12), dp(8), dp(12), dp(8))
            close.setOnClickListener { _ ->
                NotifService.instance?.cancelNotification(it.key)
                NotifService.items = NotifService.items.filter { n -> n.key != it.key }
                rebuild()
            }
            row.addView(close)

            row.setOnClickListener { _ ->
                try {
                    it.intent?.send()
                } catch (e: Exception) {
                }
                NotifService.instance?.cancelNotification(it.key)
                finish()
            }

            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, dp(5), 0, dp(5))
            list.addView(row, lp)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#14171F"))
        root.setPadding(dp(16), dp(40), dp(16), dp(16))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "الإشعارات"
        title.setTextColor(Color.WHITE)
        title.textSize = 22f
        head.addView(title, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val clear = TextView(this)
        clear.text = "مسح الكل"
        clear.setTextColor(Color.parseColor("#3D7BFF"))
        clear.textSize = 14f
        clear.setPadding(dp(12), dp(8), dp(4), dp(8))
        clear.setOnClickListener {
            try {
                NotifService.instance?.cancelAllNotifications()
            } catch (e: Exception) {
            }
            NotifService.items = emptyList()
            rebuild()
        }
        head.addView(clear)
        root.addView(head)

        val scroll = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(0, dp(12), 0, 0)
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        rebuild()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }
}
