package com.scott.aeroshi.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Save
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.rememberOneTopState
import com.scott.aeroshi.logics.rememberOneGeneralState

enum class VideoConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general),
    ADVANCED(R.string.tab_advanced),
    OUTPUT(R.string.tab_output),
}

@Composable
fun AeroshiHomeScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val oneTopState = rememberOneTopState()
    val generalState = rememberOneGeneralState(oneTopState)
    var activeTab by rememberSaveable { mutableStateOf(VideoConfigTab.GENERAL) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        val containerWidth = maxWidth
        val horizontalPad = when {
            containerWidth >= 430.dp -> 16.dp
            containerWidth >= 380.dp -> 14.dp
            else -> 12.dp
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 104.dp),
        ) {
            AeroshiOneTopSection(
                state = oneTopState,
                containerWidth = containerWidth,
                horizontalPad = horizontalPad,
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Baris Tab General · Advanced · Output + 3 Tombol Kanan (Save, Last, ⋯)
            VideoConfigTabRow(
                activeTab = activeTab,
                onTabSelect = { activeTab = it },
                onSaveClick = {
                    Toast.makeText(context, context.getString(R.string.toast_save_soon), Toast.LENGTH_SHORT).show()
                },
                onLastClick = {
                    Toast.makeText(context, context.getString(R.string.toast_last_soon), Toast.LENGTH_SHORT).show()
                },
                onMoreClick = {
                    Toast.makeText(context, context.getString(R.string.toast_json_soon), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.padding(horizontal = horizontalPad),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Slot konten tiap tab
            when (activeTab) {
                VideoConfigTab.GENERAL -> {
                    AeroshiOneGeneralSection(
                        state = generalState,
                        horizontalPad = horizontalPad,
                    )
                }

                VideoConfigTab.ADVANCED,
                VideoConfigTab.OUTPUT,
                -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad)
                            .height(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(AeroshiColors.Surface)
                            .border(1.dp, AeroshiColors.SlateBorder.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.tab_controls_soon_fmt, stringResource(activeTab.labelRes)),
                            color = AeroshiColors.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoConfigTabRow(
    activeTab: VideoConfigTab,
    onTabSelect: (VideoConfigTab) -> Unit,
    onSaveClick: () -> Unit,
    onLastClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VideoConfigTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val textColor by animateColorAsState(
                        targetValue = if (selected) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                        animationSpec = tween(durationMillis = 160),
                        label = "configTabText",
                    )
                    val lineColor by animateColorAsState(
                        targetValue = if (selected) AeroshiColors.TextActiveTab else Color.Transparent,
                        animationSpec = tween(durationMillis = 160),
                        label = "configTabLine",
                    )

                    Column(
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onTabSelect(tab) },
                            )
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(tab.labelRes),
                            color = textColor,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .height(2.dp)
                                .size(width = if (selected) 24.dp else 0.dp, height = 2.dp)
                                .clip(CircleShape)
                                .background(lineColor),
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConfigActionIconButton(
                    icon = Lucide.Save,
                    contentDescription = stringResource(R.string.cd_save_preset),
                    onClick = onSaveClick,
                )
                ConfigActionIconButton(
                    icon = Lucide.History,
                    contentDescription = stringResource(R.string.cd_last_preset),
                    onClick = onLastClick,
                )
                ConfigActionIconButton(
                    icon = Lucide.Ellipsis,
                    contentDescription = stringResource(R.string.cd_more_options),
                    onClick = onMoreClick,
                )
            }
        }
    }
}

@Composable
private fun ConfigActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = graphicsLayerScale(pressed)
    val borderColor by animateColorAsState(
        targetValue = if (pressed) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = 120),
        label = "configBtnBorder",
    )

    Box(
        modifier = Modifier
            .size(30.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(9.dp))
            .background(AeroshiColors.SurfaceCtrl)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (pressed) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
            modifier = Modifier.size(14.5.dp),
        )
    }
}

private fun graphicsLayerScale(pressed: Boolean): Float = if (pressed) 0.92f else 1f
