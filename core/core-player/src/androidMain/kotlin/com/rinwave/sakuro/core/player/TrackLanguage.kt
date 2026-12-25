package com.rinwave.sakuro.core.player

import java.util.Locale

/** Use the system language for track names, keeping the original tag for selection. */
fun trackLanguageName(tag: String?): String? {
    val code = tag?.takeUnless { it.isBlank() || it.equals("und", ignoreCase = true) } ?: return null
    val locale = Locale.forLanguageTag(code.replace('_', '-'))
    return locale.displayName.ifBlank { code }.replaceFirstChar { it.titlecase(Locale.getDefault()) }
}
