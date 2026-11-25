package et.sera.nativeapp

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


/** Shared signature geometry; footer destinations retain their exact existing shapes. */
@Composable internal fun SeraDockGlyph(section:String,tint:Color,modifier:Modifier=Modifier){
    val key=when(section){"Home"->"Home";"Videos"->"VideoPlay";"Search"->"Search";"Explore"->"Explore";"Marketplace"->"Storefront";"Notifications"->"NotificationsNone";"Inbox"->"Inbox";"Network"->"PeopleOutline";"Jobs"->"WorkOutline";else->"AccountCircle"}
    SeraSignatureGlyph(key,tint,modifier,size=25.dp)
}

/** Full-width, pinned navigation dock inspired by Sera's approved social-feed reference. */
@Composable
internal fun SeraFloatingDock(
    selected: String,
    sections: List<String>,
    onNavigate: (String) -> Unit,
    canCompose: Boolean = true,
    profileAvatarUrl: String? = null,
    inboxCount: Int = 0,
    notificationCount: Int = 0
) {
    val colors = MaterialTheme.colorScheme
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val purple = colors.tertiary
    Column(
        Modifier.fillMaxWidth().testTag("sera_dock_root")
            .background(Color.Transparent)
    ) {
        Column(
            Modifier.fillMaxWidth().height(64.dp)
                .clip(RoundedCornerShape(topStart=24.dp,topEnd=24.dp))
                .background(colors.surface.copy(alpha = .94f))
                .drawBehind {
                    drawLine(
                        color = colors.outlineVariant.copy(alpha = .40f),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                .testTag("sera_dock_surface")
        ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            sections.forEach { section ->
                val active = selected == section || (section=="Marketplace" && selected=="Jobs")
                val description = when (section) {
                    "Home" -> stringResource(R.string.home)
                    "Videos" -> stringResource(R.string.sera_nav_videos)
                    "Marketplace" -> stringResource(R.string.sera_nav_marketplace)
                    "Explore" -> stringResource(R.string.explore_title)
                    "Inbox" -> if (inboxCount > 0) "Messages, $inboxCount unread" else "Messages"
                    "Notifications" -> if (notificationCount > 0) "Notifications, $notificationCount unread" else "Notifications"
                    else -> section
                }
                val count = when (section) {
                    "Inbox" -> inboxCount
                    "Notifications" -> notificationCount
                    else -> 0
                }
                val tint by animateColorAsState(
                    targetValue = if (active) colors.primary else colors.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "dock tint"
                )
                val scale by animateFloatAsState(if (active) 1.04f else 1f, tween(200), label = "dock icon scale")
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight()
                        .clip(CircleShape)
                        .testTag("sera_dock_" + section)
                        .semantics { this.selected = active; contentDescription = description }
                        .clickable(
                            enabled = true,
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true)
                        ) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onNavigate(section)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    BadgedBox(badge = {
                        if (count > 0) Badge(
                            containerColor = purple,
                            contentColor = colors.onTertiary
                        ) { Text(if (count > 99) "99+" else count.toString(), fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                    }) {
                        SeraDockGlyph(section, tint, Modifier.graphicsLayer { scaleX = scale; scaleY = scale }.size(25.dp))
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.width(16.dp).height(2.dp).clip(RoundedCornerShape(2.dp)).background(if(active)colors.primary else Color.Transparent))
                }
            }
        }
        }
        Spacer(Modifier.fillMaxWidth().background(colors.surface.copy(alpha=.94f)).windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}
