package id.panduku

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.util.Base64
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
import java.io.ByteArrayOutputStream
import java.util.Locale

/** Panel floating PanduKu: gelembung "P" yang bisa digeser (snap ke tepi),
 *  ketuk untuk membuka panel. Tema panel bisa transparan/kaca dengan slider
 *  opacity + blur (Android 12+). Tab: PANDU, CHAT, RINGKAS, TRANSLATE,
 *  LATIHAN, KARTU (flashcard), TEKS, RIWAYAT.
 *  Panel hanya menampilkan hasil; user menerapkan sendiri jawabannya. */
class FloatingService : Service() {

    companion object {
        @Volatile var isRunning: Boolean = false
            private set
        const val ACTION_REFRESH = "id.panduku.REFRESH_FLOATING"
    }

    private data class ThemeColors(val bg: Int, val card: Int, val ink: Int, val muted: Int, val stroke: Int)

    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelVisible = false
    private var resultView: TextView? = null
    private var inputView: EditText? = null
    private var actionButton: Button? = null
    private var secondaryRow: LinearLayout? = null
    private var secondaryA: Button? = null
    private var secondaryB: Button? = null
    private val tabButtons = mutableMapOf<String, Button>()
    private var currentTab = "PANDU"
    private var busy = false
    private var tts: TextToSpeech? = null

    private val bufferLines = LinkedHashSet<String>()
    private var latihanFull: String = ""
    private var latihanShowKey = false
    private var cards: List<Pair<String, String>> = emptyList()
    private var cardIndex = 0
    private var cardBack = false
    private var historyIndex = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundWithNotification()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_REFRESH) refreshViews()
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        tts?.stop(); tts?.shutdown(); tts = null
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble = null; panel = null
        super.onDestroy()
    }

    private fun refreshViews() {
        val wasVisible = panelVisible
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble = null; panel = null; panelVisible = false
        showBubble()
        if (wasVisible) {
            buildPanel()
            panel?.visibility = View.VISIBLE
            panelVisible = true
        }
    }

    // ---------- Tema transparan ----------
    private fun withAlpha(color: Int, percent: Int): Int {
        val a = (255 * percent.coerceIn(0, 100) / 100)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun themeColors(): ThemeColors {
        val op = Prefs.panelOpacity(this)
        return when (Prefs.panelTheme(this)) {
            Prefs.THEME_KERTAS, Prefs.THEME_KREM -> ThemeColors(
                withAlpha(Color.parseColor("#FAF5EC"), op), withAlpha(Color.parseColor("#FFFDF8"), maxOf(op, 88)),
                Color.parseColor("#38322B"), Color.parseColor("#8A8175"), Color.parseColor("#E9E0CF")
            )
            Prefs.THEME_GELAP -> ThemeColors(
                withAlpha(Ui.CREAM, op), withAlpha(Ui.CARD, maxOf(op, 85)),
                Ui.INK, Ui.MUTED, Ui.BORDER
            )
            Prefs.THEME_PUTIH -> ThemeColors(
                withAlpha(Color.WHITE, op), withAlpha(Color.WHITE, maxOf(op, 85)),
                Color.parseColor("#38322B"), Color.parseColor("#8A8175"), Color.parseColor("#E9E0CF")
            )
            else -> ThemeColors( // kaca
                withAlpha(Color.WHITE, op), withAlpha(Color.WHITE, minOf(op + 15, 95)),
                Color.parseColor("#38322B"), Color.parseColor("#8A8175"),
                withAlpha(Color.WHITE, 200)
            )
        }
    }

    private fun glassBg(fill: Int, radiusDp: Int, stroke: Int, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = Ui.dp(this@FloatingService, radiusDp).toFloat()
            setStroke(Ui.dp(this@FloatingService, strokeDp), stroke)
        }

    private fun applyBlur(params: WindowManager.LayoutParams) {
        val blur = Prefs.blurRadius(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blur > 0) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = blur
        }
    }

    // ---------- Foreground ----------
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

    // ---------- Gelembung ----------
    private fun showBubble() {
        val size = Prefs.bubbleSize(this)
        val tv = TextView(this).apply {
            text = "P"
            textSize = 20f
            setTextColor(Ui.INK_DARK)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = glassBg(withAlpha(Ui.ACCENT, Prefs.bubbleOpacity(this@FloatingService)), size / 2, Ui.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@FloatingService, size), Ui.dp(this@FloatingService, size))
        }
        val params = WindowManager.LayoutParams(
            Ui.dp(this, size), Ui.dp(this, size), overlayType(),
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
                    if (!moved) {
                        togglePanel()
                    } else {
                        // Snap ke tepi kiri/kanan terdekat.
                        val screenW = resources.displayMetrics.widthPixels
                        val sizePx = Ui.dp(this@FloatingService, size)
                        params.x = if (params.x + sizePx / 2 < screenW / 2) 0 else screenW - sizePx
                        try { wm.updateViewLayout(tv, params) } catch (_: Exception) {}
                    }
                    true
                }
                else -> false
            }
        }
        bubble = tv
        bubbleParams = params
        try { wm.addView(tv, params) } catch (_: Exception) {
            Toast.makeText(this, "Izin tampil di atas aplikasi lain belum diberikan.", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun togglePanel() {
        if (panel == null) buildPanel()
        val p = panel ?: return
        if (p.visibility == View.VISIBLE) {
            p.visibility = View.GONE
            panelVisible = false
        } else {
            p.visibility = View.VISIBLE
            panelVisible = true
        }
    }

    // ---------- Panel ----------
    private fun buildPanel() {
        val ctx = this
        val th = themeColors()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = glassBg(th.bg, 16, th.stroke, 1)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
        }

        val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val titleView = TextView(ctx).apply {
            text = "PanduKu"
            textSize = 18f
            setTextColor(th.ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(titleView)
        header.addView(smallBtn(ctx, "Tutup", th) { panel?.visibility = View.GONE; panelVisible = false })
        header.addView(smallBtn(ctx, "Matikan", th) { stopSelf() })
        root.addView(header)

        // Panel bisa digeser lewat header.
        var hDownX = 0f; var hDownY = 0f; var hStartX = 0; var hStartY = 0
        header.setOnTouchListener { _, e ->
            val params = panelParams ?: return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { hDownX = e.rawX; hDownY = e.rawY; hStartX = params.x; hStartY = params.y; true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = hStartX + (e.rawX - hDownX).toInt()
                    params.y = hStartY + (e.rawY - hDownY).toInt()
                    try { wm.updateViewLayout(root, params) } catch (_: Exception) {}
                    true
                }
                else -> false
            }
        }

        val tabRows = listOf(
            listOf("PANDU", "CHAT", "RINGKAS", "TRANSLATE"),
            listOf("LATIHAN", "KARTU", "TEKS", "RIWAYAT")
        )
        tabRows.forEach { tabs ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = Ui.dp(ctx, 6) }
            }
            tabs.forEach { tab ->
                val tabBtn = smallBtn(ctx, tab, th) { selectTab(tab) }
                tabButtons[tab] = tabBtn
                row.addView(tabBtn.apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = Ui.dp(ctx, 4)
                    }
                })
            }
            root.addView(row)
        }

        val resultHeight = when (Prefs.panelSize(ctx)) {
            "kecil" -> 180
            "besar" -> 340
            else -> 260
        }
        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, resultHeight)
            ).apply { topMargin = Ui.dp(ctx, 8) }
            background = glassBg(th.card, 10, th.stroke, 1)
        }
        val result = TextView(ctx).apply {
            text = "Pilih tab, lalu tekan tombol aksinya."
            textSize = 14f
            setTextColor(th.ink)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
        }
        scroll.addView(result)
        root.addView(scroll)
        resultView = result

        val input = EditText(ctx).apply {
            hint = "Tulis di sini (Chat / Translate / teks)"
            textSize = 14f
            setTextColor(th.ink)
            setHintTextColor(th.muted)
            background = glassBg(th.card, 10, th.stroke, 1)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 10))
            minLines = 2
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        root.addView(input)
        inputView = input

        val secRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        val secA = smallBtn(ctx, "", th) { runSecondary(true) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(ctx, 4) }
        }
        val secB = smallBtn(ctx, "", th) { runSecondary(false) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        secRow.addView(secA); secRow.addView(secB)
        root.addView(secRow)
        secondaryRow = secRow; secondaryA = secA; secondaryB = secB

        val action = Button(ctx).apply {
            text = "Baca Layar & Minta Petunjuk"
            textSize = 14f
            setTextColor(Ui.INK_DARK)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isAllCaps = false
            background = glassBg(Ui.ACCENT, 14, Ui.BORDER, 1)
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 10), Ui.dp(ctx, 14), Ui.dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
            setOnClickListener { runAction() }
        }
        root.addView(action)
        actionButton = action

        val bottomRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        bottomRow.addView(smallBtn(ctx, "Salin Hasil", th) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("PanduKu", resultView?.text ?: ""))
            Toast.makeText(ctx, "Hasil disalin.", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(ctx, 4) }
        })
        bottomRow.addView(smallBtn(ctx, "Bacakan", th) { speakResult() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        root.addView(bottomRow)

        val dm = resources.displayMetrics
        val widthFrac = when (Prefs.panelSize(ctx)) {
            "kecil" -> 0.82
            "besar" -> 0.98
            else -> 0.94
        }
        val params = WindowManager.LayoutParams(
            (dm.widthPixels * widthFrac).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = Ui.dp(ctx, 60)
        }
        applyBlur(params)
        panelParams = params
        panel = root
        root.visibility = View.GONE
        panelVisible = false
        try { wm.addView(root, params) } catch (_: Exception) {}
        selectTab(currentTab)
    }

    private fun smallBtn(ctx: Context, text: String, th: ThemeColors, onClick: () -> Unit): Button = Button(ctx).apply {
        this.text = text
        textSize = 12f
        setTextColor(th.ink)
        isAllCaps = false
        background = glassBg(th.card, 8, th.stroke, 1)
        setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 4), Ui.dp(ctx, 8), Ui.dp(ctx, 4))
        setOnClickListener { onClick() }
    }

    private fun speakResult() {
        val text = resultView?.text?.toString().orEmpty()
        if (text.isBlank()) return
        if (tts == null) {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("id", "ID")
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "panduku")
                }
            }
        } else {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "panduku")
        }
    }

    private fun selectTab(tab: String) {
        currentTab = tab
        val th = themeColors()
        tabButtons.forEach { (id, b) ->
            val isActive = id == tab
            b.background = glassBg(if (isActive) Ui.ACCENT else th.card, 8, th.stroke, 1)
            b.setTextColor(if (isActive) Ui.INK_DARK else th.ink)
        }
        actionButton?.text = when (tab) {
            "PANDU" -> "Baca Layar & Minta Petunjuk"
            "CHAT" -> "Kirim Chat"
            "RINGKAS" -> "Ringkas Layar / Teks"
            "TRANSLATE" -> "Terjemahkan Layar / Teks"
            "LATIHAN" -> "Buatkan Soal Latihan"
            "KARTU" -> "Buatkan Flashcard"
            "TEKS" -> "Jelaskan Teks Ini"
            else -> "Muat Riwayat"
        }
        val sec = when (tab) {
            "PANDU" -> "Foto Layar" to "Tambah Bacaan"
            "LATIHAN" -> "Lihat Kunci" to "Sembunyikan Kunci"
            "KARTU" -> "Balik Kartu" to "Kartu Berikutnya"
            "TEKS" -> "Dari Clipboard" to "Bersihkan Teks"
            "RIWAYAT" -> "Sebelumnya" to "Berikutnya"
            "CHAT" -> "Chat dengan Foto" to "Bersihkan Teks"
            else -> null
        }
        if (sec == null) {
            secondaryRow?.visibility = View.GONE
        } else {
            secondaryRow?.visibility = View.VISIBLE
            secondaryA?.text = sec.first
            secondaryB?.text = sec.second
        }
        resultView?.text = when (tab) {
            "PANDU" -> "Buka soal/materi di aplikasi lain, lalu tekan tombol di bawah. PanduKu membaca layar dan memberi petunjuk bertahap.\n\nFoto Layar: untuk soal berupa gambar. Tambah Bacaan: kumpulkan beberapa layar (geser sendiri lalu tambah) sebelum minta petunjuk."
            "CHAT" -> "Tulis pertanyaanmu di kotak bawah, lalu Kirim Chat. Tombol Chat dengan Foto membuka layar chat foto."
            "RINGKAS" -> "Tekan tombol untuk meringkas layar yang sedang tampil, atau tulis/tempel teks dulu lalu ringkas teks itu."
            "TRANSLATE" -> "Tekan tombol untuk menerjemahkan layar, atau tulis teks dulu. Bahasa tujuan bisa diganti di aplikasi utama."
            "LATIHAN" -> "Buatkan 5 soal latihan dari layar yang tampil atau dari teks yang kamu tulis. Kunci jawaban disembunyikan dulu."
            "KARTU" -> "Buatkan flashcard dari layar/teks. Balik Kartu untuk melihat jawaban, Kartu Berikutnya untuk lanjut."
            "TEKS" -> "Tempel teks atau ambil dari clipboard, lalu minta dijelaskan. Cocok untuk teks panjang, istilah sulit, atau soal dari chat."
            else -> "Tekan Muat Riwayat untuk melihat hasil-hasil sebelumnya. Gunakan Sebelumnya/Berikutnya untuk berpindah."
        }
    }

    private fun setBusy(b: Boolean, label: String? = null) {
        busy = b
        actionButton?.isEnabled = !b
        if (b) resultView?.text = label ?: "Memproses…"
    }

    private fun showResult(text: String?, error: String?, saveHistory: Boolean = true) {
        setBusy(false)
        resultView?.text = when {
            error != null -> "Gagal: $error"
            text.isNullOrBlank() -> "Tidak ada hasil."
            else -> text
        }
        if (saveHistory && error == null && !text.isNullOrBlank()) {
            History.add(this, currentTab, text)
        }
    }

    private fun readScreenOrWarn(): ScreenReader.Snap? {
        val svc = PanduAccessibilityService.instance
        if (svc == null) {
            showResult(null, "Layanan aksesibilitas PanduKu belum aktif. Aktifkan di Pengaturan > Aksesibilitas > PanduKu — Baca Layar.", saveHistory = false)
            return null
        }
        val snap = svc.readScreen()
        if (snap == null || snap.text.isBlank()) {
            showResult(null, "Layar tidak terbaca (kosong). Coba Foto Layar untuk soal berupa gambar.", saveHistory = false)
            return null
        }
        if (snap.hasPassword) {
            showResult(null, "Terdeteksi layar login (ada kolom password). PanduKu tidak memproses layar login. Selesaikan login dulu, lalu buka soal/materinya.", saveHistory = false)
            return null
        }
        return snap
    }

    private fun sourceText(inputText: String): String? {
        if (inputText.isNotBlank()) return inputText
        return readScreenOrWarn()?.text
    }

    private fun runAction() {
        if (busy) return
        val inputText = inputView?.text?.toString()?.trim().orEmpty()
        when (currentTab) {
            "PANDU" -> {
                val snap = readScreenOrWarn() ?: return
                snap.text.lineSequence().forEach { bufferLines.add(it) }
                val source = bufferLines.joinToString("\n").take(9000)
                bufferLines.clear()
                setBusy(true, "Membaca layar & meminta petunjuk…")
                Prefs.incStat(this, "pandu")
                AiClient.ask(this, Prompts.TUTOR, "Isi layar:\n$source") { t, e -> showResult(t, e) }
            }
            "CHAT" -> {
                if (inputText.isBlank()) { showResult(null, "Tulis pertanyaan dulu.", saveHistory = false); return }
                setBusy(true, "Mengirim chat…")
                Prefs.incStat(this, "chat")
                AiClient.ask(this, Prompts.CHAT, inputText) { t, e -> showResult(t, e) }
            }
            "RINGKAS" -> {
                val source = sourceText(inputText) ?: return
                setBusy(true, "Meringkas…")
                Prefs.incStat(this, "ringkas")
                AiClient.ask(this, Prompts.SUMMARIZE, source) { t, e -> showResult(t, e) }
            }
            "TRANSLATE" -> {
                val source = sourceText(inputText) ?: return
                setBusy(true, "Menerjemahkan…")
                Prefs.incStat(this, "translate")
                AiClient.translate(this, source, Prefs.translateTarget(this)) { t, e -> showResult(t, e) }
            }
            "LATIHAN" -> {
                val source = sourceText(inputText) ?: return
                setBusy(true, "Membuat soal latihan…")
                Prefs.incStat(this, "latihan")
                AiClient.ask(this, Prompts.LATIHAN, source) { t, e ->
                    if (e == null && !t.isNullOrBlank()) {
                        latihanFull = t
                        latihanShowKey = false
                        val soal = t.substringBefore("KUNCI:").trim()
                        showResult(soal, null)
                    } else showResult(t, e)
                }
            }
            "KARTU" -> {
                val source = sourceText(inputText) ?: return
                setBusy(true, "Membuat flashcard…")
                Prefs.incStat(this, "kartu")
                AiClient.ask(this, Prompts.KARTU, source) { t, e ->
                    if (e == null && !t.isNullOrBlank()) {
                        cards = parseCards(t)
                        cardIndex = 0; cardBack = false
                        if (cards.isEmpty()) showResult(t, null) else { showCard(); History.add(this, "KARTU", t) }
                    } else showResult(t, e)
                }
            }
            "TEKS" -> {
                val source = sourceText(inputText) ?: return
                setBusy(true, "Menjelaskan teks…")
                Prefs.incStat(this, "teks")
                AiClient.ask(this, Prompts.TEKS, source) { t, e -> showResult(t, e) }
            }
            else -> { // RIWAYAT
                val entries = History.list(this)
                if (entries.isEmpty()) {
                    showResult("Riwayat masih kosong. Hasil AI berikutnya akan tersimpan otomatis di sini.", null, saveHistory = false)
                } else {
                    historyIndex = 0
                    showHistoryEntry(entries)
                }
            }
        }
    }

    private fun parseCards(text: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        text.lineSequence().forEach { line ->
            val clean = line.trim().removePrefix("-").trim()
            if (clean.startsWith("DEPAN:")) {
                val parts = clean.split("|")
                if (parts.size >= 2) {
                    val front = parts[0].removePrefix("DEPAN:").trim()
                    val back = parts.drop(1).joinToString("|").removePrefix(" BELAKANG:").removePrefix("BELAKANG:").trim()
                    if (front.isNotBlank()) out.add(front to back)
                }
            }
        }
        return out
    }

    private fun showCard() {
        if (cards.isEmpty()) return
        val (front, back) = cards[cardIndex]
        resultView?.text = "Kartu ${cardIndex + 1}/${cards.size}\n\n" +
            if (cardBack) "BELAKANG:\n$back" else "DEPAN:\n$front\n\n(Tekan Balik Kartu untuk jawaban)"
    }

    private fun showHistoryEntry(entries: List<History.Entry>) {
        if (entries.isEmpty()) return
        historyIndex = historyIndex.coerceIn(0, entries.size - 1)
        val e = entries[historyIndex]
        resultView?.text = "Riwayat ${historyIndex + 1}/${entries.size} — ${e.tab} — ${History.formatTime(e.ts)}\n\n${e.body}"
    }

    private fun runSecondary(isA: Boolean) {
        when (currentTab) {
            "PANDU" -> if (isA) photoScreen() else addReading()
            "LATIHAN" -> {
                if (latihanFull.isBlank()) return
                latihanShowKey = isA
                resultView?.text = if (isA) latihanFull else latihanFull.substringBefore("KUNCI:").trim()
            }
            "KARTU" -> {
                if (cards.isEmpty()) return
                if (isA) {
                    cardBack = !cardBack
                } else {
                    cardIndex = (cardIndex + 1) % cards.size
                    cardBack = false
                }
                showCard()
            }
            "TEKS" -> {
                if (isA) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
                    if (clip.isNullOrBlank()) {
                        Toast.makeText(this, "Clipboard kosong.", Toast.LENGTH_SHORT).show()
                    } else {
                        inputView?.setText(clip)
                        Toast.makeText(this, "Teks clipboard ditempel.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    inputView?.setText("")
                }
            }
            "RIWAYAT" -> {
                val entries = History.list(this)
                if (entries.isEmpty()) return
                historyIndex = if (isA) {
                    (historyIndex - 1 + entries.size) % entries.size
                } else {
                    (historyIndex + 1) % entries.size
                }
                showHistoryEntry(entries)
            }
            "CHAT" -> {
                if (isA) {
                    val intent = Intent(this, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                } else {
                    inputView?.setText("")
                }
            }
        }
    }

    private fun addReading() {
        val snap = readScreenOrWarn() ?: return
        val before = bufferLines.size
        snap.text.lineSequence().forEach { bufferLines.add(it) }
        val added = bufferLines.size - before
        resultView?.text = "Bacaan ditambah: +$added baris baru. Total terkumpul: ${bufferLines.size} baris.\n\nGeser layar sendiri lalu tekan Tambah Bacaan lagi, atau tekan Baca Layar & Minta Petunjuk untuk memproses semua bacaan."
    }

    private fun photoScreen() {
        if (busy) return
        val svc = PanduAccessibilityService.instance
        if (svc == null) {
            showResult(null, "Layanan aksesibilitas PanduKu belum aktif.", saveHistory = false)
            return
        }
        setBusy(true, "Memfoto layar…")
        // Sembunyikan panel sebentar agar tidak ikut terfoto.
        panel?.visibility = View.GONE
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            svc.screenshot { bmp ->
                panel?.visibility = View.VISIBLE
                if (bmp == null) {
                    showResult(null, "Foto layar gagal. Fitur ini butuh Android 11+ dan layanan aksesibilitas aktif.", saveHistory = false)
                    return@screenshot
                }
                setBusy(true, "Foto layar terbaca. Meminta petunjuk ke AI…")
                Prefs.incStat(this, "foto")
                val scaled = scaleDown(bmp, 1280)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                AiClient.ask(
                    this, Prompts.TUTOR,
                    "Foto layar terlampir. Baca soal/materi di foto itu, lalu beri petunjuk bertahap dan penjelasan.",
                    b64
                ) { t, e -> showResult(t, e) }
            }
        }, 350)
    }

    private fun scaleDown(bmp: Bitmap, maxDim: Int): Bitmap {
        val w = bmp.width; val h = bmp.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bmp
        val ratio = maxDim.toFloat() / longest
        return Bitmap.createScaledBitmap(bmp, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }
}
