package et.sera.nativeapp

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val SeraInputShape = RoundedCornerShape(20.dp)
internal val SeraPostInputShape = RoundedCornerShape(24.dp)

/** Inherit the actual active locale typography (including imported Benaiah). */
@Composable
internal fun seraInputTextStyle(): TextStyle =
    MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp,lineHeight=24.sp,letterSpacing=0.sp)

@Composable
internal fun SeraPostTextInput(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    enabled: Boolean,
    keyboardOpen: Boolean,
    ink: Color,
    muted: Color,
    surface: Color,
    line: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val light = MaterialTheme.colorScheme.surface.luminance() > .5f
    val border by animateColorAsState(if(focused)accent else if(light)MaterialTheme.colorScheme.outlineVariant else line,tween(180),label="Post input focus")
    val textStyle = seraInputTextStyle().copy(color=ink,fontSize=17.sp,lineHeight=27.sp)
    BasicTextField(
        value=value,onValueChange=onValueChange,enabled=enabled,
        modifier=modifier.fillMaxWidth().heightIn(min=if(keyboardOpen)132.dp else 220.dp)
            .then(if(light)Modifier.shadow(1.dp,SeraPostInputShape) else Modifier)
            .clip(SeraPostInputShape).background(if(light)MaterialTheme.colorScheme.surface else surface)
            .border(1.dp,border,SeraPostInputShape)
            .onFocusChanged { focused=it.isFocused }
            .testTag("sera_post_text_input"),
        textStyle=textStyle,cursorBrush=SolidColor(accent),
        decorationBox={inner->
            Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp)){
                if(value.text.isEmpty())Text(stringResource(R.string.composer_placeholder),style=textStyle.copy(color=muted))
                inner()
            }
        },
        singleLine=false,keyboardOptions=seraMultilineKeyboard,
        minLines=if(keyboardOpen)4 else 7,maxLines=20
    )
}
