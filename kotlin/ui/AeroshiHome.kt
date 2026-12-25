package com.scott.aeroshi.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.DraftTabState
import com.scott.aeroshi.logics.rememberDraftTabState
import com.scott.aeroshi.logics.OneGeneralState
import com.scott.aeroshi.logics.OneTopState
import com.scott.aeroshi.logics.rememberOneGeneralState
import com.scott.aeroshi.logics.rememberOneTopState
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class VideoConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced), OUTPUT(R.string.tab_output),
}

@Composable
fun AeroshiHomeScreen(
    modifier: Modifier = Modifier,
    draftState: DraftTabState = rememberDraftTabState(),
    oneTopState: OneTopState = rememberOneTopState(),
    generalState: OneGeneralState = rememberOneGeneralState(oneTopState),
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf(VideoConfigTab.GENERAL) }
    val scope = rememberCoroutineScope()
    var showJsonMenu by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val (cfg, outExt) = generalState.buildExportSnapshot()
        val rawJson = AeroshiMediaHelper.exportPresetJson(cfg, outputExt = outExt, sourcePreset = cfg.sourcePreset)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: error("Unable to open destination file.")
                    out.bufferedWriter(Charsets.UTF_8).use { it.write(rawJson) }
                }
            }
            result.onSuccess {
                Toast.makeText(context, "Preset exported", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to export JSON", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Unable to open selected file.")
                    val rawText = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    AeroshiMediaHelper.importPresetJson(rawText).getOrThrow()
                }
            }
            parsed.onSuccess { cfg ->
                val hwWarning = generalState.applyFullSnapshot(cfg)
                Toast.makeText(
                    context,
                    hwWarning ?: "Preset imported",
                    if (hwWarning != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Invalid preset JSON", Toast.LENGTH_LONG).show()
            }
        }
    }

    val showCodecPlaceholder = !generalState.hasVideo && !oneTopState.presetsEnabled && !generalState.hasImportedSnapshot
    val compressSublabel = if (showCodecPlaceholder) "— · —" else generalState.buildCompressSublabel()

    BoxWithConstraints(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val containerWidth = maxWidth
        val horizontalPad = when { containerWidth >= 430.dp -> 16.dp; containerWidth >= 380.dp -> 14.dp; else -> 12.dp }

        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 104.dp)) {
            AeroshiOneTopSection(
                state = oneTopState, containerWidth = containerWidth, horizontalPad = horizontalPad,
                activeVideoCodec = if (showCodecPlaceholder) null else generalState.videoCodec,
                compressSublabelOverride = compressSublabel,
            )

            Spacer(modifier = Modifier.height(22.dp))

            VideoConfigTabRow(
                activeTab = activeTab, onTabSelect = { activeTab = it },
                onSaveClick = {
                    val (cfg, outExt) = generalState.buildExportSnapshot()
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                AeroshiMediaHelper.saveLastVideoPreset(
                                    context = context.applicationContext,
                                    preset = cfg,
                                    outputExt = outExt,
                                    sourcePreset = cfg.sourcePreset,
                                )
                            }
                        }
                        Toast.makeText(
                            context,
                            if (saved.isSuccess) "Preset saved" else "Failed to save preset",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onLastClick = {
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) {
                            AeroshiMediaHelper.loadLastVideoPreset(context.applicationContext)
                        }
                        if (loaded == null) {
                            Toast.makeText(context, "No saved preset yet", Toast.LENGTH_SHORT).show()
                        } else {
                            val hwWarning = generalState.applyFullSnapshot(loaded)
                            Toast.makeText(
                                context,
                                hwWarning ?: "Loaded last saved preset",
                                if (hwWarning != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onMoreClick = { showJsonMenu = true },
                modifier = Modifier.padding(horizontal = horizontalPad),
            )

            Spacer(modifier = Modifier.height(10.dp))

            AeroshiPresetStatusBar(
                state = generalState,
                modifier = Modifier.padding(horizontal = horizontalPad),
            )

            Spacer(modifier = Modifier.height(12.dp))

            when (activeTab) {
                VideoConfigTab.GENERAL -> AeroshiOneGeneralSection(state = generalState, horizontalPad = horizontalPad)
                VideoConfigTab.ADVANCED -> AeroshiOneAdvancedSection(state = generalState, horizontalPad = horizontalPad)
                VideoConfigTab.OUTPUT -> Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPad).height(120.dp)
                        .clip(RoundedCornerShape(16.dp)).background(AeroshiColors.Surface)
                        .border(1.dp, AeroshiColors.SlateBorder.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.tab_controls_soon_fmt, stringResource(activeTab.labelRes)),
                        color = AeroshiColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }

    oneTopState.previewResult?.let { preview ->
        AeroshiVideoPreviewDialog(
            result = preview, isFromDraft = false,
            onClearInput = { oneTopState.clearPickedVideo(silent = true) },
            onDraftSaved = { draftState.refresh() },
            enableAudioBooster = !oneTopState.isCompressing,
            onClose = { oneTopState.dismissPreview() },
        )
    }
    if (showJsonMenu) {
        AeroshiOptionPopup(
            title = "Preset JSON",
            options = listOf(
                SheetOption(
                    value = "export",
                    label = "Export JSON",
                    subtitle = "Save current settings to a .json file",
                ),
                SheetOption(
                    value = "import",
                    label = "Import JSON",
                    subtitle = "Load settings from a .json file",
                ),
            ),
            selected = "",
            onSelect = { action ->
                when (action) {
                    "export" -> {
                        val stamp = SimpleDateFormat("ddMMMyyyy_HHmm", Locale.ENGLISH).format(Date())
                        exportJsonLauncher.launch("aeroshi_preset_$stamp.json")
                    }
                    "import" -> importJsonLauncher.launch(arrayOf("*/*"))
                }
            },
            onDismiss = { showJsonMenu = false },
        )
    }
}

@Composable
private fun VideoConfigTabRow(
    activeTab: VideoConfigTab, onTabSelect: (VideoConfigTab) -> Unit,
    onSaveClick: () -> Unit, onLastClick: () -> Unit, onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                VideoConfigTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val textColor by animateColorAsState(if (selected) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(160), label = "configTabText")
                    val lineColor by animateColorAsState(if (selected) AeroshiColors.TextActiveTab else Color.Transparent, tween(160), label = "configTabLine")

                    Column(
                        modifier = Modifier
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = { onTabSelect(tab) })
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(tab.labelRes), color = textColor, fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.size(width = if (selected) 24.dp else 0.dp, height = 2.dp).clip(CircleShape).background(lineColor))
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ConfigActionIconButton(icon = Lucide.Save, contentDescription = stringResource(R.string.cd_save_preset), onClick = onSaveClick)
                ConfigActionIconButton(icon = Lucide.History, contentDescription = stringResource(R.string.cd_last_preset), onClick = onLastClick)
                ConfigActionIconButton(icon = Lucide.Ellipsis, contentDescription = stringResource(R.string.cd_more_options), onClick = onMoreClick)
            }
        }
    }
}

@Composable
private fun ConfigActionIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = graphicsLayerScale(pressed)
    val borderColor by animateColorAsState(
        if (pressed) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(alpha = 0.65f),
        tween(120), label = "configBtnBorder",
    )

    Box(
        modifier = Modifier.size(30.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(9.dp)).background(AeroshiColors.SurfaceCtrl)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = if (pressed) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, modifier = Modifier.size(14.5.dp))
    }
}

@Composable
private fun AeroshiPresetStatusBar(
    state: OneGeneralState,
    modifier: Modifier = Modifier,
) {
    val sourceName = state.sourcePresetName
    val label = when {
        state.isCustom && sourceName != null ->
            stringResource(R.string.general_modified_from_fmt, sourceName)
        state.isCustom ->
            stringResource(R.string.general_custom_badge)
        sourceName != null ->
            stringResource(R.string.general_preset_active_fmt, sourceName)
        else ->
            state.activeConfigName
    }

    val canReset = state.controlsEnabled && state.canResetToSource
    val labelColor by animateColorAsState(
        targetValue = if (state.isCustom) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
        animationSpec = tween(140),
        label = "presetStatusText",
    )
    val resetTextColor by animateColorAsState(
        targetValue = if (canReset) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(alpha = 0.40f),
        animationSpec = tween(140),
        label = "resetBtnText",
    )
    val resetBorderColor by animateColorAsState(
        targetValue = if (canReset) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(alpha = 0.40f),
        animationSpec = tween(140),
        label = "resetBtnBorder",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 28.dp)
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 10.dp),
        )
        Text(
            text = stringResource(R.string.general_reset_preset),
            color = resetTextColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, resetBorderColor, RoundedCornerShape(8.dp))
                .clickable(
                    enabled = canReset,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = state::resetToSourcePreset,
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

private fun graphicsLayerScale(pressed: Boolean): Float = if (pressed) 0.92f else 1f
