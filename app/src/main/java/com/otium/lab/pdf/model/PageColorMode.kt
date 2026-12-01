package com.otium.lab.pdf.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.otium.lab.R

enum class PageColorMode(
    @StringRes val labelResId: Int,
    val containerBg: Color,
    val barBg: Color,
    val textColor: Color,
    val cardBg: Color
) {
    ORIGINAL(
        labelResId = R.string.page_color_original,
        containerBg = Color(0xFFF1F5F9),
        barBg = Color(0xFFF8FAFC),
        textColor = Color(0xFF0F172A),
        cardBg = Color.White
    ),
    AMOLED_BLACK(
        labelResId = R.string.page_color_amoled,
        containerBg = Color(0xFF0A0B0E),
        barBg = Color(0xFF14151B),
        textColor = Color(0xFFF5F6F8),
        cardBg = Color.Black
    ),
    SEPIA(
        labelResId = R.string.page_color_sepia,
        containerBg = Color(0xFFFBF7EE),
        barBg = Color(0xFFF4EBD9),
        textColor = Color(0xFF2C2416),
        cardBg = Color(0xFFFBF7EE)
    )
}
