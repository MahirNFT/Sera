package et.sera.nativeapp

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val seraVideoReactionKeys=listOf("love","clap","like","fire","wow","support")
private val emojis=listOf("❤️","👏","👍","🔥","😮","🤝")
private val labels=listOf(R.string.sera_vr_love,R.string.sera_vr_clap,R.string.sera_vr_like,R.string.sera_vr_fire,R.string.sera_vr_wow,R.string.sera_vr_support)
internal fun seraVideoTapReaction(current:String?):String?=if(current==null)"love" else null

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun SeraVideoReactionButton(selected:String?,count:Long,enabled:Boolean=true,onReaction:(String?)->Unit){
    var expanded by remember{mutableStateOf(false)}
    val haptics=LocalHapticFeedback.current
    val index=seraVideoReactionKeys.indexOf(selected)
    val label=stringResource(if(index>=0)labels[index] else R.string.sera_vr_like)
    Box{
        Row(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(24.dp))
            .combinedClickable(enabled=enabled,role=Role.Button,onClickLabel=stringResource(if(index>=0)R.string.sera_vr_remove else R.string.sera_vr_love),
                onLongClickLabel=stringResource(R.string.sera_vr_choose),onLongClick={haptics.performHapticFeedback(HapticFeedbackType.LongPress);expanded=true},
                onClick={onReaction(seraVideoTapReaction(selected))}).testTag("sera_video_reaction_button").padding(horizontal=10.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            if(index<0)Icon(Icons.Outlined.FavoriteBorder,null,modifier=Modifier.size(21.dp))
            else Text(emojis[index],fontSize=21.sp)
            Text(label,style=MaterialTheme.typography.labelLarge)
            Text(count.toString(),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded=expanded&&enabled,onDismissRequest={expanded=false}){
            Row(Modifier.padding(horizontal=4.dp),horizontalArrangement=Arrangement.spacedBy(0.dp)){
                seraVideoReactionKeys.forEachIndexed{i,key->
                    val name=stringResource(labels[i])
                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.width(44.dp)){
                        IconButton(onClick={expanded=false;haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove);onReaction(key)},modifier=Modifier.size(44.dp).semantics{contentDescription=name;this.selected=index==i}.testTag("sera_video_reaction_"+key)){
                            Text(emojis[i],fontSize=24.sp)
                        }
                        Text(name,style=MaterialTheme.typography.labelSmall,maxLines=1)
                    }
                }
            }
        }
    }
}
