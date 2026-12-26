package com.example.webrtccall.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    ARABIC("ar"),
    ENGLISH("en");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Global runtime localization controller for Wasl (Arabic <-> English).
 * Follows the device's system language by default and can be overridden anytime from Settings.
 */
object WaslLocale {
    @Volatile
    var currentPreference: AppLanguage = AppLanguage.SYSTEM

    fun isArabic(pref: AppLanguage = currentPreference): Boolean = when (pref) {
        AppLanguage.ARABIC -> true
        AppLanguage.ENGLISH -> false
        AppLanguage.SYSTEM -> Locale.getDefault().language.equals("ar", ignoreCase = true)
    }

    fun isEnglish(pref: AppLanguage = currentPreference): Boolean = !isArabic(pref)

    fun t(ar: String, en: String): String = if (isArabic()) ar else en

    fun languageDisplayName(pref: AppLanguage, inArabic: Boolean = isArabic()): String = when (pref) {
        AppLanguage.SYSTEM -> if (inArabic) "تلقائي (لغة الجهاز)" else "System Default"
        AppLanguage.ARABIC -> "العربية"
        AppLanguage.ENGLISH -> "English"
    }
}

val LocalWaslIsArabic = staticCompositionLocalOf { WaslLocale.isArabic() }

@Composable
fun tr(ar: String, en: String): String = if (LocalWaslIsArabic.current) ar else en
