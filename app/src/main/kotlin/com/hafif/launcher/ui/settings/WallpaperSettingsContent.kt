package com.hafif.launcher.ui.settings

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.platform.WallpaperCropSpec
import com.hafif.launcher.platform.WallpaperFitMode
import com.hafif.launcher.platform.WallpaperGenStyle
import com.hafif.launcher.platform.WallpaperHelper
import com.hafif.launcher.platform.WallpaperTarget
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.LauncherUiState
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WallpaperSettingsContent(
    uiState: LauncherUiState,
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    var tabIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Fotoğraf, 1 = Minimal/AMOLED
    var pickedUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val pickedUri = remember(pickedUriString) { pickedUriString?.let(Uri::parse) }

    var previewPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var fitMode by rememberSaveable { mutableStateOf(WallpaperFitMode.Fill) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    var genStyle by rememberSaveable { mutableStateOf(WallpaperGenStyle.LinearVertical) }
    var presetIdx by rememberSaveable { mutableIntStateOf(0) }
    val selectedPreset = WallpaperHelper.presets[presetIdx.coerceIn(0, WallpaperHelper.presets.lastIndex)]

    var target by rememberSaveable { mutableStateOf(WallpaperTarget.Both) }
    var applying by remember { mutableStateOf(false) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedUriString = uri.toString()
            tabIndex = 0
            zoomScale = 1f
            panX = 0f
            panY = 0f
        }
    }

    LaunchedEffect(pickedUri) {
        if (pickedUri == null) {
            previewPhoto = null
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            WallpaperHelper.decodePreviewBitmap(context, pickedUri, maxSidePx = 960)
        }
        previewPhoto = decoded
        if (decoded == null) {
            stateHolder.notifyStatus(resources.getString(R.string.wallpaper_decode_failed))
        }
    }

    val genPreviewBitmap = remember(genStyle, selectedPreset) {
        WallpaperHelper.generateWallpaperBitmap(360, 760, genStyle, selectedPreset)
    }

    // Sekme çubuğu
    SettingsGroupCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                label = { Text(stringResource(R.string.wallpaper_tab_photo)) },
            )
            FilterChip(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                label = { Text(stringResource(R.string.wallpaper_tab_generator)) },
            )
        }
    }

    // Canlı önizleme
    val activeBitmap = if (tabIndex == 0) previewPhoto else genPreviewBitmap
    val activeImage = remember(activeBitmap) { activeBitmap?.asImageBitmap() }
    val dimFraction = (uiState.wallpaperDimPercent.coerceIn(0, 60)) / 100f

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .height(320.dp)
                .aspectRatio(9f / 19f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.Black)
                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                .then(
                    if (tabIndex == 0 && previewPhoto != null) {
                        Modifier.pointerInput(fitMode) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                zoomScale = nextScale
                                val denomX = (size.width * 0.5f * nextScale).coerceAtLeast(1f)
                                val denomY = (size.height * 0.5f * nextScale).coerceAtLeast(1f)
                                panX = (panX + pan.x / denomX).coerceIn(-1f, 1f)
                                panY = (panY + pan.y / denomY).coerceIn(-1f, 1f)
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (activeImage != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val crop = if (tabIndex == 0) {
                        WallpaperCropSpec(fitMode, zoomScale, panX, panY)
                    } else {
                        WallpaperCropSpec(WallpaperFitMode.Fill, 1f, 0f, 0f)
                    }
                    val dst = WallpaperHelper.computeDrawRect(
                        srcW = activeImage.width.toFloat(),
                        srcH = activeImage.height.toFloat(),
                        frameW = size.width,
                        frameH = size.height,
                        crop = crop,
                    )
                    drawImage(
                        image = activeImage,
                        dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt()),
                        dstSize = IntSize(dst.width().roundToInt().coerceAtLeast(1), dst.height().roundToInt().coerceAtLeast(1)),
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.wallpaper_pick_photo),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }

            // Canlı karartma katmanı (WorkspaceScreen ile aynı eğri)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = (0.28f + dimFraction * 0.65f).coerceAtMost(0.85f)),
                            0.28f to Color.Black.copy(alpha = dimFraction),
                            0.68f to Color.Black.copy(alpha = dimFraction),
                            1.0f to Color.Black.copy(alpha = (0.36f + dimFraction * 0.60f).coerceAtMost(0.88f)),
                        ),
                    ),
            )

            // Okunabilirlik şablonu (saat + simge siluetleri + dock)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "14:28",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )
                    Text(
                        text = "Paz, 27 Ara",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.78f)),
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.34f),
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.9f)),
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.wallpaper_preview_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // Sekmeye göre kontroller
    if (tabIndex == 0) {
        SettingsGroupCard {
            HighlightableTarget("wallpaper.picker", highlightedId, highlightNonce) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.wallpaper_photo_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                pickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                stringResource(
                                    if (pickedUri == null) R.string.wallpaper_pick_photo else R.string.wallpaper_pick_another,
                                ),
                            )
                        }
                        if (previewPhoto != null && (zoomScale > 1.01f || panX != 0f || panY != 0f)) {
                            TextButton(onClick = {
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                            }) {
                                Text(stringResource(R.string.wallpaper_reset_crop))
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            WallpaperFitMode.Fill to R.string.wallpaper_mode_fill,
                            WallpaperFitMode.Center to R.string.wallpaper_mode_center,
                            WallpaperFitMode.Parallax to R.string.wallpaper_mode_parallax,
                        ).forEach { (mode, resId) ->
                            FilterChip(
                                selected = fitMode == mode,
                                onClick = {
                                    fitMode = mode
                                    panX = 0f
                                    panY = 0f
                                },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                }
            }
        }
    } else {
        SettingsGroupCard {
            HighlightableTarget("wallpaper.generator", highlightedId, highlightNonce) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.wallpaper_gen_style),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            WallpaperGenStyle.Amoled to R.string.wallpaper_gen_amoled,
                            WallpaperGenStyle.Solid to R.string.wallpaper_gen_solid,
                            WallpaperGenStyle.LinearVertical to R.string.wallpaper_gen_linear,
                            WallpaperGenStyle.Diagonal to R.string.wallpaper_gen_diagonal,
                            WallpaperGenStyle.Radial to R.string.wallpaper_gen_radial,
                        ).forEach { (st, resId) ->
                            FilterChip(
                                selected = genStyle == st,
                                onClick = { genStyle = st },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }
                    if (genStyle != WallpaperGenStyle.Amoled) {
                        Text(
                            text = stringResource(R.string.wallpaper_gen_palette),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WallpaperHelper.presets.forEachIndexed { idx, preset ->
                                val selected = presetIdx == idx
                                FilterChip(
                                    selected = selected,
                                    onClick = { presetIdx = idx },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(preset.startColor), Color(preset.midColor)),
                                                    ),
                                                )
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                        )
                                    },
                                    label = { Text(preset.name) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Hedef ve Uygula
    SettingsGroupCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                WallpaperTarget.Home to R.string.wallpaper_target_home,
                WallpaperTarget.Lock to R.string.wallpaper_target_lock,
                WallpaperTarget.Both to R.string.wallpaper_target_both,
            ).forEach { (t, resId) ->
                FilterChip(
                    selected = target == t,
                    onClick = { target = t },
                    label = { Text(stringResource(resId)) },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Button(
            enabled = !applying && (tabIndex == 1 || previewPhoto != null),
            onClick = {
                applying = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        if (tabIndex == 0 && pickedUri != null) {
                            WallpaperHelper.applyPhotoWallpaper(
                                context = context,
                                uri = pickedUri,
                                crop = WallpaperCropSpec(fitMode, zoomScale, panX, panY),
                                target = target,
                            )
                        } else {
                            WallpaperHelper.applyGeneratedWallpaper(
                                context = context,
                                style = genStyle,
                                preset = selectedPreset,
                                target = target,
                            )
                        }
                    }
                    applying = false
                    res.onSuccess {
                        stateHolder.notifyStatus(resources.getString(R.string.wallpaper_applied_ok))
                    }.onFailure { err ->
                        stateHolder.notifyStatus(resources.getString(R.string.error_generic, err.message ?: ""))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (applying) R.string.wallpaper_applying else R.string.wallpaper_apply))
        }
    }

    // Duvar kâğıdı karartma
    SettingsGroupCard {
        Text(
            text = stringResource(R.string.wallpaper_readability_title),
            style = MaterialTheme.typography.titleSmall,
        )
        HighlightableTarget("wallpaper.dim", highlightedId, highlightNonce) {
            SliderPref(
                labelFor = { stringResource(R.string.pref_wallpaper_dim, it) },
                value = uiState.wallpaperDimPercent.toFloat(),
                range = 0f..60f,
                steps = 11,
                onCommitted = { v -> stateHolder.setWallpaperDimPercent(v.roundToInt()) },
            )
        }
    }

    // Sistem ve canlı duvar kâğıdı kısayolları
    SettingsGroupCard {
        HighlightableTarget("wallpaper.system", highlightedId, highlightNonce) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.wallpaper_system_section),
                    style = MaterialTheme.typography.titleSmall,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                OutlinedButton(
                    onClick = {
                        if (!WallpaperHelper.openLiveWallpaperChooser(context)) {
                            stateHolder.notifyStatus(resources.getString(R.string.wallpaper_system_unavailable))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.wallpaper_open_live))
                }
                OutlinedButton(
                    onClick = {
                        if (!WallpaperHelper.openSystemWallpaperPicker(context)) {
                            stateHolder.notifyStatus(resources.getString(R.string.wallpaper_system_unavailable))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.wallpaper_open_system))
                }
            }
        }
    }
}
