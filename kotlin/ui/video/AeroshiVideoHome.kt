package com.scott.aeroshi.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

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
                val lineW by animateDpAsState(if (sel) 24.dp else 0.dp, tween(200, easing = AeroshiMotion.Easing), label = "tabLineW")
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
