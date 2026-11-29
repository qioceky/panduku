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

/** Helper tampilan programatik bergaya soft-neobrutalism: latar krem, kartu putih
 *  berbingkai hitam, tombol kuning/teal dengan teks hitam tebal. */
object Ui {
    val INK: Int = Color.parseColor("#141414")
    val CREAM: Int = Color.parseColor("#F7F3E8")
    val YELLOW: Int = Color.parseColor("#FFD93D")
    val TEAL: Int = Color.parseColor("#0E7C66")
    val WHITE: Int = Color.WHITE
    val MUTED: Int = Color.parseColor("#5A5A5A")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun cardBg(ctx: Context, fill: Int = WHITE, radiusDp: Int = 10, strokeDp: Int = 2): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setStroke(dp(ctx, strokeDp), INK)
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
            background = cardBg(ctx, WHITE, 8, 1)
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

    fun button(ctx: Context, text: String, fill: Int = YELLOW, textColor: Int = INK): Button = Button(ctx).apply {
        this.text = text
        textSize = 14f
        setTextColor(textColor)
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        background = cardBg(ctx, fill, 8, 2)
        setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(ctx, 10) }
    }

    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = cardBg(ctx)
        setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(ctx, 14) }
    }

    fun spacer(ctx: Context, hDp: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, hDp))
    }
}
