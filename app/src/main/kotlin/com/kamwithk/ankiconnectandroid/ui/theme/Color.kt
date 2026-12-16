package com.kamwithk.ankiconnectandroid.ui.theme

import androidx.compose.ui.graphics.Color

// Fallback palette for devices without Material You (Android 12+ uses the wallpaper colours).
// Seeded from an indigo/blue accent so the app reads as a developer tool, not a stock template.
internal val LightColors =
    androidx.compose.material3.lightColorScheme(
        primary = Color(0xFF3F5AA9),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDBE1FF),
        onPrimaryContainer = Color(0xFF00174B),
        secondary = Color(0xFF5B5D72),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDFE1F9),
        onSecondaryContainer = Color(0xFF181A2C),
        tertiary = Color(0xFF77536D),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFD7F0),
        onTertiaryContainer = Color(0xFF2D1228),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFEFBFF),
        onBackground = Color(0xFF1B1B1F),
        surface = Color(0xFFFEFBFF),
        onSurface = Color(0xFF1B1B1F),
        surfaceVariant = Color(0xFFE2E1EC),
        onSurfaceVariant = Color(0xFF45464F),
        outline = Color(0xFF767680),
        outlineVariant = Color(0xFFC6C5D0),
    )

internal val DarkColors =
    androidx.compose.material3.darkColorScheme(
        primary = Color(0xFFB6C4FF),
        onPrimary = Color(0xFF0A2A6B),
        primaryContainer = Color(0xFF264191),
        onPrimaryContainer = Color(0xFFDBE1FF),
        secondary = Color(0xFFC3C5DD),
        onSecondary = Color(0xFF2D2F42),
        secondaryContainer = Color(0xFF434559),
        onSecondaryContainer = Color(0xFFDFE1F9),
        tertiary = Color(0xFFE6BAD7),
        onTertiary = Color(0xFF44263E),
        tertiaryContainer = Color(0xFF5D3C55),
        onTertiaryContainer = Color(0xFFFFD7F0),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF1B1B1F),
        onBackground = Color(0xFFE4E1E6),
        surface = Color(0xFF1B1B1F),
        onSurface = Color(0xFFE4E1E6),
        surfaceVariant = Color(0xFF45464F),
        onSurfaceVariant = Color(0xFFC6C5D0),
        outline = Color(0xFF90909A),
        outlineVariant = Color(0xFF45464F),
    )
