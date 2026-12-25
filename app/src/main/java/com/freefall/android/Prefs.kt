package com.freefall.android

import android.content.Context

enum class Provider(val id: String, val defaultModel: String) {
    GEMINI("gemini", "gemini-2.5-flash"),
    OPENROUTER("openrouter", "google/gemini-2.5-flash");

    companion object {
        fun fromId(id: String?): Provider =
            entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("freefall_prefs", Context.MODE_PRIVATE)

    var provider: Provider
        get() = Provider.fromId(sp.getString("provider", Provider.GEMINI.id))
        set(value) = sp.edit().putString("provider", value.id).apply()

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(value) = sp.edit().putString("api_key", value.trim()).apply()

    var modelId: String
        get() {
            val saved = sp.getString("model_id", "") ?: ""
            return saved.ifBlank { provider.defaultModel }
        }
        set(value) = sp.edit().putString("model_id", value.trim()).apply()

    var dryRun: Boolean
        get() = sp.getBoolean("dry_run", true)
        set(value) = sp.edit().putBoolean("dry_run", value).apply()
}
