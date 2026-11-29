package id.panduku

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import org.json.JSONObject

/** Mode Web PanduKu: browser bawaan yang bisa membaca isi halaman lalu meminta
 *  petunjuk ke AI. Hasil ditampilkan di panel bawah; user menerapkan sendiri. */
class WebActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private lateinit var urlInput: EditText
    private lateinit var resultView: TextView
    private var busy = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.CREAM)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
        }
        root.addView(Ui.title(ctx, "Mode Web PanduKu", 20f))

        val urlRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        urlInput = Ui.input(ctx, "Alamat web, mis. https://…").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        urlRow.addView(urlInput)
        urlRow.addView(Ui.button(ctx, "Buka", fill = Ui.WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 2); marginStart = Ui.dp(ctx, 6) }
            setOnClickListener { loadUrl() }
        })
        root.addView(urlRow)

        webView = WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != null) urlInput.setText(url)
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        root.addView(webView)

        val readBtn = Ui.button(ctx, "Baca Halaman & Minta Petunjuk")
        readBtn.setOnClickListener { readPage(Prompts.PAGE, "web") }
        root.addView(readBtn)

        val webRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        webRow.addView(Ui.button(ctx, "Ringkas Halaman", fill = Ui.WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(ctx, 4) }
            setOnClickListener { readPage(Prompts.SUMMARIZE, "ringkas") }
        })
        webRow.addView(Ui.button(ctx, "Latihan dari Halaman", fill = Ui.WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { readPage(Prompts.LATIHAN, "latihan") }
        })
        root.addView(webRow)

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 220)
            ).apply { topMargin = Ui.dp(ctx, 8) }
            background = Ui.cardBg(ctx, Ui.WHITE, 8, 1)
        }
        resultView = Ui.body(ctx, "Buka halaman belajar, lalu tekan Baca Halaman.").apply {
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
        }
        scroll.addView(resultView)
        root.addView(scroll)

        setContentView(root)
        webView.loadUrl("https://id.wikipedia.org")
    }

    private fun loadUrl() {
        var url = urlInput.text.toString().trim()
        if (url.isBlank()) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        webView.loadUrl(url)
    }

    private fun readPage(prompt: String, statKey: String) {
        if (busy) return
        busy = true
        resultView.text = "Membaca halaman…"
        val js = try {
            assets.open("pandu_extract.js").bufferedReader().readText()
        } catch (e: Exception) {
            busy = false
            resultView.text = "Gagal memuat skrip pembaca halaman: ${e.message}"
            return
        }
        webView.evaluateJavascript(js) { raw ->
            val pageText = parseExtract(raw)
            if (pageText.isBlank()) {
                busy = false
                resultView.text = "Halaman tidak terbaca (kosong). Tunggu halaman selesai dimuat lalu coba lagi."
                return@evaluateJavascript
            }
            resultView.text = "Halaman terbaca. Meminta petunjuk ke AI…"
            Prefs.incStat(this, statKey)
            AiClient.ask(this, prompt, pageText) { t, e ->
                busy = false
                resultView.text = when {
                    e != null -> "Gagal: $e"
                    t.isNullOrBlank() -> "Tidak ada hasil dari AI."
                    else -> t
                }
                if (e == null && !t.isNullOrBlank()) History.add(this, "WEB", t)
            }
        }
    }

    /** evaluateJavascript mengembalikan string JSON yang dibungkus kutip; uraikan dua lapis. */
    private fun parseExtract(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            val inner = JSONObject("{\"v\":$raw}").optString("v", "")
            val obj = JSONObject(inner)
            val title = obj.optString("title", "")
            val url = obj.optString("url", "")
            val text = obj.optString("text", "")
            val options = obj.optString("options", "")
            val inputs = obj.optString("inputs", "")
            buildString {
                append("Judul: ").append(title).append("\n")
                append("URL: ").append(url).append("\n\n")
                append("Isi halaman:\n").append(text)
                if (options.isNotBlank()) append("\n\nPilihan yang tampil:\n").append(options)
                if (inputs.isNotBlank()) append("\n\nKolom isian:\n").append(inputs)
            }.take(9000)
        } catch (_: Exception) {
            raw.take(9000)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }
}
