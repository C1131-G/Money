@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The floating glass tab bar from the Task app: a lens slides under the selected tab. */
@Composable
fun GlassTabBar(
    titles: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val dark = Apple.colors.groupedBackground == Color.Black
    Surface(
        modifier =
            modifier
                .shadow(18.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.18f))
                .border(0.5.dp, if (dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.7f), CircleShape),
        shape = CircleShape,
        color = Apple.colors.cell.copy(alpha = if (dark) 0.86f else 0.9f),
    ) {
        BoxWithConstraints(modifier = Modifier.padding(5.dp).height(58.dp)) {
            val itemWidth = maxWidth / titles.size
            val compact = itemWidth < 56.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
            val lensOffset by animateDpAsState(
                itemWidth * selected,
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                label = "tabLens",
            )
            Box(
                Modifier
                    .offset(x = lensOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            )
            Row(modifier = Modifier.fillMaxSize()) {
                titles.forEachIndexed { index, title ->
                    val isSelected = index == selected
                    val tint by animateColorAsState(
                        if (isSelected) MaterialTheme.colorScheme.primary else Apple.colors.secondaryLabel,
                        Apple.settle(),
                        label = "tabTint",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    interactionSource = null,
                                    indication = null,
                                    onClick = {
                                        if (!isSelected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onSelect(index)
                                    },
                                ),
                    ) {
                        Icon(
                            icons[index],
                            contentDescription =
                                if (compact &&
                                    !isSelected
                                ) {
                                    title
                                } else {
                                    null
                                },
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                        if (!compact || isSelected) {
                            Text(
                                title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
