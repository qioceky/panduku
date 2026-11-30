package id.panduku

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Helper tampilan programatik bergaya DARK SOFT (mockup D pilihan user):
 *  latar gelap lembut #262A38, kartu #34394A membulat dengan tepi abu-biru tipis,
 *  teks terang #F0F3F8, aksen mint #6EE7B7 dengan teks gelap di atasnya,
 *  sans-serif tegas. Enak di mata, kontras jelas. */
object Ui {
    val INK: Int = Color.parseColor("#F0F3F8")        // teks terang
    val INK_DARK: Int = Color.parseColor("#14201A")   // teks di atas aksen mint
    val CREAM: Int = Color.parseColor("#262A38")      // latar gelap lembut
    val CARD: Int = Color.parseColor("#34394A")       // kartu gelap
    val BORDER: Int = Color.parseColor("#5A6278")     // tepi abu-biru
    val ACCENT: Int = Color.parseColor("#6EE7B7")     // mint (tombol utama/tab aktif)
    val ACCENT_DARK: Int = Color.parseColor("#2FA37C")
    val YELLOW: Int = ACCENT                          // sorotan = mint
    val TEAL: Int = Color.parseColor("#5ED6C0")       // grafik
    val WHITE: Int = CARD
    val MUTED: Int = Color.parseColor("#A5ACBE")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun cardBg(ctx: Context, fill: Int = CARD, radiusDp: Int = 16, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setStroke(dp(ctx, strokeDp), BORDER)
        }

    fun title(ctx: Context, text: String, sizeSp: Float = 24f): TextView = TextView(ctx).apply {
        this.text = text
        textSize = sizeSp
        setTextColor(INK)
        typeface = Typeface.DEFAULT_BOLD
    }

    fun label(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 14f
        setTextColor(INK)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(ctx, 12), 0, dp(ctx, 4))
    }

    fun body(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 14f
        setTextColor(INK)
    }

    fun muted(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 13f
        setTextColor(MUTED)
    }

    fun input(ctx: Context, hint: String, multiLine: Boolean = false, password: Boolean = false): EditText =
        EditText(ctx).apply {
            this.hint = hint
            textSize = 14f
            setTextColor(INK)
            setHintTextColor(MUTED)
            background = cardBg(ctx, CARD, 12, 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            if (multiLine) {
                minLines = 3
                gravity = android.view.Gravity.TOP
            }
            if (password) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 2) }
        }

    fun button(ctx: Context, text: String, fill: Int = ACCENT, textColor: Int = -1): Button = Button(ctx).apply {
        this.text = text
        textSize = 14f
        setTextColor(if (textColor != -1) textColor else if (fill == ACCENT) INK_DARK else INK)
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        background = cardBg(ctx, fill, 14, 1)
        elevation = dp(ctx, 2).toFloat()
        setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(ctx, 10) }
    }

    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = cardBg(ctx)
        elevation = dp(ctx, 3).toFloat()
        setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 16))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(ctx, 14) }
    }

    fun spacer(ctx: Context, hDp: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, hDp))
    }
}
