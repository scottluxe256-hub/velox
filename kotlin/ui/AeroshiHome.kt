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
import androidx.compose.ui.graphics.asImageBitmap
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
private const val KEY_LAST_PHOTO_JSON = "last_photo_preset_json"
private const val KEY_LAST_PHOTO_ADV_JSON = "last_photo_advanced_json"
private const val KEY_LAST_AUDIO_JSON = "last_audio_preset_json"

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
                    val raw = (ctx.contentResolver.openInputStream(uri) ?: error(ctx.getString(R.string.preset_toast_open_src_failed)))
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
                Toast.makeText(ctx, warn ?: ctx.getString(R.string.preset_toast_imported), if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(ctx, it.message ?: ctx.getString(R.string.preset_toast_invalid_json), Toast.LENGTH_LONG).show() }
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
                            Toast.makeText(ctx, ctx.getString(R.string.preset_toast_none), Toast.LENGTH_SHORT).show()
                        } else {
                            val warn = generalState.applyFullSnapshot(loaded, snapshotMp4Movflags = movflags)
                            advJson?.let { advancedState.importJson(it) }
                            outJson?.let { outputState.importJson(it) }
                            Toast.makeText(ctx, warn ?: ctx.getString(R.string.preset_toast_loaded), if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onMoreClick = { showJsonMenu = true },
                modifier = Modifier.padding(horizontal = hPad),
            )
            Spacer(Modifier.height(10.dp))
            AeroshiPresetStatusBar(generalState, Modifier.padding(horizontal = hPad))
            Spacer(Modifier.height(12.dp))
                        key(activeTab) {
                Box(Modifier.aeroshiEnter(offsetY = 10.dp, durationMs = 260)) {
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
        }
    }

    oneTopState.previewResult?.let {
        AeroshiVideoPreviewDialog(it, isFromDraft = false, onClearInput = { oneTopState.clearPickedVideo(silent = true) }, onDraftSaved = { draftState.refresh() }, enableAudioBooster = !oneTopState.isCompressing, onClose = oneTopState::dismissPreview)
    }
    if (showJsonMenu) {
        AeroshiOptionPopup(
            title = stringResource(R.string.preset_json_title),
            options = listOf(
                SheetOption("export", stringResource(R.string.preset_json_export), stringResource(R.string.preset_json_export_sub)),
                SheetOption("import", stringResource(R.string.preset_json_import), stringResource(R.string.preset_json_import_sub)),
            ),
            selected = "",
            onSelect = { if (it == "export") exportLauncher.launch("aeroshi_preset_${SimpleDateFormat("ddMMMyyyy_HHmm", Locale.ENGLISH).format(Date())}.json") else importLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showJsonMenu = false },
        )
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
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            VideoConfigTab.entries.forEachIndexed { idx, tab ->
                val sel = tab == activeTab
                val textColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(180, easing = AeroshiMotion.Easing), label = "tabTxt")
                val lineColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else Color.Transparent, tween(180, easing = AeroshiMotion.Easing), label = "tabLine")
                val lineW by androidx.compose.animation.core.animateDpAsState(if (sel) 24.dp else 0.dp, tween(200, easing = AeroshiMotion.Easing), label = "tabLineW")
                Column(
                    Modifier
                        .aeroshiEnter(delayMs = idx * AeroshiMotion.STAGGER_STEP_MS, offsetY = 8.dp, durationMs = 260)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onTabSelect(tab) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(tab.labelRes), color = textColor, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.size(lineW, 2.dp).clip(CircleShape).background(lineColor))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            AeroshiIconButton(
                Lucide.Save, stringResource(R.string.cd_save_preset), onSaveClick,
                size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                modifier = Modifier.aeroshiEnter(delayMs = 0),
            )
            AeroshiIconButton(
                Lucide.History, stringResource(R.string.cd_last_preset), onLastClick,
                size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                modifier = Modifier.aeroshiEnter(delayMs = AeroshiMotion.STAGGER_STEP_MS),
            )
            AeroshiIconButton(
                Lucide.Ellipsis, stringResource(R.string.cd_more_options), onMoreClick,
                size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                modifier = Modifier.aeroshiEnter(delayMs = AeroshiMotion.STAGGER_STEP_MS * 2),
            )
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
    var activeTab by rememberSaveable { mutableStateOf(PhotoConfigTab.GENERAL) }
    val ctx = LocalContext.current
    var showJsonMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val buildPhotoSnapshotJson: () -> String = {
        val (baseCfg, ext) = generalState.buildExportSnapshot()
        val cfg = baseCfg.copy(
            imageScaleAlgo = advancedState.scaleAlgo,
            imageBitDepth = if (advancedState.isAvif) advancedState.bitDepth else null,
            imageChroma = if (advancedState.isAvif || advancedState.isJpg) advancedState.chroma else null,
            stripMetadata = advancedState.stripMetadata,
        )
        val baseJson = AeroshiMediaHelper.exportPresetJson(cfg, outputExt = ext, sourcePreset = cfg.sourcePreset)
        runCatching {
            JSONObject(baseJson).apply {
                put("photo_advanced", JSONObject(advancedState.exportJson()))
            }.toString(2)
        }.getOrDefault(baseJson)
    }

    val applyPhotoSnapshotJson: (String) -> String? = { raw ->
        val root = runCatching { JSONObject(raw.trim()) }.getOrNull()
        val cfg = AeroshiMediaHelper.importPresetJson(raw).getOrThrow()
        val warn = generalState.applyFullSnapshot(cfg)
        val advObj = root?.optJSONObject("photo_advanced")
        if (advObj != null) {
            advancedState.importJson(advObj.toString())
        } else {
            cfg.imageScaleAlgo?.let(advancedState::onSelectScaleAlgo)
            cfg.imageBitDepth?.let(advancedState::onSelectBitDepth)
            cfg.imageChroma?.let(advancedState::onSelectChroma)
            advancedState.onStripMetadataToggle(cfg.stripMetadata)
        }
        warn
    }

    val photoExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val json = buildPhotoSnapshotJson()
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    (ctx.contentResolver.openOutputStream(uri) ?: error(ctx.getString(R.string.preset_toast_open_dest_failed)))
                        .bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                }
            }
            Toast.makeText(
                ctx,
                res.exceptionOrNull()?.message ?: ctx.getString(R.string.photo_preset_toast_exported),
                if (res.isSuccess) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
        }
    }

    val photoImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    (ctx.contentResolver.openInputStream(uri) ?: error("Unable to open selected file."))
                        .bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
            }
            res.onSuccess { raw ->
                runCatching { applyPhotoSnapshotJson(raw) }.onSuccess { warn ->
                    Toast.makeText(ctx, warn ?: "Photo preset imported", if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(ctx, err.message ?: "Invalid preset JSON", Toast.LENGTH_LONG).show()
                }
            }.onFailure { err ->
                Toast.makeText(ctx, err.message ?: "Failed to read file", Toast.LENGTH_LONG).show()
            }
        }
    }

    val showPlaceholder = !generalState.hasPhoto && !twoTopState.presetsEnabled && !generalState.hasImportedSnapshot
    val compressSub = if (showPlaceholder) "— · —" else generalState.buildCompressSublabel()

    SideEffect {
        twoTopState.attachGeneralProviders(
            cfg = {
                val (baseCfg, ext) = generalState.buildExportSnapshot()
                baseCfg.copy(
                    imageScaleAlgo = advancedState.scaleAlgo,
                    imageBitDepth = if (advancedState.isAvif) advancedState.bitDepth else null,
                    imageChroma = if (advancedState.isAvif || advancedState.isJpg) advancedState.chroma else null,
                    stripMetadata = advancedState.stripMetadata,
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
            Spacer(Modifier.height(22.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = hPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhotoConfigTab.entries.forEachIndexed { idx, tab ->
                        val sel = tab == activeTab
                        val textColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(180, easing = AeroshiMotion.Easing), label = "pTabTxt")
                        val lineColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else Color.Transparent, tween(180, easing = AeroshiMotion.Easing), label = "pTabLine")
                        val lineW by androidx.compose.animation.core.animateDpAsState(if (sel) 24.dp else 0.dp, tween(200, easing = AeroshiMotion.Easing), label = "pTabLineW")
                        Column(
                            Modifier
                                .aeroshiEnter(delayMs = idx * AeroshiMotion.STAGGER_STEP_MS, offsetY = 8.dp, durationMs = 260)
                                .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { activeTab = tab }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(stringResource(tab.labelRes), color = textColor, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.size(lineW, 2.dp).clip(CircleShape).background(lineColor))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AeroshiIconButton(
                        Lucide.Save, stringResource(R.string.cd_save_preset), {
                            val json = buildPhotoSnapshotJson()
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching {
                                        ctx.applicationContext.getSharedPreferences(AEROSHI_PREFS, 0)
                                            .edit()
                                            .putString(KEY_LAST_PHOTO_JSON, json)
                                            .apply()
                                    }.isSuccess
                                }
                                Toast.makeText(ctx, if (ok) "Photo preset saved" else "Failed to save preset", Toast.LENGTH_SHORT).show()
                            }
                        },
                        size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                        borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        modifier = Modifier.aeroshiEnter(delayMs = 0),
                    )
                    AeroshiIconButton(
                        Lucide.History, stringResource(R.string.cd_last_preset), {
                            scope.launch {
                                val raw = withContext(Dispatchers.IO) {
                                    ctx.applicationContext.getSharedPreferences(AEROSHI_PREFS, 0)
                                        .getString(KEY_LAST_PHOTO_JSON, null)
                                }
                                       if (raw.isNullOrBlank()) {
                                    Toast.makeText(ctx, ctx.getString(R.string.photo_preset_toast_none), Toast.LENGTH_SHORT).show()
                                } else {
                                    runCatching { applyPhotoSnapshotJson(raw) }.onSuccess { warn ->
                                        Toast.makeText(ctx, warn ?: ctx.getString(R.string.photo_preset_toast_loaded), if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(ctx, err.message ?: ctx.getString(R.string.preset_toast_load_failed), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                        borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        modifier = Modifier.aeroshiEnter(delayMs = AeroshiMotion.STAGGER_STEP_MS),
                    )
                    AeroshiIconButton(
                        Lucide.Ellipsis, stringResource(R.string.cd_more_options), { showJsonMenu = true },
                        size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                        borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        modifier = Modifier.aeroshiEnter(delayMs = AeroshiMotion.STAGGER_STEP_MS * 2),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = hPad)
                    .heightIn(min = 28.dp)
                    .aeroshiEnter(delayMs = 80, offsetY = 8.dp, durationMs = 260),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val srcName = generalState.sourcePresetName
                val label = when {
                    generalState.isCustom && srcName != null -> stringResource(R.string.general_modified_from_fmt, srcName)
                    generalState.isCustom -> stringResource(R.string.general_custom_badge)
                    srcName != null -> stringResource(R.string.general_preset_active_fmt, srcName)
                    else -> stringResource(R.string.audio_status_manual)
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
            key(activeTab) {
                Box(Modifier.aeroshiEnter(offsetY = 10.dp, durationMs = 260)) {
                    when (activeTab) {
                        PhotoConfigTab.GENERAL -> AeroshiTwoGeneralSection(generalState, hPad)
                        PhotoConfigTab.ADVANCED -> AeroshiTwoAdvancedSection(advancedState, hPad)
                    }
                }
            }
        }
    }

    twoTopState.previewResult?.let { result ->
        PhotoCompressPreviewDialog(
            result = result,
            onClearInput = { twoTopState.clearPickedPhoto(silent = true) },
            onDraftSaved = { draftState.refresh() },
            onClose = twoTopState::dismissPreview,
        )
    }

    if (showJsonMenu) {
        AeroshiOptionPopup(
            title = stringResource(R.string.preset_json_title),
            options = listOf(
                SheetOption("export", stringResource(R.string.preset_json_export), stringResource(R.string.preset_json_export_sub)),
                SheetOption("import", stringResource(R.string.preset_json_import), stringResource(R.string.preset_json_import_sub)),
            ),
            selected = "",
            onSelect = {
                if (it == "export") {
                    photoExportLauncher.launch("aeroshi_photo_preset_${SimpleDateFormat("ddMMMyyyy_HHmm", Locale.ENGLISH).format(Date())}.json")
                } else {
                    photoImportLauncher.launch(arrayOf("*/*"))
                }
            },
            onDismiss = { showJsonMenu = false },
        )
    }
}

@Composable
private fun PhotoCompressPreviewDialog(
    result: PreviewResult,
    onClearInput: () -> Unit,
    onDraftSaved: () -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    var isSaved by remember { mutableStateOf(false) }
    var isDrafting by remember { mutableStateOf(false) }
    var isDrafted by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }

    var fallbackPngFile by remember { mutableStateOf<java.io.File?>(null) }
    var decodeError by remember { mutableStateOf<String?>(null) }

    val bmp by produceState<android.graphics.Bitmap?>(null, result.tempFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            val isAvif = result.outputExt.equals("avif", ignoreCase = true)
            if (isAvif) {
                val avifBmp = AeroshiDraftStore.decodeAvifToBitmap(result.tempFile)
                if (avifBmp != null) return@withContext avifBmp
            }
            val direct = AeroshiDraftStore.decodeSampledBitmap(result.tempFile, 2048)
            if (direct != null) return@withContext direct
            // Fallback FFmpeg untuk HEIC (10-bit / 4:4:4 / pc range)
            val ffmpegPath = ctx.applicationInfo.nativeLibraryDir
                ?.let { java.io.File(it, "libffmpeg.so").absolutePath }
                .orEmpty()
            if (java.io.File(ffmpegPath).isFile) {
                val tmpPng = java.io.File(ctx.cacheDir, "preview_heic_${System.currentTimeMillis()}.png")
                val ok = runCatching {
                    val proc = ProcessBuilder(
                        ffmpegPath, "-nostdin", "-hide_banner", "-y",
                        "-i", result.tempFile.absolutePath,
                        "-map", "0:v:0", "-frames:v", "1",
                        "-vf", "scale='min(2048,iw)':-1",
                        tmpPng.absolutePath,
                    ).redirectErrorStream(true).start()
                    proc.inputStream.bufferedReader().use { it.forEachLine { } }
                    proc.waitFor() == 0 && tmpPng.isFile && tmpPng.length() > 0L
                }.getOrDefault(false)
                if (ok) {
                    fallbackPngFile = tmpPng
                    AeroshiDraftStore.decodeSampledBitmap(tmpPng, 2048)?.let { return@withContext it }
                } else {
                    try { tmpPng.delete() } catch (_: Throwable) {}
                }
            }
            decodeError = ctx.getString(R.string.preview_decode_failed_fmt, result.outputExt.uppercase())
            null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fallbackPngFile?.let { f ->
                try { if (f.exists()) f.delete() } catch (_: Throwable) {}
            }
            bmp?.let {
                if (!it.isRecycled) it.recycle()
            }
        }
    }

    val handleClose: () -> Unit = {
        if (!isSaving && !isDrafting && !isClosing) {
            val appContext = ctx.applicationContext
            val outFile = result.tempFile
            val pngTmp = fallbackPngFile

            if (isSaved || isDrafted) {
                // Sudah Save / Draft: langsung hapus output temp + png fallback
                isClosing = true
                CoroutineScope(NonCancellable + Dispatchers.IO).launch {
                    try { if (outFile.exists()) outFile.delete() } catch (_: Throwable) {}
                    try { pngTmp?.let { if (it.exists()) it.delete() } } catch (_: Throwable) {}
                }
                onClose()
            } else {
                // Belum Save / Draft: otomatis masuk filesDir (Draft Photo 7 hari) + hapus cache input & output
                isClosing = true
                isDrafting = true
                CoroutineScope(NonCancellable + Dispatchers.IO).launch {
                    val saved = AeroshiDraftStore.savePhotoDraft(appContext, result)
                    if (saved.isSuccess) {
                        try { if (outFile.exists()) outFile.delete() } catch (_: Throwable) {}
                    }
                    try { pngTmp?.let { if (it.exists()) it.delete() } } catch (_: Throwable) {}
                    withContext(Dispatchers.Main) {
                        isDrafting = false
                        saved.onSuccess {
                            onClearInput()
                            onDraftSaved()
                            Toast.makeText(appContext, appContext.getString(R.string.preview_toast_auto_drafted), Toast.LENGTH_SHORT).show()
                            onClose()
                        }.onFailure { err ->
                            isClosing = false
                            Toast.makeText(appContext, err.message ?: appContext.getString(R.string.preview_toast_draft_failed), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    val meta = remember(result) {
        when {
            result.sourceSizeBytes > 0L && result.outputSizeBytes > 0L ->
                "${formatFileSize(result.sourceSizeBytes)} → ${formatFileSize(result.outputSizeBytes)} · ${result.codecLabel}"
            result.outputSizeBytes > 0L -> "${formatFileSize(result.outputSizeBytes)} · ${result.codecLabel}"
            else -> result.codecLabel
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = handleClose,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        androidx.activity.compose.BackHandler(onBack = handleClose)
        Column(
            Modifier
                .fillMaxSize()
                .background(AeroshiColors.PreviewBg)
                .statusBarsPadding(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(AeroshiColors.PreviewBar)
                    .padding(16.dp, 10.dp),
            ) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.preview_title),
                        color = AeroshiColors.TextActiveTab,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        meta,
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        decodeError ?: stringResource(R.string.draft_photo_load_failed),
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(AeroshiColors.PreviewBar)
                    .navigationBarsPadding()
                    .padding(16.dp, 14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AeroshiGlassButton(
                        label = stringResource(
                            when {
                                isSaving -> R.string.preview_saving
                                isSaved -> R.string.preview_saved
                                else -> R.string.preview_save
                            }
                        ),
                        icon = if (isSaved) Lucide.Check else Lucide.Download,
                        onClick = {
                            if (isSaving || isSaved || isDrafting || isClosing) return@AeroshiGlassButton
                            isSaving = true
                            val app = ctx.applicationContext
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    AeroshiMediaHelper.saveFileToPublicMediaStore(
                                        context = app,
                                        sourceFile = result.tempFile,
                                        displayName = result.tempFile.name,
                                        mimeType = result.mimeType,
                                        folder = AeroshiMediaFolder.PHOTO,
                                    )
                                }
                                isSaving = false
                                res.onSuccess { loc ->
                                    isSaved = true
                                    onClearInput()
                                    Toast.makeText(app, app.getString(R.string.preview_toast_saved_fmt, loc), Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(app, err.message ?: app.getString(R.string.preview_toast_save_failed), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving && !isSaved && !isDrafting && !isClosing,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 13.5.sp,
                        iconSize = 17.dp,
                    )
                    AeroshiGlassButton(
                        label = stringResource(
                            when {
                                isDrafting -> R.string.preview_drafting
                                isDrafted -> R.string.preview_drafted
                                else -> R.string.preview_draft
                            }
                        ),
                        icon = if (isDrafted) Lucide.Check else Lucide.History,
                        onClick = {
                            if (isSaving || isDrafting || isDrafted || isSaved || isClosing) return@AeroshiGlassButton
                            isDrafting = true
                            val app = ctx.applicationContext
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    AeroshiDraftStore.savePhotoDraft(app, result)
                                }
                                isDrafting = false
                                res.onSuccess {
                                    isDrafted = true
                                    onClearInput()
                                    onDraftSaved()
                                    Toast.makeText(app, app.getString(R.string.preview_toast_draft_saved), Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(app, err.message ?: app.getString(R.string.preview_toast_draft_failed), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving && !isDrafting && !isDrafted && !isSaved && !isClosing,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 13.5.sp,
                        iconSize = 17.dp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(!isSaving && !isDrafting && !isClosing, role = Role.Button, onClick = handleClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.preview_close),
                        color = if (isSaving || isDrafting || isClosing) AeroshiColors.TextMuted.copy(0.45f) else AeroshiColors.TextActiveTab,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

enum class AudioConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced),
}

@Composable
fun AeroshiAudioHomeScreen(
    modifier: Modifier = Modifier,
    draftState: DraftTabState = rememberDraftTabState(),
    threeTopState: ThreeTopState = rememberThreeTopState(),
    generalState: ThreeGeneralState = rememberThreeGeneralState(threeTopState),
    advancedState: ThreeAdvancedState = rememberThreeAdvancedState(generalState),
) {
    var activeTab by rememberSaveable { mutableStateOf(AudioConfigTab.GENERAL) }
    val ctx = LocalContext.current
    var showJsonMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val buildAudioSnapshotJson: () -> String = {
        val (cfg, ext) = generalState.buildExportSnapshot()
        val baseJson = AeroshiMediaHelper.exportPresetJson(cfg, outputExt = ext, sourcePreset = cfg.sourcePreset)
        runCatching {
            JSONObject(baseJson).apply {
                put("audio_advanced", JSONObject(advancedState.exportJson()))
            }.toString(2)
        }.getOrDefault(baseJson)
    }

    val applyAudioSnapshotJson: (String) -> String? = { raw ->
        val root = runCatching { JSONObject(raw.trim()) }.getOrNull()
        val cfg = AeroshiMediaHelper.importPresetJson(raw).getOrThrow()
        val warn = generalState.applyFullSnapshot(cfg)
        val advObj = root?.optJSONObject("audio_advanced")
        if (advObj != null) {
            advancedState.importJson(advObj.toString())
        } else if (threeTopState.presetsEnabled) {
            advancedState.applyPresetDefaults(threeTopState.activePreset.profile)
        }
        warn
    }

    val audioExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val json = buildAudioSnapshotJson()
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    (ctx.contentResolver.openOutputStream(uri) ?: error(ctx.getString(R.string.preset_toast_open_src_failed)))
                        .bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                }
            }
            Toast.makeText(
                ctx,
                res.exceptionOrNull()?.message ?: ctx.getString(R.string.audio_preset_toast_exported),
                if (res.isSuccess) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
        }
    }

    val audioImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    (ctx.contentResolver.openInputStream(uri) ?: error(ctx.getString(R.string.preset_toast_open_src_failed)))
                        .bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
            }
            res.onSuccess { raw ->
                runCatching { applyAudioSnapshotJson(raw) }.onSuccess { warn ->
                    Toast.makeText(ctx, warn ?: ctx.getString(R.string.audio_preset_toast_imported), if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(ctx, err.message ?: ctx.getString(R.string.preset_toast_invalid_json), Toast.LENGTH_LONG).show()
                }
            }.onFailure { err ->
                Toast.makeText(ctx, err.message ?: ctx.getString(R.string.preset_toast_read_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    val showPlaceholder = !generalState.hasInput && !threeTopState.presetsEnabled && !generalState.hasImportedSnapshot
    val compressSub = if (showPlaceholder) "— · —" else generalState.buildCompressSublabel()

    SideEffect {
        threeTopState.attachGeneralProviders(
            cfg = generalState::buildExportSnapshot,
            sublabel = generalState::buildCompressSublabel,
            validate = generalState::validateBeforeCompress,
        )
    }

    LaunchedEffect(threeTopState.activePresetIndex, threeTopState.presetsEnabled) {
        val key = threeTopState.activePresetIndex to threeTopState.presetsEnabled
        if (generalState.lastPresetEffectKey == key) return@LaunchedEffect
        generalState.lastPresetEffectKey = key
        if (threeTopState.presetsEnabled) {
            generalState.applyPreset(threeTopState.activePreset)
            advancedState.applyPresetDefaults(threeTopState.activePreset.profile)
        } else {
            generalState.onPresetsDisabled()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val w = maxWidth
        val hPad = horizontalPadFor(w)
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 104.dp)) {
            AeroshiThreeTopSection(
                state = threeTopState,
                containerWidth = w,
                horizontalPad = hPad,
                compressSublabelOverride = compressSub,
            )
            Spacer(Modifier.height(22.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = hPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AudioConfigTab.entries.forEachIndexed { idx, tab ->
                        val sel = tab == activeTab
                        val textColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(180, easing = AeroshiMotion.Easing), label = "aTabTxt")
                        val lineColor by animateColorAsState(if (sel) AeroshiColors.TextActiveTab else Color.Transparent, tween(180, easing = AeroshiMotion.Easing), label = "aTabLine")
                        val lineW by androidx.compose.animation.core.animateDpAsState(if (sel) 24.dp else 0.dp, tween(200, easing = AeroshiMotion.Easing), label = "aTabLineW")
                        Column(
                            Modifier
                                .aeroshiEnter(delayMs = idx * AeroshiMotion.STAGGER_STEP_MS, offsetY = 8.dp, durationMs = 260)
                                .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { activeTab = tab }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(stringResource(tab.labelRes), color = textColor, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.size(lineW, 2.dp).clip(CircleShape).background(lineColor))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AeroshiIconButton(
                        Lucide.Save, stringResource(R.string.cd_save_preset), {
                            val json = buildAudioSnapshotJson()
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching {
                                        ctx.applicationContext.getSharedPreferences(AEROSHI_PREFS, 0)
                                            .edit()
                                            .putString(KEY_LAST_AUDIO_JSON, json)
                                            .apply()
                                    }.isSuccess
                                }
                                Toast.makeText(ctx, if (ok) "Audio preset saved" else "Failed to save preset", Toast.LENGTH_SHORT).show()
                            }
                        },
                        size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                        borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        modifier = Modifier.aeroshiEnter(delayMs = 0),
                    )
                    AeroshiIconButton(
                        Lucide.History, stringResource(R.string.cd_last_preset), {
                            scope.launch {
                                val raw = withContext(Dispatchers.IO) {
                                    ctx.applicationContext.getSharedPreferences(AEROSHI_PREFS, 0)
                                        .getString(KEY_LAST_AUDIO_JSON, null)
                                }
                                if (raw.isNullOrBlank()) {
                                    Toast.makeText(ctx, ctx.getString(R.string.preset_toast_none), Toast.LENGTH_SHORT).show()
                                } else {
                                    runCatching { applyAudioSnapshotJson(raw) }.onSuccess { warn ->
                                        Toast.makeText(ctx, warn ?: ctx.getString(R.string.preset_toast_loaded), if (warn != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(ctx, err.message ?: ctx.getString(R.string.preset_toast_load_failed), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                        borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        modifier = Modifier.aeroshiEnter(delayMs = AeroshiMotion.STAGGER_STEP_MS),
                    )
                    AeroshiIconButton(
                        Lucide.Ellipsis, stringResource(R.string.cd_more_options), { showJsonMenu = true },
                        size = 30.dp, iconSize = 14.5.dp, shape = RoundedCornerShape(9.dp),
                        borderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        modifier = Modifier.aeroshiEnter(delayMs = AeroshiMotion.STAGGER_STEP_MS * 2),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = hPad)
                    .heightIn(min = 28.dp)
                    .aeroshiEnter(delayMs = 80, offsetY = 8.dp, durationMs = 260),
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
                val labelColor by animateColorAsState(if (generalState.isCustom) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(140), label = "aStatusTxt")
                val resetTxt by animateColorAsState(if (canReset) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(0.40f), tween(140), label = "aResetTxt")
                val resetBdr by animateColorAsState(if (canReset) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(0.40f), tween(140), label = "aResetBdr")
                Text(label, color = labelColor, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                Text(
                    stringResource(R.string.general_reset_preset), color = resetTxt, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, resetBdr, RoundedCornerShape(8.dp))
                        .clickable(enabled = canReset, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = {
                            generalState.resetToSourcePreset()
                            if (threeTopState.presetsEnabled) {
                                advancedState.applyPresetDefaults(threeTopState.activePreset.profile)
                            }
                        })
                        .padding(9.dp, 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            key(activeTab) {
                Box(Modifier.fillMaxWidth().aeroshiEnter(offsetY = 10.dp, durationMs = 260)) {
                    when (activeTab) {
                        AudioConfigTab.GENERAL -> AeroshiThreeGeneralSection(generalState, hPad)
                        AudioConfigTab.ADVANCED -> AeroshiThreeAdvancedSection(advancedState, hPad)
                    }
                }
            }
        }
    }

    threeTopState.previewResult?.let { result ->
        AeroshiAudioPreviewDialog(
            result = result,
            isFromDraft = false,
            onClearInput = { threeTopState.clearPickedInput(silent = true) },
            onDraftSaved = { draftState.refresh() },
            enableAudioBooster = !threeTopState.isCompressing,
            onClose = threeTopState::dismissPreview,
        )
    }

    if (showJsonMenu) {
        AeroshiOptionPopup(
            title = stringResource(R.string.preset_json_title),
            options = listOf(
                SheetOption("export", stringResource(R.string.preset_json_export), stringResource(R.string.preset_json_export_sub)),
                SheetOption("import", stringResource(R.string.preset_json_import), stringResource(R.string.preset_json_import_sub)),
            ),
            selected = "",
            onSelect = {
                if (it == "export") {
                    audioExportLauncher.launch("aeroshi_audio_preset_${SimpleDateFormat("ddMMMyyyy_HHmm", Locale.ENGLISH).format(Date())}.json")
                } else {
                    audioImportLauncher.launch(arrayOf("*/*"))
                }
            },
            onDismiss = { showJsonMenu = false },
        )
    }
}
