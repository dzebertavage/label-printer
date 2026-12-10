package com.quartermaine.qlp.data

import android.content.Context
import com.quartermaine.qlp.i18n.Lang
import java.security.MessageDigest

/** Small persistent settings: chosen printer and the admin PIN (stored as a hash). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("qlp", Context.MODE_PRIVATE)

    var printerAddress: String?
        get() = prefs.getString("printer_address", null)
        set(value) { prefs.edit().putString("printer_address", value).apply() }

    var language: Lang
        get() = if (prefs.getString("language", "en") == "es") Lang.ES else Lang.EN
        set(value) { prefs.edit().putString("language", if (value == Lang.ES) "es" else "en").apply() }

    /**
     * How sideways-fed labels (e.g. 3×2 fed 2" wide) are turned. The app normally works out
     * the feed direction from the printer's label measurement; these are the fallbacks.
     */
    var sidewaysWhenUnknown: Boolean
        get() = prefs.getBoolean("sideways_when_unknown", false)
        set(value) { prefs.edit().putBoolean("sideways_when_unknown", value).apply() }

    /** Turn sideways labels the other way (if they come out upside down). */
    var sidewaysFlip: Boolean
        get() = prefs.getBoolean("sideways_flip", false)
        set(value) { prefs.edit().putBoolean("sideways_flip", value).apply() }

    val hasPin: Boolean get() = prefs.getString("pin_hash", null) != null

    fun setPin(pin: String) { prefs.edit().putString("pin_hash", hash(pin)).apply() }

    fun checkPin(pin: String): Boolean = prefs.getString("pin_hash", null) == hash(pin)

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("qlp:" + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }
}
