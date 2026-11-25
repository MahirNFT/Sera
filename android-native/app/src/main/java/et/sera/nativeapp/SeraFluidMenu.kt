package et.sera.nativeapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shared Titanium internal-page hierarchy; no fake destinations or callbacks. */
@Composable internal fun SeraFluidPageHeading(title:String,onBack:(()->Unit)?=null){
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        if(onBack!=null)IconButton(onClick=onBack){Icon(Icons.Outlined.ArrowBack,"Back")}
        Text(title,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
    }
}

@Composable internal fun SeraFluidMenuRow(title:String,description:String,icon:ImageVector,tag:String,onClick:()->Unit){
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min=72.dp).clip(RoundedCornerShape(12.dp)).clickable(role=Role.Button,onClick=onClick).testTag(tag).padding(horizontal=8.dp,vertical=10.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Surface(shape=RoundedCornerShape(12.dp),color=colors.surfaceVariant){
            Box(Modifier.size(42.dp),contentAlignment=Alignment.Center){Icon(icon,null,tint=colors.onSurfaceVariant,modifier=Modifier.size(22.dp))}
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium,color=colors.onSurface)
            Text(description,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight,null,tint=colors.onSurfaceVariant,modifier=Modifier.size(20.dp))
    }
}
