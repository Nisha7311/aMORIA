package com.twoverse.app.data

import android.content.Context

/** Appearance choices on this phone, keyed by account id. Signing out keeps them. */
class AppearancePreferences(context: Context) : AppearanceStore {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    override fun read(userId: String): String? = prefs.getString("user_$userId", null)

    override fun write(userId: String, document: String) {
        prefs.edit().putString("user_$userId", document).apply()
    }

    override var lastUser: String
        get() = prefs.getString("last_user", "")!!
        set(value) = prefs.edit().putString("last_user", value).apply()
}
