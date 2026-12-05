package com.otium.lab.ui.theme

import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.otium.lab.R
import com.otium.shared.theme.OtiumShapes as SharedOtiumShapes
import com.otium.shared.theme.createOtiumTypography

val TajawalFontFamily = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.SemiBold),
    Font(R.font.tajawal_bold, FontWeight.Bold)
)

val OtiumTypography: Typography = createOtiumTypography(TajawalFontFamily)

val OtiumShapes: Shapes = SharedOtiumShapes
