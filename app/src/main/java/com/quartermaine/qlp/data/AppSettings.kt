package com.quartermaine.qlp.data

import android.content.Context
import java.security.MessageDigest

/** Small persistent settings: chosen printer and the admin PIN (stored as a hash). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("qlp", Context.MODE_PRIVATE)

    var printerAddress: String?
        get() = prefs.getString("printer_address", null)
        set(value) { prefs.edit().putString("printer_address", value).apply() }

    val hasPin: Boolean get() = prefs.getString("pin_hash", null) != null

    fun setPin(pin: String) { prefs.edit().putString("pin_hash", hash(pin)).apply() }

    fun checkPin(pin: String): Boolean = prefs.getString("pin_hash", null) == hash(pin)

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("qlp:" + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }
}
