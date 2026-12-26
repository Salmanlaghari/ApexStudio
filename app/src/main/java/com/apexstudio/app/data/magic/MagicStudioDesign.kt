package com.apexstudio.app.data.magic

/** Presentation style for Magic Studio's grade list. */
enum class MagicStudioDesign(val storedValue: String) {
    CARDS("cards"),
    TABLE("table");

    companion object {
        fun fromStoredValue(value: String?): MagicStudioDesign =
            entries.firstOrNull { it.storedValue == value } ?: TABLE
    }
}