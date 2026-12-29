// VERSION 12
package com.example.mylauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    class AppItem(val label: String, val icon: Drawable, val pkg: String)
    class Holder(val icon: ImageView, val label: TextView, val badge: TextView)

    private var allApps: List<AppItem> = emptyList()
    private var apps: List<AppItem> = emptyList()
    private lateinit var search: EditText
    private var adapterRef: BaseAdapter? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun barSize(name: String): Int {
        val id = resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun notifEnabled(): Boolean {
        val s = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return s != null && s.contains(packageName)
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

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#66000000"))
        root.setPadding(
            dp(8),
            barSize("status_bar_height") + dp(12),
            dp(8),
            barSize("navigation_bar_height") + dp(12)
        )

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
        val sp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sp.setMargins(dp(8), dp(12), dp(8), dp(8))
        root.addView(search, sp)

        search.setOnLongClickListener {
            val items = arrayOf(
                "أيقونات صغيرة", "أيقونات متوسطة", "أيقونات كبيرة",
                "4 أعمدة", "5 أعمدة", "6 أعمدة"
            )
            AlertDialog.Builder(this)
                .setTitle("الإعدادات")
                .setItems(items) { _, w ->
                    val e = prefs.edit()
                    when (w) {
                        0 -> e.putInt("iconDp", 36)
                        1 -> e.putInt("iconDp", 48)
                        2 -> e.putInt("iconDp", 60)
                        3 -> e.putInt("cols", 4)
                        4 -> e.putInt("cols", 5)
                        5 -> e.putInt("cols", 6)
                    }
                    e.apply()
                    recreate()
                }
                .show()
            true
        }

        val grid = GridView(this)
        grid.numColumns = cols
        grid.selector = ColorDrawable(Color.TRANSPARENT)
        grid.isVerticalScrollBarEnabled = false
        root.addView(grid, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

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
            runOnUiThread { adapter.notifyDataSetChanged() }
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
        if (::search.isInitialized) search.setText("")
        adapterRef?.notifyDataSetChanged()
    }

    override fun onBackPressed() {}
}
