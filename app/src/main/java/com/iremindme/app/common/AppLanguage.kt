package com.iremindme.app.common

import androidx.annotation.StringRes
import com.iremindme.app.R
import com.iremindme.app.util.emptyString

enum class AppLanguage(
    val tag: String,
    @get:StringRes val displayNameRes: Int
) {
    SYSTEM(emptyString(), R.string.language_system),
    ENGLISH("en", R.string.language_english),
    ARABIC("ar", R.string.language_arabic),
    SPANISH("es", R.string.language_spanish),
    CHINESE("zh", R.string.language_chinese);

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            val primaryTag = tag.split(",")[0].split("-")[0]
            return entries.find { it.tag == primaryTag } ?: SYSTEM
        }
    }
}
