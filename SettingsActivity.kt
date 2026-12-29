package com.example.mylauncher

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.graphics.Outline
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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

    private fun slider(
        parent: LinearLayout, heading: String, key: String, max: Int, def: Int
    ) {
        title(parent, heading)
        val prefs = getSharedPreferences("p", Context.MODE_PRIVATE)
        val sb = SeekBar(this)
        sb.max = max
        sb.progress = prefs.getInt(key, def)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {}
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                prefs.edit().putInt(key, sb.progress).apply()
            }
        })
        parent.addView(sb)
    }

    private fun preview(parent: LinearLayout) {
        val f = File(filesDir, "lock_preview.jpg")
        if (f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.path)
            if (bmp != null) {
                val iv = ImageView(this)
                iv.scaleType = ImageView.ScaleType.CENTER_CROP
                iv.setImageBitmap(bmp)
                iv.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dp(16).toFloat())
                    }
                }
                iv.clipToOutline = true
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(170))
                lp.setMargins(dp(3), dp(6), dp(3), dp(6))
                parent.addView(iv, lp)
                return
            }
        }
        val e = TextView(this)
        e.text = "لا توجد معاينة بعد"
        e.setTextColor(Color.LTGRAY)
        e.textSize = 13f
        e.setPadding(dp(4), dp(4), dp(4), dp(4))
        parent.addView(e)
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

        title(col, "الخلفية الحية", true)
        section(col, "عرض الإشعارات في الخلفية",
            arrayOf("مخفية", "سطر", "بطاقات", "نص شفاف"),
            intArrayOf(0, 1, 2, 3), "notifStyle", 1)
        section(col, "عدد الإشعارات المعروضة", arrayOf("1", "3", "5"),
            intArrayOf(1, 3, 5), "notifCount", 3)
        section(col, "عرض الموسيقى", arrayOf("مخفية", "مفعّلة"),
            intArrayOf(0, 1), "musicStyle", 1)
        section(col, "غلاف الأغنية كخلفية", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "musicBg", 0)
        title(col, "شاشة القفل", true)
        preview(col)
        button(col, "اختيار صورة (صورتك الشخصية أو أي صورة)") {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            startActivityForResult(i, 78)
        }
        section(col, "غلاف الأغنية على شاشة القفل", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "lockArt", 0)

        title(col, "الزجاج", true)
        slider(col, "الشفافية (يسار = أشفّ، يمين = أوضح)", "glassA", 200, 70)

        title(col, "الشاشة الرئيسية", true)
        section(col, "التطبيقات الأخيرة", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "recentOn", 1)
        section(col, "الساعة والتاريخ", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "clockOn", 0)
        section(col, "بطارية الهاتف", arrayOf("إيقاف", "تشغيل"),
            intArrayOf(0, 1), "batOn", 0)

        title(col, "نوع الخلفية", true)
        section(col, "الخلفية", arrayOf("النظام", "صورة", "لون", "عرض صور"),
            intArrayOf(0, 1, 2, 3), "bgMode", 0)
        button(col, "اختيار صورة من المعرض") {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            startActivityForResult(i, 77)
        }
        button(col, "اختيار عدة صور (عرض حي)") {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            startActivityForResult(i, 79)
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

        title(col, "التطبيقات", true)
        section(col, "حجم الأيقونات", arrayOf("صغير", "متوسط", "كبير"),
            intArrayOf(36, 48, 60), "iconDp", 48)
        section(col, "عدد الأعمدة", arrayOf("4", "5", "6"),
            intArrayOf(4, 5, 6), "cols", 5)
        section(col, "شكل الأيقونات", arrayOf("أصلي", "دائري", "مربع مدوّر"),
            intArrayOf(0, 1, 2), "shape", 0)

        title(col, "أدوات", true)
        button(col, "إظهار التطبيقات المخفية") {
            getSharedPreferences("p", Context.MODE_PRIVATE).edit().remove("hidden").apply()
            Toast.makeText(this, "تم", Toast.LENGTH_SHORT).show()
        }
        button(col, "تغيير خلفية النظام") {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SET_WALLPAPER), "الخلفية"))
        }
        button(col, "بيانات الاستخدام (لدقة التطبيقات الأخيرة)") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        button(col, "صلاحية الإشعارات") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        setContentView(scroll)
    }

    private fun saveSlides(data: Intent?) {
        val uris = ArrayList<Uri>()
        val cd = data?.clipData
        if (cd != null) {
            for (k in 0 until cd.itemCount) uris.add(cd.getItemAt(k).uri)
        } else {
            data?.data?.let { uris.add(it) }
        }
        if (uris.isEmpty()) return
        Thread {
            try {
                val dir = File(filesDir, "bgs")
                dir.mkdirs()
                dir.listFiles()?.forEach { it.delete() }
                var n = 0
                for (u in uris.take(10)) {
                    try {
                        val o = BitmapFactory.Options()
                        o.inJustDecodeBounds = true
                        contentResolver.openInputStream(u).use { BitmapFactory.decodeStream(it, null, o) }
                        var s = 1
                        while (o.outWidth / s > 1600 || o.outHeight / s > 1600) s *= 2
                        val o2 = BitmapFactory.Options()
                        o2.inSampleSize = s
                        val bmp: Bitmap? = contentResolver.openInputStream(u).use {
                            BitmapFactory.decodeStream(it, null, o2)
                        }
                        if (bmp != null) {
                            FileOutputStream(File(dir, "s" + n + ".jpg")).use {
                                bmp.compress(Bitmap.CompressFormat.JPEG, 88, it)
                            }
                            n++
                        }
                    } catch (e: Exception) {
                    }
                }
                getSharedPreferences("p", Context.MODE_PRIVATE).edit()
                    .putInt("bgMode", 3)
                    .putLong("bgStamp", System.currentTimeMillis())
                    .apply()
            } catch (e: Exception) {
            }
            runOnUiThread { recreate() }
        }.start()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK && requestCode == 79) {
            saveSlides(data)
            return
        }
        if (resultCode != RESULT_OK || (requestCode != 77 && requestCode != 78)) return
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
                if (bmp != null && requestCode == 78) {
                    try {
                        FileOutputStream(File(filesDir, "lock_preview.jpg")).use {
                            bmp.compress(Bitmap.CompressFormat.JPEG, 85, it)
                        }
                        WallpaperManager.getInstance(this).setBitmap(
                            bmp, null, true, WallpaperManager.FLAG_LOCK)
                        runOnUiThread {
                            Toast.makeText(this, "تم تغيير خلفية القفل", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            Toast.makeText(this, "تعذّر التغيير (الصلاحية)", Toast.LENGTH_LONG).show()
                        }
                    }
                } else if (bmp != null) {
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
