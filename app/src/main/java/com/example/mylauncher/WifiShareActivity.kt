package com.example.mylauncher

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

class WifiShareActivity : Activity() {

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun esc(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            if (c == '\\' || c == ';' || c == ',' || c == ':' || c == '"') sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }

    private fun makeQr(text: String): Bitmap {
        val size = 800
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val px = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                px[y * size + x] = if (m.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun field(hint: String, value: String): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(Color.GRAY)
        e.setSingleLine(true)
        return e
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("p", Context.MODE_PRIVATE)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#14171F"))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(40), dp(16), dp(40))
        scroll.addView(col)

        val head = TextView(this)
        head.text = "مشاركة الواي فاي"
        head.setTextColor(Color.WHITE)
        head.textSize = 22f
        col.addView(head)

        val ssid = field("اسم الشبكة", prefs.getString("wifiSsid", "") ?: "")
        val pass = field("كلمة المرور", "")
        col.addView(ssid)
        col.addView(pass)

        val btn = TextView(this)
        btn.text = "إنشاء رمز QR"
        btn.gravity = Gravity.CENTER
        btn.textSize = 14f
        btn.setTextColor(Color.WHITE)
        btn.setPadding(dp(4), dp(12), dp(4), dp(12))
        val g = GradientDrawable()
        g.cornerRadius = dp(14).toFloat()
        g.setColor(Color.parseColor("#3D7BFF"))
        btn.background = g
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(dp(3), dp(16), dp(3), dp(16))
        col.addView(btn, lp)

        val info = TextView(this)
        info.setTextColor(Color.WHITE)
        info.textSize = 16f
        info.gravity = Gravity.CENTER
        col.addView(info)

        val img = ImageView(this)
        col.addView(img, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(300)))

        btn.setOnClickListener {
            val name = ssid.text.toString()
            val pw = pass.text.toString()
            if (name.isEmpty()) {
                info.text = "اكتب اسم الشبكة أولاً"
            } else {
                prefs.edit().putString("wifiSsid", name).apply()
                val type = if (pw.isEmpty()) "nopass" else "WPA"
                val data = "WIFI:T:" + type + ";S:" + esc(name) + ";P:" + esc(pw) + ";;"
                img.setImageBitmap(makeQr(data))
                info.text = "الشبكة: " + name + "\nكلمة المرور: " + pw
            }
        }

        setContentView(scroll)
    }
}
