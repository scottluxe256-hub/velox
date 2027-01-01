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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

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
                        val lineW by animateDpAsState(if (sel) 24.dp else 0.dp, tween(200, easing = AeroshiMotion.Easing), label = "pTabLineW")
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
