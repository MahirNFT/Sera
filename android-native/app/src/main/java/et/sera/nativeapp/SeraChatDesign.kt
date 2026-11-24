package et.sera.nativeapp

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Shared chat tokens. Use platform fonts for script fallback and system font scaling. */
internal data class SeraChatPalette(
    val canvas:Color,val surface:Color,val incoming:Color,val outgoing:Color,
    val ink:Color,val muted:Color,val accent:Color,val border:Color,val quote:Color,
    val selection:Color,val onOutgoing:Color,val outgoingMeta:Color,
    val outgoingLink:Color,val outgoingQuote:Color,val read:Color,
    val button:Color,val onButton:Color,val outgoingBorder:Color,val header:Color
)
internal fun seraChatPalette(dark:Boolean):SeraChatPalette {
    val s=seraColorScheme(dark)
    return SeraChatPalette(
        canvas=s.background,surface=s.surface,incoming=s.surface,outgoing=s.primaryContainer,
        ink=s.onSurface,muted=s.onSurfaceVariant,accent=s.primary,border=s.outlineVariant,
        quote=s.surfaceContainer,selection=s.secondaryContainer,onOutgoing=s.onPrimaryContainer,
        outgoingMeta=s.onSurfaceVariant,outgoingLink=s.onPrimaryContainer,outgoingQuote=s.surfaceContainerHigh,
        read=s.tertiary,button=s.primary,onButton=s.onPrimary,outgoingBorder=s.outlineVariant,header=s.background
    )
}
// Follow the active scoped theme, including dark previews and conversation dialogs.
@Composable internal fun seraChatColors()=seraChatPalette(MaterialTheme.colorScheme.surface.luminance()<.5f)
internal fun seraChatTypography(base:Typography)=base.copy(
    bodyLarge=seraChatBody(base.bodyLarge),
    bodyMedium=base.bodyMedium.copy(fontFamily=FontFamily.SansSerif,fontSize=14.sp,lineHeight=22.sp,letterSpacing=0.sp,fontWeight=FontWeight.Normal),
    bodySmall=base.bodySmall.copy(fontFamily=FontFamily.SansSerif,fontSize=12.sp,lineHeight=18.sp,letterSpacing=0.sp),
    labelSmall=seraChatMeta(base.labelSmall),
    labelMedium=base.labelMedium.copy(fontSize=12.sp,lineHeight=18.sp,letterSpacing=0.1.sp,fontWeight=FontWeight.Medium),
    labelLarge=base.labelLarge.copy(fontSize=13.sp,lineHeight=20.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium),
    titleMedium=base.titleMedium.copy(fontSize=17.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-0.15).sp),
    titleLarge=base.titleLarge.copy(fontSize=22.sp,lineHeight=30.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-0.3).sp)
)
internal fun seraChatBody(base:TextStyle)=base.copy(fontFamily=FontFamily.SansSerif,fontSize=15.sp,lineHeight=24.sp,letterSpacing=0.sp,fontWeight=FontWeight.Normal)
internal fun seraChatMeta(base:TextStyle)=base.copy(fontFamily=FontFamily.SansSerif,fontSize=11.sp,lineHeight=16.sp,letterSpacing=0.1.sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum")
internal fun seraChatBubbleShape(own:Boolean)=if(own)
    RoundedCornerShape(topStart=22.dp,topEnd=22.dp,bottomStart=22.dp,bottomEnd=9.dp)
    else RoundedCornerShape(topStart=22.dp,topEnd=22.dp,bottomStart=9.dp,bottomEnd=22.dp)
internal fun seraChatScheme(base:ColorScheme,p:SeraChatPalette,dark:Boolean)=base.copy(
    primary=p.accent,onPrimary=p.onButton,
    primaryContainer=p.selection,onPrimaryContainer=p.ink,
    surface=p.surface,onSurface=p.ink,surfaceVariant=p.quote,onSurfaceVariant=p.muted,
    background=p.canvas,onBackground=p.ink,outline=p.border,outlineVariant=p.border
)
