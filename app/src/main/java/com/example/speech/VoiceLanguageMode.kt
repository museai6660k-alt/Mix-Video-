package com.example.speech

enum class VoiceLanguageMode(
    val primaryLocaleTag: String,
    val secondaryLocaleTag: String?,
    val chipLabel: String,
    val displayName: String
) {
    AUTO_BN_EN(
        primaryLocaleTag = "bn-BD",
        secondaryLocaleTag = "en-US",
        chipLabel = "Bengali + EN",
        displayName = "Bengali & English"
    ),
    BANGLA_BD(
        primaryLocaleTag = "bn-BD",
        secondaryLocaleTag = null,
        chipLabel = "Bengali",
        displayName = "Bengali (bn-BD)"
    ),
    ENGLISH_US(
        primaryLocaleTag = "en-US",
        secondaryLocaleTag = null,
        chipLabel = "English",
        displayName = "English (en-US)"
    )
}
