package com.example.mylauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private var apps: List<ResolveInfo> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

        val grid = GridView(this)
        grid.numColumns = 4
        grid.setPadding(16, 80, 16, 16)
        setContentView(grid)

        grid.adapter = object : BaseAdapter() {
            override fun getCount() = apps.size
            override fun getItem(p: Int) = apps[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, v: View?, parent: ViewGroup): View {
                val info = apps[p]
                val box = LinearLayout(this@MainActivity)
                box.orientation = LinearLayout.VERTICAL
                box.gravity = Gravity.CENTER
                box.setPadding(0, 16, 0, 16)
                val icon = ImageView(this@MainActivity)
                icon.setImageDrawable(info.loadIcon(packageManager))
                box.addView(icon, LinearLayout.LayoutParams(128, 128))
                val label = TextView(this@MainActivity)
                label.text = info.loadLabel(packageManager)
                label.setTextColor(Color.WHITE)
                label.textSize = 12f
                label.gravity = Gravity.CENTER
                label.maxLines = 1
                box.addView(label)
                return box
            }
        }

        grid.setOnItemClickListener { _, _, p, _ ->
            val i = packageManager.getLaunchIntentForPackage(apps[p].activityInfo.packageName)
            if (i != null) startActivity(i)
        }
    }

    override fun onBackPressed() {}
}
