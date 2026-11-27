package et.sera.nativeapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun seraPublishedCopySize(copy:String):Int {
    val length=copy.codePointCount(0,copy.length)
    return when { length<=60 && copy.count{it=='\n'}<=1 -> 24; length<=140 -> 18; else -> 16 }
}

internal fun seraWritingStyle(base:TextStyle,ink:Color,size:Int):TextStyle =
    base.copy(color=ink,fontSize=size.sp,lineHeight=(size+9).sp,fontWeight=FontWeight.Normal,letterSpacing=0.sp)

@Composable
internal fun SeraWideWritingField(value:String,onValueChange:(String)->Unit,placeholder:String,
    size:Int=18,enabled:Boolean=true,minLines:Int=2,maxLines:Int=12,modifier:Modifier=Modifier) {
    val colors=MaterialTheme.colorScheme
    val style=seraWritingStyle(MaterialTheme.typography.bodyLarge,colors.onSurface,size)
    BasicTextField(value=value,onValueChange=onValueChange,modifier=modifier.fillMaxWidth(),
        enabled=enabled,textStyle=style,cursorBrush=SolidColor(colors.primary),singleLine=false,
        minLines=minLines,maxLines=maxLines,keyboardOptions=seraMultilineKeyboard,
        decorationBox={inner->Box(Modifier.fillMaxWidth().padding(vertical=8.dp)){
            if(value.isEmpty())Text(placeholder,style=style.copy(color=colors.onSurfaceVariant))
            inner()
        }})
}
