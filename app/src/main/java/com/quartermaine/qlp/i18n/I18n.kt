package com.quartermaine.qlp.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Lang { EN, ES }

/**
 * The app's on-screen language. Only prompts, buttons and messages are translated;
 * coffee names and everything printed on the labels stay in English.
 *
 * [lang] is Compose state, so every screen that shows translated text redraws
 * as soon as the language switch is flipped.
 */
object I18n {
    var lang by mutableStateOf(Lang.EN)
}

/** Returns the English or Spanish version of a piece of on-screen text. */
fun tr(en: String, es: String): String = if (I18n.lang == Lang.ES) es else en
