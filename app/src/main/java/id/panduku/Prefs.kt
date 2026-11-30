package id.panduku

import android.content.Context
import android.content.SharedPreferences

/** Semua pengaturan PanduKu disimpan lokal di SharedPreferences "panduku".
 *  API key adalah milik user sendiri (BYO key), tidak pernah dikirim ke server PanduKu
 *  (PanduKu tidak punya server) — hanya ke provider AI yang dipilih user. */
object Prefs {
    const val PROVIDER_GEMINI = "gemini"
    const val PROVIDER_CHATGPT = "chatgpt"
    const val PROVIDER_GROK = "grok"

    const val THEME_KREM = "krem"
    const val THEME_KERTAS = "kertas"
    const val THEME_KACA = "kaca"
    const val THEME_GELAP = "gelap"
    const val THEME_PUTIH = "putih"

    private fun sp(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("panduku", Context.MODE_PRIVATE)

    fun provider(ctx: Context): String = sp(ctx).getString("provider", PROVIDER_GEMINI) ?: PROVIDER_GEMINI
    fun setProvider(ctx: Context, v: String) = sp(ctx).edit().putString("provider", v).apply()

    fun apiKey(ctx: Context, provider: String): String = sp(ctx).getString("key_$provider", "") ?: ""
    fun setApiKey(ctx: Context, provider: String, v: String) =
        sp(ctx).edit().putString("key_$provider", v.trim()).apply()

    fun extraKeys(ctx: Context, provider: String): String = sp(ctx).getString("extra_$provider", "") ?: ""
    fun setExtraKeys(ctx: Context, provider: String, v: String) =
        sp(ctx).edit().putString("extra_$provider", v.trim()).apply()

    fun model(ctx: Context, provider: String): String {
        val saved = sp(ctx).getString("model_$provider", "") ?: ""
        if (saved.isNotBlank()) return saved
        return defaultModel(provider)
    }
    fun setModel(ctx: Context, provider: String, v: String) =
        sp(ctx).edit().putString("model_$provider", v.trim()).apply()

    fun defaultModel(provider: String): String = when (provider) {
        PROVIDER_CHATGPT -> "gpt-4o-mini"
        PROVIDER_GROK -> "grok-4"
        else -> "gemini-2.0-flash"
    }

    fun timeoutSec(ctx: Context): Int = sp(ctx).getInt("timeout_sec", 60).coerceIn(10, 300)
    fun setTimeoutSec(ctx: Context, v: Int) = sp(ctx).edit().putInt("timeout_sec", v.coerceIn(10, 300)).apply()

    fun translateTarget(ctx: Context): String = sp(ctx).getString("translate_target", "id") ?: "id"
    fun setTranslateTarget(ctx: Context, v: String) =
        sp(ctx).edit().putString("translate_target", v.trim().ifBlank { "id" }).apply()

    fun incStat(ctx: Context, key: String) {
        val p = sp(ctx)
        p.edit().putInt("st_$key", p.getInt("st_$key", 0) + 1).apply()
    }
    fun stat(ctx: Context, key: String): Int = sp(ctx).getInt("st_$key", 0)

    /** Semua key untuk provider aktif: key utama + key cadangan (satu per baris / koma). */
    fun allKeys(ctx: Context, provider: String): List<String> {
        val list = mutableListOf<String>()
        apiKey(ctx, provider).takeIf { it.isNotBlank() }?.let { list.add(it) }
        extraKeys(ctx, provider).split(',', '\n').map { it.trim() }
            .filter { it.isNotBlank() }.forEach { if (!list.contains(it)) list.add(it) }
        return list
    }

    // ---- Tampilan floating ----
    fun panelTheme(ctx: Context): String = sp(ctx).getString("panel_theme", THEME_GELAP) ?: THEME_GELAP
    fun setPanelTheme(ctx: Context, v: String) = sp(ctx).edit().putString("panel_theme", v).apply()

    /** 30..100 persen. */
    fun panelOpacity(ctx: Context): Int = sp(ctx).getInt("panel_opacity", 70).coerceIn(30, 100)
    fun setPanelOpacity(ctx: Context, v: Int) = sp(ctx).edit().putInt("panel_opacity", v.coerceIn(30, 100)).apply()

    /** 0..40, dipakai di Android 12+ bila perangkat mendukung blur belakang jendela. */
    fun blurRadius(ctx: Context): Int = sp(ctx).getInt("blur_radius", 24).coerceIn(0, 40)
    fun setBlurRadius(ctx: Context, v: Int) = sp(ctx).edit().putInt("blur_radius", v.coerceIn(0, 40)).apply()

    /** kecil / sedang / besar */
    fun panelSize(ctx: Context): String = sp(ctx).getString("panel_size", "sedang") ?: "sedang"
    fun setPanelSize(ctx: Context, v: String) = sp(ctx).edit().putString("panel_size", v).apply()

    /** 44..72 dp */
    fun bubbleSize(ctx: Context): Int = sp(ctx).getInt("bubble_size", 56).coerceIn(44, 72)
    fun setBubbleSize(ctx: Context, v: Int) = sp(ctx).edit().putInt("bubble_size", v.coerceIn(44, 72)).apply()

    /** 40..100 persen */
    fun bubbleOpacity(ctx: Context): Int = sp(ctx).getInt("bubble_opacity", 100).coerceIn(40, 100)
    fun setBubbleOpacity(ctx: Context, v: Int) = sp(ctx).edit().putInt("bubble_opacity", v.coerceIn(40, 100)).apply()

    // ---- Gaya jawaban ----
    /** singkat / lengkap / langkah */
    fun answerStyle(ctx: Context): String = sp(ctx).getString("answer_style", "lengkap") ?: "lengkap"
    fun setAnswerStyle(ctx: Context, v: String) = sp(ctx).edit().putString("answer_style", v).apply()

    /** id / en */
    fun answerLang(ctx: Context): String = sp(ctx).getString("answer_lang", "id") ?: "id"
    fun setAnswerLang(ctx: Context, v: String) = sp(ctx).edit().putString("answer_lang", v).apply()

    fun customInstruction(ctx: Context): String = sp(ctx).getString("custom_instruction", "") ?: ""
    fun setCustomInstruction(ctx: Context, v: String) =
        sp(ctx).edit().putString("custom_instruction", v.trim()).apply()

    /** Tambahan instruksi yang ditempel ke semua prompt sistem. */
    fun styleSuffix(ctx: Context): String {
        val sb = StringBuilder()
        sb.append("\n\nGaya jawaban: ")
        sb.append(
            when (answerStyle(ctx)) {
                "singkat" -> "singkat dan padat, seperlunya saja."
                "langkah" -> "langkah demi langkah, urut dan rinci, seperti mengajar pelan-pelan."
                else -> "lengkap dengan penjelasan yang cukup."
            }
        )
        sb.append("\nBahasa jawaban: ")
        sb.append(if (answerLang(ctx) == "en") "English." else "Bahasa Indonesia.")
        val custom = customInstruction(ctx)
        if (custom.isNotBlank()) sb.append("\nInstruksi tambahan dari user: ").append(custom)
        return sb.toString()
    }

    fun darkSoftMigrated(ctx: Context): Boolean = sp(ctx).getBoolean("dark_soft_migrated", false)
    fun setDarkSoftMigrated(ctx: Context) = sp(ctx).edit().putBoolean("dark_soft_migrated", true).apply()

    // ---- Pengingat belajar ----
    fun reminderEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("reminder_on", false)
    fun setReminderEnabled(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("reminder_on", v).apply()
    fun reminderHour(ctx: Context): Int = sp(ctx).getInt("reminder_hour", 19).coerceIn(0, 23)
    fun reminderMinute(ctx: Context): Int = sp(ctx).getInt("reminder_min", 0).coerceIn(0, 59)
    fun setReminderTime(ctx: Context, h: Int, m: Int) =
        sp(ctx).edit().putInt("reminder_hour", h).putInt("reminder_min", m).apply()
}
