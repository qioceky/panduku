package id.panduku

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream

/** Chat AI dengan foto: pilih foto soal/materi, tulis pertanyaan, AI menjawab
 *  dengan petunjuk bertahap + penjelasan. */
class ChatActivity : ComponentActivity() {

    private lateinit var historyView: TextView
    private lateinit var inputView: EditText
    private lateinit var previewView: ImageView
    private var imageBase64: String? = null
    private var busy = false

    private val voiceInput = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val texts = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = texts?.firstOrNull().orEmpty()
        if (spoken.isNotBlank()) {
            val cur = inputView.text.toString()
            inputView.setText(if (cur.isBlank()) spoken else "$cur $spoken")
        }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp == null) {
                toast("Foto tidak bisa dibaca.")
                return@registerForActivityResult
            }
            val scaled = scaleDown(bmp, 1280)
            previewView.setImageBitmap(scaled)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            imageBase64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            toast("Foto siap dikirim.")
        } catch (e: Exception) {
            toast("Gagal memuat foto: ${e.message}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.CREAM)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
        }
        root.addView(Ui.title(ctx, "Chat dengan Foto", 20f))
        root.addView(Ui.muted(ctx, "Pilih foto soal/materi, tulis pertanyaanmu, lalu kirim."))

        previewView = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 160)
            ).apply { topMargin = Ui.dp(ctx, 8) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = Ui.cardBg(ctx, Ui.WHITE, 8, 1)
        }
        root.addView(previewView)
        root.addView(Ui.button(ctx, "Pilih Foto", fill = Ui.WHITE).apply {
            setOnClickListener { pickImage.launch("image/*") }
        })
        root.addView(Ui.button(ctx, "Input Suara", fill = Ui.WHITE).apply {
            setOnClickListener {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan pertanyaanmu")
                }
                try { voiceInput.launch(intent) }
                catch (_: Exception) { toast("Input suara tidak tersedia di HP ini.") }
            }
        })

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { topMargin = Ui.dp(ctx, 8) }
            background = Ui.cardBg(ctx, Ui.WHITE, 8, 1)
        }
        historyView = Ui.body(ctx, "Belum ada percakapan.").apply {
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
        }
        scroll.addView(historyView)
        root.addView(scroll)

        inputView = Ui.input(ctx, "Tulis pertanyaanmu…", multiLine = true)
        root.addView(inputView)
        root.addView(Ui.button(ctx, "Kirim").apply { setOnClickListener { send() } })
        root.addView(Ui.button(ctx, "Salin Percakapan", fill = Ui.WHITE).apply {
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("PanduKu Chat", historyView.text))
                toast("Percakapan disalin.")
            }
        })
        root.addView(Ui.button(ctx, "Bersihkan Percakapan", fill = Ui.WHITE).apply {
            setOnClickListener {
                historyView.text = "Belum ada percakapan."
                imageBase64 = null
                previewView.setImageBitmap(null)
            }
        })

        setContentView(root)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun scaleDown(bmp: Bitmap, maxDim: Int): Bitmap {
        val w = bmp.width; val h = bmp.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bmp
        val ratio = maxDim.toFloat() / longest
        return Bitmap.createScaledBitmap(bmp, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }

    private fun appendHistory(text: String) {
        val cur = historyView.text.toString()
        historyView.text = if (cur.startsWith("Belum ada")) text else "$cur\n\n$text"
    }

    private fun send() {
        if (busy) return
        val q = inputView.text.toString().trim()
        if (q.isBlank() && imageBase64 == null) {
            toast("Tulis pertanyaan atau pilih foto dulu.")
            return
        }
        busy = true
        appendHistory("Kamu: ${q.ifBlank { "(foto)" }}")
        appendHistory("PanduKu: memproses…")
        Prefs.incStat(this, "chat")
        val prompt = q.ifBlank { "Jelaskan isi foto ini dan bantu saya memahaminya." }
        AiClient.ask(this, Prompts.CHAT, prompt, imageBase64) { t, e ->
            busy = false
            val cur = historyView.text.toString().replace("PanduKu: memproses…", "").trimEnd()
            historyView.text = cur + "\n\nPanduKu: " + (e?.let { "Gagal: $it" } ?: (t ?: "Tidak ada hasil."))
            if (e == null && !t.isNullOrBlank()) History.add(this, "CHAT-FOTO", t)
        }
        inputView.setText("")
    }
}
