package com.freefall.android

import android.content.Context

enum class Provider(val id: String, val defaultModel: String) {
    GEMINI("gemini", "gemini-2.5-flash"),
    OPENROUTER("openrouter", "openrouter/free");

    companion object {
        fun fromId(id: String?): Provider =
            entries.firstOrNull { it.id == id } ?: OPENROUTER
    }
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("freefall_prefs", Context.MODE_PRIVATE)

    var provider: Provider
        get() = Provider.fromId(sp.getString("provider", Provider.OPENROUTER.id))
        set(value) = sp.edit().putString("provider", value.id).apply()

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(value) = sp.edit().putString("api_key", value.trim()).apply()

    var modelId: String
        get() {
            val saved = (sp.getString("model_id", "") ?: "").replace(" ", "")
            return saved.ifBlank { provider.defaultModel }
        }
        set(value) = sp.edit().putString("model_id", value.replace(" ", "").trim()).apply()

    var dryRun: Boolean
        get() = false
        set(value) = sp.edit().putBoolean("dry_run", false).apply()
}
