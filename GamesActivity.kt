package com.example.mylauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class GamesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 40)
            setBackgroundColor(Color.BLACK)
        }
        val scroll = ScrollView(this)
        scroll.addView(col)

        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val games = pm.queryIntentActivities(main, 0).filter {
            val info = it.activityInfo.applicationInfo
            info.category == ApplicationInfo.CATEGORY_GAME ||
                (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        }.sortedBy { it.loadLabel(pm).toString() }

        if (games.isEmpty()) {
            col.addView(TextView(this).apply {
                text = "لا توجد ألعاب مكتشفة"
                setTextColor(Color.WHITE)
                textSize = 18f
                gravity = Gravity.CENTER
            })
        }
        for (g in games) {
            col.addView(TextView(this).apply {
                text = g.loadLabel(pm).toString()
                setTextColor(Color.WHITE)
                textSize = 20f
                setPadding(30, 36, 30, 36)
                setOnClickListener {
                    pm.getLaunchIntentForPackage(g.activityInfo.packageName)
                        ?.let { startActivity(it) }
                }
            })
        }
        setContentView(scroll)
    }
}
