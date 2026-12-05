package com.twoverse.app.call

import android.content.Context
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** A short log of what each call actually did on this phone. Holds no addresses or keys. */
class CallReport(context: Context) {
    private val prefs = context.getSharedPreferences("call_report", Context.MODE_PRIVATE)
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")

    @Synchronized
    fun add(line: String) {
        val lines = (text().split('\n').filter { it.isNotEmpty() } + "${LocalTime.now().format(clock)} $line").takeLast(120)
        prefs.edit().putString("lines", lines.joinToString("\n")).apply()
    }

    fun text(): String = prefs.getString("lines", "")!!

    fun clear() = prefs.edit().clear().apply()
}

data class Relay(val urls: List<String>, val user: String, val password: String)
