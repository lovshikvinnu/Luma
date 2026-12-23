package com.lovshikvinnu.luma.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LumaLightColorScheme = lightColorScheme(
    primary = Color(0xFF2E6B62),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5ECE7),
    onPrimaryContainer = Color(0xFF103731),
    secondary = Color(0xFF4F635E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1EAE7),
    onSecondaryContainer = Color(0xFF1D2E2A),
    tertiary = Color(0xFF4A6072),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD9E7F2),
    onTertiaryContainer = Color(0xFF162938),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF181D1C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181D1C),
    surfaceVariant = Color(0xFFE8EEEC),
    onSurfaceVariant = Color(0xFF4E5B58),
    outline = Color(0xFF7B8783),
    outlineVariant = Color(0xFFD7E0DD),
    error = Color(0xFFB33E3E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE9E8),
    onErrorContainer = Color(0xFF4E1616),
)

private val LumaDarkColorScheme = darkColorScheme(
    primary = Color(0xFF83C5B8),
    onPrimary = Color(0xFF0D2E28),
    primaryContainer = Color(0xFF1F4740),
    onPrimaryContainer = Color(0xFFCDEEE7),
    secondary = Color(0xFFA9C0BA),
    onSecondary = Color(0xFF172C27),
    secondaryContainer = Color(0xFF263330),
    onSecondaryContainer = Color(0xFFD5E4E0),
    tertiary = Color(0xFFAEC7DC),
    onTertiary = Color(0xFF172C3C),
    tertiaryContainer = Color(0xFF263B4D),
    onTertiaryContainer = Color(0xFFD8E8F6),
    background = Color(0xFF111615),
    onBackground = Color(0xFFE7ECEA),
    surface = Color(0xFF18201E),
    onSurface = Color(0xFFE7ECEA),
    surfaceVariant = Color(0xFF25302D),
    onSurfaceVariant = Color(0xFFA8B6B2),
    outline = Color(0xFF6B7975),
    outlineVariant = Color(0xFF2E3A36),
    error = Color(0xFFE07D7D),
    onError = Color(0xFF481414),
    errorContainer = Color(0xFF492222),
    onErrorContainer = Color(0xFFFADADA),
)

private val LumaTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
)

private val LumaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun LumaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) LumaDarkColorScheme else LumaLightColorScheme,
        typography = LumaTypography,
        shapes = LumaShapes,
        content = content,
    )
}
