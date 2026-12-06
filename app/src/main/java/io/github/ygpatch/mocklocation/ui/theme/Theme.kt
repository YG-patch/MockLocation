package io.github.ygpatch.mocklocation.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6EF3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E6FF),
    onPrimaryContainer = Color(0xFF0A2C68),
    secondary = Color(0xFF0F9D8F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F5F0),
    surface = Color(0xFFF7F9FC),
    onSurface = Color(0xFF161C22),
    surfaceVariant = Color(0xFFE6EAF0),
    onSurfaceVariant = Color(0xFF454E58),
    error = Color(0xFFB3261E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9AC6FF),
    onPrimary = Color(0xFF003060),
    primaryContainer = Color(0xFF0B437F),
    onPrimaryContainer = Color(0xFFD8E6FF),
    secondary = Color(0xFF6FDBD0),
    onSecondary = Color(0xFF003733),
    secondaryContainer = Color(0xFF0B403C),
    surface = Color(0xFF10151A),
    onSurface = Color(0xFFE3E7EC),
    surfaceVariant = Color(0xFF222A33),
    onSurfaceVariant = Color(0xFFC3CBD4),
    error = Color(0xFFFFB4AB)
)

@Composable
fun MockLocationTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
