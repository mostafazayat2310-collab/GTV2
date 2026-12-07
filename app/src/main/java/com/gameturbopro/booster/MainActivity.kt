package com.gameturbopro.booster

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var tvShizukuStatus: TextView
    private lateinit var tvShizukuDesc: TextView
    private lateinit var btnConnectShizuku: Button

    private lateinit var tvRamPercent: TextView
    private lateinit var tvRamDetails: TextView
    private lateinit var tvTempValue: TextView
    private lateinit var tvBatteryLevel: TextView
    private lateinit var tvPingValue: TextView
    private lateinit var tvJitterValue: TextView
    private lateinit var progressRam: ProgressBar
    private lateinit var tvGamesHeader: TextView
    private lateinit var adapter: GamesAdapter

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var allAppsList: List<GameItem> = emptyList()
    private var gamesOnlyList: List<GameItem> = emptyList()
    private var showingAllApps = false

    private val knownGameKeywords = listOf(
        "pubg", "tencent.ig", "freefire", "dts.freefire", "efootball", "pes",
        "fifa", "ea.gp", "activision", "callofduty", "roblox", "minecraft",
        "genshin", "mobilelegends", "brawlstars", "clash", "subway", "asphalt", "game"
    )

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == ShizukuEngine.REQUEST_CODE_SHIZUKU) {
                updateShizukuUi()
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "✅ تم ربط محرك Shizuku بنجاح!", Toast.LENGTH_SHORT).show()
                }
            }
        }

    private val shizukuBinderListener = Shizuku.OnBinderReceivedListener {
        updateShizukuUi()
    }

    private val statsLoop = object : Runnable {
        override fun run() {
            refreshSystemTelemetry()
            handler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvShizukuStatus = findViewById(R.id.tvShizukuStatus)
        tvShizukuDesc = findViewById(R.id.tvShizukuDesc)
        btnConnectShizuku = findViewById(R.id.btnConnectShizuku)

        tvRamPercent = findViewById(R.id.tvRamPercent)
        tvRamDetails = findViewById(R.id.tvRamDetails)
        tvTempValue = findViewById(R.id.tvTempValue)
        tvBatteryLevel = findViewById(R.id.tvBatteryLevel)
        tvPingValue = findViewById(R.id.tvPingValue)
        tvJitterValue = findViewById(R.id.tvJitterValue)
        progressRam = findViewById(R.id.progressRam)
        tvGamesHeader = findViewById(R.id.tvGamesHeader)

        val recycler = findViewById<RecyclerView>(R.id.recyclerGames)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = GamesAdapter(emptyList()) { game ->
            launchGameWithTurbo(game)
        }
        recycler.adapter = adapter

        try {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderListener)
        } catch (_: Exception) {
        }

        requestBasicPermissions()
        setupButtons()
        updateShizukuUi()
        loadInstalledApps()
    }

    private fun requestBasicPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }

    private fun updateShizukuUi() {
        when {
            ShizukuEngine.hasPermission() -> {
                tvShizukuStatus.text = "حالة محرك Shizuku: متصل ونشط ✅"
                tvShizukuStatus.setTextColor(ContextCompat.getColor(this, R.color.neon_green))
                tvShizukuDesc.text = "صلاحيات النظام مفعّلة: إغلاق عميق للتطبيقات + تثبيت تردد المعالج"
                btnConnectShizuku.text = "مفعّل ⚡"
            }
            ShizukuEngine.isBinderAlive() -> {
                tvShizukuStatus.text = "حالة محرك Shizuku: بانتظار الإذن ⚠️"
                tvShizukuStatus.setTextColor(ContextCompat.getColor(this, R.color.neon_amber))
                tvShizukuDesc.text = "خدمة Shizuku تعمل! اضغط على الزر لمنح الصلاحية"
                btnConnectShizuku.text = "منح الإذن"
            }
            ShizukuEngine.isShizukuInstalled(this) -> {
                tvShizukuStatus.text = "حالة محرك Shizuku: مثبت ولكن متوقف ⏸️"
                tvShizukuStatus.setTextColor(ContextCompat.getColor(this, R.color.neon_amber))
                tvShizukuDesc.text = "افتح تطبيق Shizuku واضغط Start ثم ارجع هنا"
                btnConnectShizuku.text = "فتح Shizuku"
            }
            else -> {
                tvShizukuStatus.text = "حالة محرك Shizuku: غير مثبت ℹ️"
                tvShizukuStatus.setTextColor(ContextCompat.getColor(this, R.color.neon_cyan))
                tvShizukuDesc.text = "التطبيق يعمل بالوضع القياسي، وثبّت Shizuku للحصول على أقصى قوة"
                btnConnectShizuku.text = "فحص الحالة"
            }
        }
    }

    private fun setupButtons() {
        btnConnectShizuku.setOnClickListener {
            when {
                ShizukuEngine.hasPermission() -> {
                    uiScope.launch {
                        val count = withContext(Dispatchers.IO) {
                            ShizukuEngine.applyMonsterTweaks()
                        }
                        Toast.makeText(
                            this@MainActivity,
                            "⚡ تم تطبيق $count تحسينات على مستوى النظام!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                ShizukuEngine.isBinderAlive() -> {
                    ShizukuEngine.requestPermission()
                }
                ShizukuEngine.isShizukuInstalled(this) -> {
                    packageManager.getLaunchIntentForPackage(ShizukuEngine.SHIZUKU_PACKAGE)?.let {
                        startActivity(it)
                    }
                }
                else -> {
                    updateShizukuUi()
                    Toast.makeText(
                        this,
                        "قم بتثبيت تطبيق Shizuku وتفعيله لفتح صلاحيات النظام",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        findViewById<Button>(R.id.btnBoostNow).setOnClickListener {
            uiScope.launch {
                val (freed, deepStopped) = withContext(Dispatchers.IO) {
                    SystemBooster.boostRam(this@MainActivity)
                }
                refreshSystemTelemetry()
                val msg = if (deepStopped > 0) {
                    "⚡ تم تحرير $freed MB وإيقاف $deepStopped تطبيقات في الخلفية نهائياً!"
                } else {
                    "⚡ تم تنظيف الرام وتحرير $freed MB بنجاح!"
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
            }
        }

        findViewById<Button>(R.id.btnToggleHud).setOnClickListener {
            startFloatingHudIfPermitted()
        }

        findViewById<Button>(R.id.btnModeEco).setOnClickListener {
            uiScope.launch {
                withContext(Dispatchers.IO) {
                    ShizukuEngine.restoreBalancedTweaks()
                }
                SystemBooster.setDoNotDisturb(this@MainActivity, false)
                SystemBooster.lockScreenBrightness(this@MainActivity, 95)
                Toast.makeText(this@MainActivity, "❄️ تم تفعيل وضع التبريد وتوفير البطارية", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnModeBalanced).setOnClickListener {
            uiScope.launch {
                withContext(Dispatchers.IO) {
                    ShizukuEngine.restoreBalancedTweaks()
                    SystemBooster.boostRam(this@MainActivity)
                }
                Toast.makeText(this@MainActivity, "⚖️ الوضع المتوازن نشط", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnModeMonster).setOnClickListener {
            activateMonsterMode()
        }

        findViewById<Button>(R.id.btnToggleCrosshairMain).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                requestOverlayPermission()
                return@setOnClickListener
            }
            val intent = Intent(this, FloatingHudService::class.java).apply {
                action = FloatingHudService.ACTION_TOGGLE_CROSSHAIR
            }
            ContextCompat.startForegroundService(this, intent)
        }

        findViewById<Button>(R.id.btnQuickDns).setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Fast Gaming DNS", "one.one.one.one"))
            Toast.makeText(
                this,
                "📋 تم نسخ عنوان one.one.one.one — اختر Private DNS والصقه لتقليل البينج",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        val btnToggleAll = findViewById<Button>(R.id.btnToggleAllApps)
        btnToggleAll.setOnClickListener {
            showingAllApps = !showingAllApps
            if (showingAllApps) {
                adapter.updateList(allAppsList)
                tvGamesHeader.text = "كل التطبيقات المثبتة (${allAppsList.size})"
                btnToggleAll.text = "الألعاب فقط"
            } else {
                val displayList = gamesOnlyList.ifEmpty { allAppsList }
                adapter.updateList(displayList)
                tvGamesHeader.text = "مكتبة الألعاب (${displayList.size})"
                btnToggleAll.text = "عرض كل التطبيقات"
            }
        }
    }

    private fun activateMonsterMode() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(
                this,
                "امنح صلاحية عدم الإزعاج لحظر الإشعارات أثناء اللعب",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        } else {
            SystemBooster.setDoNotDisturb(this, true)
        }
        SystemBooster.lockScreenBrightness(this, 230)
        startFloatingHudIfPermitted()

        uiScope.launch {
            val (freed, deepStopped) = withContext(Dispatchers.IO) {
                ShizukuEngine.applyMonsterTweaks()
                SystemBooster.boostRam(this@MainActivity)
            }
            val extra = if (deepStopped > 0) " + إيقاف $deepStopped تطبيق" else ""
            Toast.makeText(
                this@MainActivity,
                "🔥 وضع الوحش نشط! تحرير $freed MB$extra",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun requestOverlayPermission() {
        Toast.makeText(
            this,
            "يرجى تفعيل إذن الظهور فوق التطبيقات",
            Toast.LENGTH_LONG
        ).show()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun startFloatingHudIfPermitted() {
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission()
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, FloatingHudService::class.java))
        Toast.makeText(this, "🎮 تم تشغيل الشريط العائم بنجاح!", Toast.LENGTH_SHORT).show()
    }

    private fun launchGameWithTurbo(game: GameItem) {
        SystemBooster.setDoNotDisturb(this, true)
        if (Settings.canDrawOverlays(this)) {
            ContextCompat.startForegroundService(this, Intent(this, FloatingHudService::class.java))
        }

        uiScope.launch {
            val (freed, _) = withContext(Dispatchers.IO) {
                ShizukuEngine.applyMonsterTweaks(game.packageName)
                SystemBooster.boostRam(this@MainActivity, keepPackage = game.packageName)
            }
            Toast.makeText(
                this@MainActivity,
                "🚀 تشغيل ${game.name} بأقصى أداء (تحرير $freed MB)...",
                Toast.LENGTH_SHORT
            ).show()

            val launchIntent = packageManager.getLaunchIntentForPackage(game.packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                Toast.makeText(this@MainActivity, "تعذر فتح التطبيق", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadInstalledApps() {
        uiScope.launch {
            val result = withContext(Dispatchers.IO) {
                val pm = packageManager
                val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                val parsed = mutableListOf<GameItem>()

                for (app in apps) {
                    if (app.packageName == packageName) continue
                    if (pm.getLaunchIntentForPackage(app.packageName) == null) continue

                    val label = pm.getApplicationLabel(app).toString()
                    val icon = pm.getApplicationIcon(app)
                    @Suppress("DEPRECATION")
                    val isGameFlag = (app.category == ApplicationInfo.CATEGORY_GAME) ||
                            ((app.flags and ApplicationInfo.FLAG_IS_GAME) != 0)
                    val pkgLower = app.packageName.lowercase()
                    val isKnownGame = knownGameKeywords.any { pkgLower.contains(it) }

                    parsed.add(
                        GameItem(
                            name = label,
                            packageName = app.packageName,
                            icon = icon,
                            isDetectedGame = isGameFlag || isKnownGame
                        )
                    )
                }
                parsed.sortedWith(
                    compareByDescending<GameItem> { it.isDetectedGame }.thenBy { it.name.lowercase() }
                )
            }

            allAppsList = result
            gamesOnlyList = result.filter { it.isDetectedGame }
            val initialDisplay = gamesOnlyList.ifEmpty { allAppsList }
            adapter.updateList(initialDisplay)
            tvGamesHeader.text = if (gamesOnlyList.isNotEmpty()) {
                "مكتبة الألعاب المكتشفة (${gamesOnlyList.size})"
            } else {
                "التطبيقات الجاهزة للتسريع (${allAppsList.size})"
            }
        }
    }

    private fun refreshSystemTelemetry() {
        val ram = SystemBooster.getRamStats(this)
        val usedMb = ram.totalMb - ram.availableMb
        tvRamPercent.text = "${ram.usedPercent}%"
        tvRamDetails.text = String.format("%.1f / %.1f GB", usedMb / 1024f, ram.totalMb / 1024f)
        progressRam.progress = ram.usedPercent

        val bat = SystemBooster.getBatteryStats(this)
        tvTempValue.text = "${bat.tempCelsius}°C"
        tvBatteryLevel.text = "الشحن: ${bat.level}%"

        uiScope.launch {
            val net = withContext(Dispatchers.IO) { SystemBooster.measureNetworkTelemetry() }
            if (net.pingMs > 0) {
                tvPingValue.text = "${net.pingMs} ms"
                tvJitterValue.text = "Jitter: ${net.jitterMs} ms"
            } else {
                tvPingValue.text = "Offline"
                tvJitterValue.text = "Jitter: --"
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateShizukuUi()
        handler.post(statsLoop)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(statsLoop)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderListener)
        } catch (_: Exception) {
        }
        uiScope.cancel()
    }
}
