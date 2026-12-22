package com.nexboard.ime.theme

import android.graphics.Color

data class KeyboardTheme(
    val id: String,
    val displayName: String,
    val keyboardBg: Int,
    val topBarBg: Int,
    val keyBg: Int,
    val keyPressedBg: Int,
    val specialKeyBg: Int,
    val actionKeyBg: Int,
    val keyText: Int,
    val specialKeyText: Int,
    val actionKeyText: Int,
    val subText: Int,
    val iconTint: Int,
    val chipBg: Int,
    val chipSelectedBg: Int,
    val chipText: Int,
    val chipSelectedText: Int,
    val keyShadow: Int
) {
    companion object {
        val ALL = listOf(
            KeyboardTheme(
                id = "gboard_dark",
                displayName = "Gboard Dark",
                keyboardBg = Color.parseColor("#1B1C1E"),
                topBarBg = Color.parseColor("#1B1C1E"),
                keyBg = Color.parseColor("#313338"),
                keyPressedBg = Color.parseColor("#474A52"),
                specialKeyBg = Color.parseColor("#25272B"),
                actionKeyBg = Color.parseColor("#8AB4F8"),
                keyText = Color.parseColor("#F1F3F4"),
                specialKeyText = Color.parseColor("#D2E3FC"),
                actionKeyText = Color.parseColor("#1B1C1E"),
                subText = Color.parseColor("#9AA0A6"),
                iconTint = Color.parseColor("#E8EAED"),
                chipBg = Color.parseColor("#2C2E33"),
                chipSelectedBg = Color.parseColor("#8AB4F8"),
                chipText = Color.parseColor("#E8EAED"),
                chipSelectedText = Color.parseColor("#1B1C1E"),
                keyShadow = Color.parseColor("#101113")
            ),
            KeyboardTheme(
                id = "gboard_light",
                displayName = "Gboard Light",
                keyboardBg = Color.parseColor("#ECEFF1"),
                topBarBg = Color.parseColor("#ECEFF1"),
                keyBg = Color.parseColor("#FFFFFF"),
                keyPressedBg = Color.parseColor("#DCE3EA"),
                specialKeyBg = Color.parseColor("#D8DFE6"),
                actionKeyBg = Color.parseColor("#1A73E8"),
                keyText = Color.parseColor("#202124"),
                specialKeyText = Color.parseColor("#3C4043"),
                actionKeyText = Color.parseColor("#FFFFFF"),
                subText = Color.parseColor("#5F6368"),
                iconTint = Color.parseColor("#3C4043"),
                chipBg = Color.parseColor("#DDE3EA"),
                chipSelectedBg = Color.parseColor("#1A73E8"),
                chipText = Color.parseColor("#202124"),
                chipSelectedText = Color.parseColor("#FFFFFF"),
                keyShadow = Color.parseColor("#C5CCD4")
            ),
            KeyboardTheme(
                id = "amoled_black",
                displayName = "AMOLED Pure Black",
                keyboardBg = Color.parseColor("#000000"),
                topBarBg = Color.parseColor("#000000"),
                keyBg = Color.parseColor("#1A1A1D"),
                keyPressedBg = Color.parseColor("#303036"),
                specialKeyBg = Color.parseColor("#121214"),
                actionKeyBg = Color.parseColor("#4285F4"),
                keyText = Color.parseColor("#FFFFFF"),
                specialKeyText = Color.parseColor("#C4C7C5"),
                actionKeyText = Color.parseColor("#FFFFFF"),
                subText = Color.parseColor("#8E918F"),
                iconTint = Color.parseColor("#E3E3E3"),
                chipBg = Color.parseColor("#1F1F24"),
                chipSelectedBg = Color.parseColor("#4285F4"),
                chipText = Color.parseColor("#E3E3E3"),
                chipSelectedText = Color.parseColor("#FFFFFF"),
                keyShadow = Color.parseColor("#000000")
            ),
            KeyboardTheme(
                id = "material_ocean",
                displayName = "Material Ocean Blue",
                keyboardBg = Color.parseColor("#0F1D2C"),
                topBarBg = Color.parseColor("#0F1D2C"),
                keyBg = Color.parseColor("#1E3348"),
                keyPressedBg = Color.parseColor("#2F4C6A"),
                specialKeyBg = Color.parseColor("#15273A"),
                actionKeyBg = Color.parseColor("#38BDF8"),
                keyText = Color.parseColor("#F0F9FF"),
                specialKeyText = Color.parseColor("#BAE6FD"),
                actionKeyText = Color.parseColor("#082F49"),
                subText = Color.parseColor("#7DD3FC"),
                iconTint = Color.parseColor("#E0F2FE"),
                chipBg = Color.parseColor("#1A2E42"),
                chipSelectedBg = Color.parseColor("#38BDF8"),
                chipText = Color.parseColor("#E0F2FE"),
                chipSelectedText = Color.parseColor("#082F49"),
                keyShadow = Color.parseColor("#09131E")
            ),
            KeyboardTheme(
                id = "deep_violet",
                displayName = "Material Violet",
                keyboardBg = Color.parseColor("#191426"),
                topBarBg = Color.parseColor("#191426"),
                keyBg = Color.parseColor("#2B2340"),
                keyPressedBg = Color.parseColor("#3F345C"),
                specialKeyBg = Color.parseColor("#221B33"),
                actionKeyBg = Color.parseColor("#C4B5FD"),
                keyText = Color.parseColor("#F5F3FF"),
                specialKeyText = Color.parseColor("#DDD6FE"),
                actionKeyText = Color.parseColor("#2E1065"),
                subText = Color.parseColor("#A78BFA"),
                iconTint = Color.parseColor("#EDE9FE"),
                chipBg = Color.parseColor("#28203B"),
                chipSelectedBg = Color.parseColor("#C4B5FD"),
                chipText = Color.parseColor("#EDE9FE"),
                chipSelectedText = Color.parseColor("#2E1065"),
                keyShadow = Color.parseColor("#110D1B")
            )
        )

        fun byId(id: String): KeyboardTheme = ALL.firstOrNull { it.id == id } ?: ALL.first()

        fun nextThemeId(currentId: String): String {
            val idx = ALL.indexOfFirst { it.id == currentId }
            return ALL[(idx + 1) % ALL.size].id
        }
    }
}
