package com.aeropad.console.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aeropad.console.R

val StudioSans = FontFamily(
    Font(R.font.grotesk_400, FontWeight.Normal),
    Font(R.font.grotesk_500, FontWeight.Medium),
    Font(R.font.grotesk_600, FontWeight.SemiBold),
    Font(R.font.grotesk_700, FontWeight.Bold)
)
private fun type(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontFamily = StudioSans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp
)
val AeroPadTypography = Typography(
    displayLarge = type(48,52,FontWeight.Bold,-2.3),
    displayMedium = type(40,45,FontWeight.Bold,-1.9),
    headlineLarge = type(37,41,FontWeight.SemiBold,-2.0),
    headlineMedium = type(29,33,FontWeight.Medium,-1.25),
    headlineSmall = type(24,29,FontWeight.Bold,-1.0),
    titleLarge = type(22,27,FontWeight.Bold,-0.8),
    titleMedium = type(17,22,FontWeight.SemiBold,-0.5),
    titleSmall = type(15,20,FontWeight.SemiBold,-0.3),
    bodyLarge = type(16,23,FontWeight.Normal,-0.2),
    bodyMedium = type(14,20,FontWeight.Normal,-0.1),
    bodySmall = type(12,17,FontWeight.Normal),
    labelLarge = type(14,19,FontWeight.SemiBold,-0.2),
    labelMedium = type(12,16,FontWeight.Medium),
    labelSmall = type(10,14,FontWeight.Medium,0.3)
)
