package id.panduku

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Panel floating PanduKu: gelembung "P" yang bisa digeser, ketuk untuk membuka panel.
 *  Tab: PANDU (baca layar -> petunjuk), CHAT, RINGKAS, TRANSLATE.
 *  Panel hanya menampilkan hasil; user menerapkan sendiri jawabannya. */
class FloatingService : Service() {

    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var resultView: TextView? = null
    private var inputView: EditText? = null
    private var actionButton: Button? = null
    private var currentTab = "PANDU"
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundWithNotification()
        showBubble()
    }

    override fun onDestroy() {
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble = null; panel = null
        super.onDestroy()
    }

    private fun startForegroundWithNotification() {
        val channelId = "panduku_floating"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(channelId, "PanduKu Floating", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        val notif = builder
            .setContentTitle("PanduKu aktif")
            .setContentText("Panel pemandu belajar melayang. Ketuk gelembung P untuk membuka.")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, notif)
            }
        } catch (_: Exception) {
            try { startForeground(1, notif) } catch (_: Exception) {}
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun showBubble() {
        val tv = TextView(this).apply {
            text = "P"
            textSize = 20f
            setTextColor(Ui.INK)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = Ui.cardBg(this@FloatingService, Ui.YELLOW, 28, 2)
            val s = Ui.dp(this@FloatingService, 56)
            layoutParams = LinearLayout.LayoutParams(s, s)
        }
        val params = WindowManager.LayoutParams(
            Ui.dp(this, 56), Ui.dp(this, 56), overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = Ui.dp(this@FloatingService, 16)
            y = Ui.dp(this@FloatingService, 180)
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        tv.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                    params.x = startX + dx; params.y = startY + dy
                    try { wm.updateViewLayout(tv, params) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }
        bubble = tv
        try { wm.addView(tv, params) } catch (_: Exception) {
            Toast.makeText(this, "Izin tampil di atas aplikasi lain belum diberikan.", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun togglePanel() {
        if (panel == null) buildPanel()
        val p = panel ?: return
        val params = panelParams ?: return
        if (p.visibility == View.VISIBLE) {
            p.visibility = View.GONE
        } else {
            p.visibility = View.VISIBLE
            try { wm.updateViewLayout(p, params) } catch (_: Exception) {}
        }
    }

    private fun buildPanel() {
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.cardBg(ctx, Ui.CREAM, 14, 2)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
        }

        val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(Ui.title(ctx, "PanduKu", 18f).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(smallBtn(ctx, "Tutup") { panel?.visibility = View.GONE })
        header.addView(smallBtn(ctx, "Matikan") { stopSelf() })
        root.addView(header)

        val tabs = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        listOf("PANDU", "CHAT", "RINGKAS", "TRANSLATE").forEach { tab ->
            tabs.addView(smallBtn(ctx, tab) { selectTab(tab) }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = Ui.dp(ctx, 4)
                }
            })
        }
        root.addView(tabs)

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 260)
            ).apply { topMargin = Ui.dp(ctx, 8) }
            background = Ui.cardBg(ctx, Ui.WHITE, 8, 1)
        }
        val result = Ui.body(ctx, "Pilih tab, lalu tekan tombol aksinya.").apply {
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
        }
        scroll.addView(result)
        root.addView(scroll)
        resultView = result

        val input = Ui.input(ctx, "Tulis di sini (untuk Chat / Translate / teks ringkasan)", multiLine = true)
        root.addView(input)
        inputView = input

        val action = Ui.button(ctx, "Baca Layar & Minta Petunjuk")
        action.setOnClickListener { runAction() }
        root.addView(action)
        actionButton = action

        val copy = Ui.button(ctx, "Salin Hasil", fill = Ui.WHITE)
        copy.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("PanduKu", resultView?.text ?: ""))
            Toast.makeText(ctx, "Hasil disalin.", Toast.LENGTH_SHORT).show()
        }
        root.addView(copy)

        val dm = resources.displayMetrics
        val params = WindowManager.LayoutParams(
            (dm.widthPixels * 0.94).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = Ui.dp(ctx, 60)
        }
        panelParams = params
        panel = root
        root.visibility = View.GONE
        try { wm.addView(root, params) } catch (_: Exception) {}
    }

    private fun smallBtn(ctx: Context, text: String, onClick: () -> Unit): Button = Button(ctx).apply {
        this.text = text
        textSize = 12f
        setTextColor(Ui.INK)
        isAllCaps = false
        background = Ui.cardBg(ctx, Ui.WHITE, 8, 1)
        setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 4), Ui.dp(ctx, 8), Ui.dp(ctx, 4))
        setOnClickListener { onClick() }
    }

    private fun selectTab(tab: String) {
        currentTab = tab
        actionButton?.text = when (tab) {
            "PANDU" -> "Baca Layar & Minta Petunjuk"
            "CHAT" -> "Kirim Chat"
            "RINGKAS" -> "Ringkas Layar / Teks"
            else -> "Terjemahkan Layar / Teks"
        }
        resultView?.text = when (tab) {
            "PANDU" -> "Buka soal/materi di aplikasi lain, lalu tekan tombol di bawah. PanduKu membaca layar dan memberi petunjuk bertahap."
            "CHAT" -> "Tulis pertanyaanmu di kotak bawah, lalu Kirim Chat. Untuk chat dengan foto, pakai menu Chat dengan Foto di aplikasi utama."
            "RINGKAS" -> "Tekan tombol untuk meringkas layar yang sedang tampil, atau tulis/tempel teks dulu lalu ringkas teks itu."
            else -> "Tekan tombol untuk menerjemahkan layar ke Bahasa Indonesia, atau tulis teks dulu. Bahasa tujuan bisa diganti di aplikasi utama."
        }
    }

    private fun setBusy(b: Boolean, label: String? = null) {
        busy = b
        actionButton?.isEnabled = !b
        if (b) resultView?.text = label ?: "Memproses…"
    }

    private fun showResult(text: String?, error: String?) {
        setBusy(false)
        resultView?.text = when {
            error != null -> "Gagal: $error"
            text.isNullOrBlank() -> "Tidak ada hasil."
            else -> text
        }
    }

    private fun readScreenOrWarn(): ScreenReader.Snap? {
        val svc = PanduAccessibilityService.instance
        if (svc == null) {
            showResult(null, "Layanan aksesibilitas PanduKu belum aktif. Aktifkan di Pengaturan > Aksesibilitas > PanduKu — Baca Layar.")
            return null
        }
        val snap = svc.readScreen()
        if (snap == null || snap.text.isBlank()) {
            showResult(null, "Layar tidak terbaca (kosong). Coba buka aplikasinya lagi lalu tekan tombolnya.")
            return null
        }
        if (snap.hasPassword) {
            showResult(null, "Terdeteksi layar login (ada kolom password). PanduKu tidak memproses layar login. Selesaikan login dulu, lalu buka soal/materinya.")
            return null
        }
        return snap
    }

    private fun runAction() {
        if (busy) return
        val inputText = inputView?.text?.toString()?.trim().orEmpty()
        when (currentTab) {
            "PANDU" -> {
                val snap = readScreenOrWarn() ?: return
                setBusy(true, "Membaca layar & meminta petunjuk…")
                Prefs.incStat(this, "pandu")
                AiClient.ask(this, Prompts.TUTOR, "Isi layar:\n${snap.text}") { t, e -> showResult(t, e) }
            }
            "CHAT" -> {
                if (inputText.isBlank()) { showResult(null, "Tulis pertanyaan dulu."); return }
                setBusy(true, "Mengirim chat…")
                Prefs.incStat(this, "chat")
                AiClient.ask(this, Prompts.CHAT, inputText) { t, e -> showResult(t, e) }
            }
            "RINGKAS" -> {
                val source = if (inputText.isNotBlank()) inputText else (readScreenOrWarn()?.text ?: return)
                setBusy(true, "Meringkas…")
                Prefs.incStat(this, "ringkas")
                AiClient.ask(this, Prompts.SUMMARIZE, source) { t, e -> showResult(t, e) }
            }
            else -> {
                val source = if (inputText.isNotBlank()) inputText else (readScreenOrWarn()?.text ?: return)
                setBusy(true, "Menerjemahkan…")
                Prefs.incStat(this, "translate")
                AiClient.translate(this, source, Prefs.translateTarget(this)) { t, e -> showResult(t, e) }
            }
        }
    }
}
