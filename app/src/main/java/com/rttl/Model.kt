package com.rttl

import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale

/** Languages recognised offline by Parakeet v3 and translated offline by ML Kit. */
enum class Lang(val code: String, val label: String, val tag: String, val mlkit: String) {
    EN("en", "English", "en-US", TranslateLanguage.ENGLISH),
    HU("hu", "Magyar", "hu-HU", TranslateLanguage.HUNGARIAN),
    CS("cs", "Čeština", "cs-CZ", TranslateLanguage.CZECH),
    SK("sk", "Slovenčina", "sk-SK", TranslateLanguage.SLOVAK),
    PL("pl", "Polski", "pl-PL", TranslateLanguage.POLISH),
    DE("de", "Deutsch", "de-DE", TranslateLanguage.GERMAN),
    FR("fr", "Français", "fr-FR", TranslateLanguage.FRENCH),
    ES("es", "Español", "es-ES", TranslateLanguage.SPANISH),
    IT("it", "Italiano", "it-IT", TranslateLanguage.ITALIAN),
    PT("pt", "Português", "pt-PT", TranslateLanguage.PORTUGUESE),
    NL("nl", "Nederlands", "nl-NL", TranslateLanguage.DUTCH),
    RO("ro", "Română", "ro-RO", TranslateLanguage.ROMANIAN),
    HR("hr", "Hrvatski", "hr-HR", TranslateLanguage.CROATIAN),
    SL("sl", "Slovenščina", "sl-SI", TranslateLanguage.SLOVENIAN),
    BG("bg", "Български", "bg-BG", TranslateLanguage.BULGARIAN),
    EL("el", "Ελληνικά", "el-GR", TranslateLanguage.GREEK),
    UK("uk", "Українська", "uk-UA", TranslateLanguage.UKRAINIAN),
    RU("ru", "Русский", "ru-RU", TranslateLanguage.RUSSIAN),
    DA("da", "Dansk", "da-DK", TranslateLanguage.DANISH),
    SV("sv", "Svenska", "sv-SE", TranslateLanguage.SWEDISH),
    FI("fi", "Suomi", "fi-FI", TranslateLanguage.FINNISH),
    ET("et", "Eesti", "et-EE", TranslateLanguage.ESTONIAN),
    LV("lv", "Latviešu", "lv-LV", TranslateLanguage.LATVIAN),
    LT("lt", "Lietuvių", "lt-LT", TranslateLanguage.LITHUANIAN),
    MT("mt", "Malti", "mt-MT", TranslateLanguage.MALTESE);

    val locale: Locale get() = Locale.forLanguageTag(tag)

    companion object {
        val primary = listOf(EN, HU, CS)
        fun of(code: String?): Lang = entries.firstOrNull { it.code == code } ?: EN
    }
}

data class Msg(
    val id: String,
    val from: String,
    val lang: Lang,
    val original: String,
    val translated: String?,
    val final: Boolean,
    val mine: Boolean,
    val time: Long = System.currentTimeMillis(),
    val sentTo: Int = -1, // own messages: phones it went to (0 = nobody connected)
)

val AVATARS = listOf("🙂", "😎", "🦊", "🐻", "🐱", "🐶", "🦁", "🐼", "🐸", "🦉", "🌻", "⭐", "🚀", "⚽", "🎧", "☕",
    "🇭🇺", "🇨🇿", "🇸🇰", "🇬🇧", "🇮🇪", "🇺🇸", "🇩🇪", "🇦🇹", "🇵🇱", "🇷🇴", "🇭🇷", "🇸🇮", "🇮🇹", "🇫🇷", "🇪🇸", "🇺🇦", "🇪🇺")

enum class Screen { HOME, CHECKS, SHARE, SESSION, LOG }

data class Session(val id: String, val host: String)

/** A participant and how it is linked to the host (-1 = is the host, 1 = BLE, 2 = Bluetooth, 3 = Wi-Fi, 0 = connecting). */
data class Peer(val name: String, val lang: String, val link: Int, val host: Boolean)
