package com.example.mylauncher

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

class WifiShareActivity : Activity() {
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;")
        .replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")

    private fun qr(text: String): Bitmap {
        val n = 512
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, n, n)
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        for (x in 0 until n) for (y in 0 until n) {
            bmp.setPixel(x, y, if (m.get(x, y)) Color.BLACK else Color.WHITE)
        }
        return bmp
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("p", Context.MODE_PRIVATE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setPadding(dp(20), dp(40), dp(20), dp(20))
        root.setBackgroundColor(Color.parseColor("#14171F"))

        val ssid = EditText(this)
        ssid.hint = "اسم الشبكة"
        ssid.setText(p.getString("wifiSsid", ""))
        ssid.setTextColor(Color.WHITE)
        ssid.setHintTextColor(Color.GRAY)
        val pass = EditText(this)
        pass.hint = "كلمة السر"
        pass.setText(p.getString("wifiPass", ""))
        pass.setTextColor(Color.WHITE)
        pass.setHintTextColor(Color.GRAY)
        val btn = Button(this)
        btn.text = "حفظ وعرض"
        val shown = TextView(this)
        shown.textSize = 22f
        shown.setTextColor(Color.WHITE)
        shown.gravity = Gravity.CENTER
        shown.setPadding(0, dp(20), 0, dp(20))
        val img = ImageView(this)

        fun render() {
            val s = ssid.text.toString()
            val w = pass.text.toString()
            if (s.isEmpty()) {
                img.setImageDrawable(null)
                shown.text = ""
                return
            }
            shown.text = s + "\n" + w
            val t = if (w.isEmpty()) "WIFI:T:nopass;S:" + esc(s) + ";;"
            else "WIFI:T:WPA;S:" + esc(s) + ";P:" + esc(w) + ";;"
            img.setImageBitmap(qr(t))
        }

        btn.setOnClickListener {
            p.edit().putString("wifiSsid", ssid.text.toString())
                .putString("wifiPass", pass.text.toString()).apply()
            render()
        }

        root.addView(ssid)
        root.addView(pass)
        root.addView(btn)
        root.addView(shown)
        root.addView(img, LinearLayout.LayoutParams(dp(280), dp(280)))
        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
        render()
    }
}
