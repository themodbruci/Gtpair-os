package com.gptair.os

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var home: View
    private lateinit var drawer: View
    private lateinit var search: EditText
    private lateinit var dock: LinearLayout
    private lateinit var adapter: AppAdapter
    private lateinit var prefs: SharedPreferences
    private lateinit var homeGestures: GestureDetector
    private lateinit var dragGestures: GestureDetector

    private var allApps: List<AppInfo> = emptyList()
    private var drawerOpen = false
    private val executor = Executors.newSingleThreadExecutor()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadApps()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("gptair", MODE_PRIVATE)
        root = findViewById(R.id.root)
        home = findViewById(R.id.home)
        drawer = findViewById(R.id.drawer)
        search = findViewById(R.id.search)
        dock = findViewById(R.id.dock)
        val grid = findViewById<RecyclerView>(R.id.appGrid)

        val clock = findViewById<TextClock>(R.id.clock)
        clock.format12Hour = "h:mm"
        clock.format24Hour = "HH:mm"

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            home.setPadding(bars.left + dp(24), bars.top + dp(8), bars.right + dp(24), bars.bottom + dp(8))
            drawer.setPadding(
                bars.left + dp(16), bars.top, bars.right + dp(16), max(bars.bottom, ime.bottom)
            )
            insets
        }

        adapter = AppAdapter(
            onClick = { launch(it) },
            onLongClick = { showAppMenu(it) }
        )
        grid.layoutManager = GridLayoutManager(this, 4)
        grid.adapter = adapter

        search.doAfterTextChanged { applyFilter(it?.toString().orEmpty()) }
        search.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                adapter.current().firstOrNull()?.let { launch(it) }
                true
            } else false
        }

        homeGestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onFling(
                e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                if (dy < -150 && abs(velocityY) > 400) {
                    openDrawer()
                    return true
                }
                return false
            }
            override fun onLongPress(e: MotionEvent) {
                showHomeMenu()
            }
        })
        home.setOnTouchListener { _, ev -> homeGestures.onTouchEvent(ev) }

        dragGestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                closeDrawer()
                return true
            }
            override fun onFling(
                e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
            ): Boolean {
                if (e1 != null && e2.y - e1.y > 100) {
                    closeDrawer()
                    return true
                }
                return false
            }
        })
        findViewById<View>(R.id.dragZone).setOnTouchListener { _, ev -> dragGestures.onTouchEvent(ev) }

        findViewById<View>(R.id.hint).setOnClickListener { openDrawer() }
        findViewById<View>(R.id.btnSettings).setOnClickListener {
            safeStart(Intent(Settings.ACTION_SETTINGS))
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerOpen) closeDrawer()
            }
        })
        addOnNewIntentListener { closeDrawer() }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        // Intro animation
        home.alpha = 0f
        home.translationY = dp(24).toFloat()
        home.animate().alpha(1f).translationY(0f).setDuration(600)
            .setInterpolator(DecelerateInterpolator()).start()

        loadApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(packageReceiver)
        } catch (_: Exception) {
        }
        executor.shutdown()
    }

    // ---------- App loading ----------

    private fun loadApps() {
        executor.execute {
            try {
                val pm = packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val list = pm.queryIntentActivities(intent, 0)
                    .filter { it.activityInfo.packageName != packageName }
                    .map {
                        AppInfo(
                            it.loadLabel(pm).toString(),
                            it.activityInfo.packageName,
                            ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                            it.loadIcon(pm)
                        )
                    }
                    .sortedBy { it.label.lowercase() }
                runOnUiThread {
                    allApps = list
                    applyFilter(search.text.toString())
                    ensureDefaultDock()
                    renderDock()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Could not load apps", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase()
        val list = if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) }
        adapter.submit(list)
    }

    private fun launch(app: AppInfo) {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot open ${app.label}", Toast.LENGTH_SHORT).show()
        }
        if (drawerOpen) closeDrawer()
    }

    private fun safeStart(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Drawer ----------

    private fun openDrawer() {
        if (drawerOpen) return
        drawerOpen = true
        search.setText("")
        drawer.visibility = View.VISIBLE
        drawer.translationY = root.height.toFloat()
        drawer.alpha = 0f
        drawer.animate().translationY(0f).alpha(1f).setDuration(320)
            .setInterpolator(DecelerateInterpolator()).start()
        home.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(280).start()
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
        drawer.animate().translationY(root.height.toFloat()).alpha(0f).setDuration(260)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                if (!drawerOpen) {
                    drawer.visibility = View.GONE
                    search.setText("")
                }
            }.start()
        home.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(280).start()
    }

    // ---------- Shortcuts (dock) ----------

    private fun dockPackages(): MutableList<String> =
        prefs.getString("dock", "")!!.split(",").filter { it.isNotBlank() }.toMutableList()

    private fun saveDock(list: List<String>) {
        prefs.edit().putString("dock", list.joinToString(",")).apply()
    }

    private fun ensureDefaultDock() {
        if (prefs.contains("dock") || allApps.isEmpty()) return
        val installed = allApps.map { it.packageName }.toSet()
        val candidates = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        val picks = mutableListOf<String>()
        for (c in candidates) {
            val pkg = packageManager.resolveActivity(c, 0)?.activityInfo?.packageName
            if (pkg != null && pkg in installed && pkg !in picks) picks.add(pkg)
        }
        saveDock(picks)
    }

    private fun renderDock() {
        dock.removeAllViews()
        val byPkg = allApps.groupBy { it.packageName }.mapValues { it.value.first() }
        val pkgs = dockPackages()
        var count = 0
        for (pkg in pkgs) {
            val app = byPkg[pkg] ?: continue
            count++
            val v = layoutInflater.inflate(R.layout.item_app, dock, false)
            v.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            v.findViewById<ImageView>(R.id.appIcon).setImageDrawable(app.icon)
            v.findViewById<TextView>(R.id.appLabel).visibility = View.GONE
            v.setOnClickListener { launch(app) }
            v.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setTitle(app.label)
                    .setItems(arrayOf("Remove shortcut")) { _, _ ->
                        val l = dockPackages()
                        l.remove(app.packageName)
                        saveDock(l)
                        renderDock()
                    }.show()
                true
            }
            dock.addView(v)
        }
        if (count < 5) {
            val v = layoutInflater.inflate(R.layout.item_app, dock, false)
            v.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            v.findViewById<ImageView>(R.id.appIcon).setImageResource(R.drawable.ic_add)
            v.findViewById<TextView>(R.id.appLabel).visibility = View.GONE
            v.setOnClickListener { showAddShortcutPicker() }
            dock.addView(v)
        }
    }

    private fun showAddShortcutPicker() {
        if (allApps.isEmpty()) return
        val labels = allApps.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Add shortcut")
            .setItems(labels) { _, which -> addToDock(allApps[which]) }
            .show()
    }

    private fun addToDock(app: AppInfo) {
        val l = dockPackages()
        when {
            app.packageName in l ->
                Toast.makeText(this, "Already a shortcut", Toast.LENGTH_SHORT).show()
            l.size >= 5 ->
                Toast.makeText(this, "Shortcuts full - long-press one to remove it", Toast.LENGTH_LONG).show()
            else -> {
                l.add(app.packageName)
                saveDock(l)
                renderDock()
                Toast.makeText(this, "${app.label} added", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------- Menus ----------

    private fun showAppMenu(app: AppInfo) {
        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(arrayOf("Add to home shortcuts", "App info", "Uninstall")) { _, which ->
                when (which) {
                    0 -> addToDock(app)
                    1 -> safeStart(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                    )
                    2 -> safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                }
            }.show()
    }

    private fun showHomeMenu() {
        AlertDialog.Builder(this)
            .setTitle("GPTAIR OS")
            .setItems(
                arrayOf("Add shortcut", "Wallpaper", "Android settings", "Default home app")
            ) { _, which ->
                when (which) {
                    0 -> showAddShortcutPicker()
                    1 -> safeStart(
                        Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")
                    )
                    2 -> safeStart(Intent(Settings.ACTION_SETTINGS))
                    3 -> safeStart(Intent(Settings.ACTION_HOME_SETTINGS))
                }
            }.show()
    }
}
