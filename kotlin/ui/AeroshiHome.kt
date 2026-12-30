package com.scott.aeroshi.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

enum class VideoConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced), OUTPUT(R.string.tab_output),
}

private const val AEROSHI_PREFS = "aeroshi_home_prefs"
private const val KEY_LAST_ADV_JSON = "last_advanced_json"
private const val KEY_LAST_OUT_JSON = "last_output_json"
private const val KEY_LAST_MOVFLAGS = "last_mp4_movflags"

@Composable
fun AeroshiHomeScreen(
    modifier: Modifier = Modifier,
    draftState: DraftTabState = rememberDraftTabState(),
    oneTopState: OneTopState = rememberOneTopState(),
    generalState: OneGeneralState = rememberOneGeneralState(oneTopState),
    advancedState: OneAdvancedState = rememberOneAdvancedState(generalState),
    outputState: OneOutputState = rememberOneOutputState(generalState),
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by rememberSaveable { mutableStateOf(VideoConfigTab.GENERAL) }
    var showJsonMenu by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val (baseCfg, ext) = generalState.buildExportSnapshot()
        val cfg = outputState.applyEncoderOverrides(baseCfg)
        val baseJson = AeroshiMediaHelper.exportPresetJson(cfg, outputExt = ext, sourcePreset = cfg.sourcePreset)
        val bundleJson = runCatching {
            JSONObject(baseJson).apply {
                put("mp4_movflags_mode", generalState.mp4MovflagsMode)
                put("advanced_raw", advancedState.exportJson())
                put("output_raw", outputState.exportJson())
            }.toString(2)
        }.getOrDefault(baseJson)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    (ctx.contentResolver.openOutputStream(uri) ?: error("Unable to open destination file."))
                        .bufferedWriter(Charsets.UTF_8).use { it.write(bundleJson) }
                }
            }
            Toast.makeText(ctx, res.exceptionOrNull()?.message ?: "Preset exported", if (res.isSuccess) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = (ctx.contentResolver.openInputStream(uri) ?: error("Unable to open selected file."))
                        .bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val root = runCatching { JSONObject(raw.trim()) }.getOrNull()
                    val cfg = AeroshiMediaHelper.importPresetJson(raw).getOrThrow()
                    val movflags = root?.optString("mp4_movflags_mode", "")?.takeIf { it.isNotBlank() }
                    val advRaw = root?.optString("advanced_raw", "")?.takeIf { it.isNotBlank() }
                    val outRaw = root?.optString("output_raw", "")?.takeIf { it.isNotBlank() }
                    Pair(Triple(cfg, movflags, advRaw), outRaw)
                }
            }
            res.onSuccess { (triple, outRaw) ->
                val (cfg, movflags, advRaw) = triple
                val warn = generalState.applyFullSnapshot(cfg, snapshotMp4Movflags = movflags)
                advRaw?.let { advancedState.importJson(it) }
                outRaw?.let { outputState.importJson(it) }
                Toast.makeText(ctx, warn ?: "Preset imported", if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(ctx, it.message ?: "Invalid preset JSON", Toast.LENGTH_LONG).show() }
        }
    }

    val showPlaceholder = !generalState.hasVideo && !oneTopState.presetsEnabled && !generalState.hasImportedSnapshot
    val compressSub = if (showPlaceholder) "— · —" else generalState.buildCompressSublabel()

    SideEffect {
        oneTopState.attachGeneralProviders(
            cfg = {
                val (baseCfg, ext) = generalState.buildExportSnapshot()
                outputState.applyEncoderOverrides(baseCfg) to ext
            },
            audioPath = generalState.audio::resolvedAudioSourcePath,
            audioName = { generalState.audio.attachedBadgeName },
            sublabel = generalState::buildCompressSublabel,
            validate = generalState::validateBeforeCompress,
        )
    }

    LaunchedEffect(oneTopState.pickedVideo?.localPath) {
        generalState.onVideoPickedChanged()
    }

    LaunchedEffect(oneTopState.activePresetIndex, oneTopState.presetsEnabled) {
        val key = oneTopState.activePresetIndex to oneTopState.presetsEnabled
        if (generalState.lastPresetEffectKey == key) return@LaunchedEffect
        generalState.lastPresetEffectKey = key
        if (oneTopState.presetsEnabled) {
            generalState.applyPreset(oneTopState.activePreset)
            outputState.applyPreset(com.scott.aeroshi.presets.PresetName.parse(oneTopState.activePreset.id))
        } else {
            generalState.onPresetsDisabled()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val w = maxWidth
        val hPad = horizontalPadFor(w)
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 104.dp)) {
            AeroshiOneTopSection(oneTopState, w, hPad, activeVideoCodec = if (showPlaceholder) null else generalState.videoCodec, compressSublabelOverride = compressSub)
            Spacer(Modifier.height(22.dp))
            VideoConfigTabRow(
                activeTab = activeTab,
                onTabSelect = { activeTab = it },
                onSaveClick = {
                    val (baseCfg, ext) = generalState.buildExportSnapshot()
                    val cfg = outputState.applyEncoderOverrides(baseCfg)
                    val advJson = advancedState.exportJson()
                    val outJson = outputState.exportJson()
                    val movflags = generalState.mp4MovflagsMode
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                AeroshiMediaHelper.saveLastVideoPreset(ctx.applicationContext, cfg, ext, cfg.sourcePreset)
                                ctx.applicationContext.getSharedPreferences(AEROSHI_PREFS, 0)
                                    .edit()
                                    .putString(KEY_LAST_ADV_JSON, advJson)
                                    .putString(KEY_LAST_OUT_JSON, outJson)
                                    .putString(KEY_LAST_MOVFLAGS, movflags)
                                    .apply()
                            }.isSuccess
                        }
                        Toast.makeText(ctx, if (ok) "Preset saved" else "Failed to save preset", Toast.LENGTH_SHORT).show()
                    }
                },
                onLastClick = {
                    scope.launch {
                        val (pair, outJson) = withContext(Dispatchers.IO) {
                            val cfg = AeroshiMediaHelper.loadLastVideoPreset(ctx.applicationContext)
                            val prefs = ctx.applicationContext.getSharedPreferences(AEROSHI_PREFS, 0)
                            Pair(
                                Triple(cfg, prefs.getString(KEY_LAST_ADV_JSON, null), prefs.getString(KEY_LAST_MOVFLAGS, null)),
                                prefs.getString(KEY_LAST_OUT_JSON, null),
                            )
                        }
                        val (loaded, advJson, movflags) = pair
                        if (loaded == null) {
                            Toast.makeText(ctx, "No saved preset yet", Toast.LENGTH_SHORT).show()
                        } else {
                            val warn = generalState.applyFullSnapshot(loaded, snapshotMp4Movflags = movflags)
                            advJson?.let { advancedState.importJson(it) }
                            outJson?.let { outputState.importJson(it) }
                            Toast.makeText(ctx, warn ?: "Loaded last saved preset", if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onMoreClick = { showJsonMenu = true },
                modifier = Modifier.padding(horizontal = hPad),
            )
            Spacer(Modifier.height(10.dp))
            AeroshiPresetStatusBar(generalState, Modifier.padding(horizontal = hPad))
            Spacer(Modifier.height(12.dp))
            when (activeTab) {
                VideoConfigTab.GENERAL -> AeroshiOneGeneralSection(generalState, hPad)
                VideoConfigTab.ADVANCED -> AeroshiOneAdvancedSection(advancedState, hPad)
                                VideoConfigTab.OUTPUT -> AeroshiOneOutput(
                    state = outputState.data,
                    codec = outputState.activeCodec,
                    audioCodec = outputState.activeAudioCodec,
                    enabled = generalState.controlsEnabled,
                    onStateChange = outputState::update,
                    isVideoCopy = generalState.isVideoCopy,
                    isAudioCopyOrMute = generalState.audio.selectedCodec.isCopyOrMute,
                    modifier = Modifier.padding(horizontal = hPad),
                )
            }
        }
    }

    oneTopState.previewResult?.let {
        AeroshiVideoPreviewDialog(it, isFromDraft = false, onClearInput = { oneTopState.clearPickedVideo(silent = true) }, onDraftSaved = { draftState.refresh() }, enableAudioBooster = !oneTopState.isCompressing, onClose = oneTopState::dismissPreview)
    }
    if (showJsonMenu) {
        AeroshiOptionPopup(
            title = "Preset JSON",
            options = listOf(SheetOption("export", "Export JSON", "Save current settings to a .json file"), SheetOption("import", "Import JSON", "Load settings from a .json file")),
            selected = "",
            onSelect = { if (it == "export") exportLauncher.launch("aeroshi_preset_${SimpleDateFormat("ddMMMyyyy_HHmm", Locale.ENGLISH).format(Date())}.json") else importLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showJsonMenu = false },
        )
    }
}

@Composable
private fun VideoConfigTabRow(activeTab: VideoConfigTab, onTabSelect: (VideoConfigTab) -> Unit, onSaveClick: () -> Unit, onLastClick: () -> Unit, onMoreClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            VideoConfigTab.entries.forEach { tab ->
                val sel = tab == activeTab
                val textColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(160), label = "tabTxt")
                val lineColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else Color.Transparent, tween(160), label = "tabLine")
                Column(Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onTabSelect(tab) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(tab.labelRes), color = textColor, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.size(if (sel) 24.dp else 0.dp, 2.dp).clip(CircleShape).background(lineColor))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            AeroshiIconButton(Lucide.Save, stringResource(R.string.cd_save_preset), onSaveClick, size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp), borderColor = AeroshiColors.SlateBorder.copy(0.65f))
            AeroshiIconButton(Lucide.History, stringResource(R.string.cd_last_preset), onLastClick, size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp), borderColor = AeroshiColors.SlateBorder.copy(0.65f))
            AeroshiIconButton(Lucide.Ellipsis, stringResource(R.string.cd_more_options), onMoreClick, size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp), borderColor = AeroshiColors.SlateBorder.copy(0.65f))
        }
    }
}

@Composable
private fun AeroshiPresetStatusBar(state: OneGeneralState, modifier: Modifier = Modifier) {
    val srcName = state.sourcePresetName
    val label = when { state.isCustom && srcName != null -> stringResource(R.string.general_modified_from_fmt, srcName); state.isCustom -> stringResource(R.string.general_custom_badge); srcName != null -> stringResource(R.string.general_preset_active_fmt, srcName); else -> state.activeConfigName }
    val canReset = state.controlsEnabled && state.canResetToSource
    val labelColor by animateColorAsState(if (state.isCustom) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(140), label = "statusTxt")
    val resetTxt by animateColorAsState(if (canReset) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(0.40f), tween(140), label = "resetTxt")
    val resetBdr by animateColorAsState(if (canReset) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(0.40f), tween(140), label = "resetBdr")

    Row(modifier.fillMaxWidth().heightIn(min = 28.dp).padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = labelColor, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
        Text(
            stringResource(R.string.general_reset_preset), color = resetTxt, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, resetBdr, RoundedCornerShape(8.dp))
                .clickable(enabled = canReset, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = state::resetToSourcePreset)
                .padding(9.dp, 4.dp),
        )
    }
}

enum class PhotoConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced),
}

@Composable
fun AeroshiPhotoHomeScreen(
    modifier: Modifier = Modifier,
    draftState: DraftTabState = rememberDraftTabState(),
    twoTopState: TwoTopState = rememberTwoTopState(),
    generalState: TwoGeneralState = rememberTwoGeneralState(twoTopState),
    advancedState: TwoAdvancedState = rememberTwoAdvancedState(generalState),
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by rememberSaveable { mutableStateOf(PhotoConfigTab.GENERAL) }

    val showPlaceholder = !generalState.hasPhoto && !twoTopState.presetsEnabled && !generalState.hasImportedSnapshot
    val compressSub = if (showPlaceholder) "— · —" else generalState.buildCompressSublabel()

    SideEffect {
        twoTopState.attachGeneralProviders(
            cfg = {
                val (baseCfg, ext) = generalState.buildExportSnapshot()
                baseCfg.copy(
                    imageScaleAlgo = advancedState.scaleAlgo,
                    imageBitDepth = if (advancedState.isAvif || advancedState.isHeic) advancedState.bitDepth else null,
                    imageChroma = if (advancedState.isAvif || advancedState.isHeic || advancedState.isJpg) advancedState.chroma else null,
                    stripMetadata = if (advancedState.isHeic) true else advancedState.stripMetadata,
                ) to ext
            },
            sublabel = generalState::buildCompressSublabel,
            validate = generalState::validateBeforeCompress,
        )
    }

    LaunchedEffect(twoTopState.pickedPhoto?.localPath) {
        generalState.onPhotoPickedChanged()
    }

    LaunchedEffect(twoTopState.activePresetIndex, twoTopState.presetsEnabled) {
        val key = twoTopState.activePresetIndex to twoTopState.presetsEnabled
        if (generalState.lastPresetEffectKey == key) return@LaunchedEffect
        generalState.lastPresetEffectKey = key
        if (twoTopState.presetsEnabled) {
            generalState.applyPreset(twoTopState.activePreset)
        } else {
            generalState.onPresetsDisabled()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val w = maxWidth
        val hPad = horizontalPadFor(w)
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 104.dp)) {
            AeroshiTwoTopSection(
                state = twoTopState,
                containerWidth = w,
                horizontalPad = hPad,
                activeImageCodec = if (showPlaceholder) null else generalState.imageCodec,
                compressSublabelOverride = compressSub,
            )

            Spacer(Modifier.height(14.dp))
            AeroshiGlassButton(
                text = if (twoTopState.isCompressing) {
                    stringResource(R.string.top_starting)
                } else {
                    stringResource(R.string.top_compress)
                },
                icon = Lucide.Zap,
                onClick = { twoTopState.onCompressClick() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = hPad),
                isLoading = twoTopState.isCompressing,
                enabled = generalState.hasPhoto && !twoTopState.isCompressing,
                height = 48.dp,
                cornerRadius = 14.dp,
                fontSize = 13.5.sp,
                iconSize = 17.dp,
            )

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = hPad),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PhotoConfigTab.entries.forEach { tab ->
                    val sel = tab == activeTab
                    val textColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(160), label = "pTabTxt")
                    val lineColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else Color.Transparent, tween(160), label = "pTabLine")
                    Column(
                        Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { activeTab = tab }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(tab.labelRes), color = textColor, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.size(if (sel) 24.dp else 0.dp, 2.dp).clip(CircleShape).background(lineColor))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = hPad).heightIn(min = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val srcName = generalState.sourcePresetName
                val label = when {
                    generalState.isCustom && srcName != null -> stringResource(R.string.general_modified_from_fmt, srcName)
                    generalState.isCustom -> stringResource(R.string.general_custom_badge)
                    srcName != null -> stringResource(R.string.general_preset_active_fmt, srcName)
                    else -> generalState.activeConfigName
                }
                val canReset = generalState.controlsEnabled && generalState.canResetToSource
                val labelColor by animateColorAsState(if (generalState.isCustom) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(140), label = "pStatusTxt")
                val resetTxt by animateColorAsState(if (canReset) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(0.40f), tween(140), label = "pResetTxt")
                val resetBdr by animateColorAsState(if (canReset) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(0.40f), tween(140), label = "pResetBdr")
                Text(label, color = labelColor, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                Text(
                    stringResource(R.string.general_reset_preset), color = resetTxt, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, resetBdr, RoundedCornerShape(8.dp))
                        .clickable(enabled = canReset, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = generalState::resetToSourcePreset)
                        .padding(9.dp, 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            when (activeTab) {
                PhotoConfigTab.GENERAL -> AeroshiTwoGeneralSection(generalState, hPad)
                PhotoConfigTab.ADVANCED -> AeroshiTwoAdvancedSection(advancedState, hPad)
            }
        }
    }

    twoTopState.previewResult?.let { result ->
        AeroshiVideoPreviewDialog(
            result = result,
            isFromDraft = false,
            onClearInput = { twoTopState.clearPickedPhoto(silent = true) },
            onDraftSaved = {
                scope.launch(Dispatchers.IO) {
                    AeroshiDraftStore.savePhotoDraft(ctx.applicationContext, result)
                }
                draftState.refresh()
            },
            enableAudioBooster = false,
            onClose = twoTopState::dismissPreview,
        )
    }
}
