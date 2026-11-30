package com.example.printlink.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun deskText(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.Default, fontSize = size.sp,
        lineHeight = height.sp, fontWeight = weight)

val Typography = Typography(
    headlineLarge = deskText(28, 34, FontWeight.Bold),
    headlineMedium = deskText(26, 32, FontWeight.Bold),
    headlineSmall = deskText(22, 28, FontWeight.Bold),
    titleLarge = deskText(20, 26, FontWeight.Bold),
    titleMedium = deskText(18, 24, FontWeight.SemiBold),
    titleSmall = deskText(16, 22, FontWeight.SemiBold),
    bodyLarge = deskText(16, 24),
    bodyMedium = deskText(14, 20),
    bodySmall = deskText(14, 20),
    labelLarge = deskText(15, 20, FontWeight.SemiBold),
    labelMedium = deskText(14, 20, FontWeight.SemiBold),
    labelSmall = deskText(14, 20, FontWeight.Medium)
)
