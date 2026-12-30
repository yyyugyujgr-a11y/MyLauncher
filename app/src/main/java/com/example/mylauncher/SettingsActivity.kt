package com.example.mylauncher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : Activity() {

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun title(parent: LinearLayout, text: String, big: Boolean = false) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(if (big) Color.parseColor("#3D7BFF") else Color.WHITE)
        t.textSize = if (big) 18f else 15f
        t.setPadding(dp(4), dp(if (big) 28 else 16), dp(4), dp(8))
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

    private fun slider(parent: LinearLayout, heading: String, key: String, def: Int, max: Int) {
        title(parent, heading)
        val prefs = getSharedPreferences("p", Context.MODE_PRIVATE)
        val sb = SeekBar(this)
        sb.max = max
        sb.progress = prefs.getInt(key, def)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                prefs.edit().putInt(key, p).apply()
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}

            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        parent.addView(sb, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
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

    private fun buzz() {
        try {
            val lvl = getSharedPreferences("p", Context.MODE_PRIVATE).getInt("vib", 2)
            val amp = when (lvl) {
                1 -> 60
                3 -> 255
                else -> 140
            }
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                val a = if (v.hasAmplitudeControl()) amp else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(50, a))
            } else {
                v.vibrate(50)
            }
        } catch (e: Exception) {
        }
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

        title(col, "الخلفية الحية", true)
        section(col, "عرض الإشعارات في الخلفية",
            arrayOf("مخفية", "سطر", "بطاقات", "نص شفاف"),
            intArrayOf(0, 1, 2, 3), "notifStyle", 1)
        section(col, "عدد الإشعارات المعروضة", arrayOf("1", "3", "5"),
            intArrayOf(1, 3, 5), "notifCount", 3)
        section(col, "عرض الموسيقى", arrayOf("مخفية", "شريط", "بطاقة كبيرة"),
            intArrayOf(0, 1, 2), "musicStyle", 1)
        section(col, "غلاف الأغنية كخلفية", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "musicBg", 0)
        section(col, "الساعة والتاريخ", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "clockOn", 0)
        section(col, "بطارية الهاتف", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "batOn", 0)

        title(col, "نوع الخلفية", true)
        section(col, "الخلفية", arrayOf("النظام", "صورة", "لون"),
            intArrayOf(0, 1, 2), "bgMode", 0)
        button(col, "اختيار صورة من المعرض") {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            startActivityForResult(i, 77)
        }
        section(col, "لون الخلفية", arrayOf("أسود", "كحلي", "بنفسجي", "أخضر"),
            intArrayOf(
                Color.parseColor("#000000"),
                Color.parseColor("#0B1B3A"),
                Color.parseColor("#2A1245"),
                Color.parseColor("#0C2E22")
            ), "bgColor", Color.parseColor("#000000"))
        section(col, "تعتيم الخلفية",
            arrayOf("بدون", "خفيف", "متوسط", "قوي"),
            intArrayOf(
                Color.parseColor("#00000000"),
                Color.parseColor("#33000000"),
                Color.parseColor("#66000000"),
                Color.parseColor("#99000000")
            ), "dim", Color.parseColor("#66000000"))
        slider(col, "الشفافية (اللانشر والشريط)", "glassA", 70, 100)

        title(col, "التطبيقات", true)
        section(col, "حجم الأيقونات", arrayOf("صغير", "متوسط", "كبير"),
            intArrayOf(36, 48, 60), "iconDp", 48)
        section(col, "عدد الأعمدة", arrayOf("4", "5", "6"),
            intArrayOf(4, 5, 6), "cols", 4)
        section(col, "شكل الأيقونات", arrayOf("أصلي", "دائري", "مربع مدوّر"),
            intArrayOf(0, 1, 2), "shape", 0)
        section(col, "أسماء التطبيقات", arrayOf("إخفاء", "إظهار"),
            intArrayOf(0, 1), "labels", 1)
        section(col, "شارات الإشعارات", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "badges", 1)

        title(col, "الاهتزاز", true)
        section(col, "شدة الاهتزاز", arrayOf("ضعيف", "متوسط", "قوي"),
            intArrayOf(1, 2, 3), "vib", 2)
        button(col, "تجربة الاهتزاز") { buzz() }

        title(col, "أدوات", true)
        button(col, "تغيير خلفية النظام") {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SET_WALLPAPER), "الخلفية"))
        }
        button(col, "صلاحية الإشعارات") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button(col, "تفعيل الشريط (إمكانية الوصول)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        setContentView(scroll)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 77 || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        Thread {
            try {
                val o = BitmapFactory.Options()
                o.inJustDecodeBounds = true
                contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, o) }
                var s = 1
                while (o.outWidth / s > 1600 || o.outHeight / s > 1600) s *= 2
                val o2 = BitmapFactory.Options()
                o2.inSampleSize = s
                val bmp: Bitmap? = contentResolver.openInputStream(uri).use {
                    BitmapFactory.decodeStream(it, null, o2)
                }
                if (bmp != null) {
                    FileOutputStream(File(filesDir, "bg.jpg")).use {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, it)
                    }
                    getSharedPreferences("p", Context.MODE_PRIVATE).edit()
                        .putInt("bgMode", 1)
                        .putLong("bgStamp", System.currentTimeMillis())
                        .apply()
                }
            } catch (e: Exception) {
            }
            runOnUiThread { recreate() }
        }.start()
    }
}
