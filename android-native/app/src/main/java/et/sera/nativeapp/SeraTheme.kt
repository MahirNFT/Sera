package et.sera.nativeapp

import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color

/** Shared Sera surface roles. Explicit containers prevent Material's default lavender. */
internal fun seraColorScheme(dark:Boolean):ColorScheme = if(dark) darkColorScheme(
    primary=Color(0xFF43D5CC), onPrimary=Color(0xFF073B3B),
    primaryContainer=Color(0xFF204642),onPrimaryContainer=Color(0xFFB5F2EC),
    secondary=Color(0xFF91C9C5),onSecondary=Color(0xFF163634),
    secondaryContainer=Color(0xFF244440),onSecondaryContainer=Color(0xFFDEF4F1),
    tertiary=Color(0xFFC4B5FD),onTertiary=Color(0xFF35106A),tertiaryContainer=Color(0xFF35254C),onTertiaryContainer=Color(0xFFE9DDFF),
    background=Color(0xFF090A0D),onBackground=Color(0xFFF2F4F7),
    surface=Color(0xFF111318),onSurface=Color(0xFFF2F4F7),
    surfaceVariant=Color(0xFF181B21),onSurfaceVariant=Color(0xFFB2B7C1),
    surfaceContainerLowest=Color(0xFF090A0D),surfaceContainerLow=Color(0xFF111318),
    surfaceContainer=Color(0xFF181B21),surfaceContainerHigh=Color(0xFF20232A),surfaceContainerHighest=Color(0xFF292D35),
    outline=Color(0xFF858A95),outlineVariant=Color(0xFF2B2E36),surfaceTint=Color(0xFF43D5CC),
    error=Color(0xFFFFB4AB),onError=Color(0xFF690005)
) else lightColorScheme(
    primary=Color(0xFF0D7C86),onPrimary=Color.White,
    primaryContainer=Color(0xFFE5F4F2),onPrimaryContainer=Color(0xFF0A5E66),
    secondary=Color(0xFF0A5E66),onSecondary=Color.White,
    secondaryContainer=Color(0xFFE5F4F2),onSecondaryContainer=Color(0xFF0A5E66),
    tertiary=Color(0xFF7C3AED),onTertiary=Color.White,tertiaryContainer=Color(0xFFF3ECFF),onTertiaryContainer=Color(0xFF6D28D9),
    background=Color(0xFFF6F7FB),onBackground=Color(0xFF19212D),
    surface=Color.White,onSurface=Color(0xFF19212D),
    surfaceVariant=Color(0xFFF0F2F7),onSurfaceVariant=Color(0xFF616B7C),
    surfaceContainerLowest=Color.White,surfaceContainerLow=Color(0xFFF6F7FB),
    surfaceContainer=Color(0xFFF0F2F7),surfaceContainerHigh=Color(0xFFE5F4F2),surfaceContainerHighest=Color(0xFFE8EBF2),
    outline=Color(0xFF858D9B),outlineVariant=Color(0xFFE2E5ED),surfaceTint=Color(0xFF0D7C86),
    error=Color(0xFFB3263A),onError=Color.White
)
