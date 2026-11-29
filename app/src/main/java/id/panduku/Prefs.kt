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
}
