package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.perf.LocalDevicePerf
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultTheme

data class PillNavItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
)

/**
 * Sleek floating pill bottom navigation bar with a GPU-accelerated sliding indicator
 * and light haptic feedback. Adapts shadow elevation automatically on low-RAM (<4GB) phones.
 */
@Composable
fun FloatingPillNavBar(
  currentRoute: String?,
  onNavigate: (String) -> Unit,
  inboxRoute: String,
  contactsRoute: String,
  settingsRoute: String,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val perf = LocalDevicePerf.current
  val view = LocalView.current

  val items = remember(inboxRoute, contactsRoute, settingsRoute) {
    listOf(
      PillNavItem(inboxRoute, "Chats", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_inbox"),
      PillNavItem(contactsRoute, "Contacts", Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_contacts"),
      PillNavItem(settingsRoute, "Privacy", Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_settings")
    )
  }
  val selectedIndex = items.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 24.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = RoundedCornerShape(32.dp),
      color = palette.surface.copy(alpha = 0.96f),
      border = BorderStroke(1.dp, palette.glassBorder),
      shadowElevation = if (perf.enableRichShadowsAndGradients) 10.dp else 0.dp,
      modifier = Modifier
        .fillMaxWidth()
        .height(62.dp)
    ) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .padding(5.dp)
      ) {
        val tabWidth = maxWidth / items.size
        val indicatorOffset by animateDpAsState(
          targetValue = tabWidth * selectedIndex,
          animationSpec = spring(dampingRatio = 0.82f, stiffness = 540f),
          label = "pill_indicator_offset"
        )

        // Sliding active-indicator capsule
        Box(
          modifier = Modifier
            .offset(x = indicatorOffset)
            .width(tabWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(26.dp))
            .background(palette.accentContainer)
            .border(
              width = 0.75.dp,
              color = palette.accent.copy(alpha = 0.35f),
              shape = RoundedCornerShape(26.dp)
            )
        )

        Row(
          modifier = Modifier.fillMaxSize(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val tint by animateColorAsState(
              targetValue = if (selected) palette.accent else TextTertiary,
              animationSpec = tween(durationMillis = 160),
              label = "pill_item_tint"
            )
            val iconScale by animateFloatAsState(
              targetValue = if (selected) 1.08f else 1f,
              animationSpec = spring(dampingRatio = 0.75f, stiffness = 520f),
              label = "pill_icon_scale"
            )
            val interactionSource = remember { MutableInteractionSource() }

            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(26.dp))
                .clickable(
                  interactionSource = interactionSource,
                  indication = null,
                  onClick = {
                    if (!selected) {
                      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                      onNavigate(item.route)
                    }
                  }
                )
                .testTag(item.testTag),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier
                  .size(21.dp)
                  .scale(iconScale)
              )
              Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = tint,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}
