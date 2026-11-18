package et.sera.nativeapp

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Five-position native dock, matching the reference's silhouette rather than its branding.
 * The official Sera mark occupies the central Jobs destination. No borrowed X artwork.
 */
@Composable internal fun SeraDockGlyph(
    section: String,
    tint: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    when (section) {
        "Jobs" -> SeraOfficialMark(size = 30.dp, modifier = modifier)
        "Home" -> if (active) {
            androidx.compose.material3.Icon(Icons.Filled.Home, null, modifier.size(29.dp), tint = tint)
        } else SeraSignatureGlyph("Home", tint, modifier, size = 28.dp)
        "Explore", "Search" -> SeraSignatureGlyph("Search", tint, modifier, size = 28.dp)
        "Notifications" -> SeraSignatureGlyph("NotificationsNone", tint, modifier, size = 28.dp)
        "Inbox" -> SeraSignatureGlyph("ChatBubbleOutline", tint, modifier, size = 28.dp)
        else -> SeraSignatureGlyph(
            when (section) { "Network" -> "PeopleOutline"; else -> "AccountCircle" },
            tint, modifier, size = 28.dp
        )
    }
}

/**
 * Flat, edge-to-edge five-icon dock. The system gesture region is not covered by
 * click targets and retains the dock surface color, with no floating pill.
 */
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
    val haptics = LocalHapticFeedback.current
    val unreadPurple = Color(0xFF7442C8)

    Box(
        Modifier.fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
            .testTag("sera_dock_root"),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(0.dp),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth().height(64.dp).testTag("sera_dock_surface")
        ) {
            Box {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = colors.outlineVariant.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.TopCenter)
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sections.forEach { section ->
                        val active = selected == section
                        val label = when (section) {
                            "Explore" -> androidx.compose.ui.res.stringResource(R.string.explore_title)
                            "Jobs" -> "Jobs and opportunities"
                            "Notifications" -> if (notificationCount > 0)
                                "Notifications, $notificationCount unread" else "Notifications"
                            "Inbox" -> if (inboxCount > 0)
                                "Messages, $inboxCount unread" else "Messages"
                            else -> section
                        }
                        val tint by animateColorAsState(
                            if (active) colors.primary else colors.onSurface,
                            animationSpec = spring(),
                            label = "Sera dock icon tint"
                        )
                        val interaction = remember(section) { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val scale by animateFloatAsState(
                            if (pressed) 0.92f else if (active) 1.035f else 1f,
                            animationSpec = spring(dampingRatio = .82f, stiffness = 680f),
                            label = "Sera dock press scale"
                        )
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .testTag("sera_dock_" + section)
                                .semantics {
                                    this.selected = active
                                    contentDescription = label
                                }
                                .clickable(
                                    role = Role.Tab,
                                    interactionSource = interaction,
                                    indication = ripple(bounded = true)
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNavigate(section)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val iconModifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                            val count = when (section) {
                                "Notifications" -> notificationCount
                                "Inbox" -> inboxCount
                                else -> 0
                            }
                            if (count > 0) {
                                BadgedBox(badge = {
                                    Badge(
                                        containerColor = unreadPurple,
                                        contentColor = Color.White
                                    ) {
                                        Text(if (count > 99) "99+" else count.toString(),
                                            fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }) {
                                    SeraDockGlyph(section, tint, iconModifier, active)
                                }
                            } else {
                                SeraDockGlyph(section, tint, iconModifier, active)
                            }
                        }
                    }
                }
            }
        }
    }
}
