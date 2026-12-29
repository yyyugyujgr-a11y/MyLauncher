package com.example.mylauncher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SettingsActivity : Activity() {

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun title(parent: LinearLayout, text: String) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.textSize = 16f
        t.setPadding(dp(4), dp(20), dp(4), dp(8))
        parent.addView(t)
    }

    private fun chip(text: String, selected: Boolean): TextView {
        val c = TextView(this)
        c.text = text
        c.gravity = Gravity.CENTER
        c.textSize = 13f
        c.setTextColor(Color.WHITE)
        c.setPadding(dp(4), dp(12), dp(4), dp(12))
        val g = GradientDrawable()
        g.cornerRadius = dp(14).toFloat()
        g.setColor(if (selected) Color.parseColor("#3D7BFF") else Color.parseColor("#2A2F3A"))
        c.background = g
        return c
    }

    private fun section(
        parent: LinearLayout, heading: String, names: Array<String>,
        values: IntArray, key: String, def: Int
    ) {
        title(parent, heading)
        val prefs = getSharedPreferences("p", Context.MODE_PRIVATE)
        val cur = prefs.getInt(key, def)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (i in names.indices) {
            val c = chip(names[i], cur == values[i])
            c.setOnClickListener {
                prefs.edit().putInt(key, values[i]).apply()
                recreate()
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(3), 0, dp(3), 0)
            row.addView(c, lp)
        }
        parent.addView(row)
    }

    private fun button(parent: LinearLayout, text: String, action: () -> Unit) {
        val b = chip(text, false)
        b.textSize = 14f
        b.setOnClickListener { action() }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(dp(3), dp(6), dp(3), dp(6))
        parent.addView(b, lp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#14171F"))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(40), dp(16), dp(40))
        scroll.addView(col)

        val head = TextView(this)
        head.text = "إعدادات اللانشر"
        head.setTextColor(Color.WHITE)
        head.textSize = 22f
        col.addView(head)

        section(col, "حجم الأيقونات", arrayOf("صغير", "متوسط", "كبير"),
            intArrayOf(36, 48, 60), "iconDp", 48)
        section(col, "عدد الأعمدة", arrayOf("4", "5", "6"),
            intArrayOf(4, 5, 6), "cols", 5)
        section(col, "شكل الأيقونات", arrayOf("أصلي", "دائري", "مربع مدوّر"),
            intArrayOf(0, 1, 2), "shape", 0)
        section(col, "تعتيم الخلفية",
            arrayOf("بدون", "خفيف", "متوسط", "قوي"),
            intArrayOf(
                Color.parseColor("#00000000"),
                Color.parseColor("#33000000"),
                Color.parseColor("#66000000"),
                Color.parseColor("#99000000")
            ), "dim", Color.parseColor("#66000000"))

        title(col, "أدوات")
        button(col, "تغيير الخلفية") {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SET_WALLPAPER), "الخلفية"))
        }
        button(col, "صلاحية الإشعارات") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        setContentView(scroll)
    }
}
