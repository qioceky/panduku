package id.panduku

import android.Manifest
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Aplikasi utama PanduKu: pasang API key sendiri, atur izin, tampilan floating
 *  (transparan/kaca), gaya jawaban, riwayat, pengingat, dan cek pembaruan. */
class MainActivity : ComponentActivity() {

    companion object { const val CURRENT_VERSION = "1.3.0" }

    private lateinit var statusView: TextView
    private lateinit var statsView: TextView
    private lateinit var chartView: StatChartView
    private lateinit var keyInput: EditText
    private lateinit var extraInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var timeoutInput: EditText
    private lateinit var targetInput: EditText
    private lateinit var customInput: EditText
    private lateinit var testResult: TextView
    private lateinit var updateResult: TextView
    private lateinit var historyView: TextView
    private lateinit var reminderView: TextView
    private val providerButtons = mutableMapOf<String, android.widget.Button>()
    private val themeButtons = mutableMapOf<String, android.widget.Button>()
    private val sizeButtons = mutableMapOf<String, android.widget.Button>()
    private val styleButtons = mutableMapOf<String, android.widget.Button>()
    private val langButtons = mutableMapOf<String, android.widget.Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        if (!Prefs.darkSoftMigrated(this)) {
            Prefs.setPanelTheme(this, Prefs.THEME_GELAP)
            Prefs.setDarkSoftMigrated(this)
        }
        buildUi()
        loadPrefs()
    }

    override fun onResume() {
        super.onResume()
        if (::statusView.isInitialized) refreshStatus()
    }

    private fun choiceRow(
        parent: LinearLayout,
        options: List<Pair<String, String>>,
        store: MutableMap<String, android.widget.Button>,
        onPick: (String) -> Unit
    ) {
        val ctx = this
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEach { (id, labelText) ->
            val b = Ui.button(ctx, labelText, fill = Ui.WHITE).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    topMargin = Ui.dp(ctx, 4); marginEnd = Ui.dp(ctx, 4)
                }
                setOnClickListener { onPick(id) }
            }
            store[id] = b
            row.addView(b)
        }
        parent.addView(row)
    }

    private fun sliderRow(
        parent: LinearLayout, labelText: String, min: Int, max: Int, initial: Int,
        suffix: String, onChange: (Int) -> Unit
    ) {
        val ctx = this
        val valueView = Ui.muted(ctx, "")
        parent.addView(Ui.label(ctx, labelText))
        parent.addView(valueView)
        val seek = SeekBar(ctx).apply {
            this.max = max - min
            progress = initial - min
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        fun updateLabel() { valueView.text = "${seek.progress + min}$suffix" }
        updateLabel()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                updateLabel()
                if (fromUser) onChange(progress + min)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        parent.addView(seek)
    }

    private fun buildUi() {
        val ctx = this
        val scroll = ScrollView(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.CREAM)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 24))
        }
        scroll.addView(root)

        root.addView(Ui.title(ctx, "PanduKu", 28f))
        root.addView(Ui.muted(ctx, "Pemandu belajar floating: baca layar, petunjuk bertahap, latihan, flashcard, ringkas, translate, chat foto. API key pakai milikmu sendiri."))

        // ---- Status ----
        val statusCard = Ui.card(ctx)
        statusCard.addView(Ui.label(ctx, "Status"))
        statusView = Ui.body(ctx, "…")
        statusCard.addView(statusView)
        statusCard.addView(Ui.button(ctx, "Buka Pengaturan Aksesibilitas", fill = Ui.WHITE).apply {
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                catch (_: Exception) { toast("Tidak bisa membuka pengaturan aksesibilitas.") }
            }
        })
        statusCard.addView(Ui.button(ctx, "Minta Izin Tampil di Atas Aplikasi Lain", fill = Ui.WHITE).apply {
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } catch (_: Exception) { toast("Tidak bisa membuka pengaturan overlay.") }
            }
        })
        root.addView(statusCard)

        // ---- AI ----
        val aiCard = Ui.card(ctx)
        aiCard.addView(Ui.label(ctx, "Provider AI"))
        choiceRow(
            aiCard,
            listOf(Prefs.PROVIDER_GEMINI to "Gemini", Prefs.PROVIDER_CHATGPT to "ChatGPT", Prefs.PROVIDER_GROK to "Grok"),
            providerButtons
        ) { id -> savePrefs(); Prefs.setProvider(ctx, id); loadPrefs(); toast("Provider dipilih.") }
        aiCard.addView(Ui.label(ctx, "API Key (milikmu sendiri)"))
        keyInput = Ui.input(ctx, "Tempel API key di sini", password = true)
        aiCard.addView(keyInput)
        aiCard.addView(Ui.label(ctx, "API Key Cadangan (opsional, satu per baris)"))
        extraInput = Ui.input(ctx, "Key cadangan bila key utama limit", multiLine = true)
        aiCard.addView(extraInput)
        aiCard.addView(Ui.label(ctx, "Model"))
        modelInput = Ui.input(ctx, "Nama model")
        aiCard.addView(modelInput)
        aiCard.addView(Ui.label(ctx, "Batas Waktu (detik)"))
        timeoutInput = Ui.input(ctx, "60")
        aiCard.addView(timeoutInput)
        aiCard.addView(Ui.label(ctx, "Bahasa Tujuan Translate (kode, mis. id / en)"))
        targetInput = Ui.input(ctx, "id")
        aiCard.addView(targetInput)
        aiCard.addView(Ui.button(ctx, "Simpan Pengaturan").apply {
            setOnClickListener { savePrefs(); toast("Pengaturan disimpan.") }
        })
        aiCard.addView(Ui.button(ctx, "Tes API", fill = Ui.WHITE).apply {
            setOnClickListener {
                savePrefs()
                testResult.text = "Menguji API…"
                AiClient.ask(ctx, "Balas singkat saja.", "Balas dengan kata: OK") { t, e ->
                    testResult.text = if (e != null) "Tes gagal: $e" else "Tes berhasil. Balasan AI: ${t?.take(120)}"
                }
            }
        })
        testResult = Ui.muted(ctx, "")
        aiCard.addView(testResult)
        root.addView(aiCard)

        // ---- Gaya jawaban ----
        val styleCard = Ui.card(ctx)
        styleCard.addView(Ui.label(ctx, "Gaya Jawaban AI"))
        choiceRow(
            styleCard,
            listOf("singkat" to "Singkat", "lengkap" to "Lengkap", "langkah" to "Langkah"),
            styleButtons
        ) { id -> Prefs.setAnswerStyle(ctx, id); refreshStatus() }
        styleCard.addView(Ui.label(ctx, "Bahasa Jawaban"))
        choiceRow(styleCard, listOf("id" to "Indonesia", "en" to "English"), langButtons) { id ->
            Prefs.setAnswerLang(ctx, id); refreshStatus()
        }
        styleCard.addView(Ui.label(ctx, "Instruksi Tambahan (opsional)"))
        customInput = Ui.input(ctx, "Mis. jelaskan seperti ke anak SMP", multiLine = true)
        styleCard.addView(customInput)
        styleCard.addView(Ui.button(ctx, "Simpan Gaya Jawaban", fill = Ui.WHITE).apply {
            setOnClickListener {
                Prefs.setCustomInstruction(ctx, customInput.text.toString())
                toast("Gaya jawaban disimpan.")
            }
        })
        root.addView(styleCard)

        // ---- Tampilan floating ----
        val lookCard = Ui.card(ctx)
        lookCard.addView(Ui.label(ctx, "Tampilan Floating (Transparan / Kaca)"))
        lookCard.addView(Ui.muted(ctx, "Tema Gelap = gaya Dark Soft (gelap lembut, aksen mint). Tema Kaca = putih transparan tembus pandang. Blur belakang butuh Android 12+ dan dukungan perangkat; bila tidak didukung, panel tetap transparan tanpa blur."))
        choiceRow(
            lookCard,
            listOf(
                Prefs.THEME_GELAP to "Gelap", Prefs.THEME_KACA to "Kaca",
                Prefs.THEME_PUTIH to "Putih", Prefs.THEME_KERTAS to "Kertas"
            ),
            themeButtons
        ) { id -> Prefs.setPanelTheme(ctx, id); refreshStatus() }
        sliderRow(lookCard, "Transparansi Panel", 30, 100, Prefs.panelOpacity(ctx), "% terlihat") {
            Prefs.setPanelOpacity(ctx, it)
        }
        sliderRow(lookCard, "Blur Belakang Panel", 0, 40, Prefs.blurRadius(ctx), "") {
            Prefs.setBlurRadius(ctx, it)
        }
        lookCard.addView(Ui.label(ctx, "Ukuran Panel"))
        choiceRow(lookCard, listOf("kecil" to "Kecil", "sedang" to "Sedang", "besar" to "Besar"), sizeButtons) { id ->
            Prefs.setPanelSize(ctx, id); refreshStatus()
        }
        sliderRow(lookCard, "Ukuran Gelembung P", 44, 72, Prefs.bubbleSize(ctx), " dp") {
            Prefs.setBubbleSize(ctx, it)
        }
        sliderRow(lookCard, "Transparansi Gelembung P", 40, 100, Prefs.bubbleOpacity(ctx), "% terlihat") {
            Prefs.setBubbleOpacity(ctx, it)
        }
        lookCard.addView(Ui.button(ctx, "Terapkan Tampilan").apply {
            setOnClickListener {
                if (FloatingService.isRunning) {
                    val intent = Intent(ctx, FloatingService::class.java).setAction(FloatingService.ACTION_REFRESH)
                    try { startService(intent) } catch (_: Exception) {}
                    toast("Tampilan diterapkan ke panel yang aktif.")
                } else {
                    toast("Tampilan disimpan. Berlaku saat panel diaktifkan.")
                }
            }
        })
        root.addView(lookCard)

        // ---- Pakai ----
        val useCard = Ui.card(ctx)
        useCard.addView(Ui.label(ctx, "Pakai PanduKu"))
        useCard.addView(Ui.button(ctx, "Aktifkan Panel Floating").apply {
            setOnClickListener {
                if (!Settings.canDrawOverlays(ctx)) {
                    toast("Berikan izin tampil di atas aplikasi lain dulu.")
                    return@setOnClickListener
                }
                val intent = Intent(ctx, FloatingService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
                else startService(intent)
                toast("Panel floating aktif. Ketuk gelembung P.")
            }
        })
        useCard.addView(Ui.button(ctx, "Matikan Panel Floating", fill = Ui.WHITE).apply {
            setOnClickListener { stopService(Intent(ctx, FloatingService::class.java)); toast("Panel floating dimatikan.") }
        })
        useCard.addView(Ui.button(ctx, "Buka Mode Web", fill = Ui.WHITE).apply {
            setOnClickListener { startActivity(Intent(ctx, WebActivity::class.java)) }
        })
        useCard.addView(Ui.button(ctx, "Chat dengan Foto", fill = Ui.WHITE).apply {
            setOnClickListener { startActivity(Intent(ctx, ChatActivity::class.java)) }
        })
        root.addView(useCard)

        // ---- Pengingat ----
        val reminderCard = Ui.card(ctx)
        reminderCard.addView(Ui.label(ctx, "Pengingat Belajar Harian"))
        reminderView = Ui.body(ctx, "")
        reminderCard.addView(reminderView)
        reminderCard.addView(Ui.button(ctx, "Pilih Jam Pengingat", fill = Ui.WHITE).apply {
            setOnClickListener {
                TimePickerDialog(ctx, { _, h, m ->
                    Prefs.setReminderTime(ctx, h, m)
                    if (Prefs.reminderEnabled(ctx)) ReminderReceiver.schedule(ctx)
                    refreshStatus()
                }, Prefs.reminderHour(ctx), Prefs.reminderMinute(ctx), true).show()
            }
        })
        reminderCard.addView(Ui.button(ctx, "Aktifkan / Matikan Pengingat", fill = Ui.WHITE).apply {
            setOnClickListener {
                val now = !Prefs.reminderEnabled(ctx)
                Prefs.setReminderEnabled(ctx, now)
                if (now) ReminderReceiver.schedule(ctx) else ReminderReceiver.cancel(ctx)
                toast(if (now) "Pengingat belajar aktif." else "Pengingat belajar dimatikan.")
                refreshStatus()
            }
        })
        root.addView(reminderCard)

        // ---- Statistik ----
        val statCard = Ui.card(ctx)
        statCard.addView(Ui.label(ctx, "Statistik Pemakaian"))
        chartView = StatChartView(ctx)
        chartView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 140)
        )
        statCard.addView(chartView)
        statsView = Ui.body(ctx, "")
        statCard.addView(statsView)
        root.addView(statCard)

        // ---- Riwayat ----
        val historyCard = Ui.card(ctx)
        historyCard.addView(Ui.label(ctx, "Riwayat Hasil"))
        historyView = Ui.body(ctx, "")
        historyCard.addView(historyView)
        historyCard.addView(Ui.button(ctx, "Bagikan Riwayat", fill = Ui.WHITE).apply {
            setOnClickListener {
                val text = History.exportText(ctx)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                try { startActivity(Intent.createChooser(intent, "Bagikan riwayat PanduKu")) }
                catch (_: Exception) { toast("Tidak ada aplikasi untuk membagikan.") }
            }
        })
        historyCard.addView(Ui.button(ctx, "Hapus Riwayat", fill = Ui.WHITE).apply {
            setOnClickListener { History.clear(ctx); refreshStatus(); toast("Riwayat dihapus.") }
        })
        root.addView(historyCard)

        // ---- Pembaruan + Tentang ----
        val aboutCard = Ui.card(ctx)
        aboutCard.addView(Ui.label(ctx, "Pembaruan"))
        aboutCard.addView(Ui.button(ctx, "Periksa Pembaruan", fill = Ui.WHITE).apply {
            setOnClickListener { checkUpdate() }
        })
        updateResult = Ui.muted(ctx, "Versi terpasang: v$CURRENT_VERSION")
        aboutCard.addView(updateResult)
        aboutCard.addView(Ui.label(ctx, "Tentang"))
        aboutCard.addView(
            Ui.body(
                ctx,
                "PanduKu v$CURRENT_VERSION — pemandu belajar. PanduKu membaca teks layar lewat aksesibilitas hanya saat kamu menekan tombolnya, lalu meminta petunjuk ke AI dengan API key milikmu sendiri. PanduKu tidak menekan tombol, tidak mengisi jawaban, dan tidak memproses layar login. Terapkan sendiri petunjuknya di aplikasimu."
            )
        )
        root.addView(aboutCard)

        setContentView(scroll)
    }

    private fun checkUpdate() {
        updateResult.text = "Memeriksa pembaruan…"
        val main = Handler(Looper.getMainLooper())
        Thread {
            try {
                val conn = URL("https://api.github.com/repos/qioceky/panduku/releases/latest")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText() ?: ""
                if (code !in 200..299) throw Exception("HTTP $code")
                val tag = JSONObject(text).optString("tag_name", "")
                val url = JSONObject(text).optString("html_url", "")
                main.post {
                    updateResult.text = when {
                        tag.isBlank() -> "Tidak bisa membaca versi terbaru."
                        tag.removePrefix("v") == CURRENT_VERSION -> "Sudah versi terbaru (v$CURRENT_VERSION)."
                        else -> "Ada versi baru: $tag (terpasang v$CURRENT_VERSION)."
                    }
                    if (tag.isNotBlank() && tag.removePrefix("v") != CURRENT_VERSION && url.isNotBlank()) {
                        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                main.post { updateResult.text = "Gagal memeriksa pembaruan: ${e.message}" }
            }
        }.start()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun accessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val comp = ComponentName(this, PanduAccessibilityService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(comp, ignoreCase = true) }
    }

    private fun refreshStatus() {
        val a11y = if (accessibilityEnabled()) "Aktif" else "Belum aktif"
        val overlay = if (Settings.canDrawOverlays(this)) "Diberikan" else "Belum diberikan"
        val provider = Prefs.provider(this)
        val hasKey = Prefs.allKeys(this, provider).isNotEmpty()
        statusView.text = "Aksesibilitas (Baca Layar): $a11y\nIzin overlay: $overlay\nProvider aktif: $provider — API key: ${if (hasKey) "terisi" else "belum diisi"}\nModel: ${Prefs.model(this, provider)}"

        val stats = listOf(
            "Pandu" to Prefs.stat(this, "pandu"),
            "Foto" to Prefs.stat(this, "foto"),
            "Chat" to Prefs.stat(this, "chat"),
            "Ringkas" to Prefs.stat(this, "ringkas"),
            "Translate" to Prefs.stat(this, "translate"),
            "Latihan" to Prefs.stat(this, "latihan"),
            "Kartu" to Prefs.stat(this, "kartu"),
            "Teks" to Prefs.stat(this, "teks"),
            "Web" to Prefs.stat(this, "web")
        )
        chartView.setData(stats)
        statsView.text = stats.joinToString("\n") { "${it.first}: ${it.second}x" }

        val entries = History.list(this)
        historyView.text = if (entries.isEmpty()) {
            "Belum ada riwayat. Hasil AI akan tersimpan otomatis."
        } else {
            entries.take(8).joinToString("\n") { "• [${History.formatTime(it.ts)}] ${it.tab}: ${it.title}" } +
                if (entries.size > 8) "\n…dan ${entries.size - 8} lainnya (lihat di tab Riwayat panel)." else ""
        }

        reminderView.text = "Status: ${if (Prefs.reminderEnabled(this)) "Aktif" else "Mati"} — jam ${"%02d:%02d".format(Prefs.reminderHour(this), Prefs.reminderMinute(this))} setiap hari."

        fun highlight(map: Map<String, android.widget.Button>, active: String) {
            map.forEach { (id, b) ->
                val isActive = id == active
                b.background = Ui.cardBg(this, if (isActive) Ui.ACCENT else Ui.WHITE, 14, 1)
                b.setTextColor(if (isActive) Ui.INK_DARK else Ui.INK)
            }
        }
        highlight(providerButtons, provider)
        highlight(themeButtons, Prefs.panelTheme(this))
        highlight(sizeButtons, Prefs.panelSize(this))
        highlight(styleButtons, Prefs.answerStyle(this))
        highlight(langButtons, Prefs.answerLang(this))
    }

    private fun loadPrefs() {
        val provider = Prefs.provider(this)
        keyInput.setText(Prefs.apiKey(this, provider))
        extraInput.setText(Prefs.extraKeys(this, provider))
        modelInput.setText(Prefs.model(this, provider))
        timeoutInput.setText(Prefs.timeoutSec(this).toString())
        targetInput.setText(Prefs.translateTarget(this))
        customInput.setText(Prefs.customInstruction(this))
        refreshStatus()
    }

    private fun savePrefs() {
        val provider = Prefs.provider(this)
        Prefs.setApiKey(this, provider, keyInput.text.toString())
        Prefs.setExtraKeys(this, provider, extraInput.text.toString())
        Prefs.setModel(this, provider, modelInput.text.toString())
        timeoutInput.text.toString().trim().toIntOrNull()?.let { Prefs.setTimeoutSec(this, it) }
        Prefs.setTranslateTarget(this, targetInput.text.toString())
        Prefs.setCustomInstruction(this, customInput.text.toString())
        refreshStatus()
    }
}

/** Grafik batang sederhana untuk statistik pemakaian. */
class StatChartView(ctx: Context) : View(ctx) {
    private var data: List<Pair<String, Int>> = emptyList()
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.TEAL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.INK; textSize = 26f; textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.INK; textSize = 26f; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }

    fun setData(d: List<Pair<String, Int>>) {
        data = d
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) return
        val maxVal = maxOf(1, data.maxOf { it.second })
        val slot = width.toFloat() / data.size
        val barW = slot * 0.55f
        val topPad = 36f
        val bottomPad = 34f
        val chartH = height - topPad - bottomPad
        data.forEachIndexed { i, (_, v) ->
            val cx = slot * i + slot / 2
            val h = chartH * (v.toFloat() / maxVal)
            canvas.drawRect(cx - barW / 2, topPad + (chartH - h), cx + barW / 2, topPad + chartH, barPaint)
            canvas.drawText(v.toString(), cx, topPad + (chartH - h) - 8f, valuePaint)
            canvas.drawText(data[i].first.take(4), cx, height - 8f, textPaint)
        }
    }
}
