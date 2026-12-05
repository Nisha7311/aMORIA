package com.twoverse.app.data

import android.content.Context

/** Sound choices on this phone, keyed by account id. Signing out keeps them. */
class SoundPreferences(context: Context) : SoundStore {
    private val prefs = context.getSharedPreferences("sounds", Context.MODE_PRIVATE)

    override fun read(userId: String): String? = prefs.getString("user_$userId", null)

    override fun write(userId: String, document: String) {
        prefs.edit().putString("user_$userId", document).apply()
    }
}
