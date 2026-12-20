package com.rttl

import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale

enum class Lang(val code: String, val label: String, val tag: String, val mlkit: String) {
    EN("en", "English", "en-US", TranslateLanguage.ENGLISH),
    HU("hu", "Magyar", "hu-HU", TranslateLanguage.HUNGARIAN),
    CS("cs", "Čeština", "cs-CZ", TranslateLanguage.CZECH);

    val locale: Locale get() = Locale.forLanguageTag(tag)

    companion object {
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
