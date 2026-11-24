package et.sera.nativeapp

import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color

/** Shared Sera surface roles. Titanium brand roles for light and dark themes. */
internal fun seraColorScheme(dark:Boolean):ColorScheme = if(dark) darkColorScheme(
    primary=Color(0xFFB8C5DC), onPrimary=Color(0xFF101216),
    primaryContainer=Color(0xFF30394A),onPrimaryContainer=Color(0xFFE3E9F4),
    secondary=Color(0xFFAAB6CB),onSecondary=Color(0xFF20242C),
    secondaryContainer=Color(0xFF303744),onSecondaryContainer=Color(0xFFE4E8F0),
    tertiary=Color(0xFFC7D2E5),onTertiary=Color(0xFF20242C),tertiaryContainer=Color(0xFF384354),onTertiaryContainer=Color(0xFFE8EDF6),
    background=Color(0xFF101216),onBackground=Color(0xFFF2F4F7),
    surface=Color(0xFF20242C),onSurface=Color(0xFFF2F4F7),
    surfaceVariant=Color(0xFF272C35),onSurfaceVariant=Color(0xFFB8C5DC),
    surfaceContainerLowest=Color(0xFF101216),surfaceContainerLow=Color(0xFF20242C),
    surfaceContainer=Color(0xFF272C35),surfaceContainerHigh=Color(0xFF303641),surfaceContainerHighest=Color(0xFF383F4B),
    outline=Color(0xFF8994A8),outlineVariant=Color(0xFF414B60),surfaceTint=Color(0xFFB8C5DC),
    error=Color(0xFFFFB4AB),onError=Color(0xFF690005)
) else lightColorScheme(
    primary=Color(0xFF414B60),onPrimary=Color.White,
    primaryContainer=Color(0xFFE4E9F1),onPrimaryContainer=Color(0xFF343E51),
    secondary=Color(0xFF343E51),onSecondary=Color.White,
    secondaryContainer=Color(0xFFE4E9F1),onSecondaryContainer=Color(0xFF343E51),
    tertiary=Color(0xFF52627C),onTertiary=Color.White,tertiaryContainer=Color(0xFFE8EDF5),onTertiaryContainer=Color(0xFF414B60),
    background=Color(0xFFF2F4F7),onBackground=Color(0xFF20242C),
    surface=Color.White,onSurface=Color(0xFF20242C),
    surfaceVariant=Color(0xFFEBEEF3),onSurfaceVariant=Color(0xFF505B6D),
    surfaceContainerLowest=Color.White,surfaceContainerLow=Color(0xFFF2F4F7),
    surfaceContainer=Color(0xFFEBEEF3),surfaceContainerHigh=Color(0xFFE4E9F1),surfaceContainerHighest=Color(0xFFDCE2EB),
    outline=Color(0xFF6D788B),outlineVariant=Color(0xFFD5DAE3),surfaceTint=Color(0xFF414B60),
    error=Color(0xFFB3263A),onError=Color.White
)
