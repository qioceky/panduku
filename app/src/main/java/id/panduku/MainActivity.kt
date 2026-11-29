package id.panduku

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity

/** Aplikasi utama PanduKu: pasang API key sendiri, atur izin, nyalakan panel floating. */
class MainActivity : ComponentActivity() {

    private lateinit var statusView: TextView
    private lateinit var statsView: TextView
    private lateinit var keyInput: EditText
    private lateinit var extraInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var timeoutInput: EditText
    private lateinit var targetInput: EditText
    private lateinit var testResult: TextView
    private val providerButtons = mutableMapOf<String, android.widget.Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        buildUi()
        loadPrefs()
    }

    override fun onResume() {
        super.onResume()
        if (::statusView.isInitialized) refreshStatus()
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
        root.addView(Ui.muted(ctx, "Pemandu belajar floating: baca layar, petunjuk bertahap, ringkas, translate, chat foto. API key pakai milikmu sendiri."))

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
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                } catch (_: Exception) { toast("Tidak bisa membuka pengaturan overlay.") }
            }
        })
        root.addView(statusCard)

        val aiCard = Ui.card(ctx)
        aiCard.addView(Ui.label(ctx, "Provider AI"))
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            Prefs.PROVIDER_GEMINI to "Gemini",
            Prefs.PROVIDER_CHATGPT to "ChatGPT",
            Prefs.PROVIDER_GROK to "Grok"
        ).forEach { (id, labelText) ->
            val b = Ui.button(ctx, labelText, fill = Ui.WHITE).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    topMargin = Ui.dp(ctx, 4); marginEnd = Ui.dp(ctx, 4)
                }
                setOnClickListener {
                    savePrefs()
                    Prefs.setProvider(ctx, id)
                    loadPrefs()
                    toast("Provider: $labelText")
                }
            }
            providerButtons[id] = b
            row.addView(b)
        }
        aiCard.addView(row)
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

        val statCard = Ui.card(ctx)
        statCard.addView(Ui.label(ctx, "Statistik Pemakaian"))
        statsView = Ui.body(ctx, "")
        statCard.addView(statsView)
        root.addView(statCard)

        val aboutCard = Ui.card(ctx)
        aboutCard.addView(Ui.label(ctx, "Tentang"))
        aboutCard.addView(
            Ui.body(
                ctx,
                "PanduKu v1.0.0 — pemandu belajar. PanduKu membaca teks layar lewat aksesibilitas hanya saat kamu menekan tombolnya, lalu meminta petunjuk ke AI dengan API key milikmu sendiri. PanduKu tidak menekan tombol, tidak mengisi jawaban, dan tidak memproses layar login. Terapkan sendiri petunjuknya di aplikasimu."
            )
        )
        root.addView(aboutCard)

        setContentView(scroll)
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
        statsView.text = "Pandu (baca layar): ${Prefs.stat(this, "pandu")}x\nChat: ${Prefs.stat(this, "chat")}x\nRingkas: ${Prefs.stat(this, "ringkas")}x\nTranslate: ${Prefs.stat(this, "translate")}x\nMode Web: ${Prefs.stat(this, "web")}x"
        providerButtons.forEach { (id, b) ->
            b.background = Ui.cardBg(this, if (id == provider) Ui.YELLOW else Ui.WHITE, 8, 2)
        }
    }

    private fun loadPrefs() {
        val provider = Prefs.provider(this)
        keyInput.setText(Prefs.apiKey(this, provider))
        extraInput.setText(Prefs.extraKeys(this, provider))
        modelInput.setText(Prefs.model(this, provider))
        timeoutInput.setText(Prefs.timeoutSec(this).toString())
        targetInput.setText(Prefs.translateTarget(this))
        refreshStatus()
    }

    private fun savePrefs() {
        val provider = Prefs.provider(this)
        Prefs.setApiKey(this, provider, keyInput.text.toString())
        Prefs.setExtraKeys(this, provider, extraInput.text.toString())
        Prefs.setModel(this, provider, modelInput.text.toString())
        timeoutInput.text.toString().trim().toIntOrNull()?.let { Prefs.setTimeoutSec(this, it) }
        Prefs.setTranslateTarget(this, targetInput.text.toString())
        refreshStatus()
    }
}
