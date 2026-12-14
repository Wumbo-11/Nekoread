@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.ViewComfy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.reader.MangaOrigLang
import com.example.reader.MangaTargetLang
import com.example.reader.MangaTranslateEngine
import com.example.reader.MangaTranslateRuntime
import com.example.reader.MangaTranslateSettings
import com.example.reader.MangaTranslateUi
import com.example.reader.OfflineLangModel
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.ChapterEntity
import com.example.ui.ReaderBg
import com.example.ui.ReaderFit
import com.example.ui.ReaderHideThreshold
import com.example.ui.ReaderMode
import com.example.ui.ReaderOrientation
import com.example.ui.TappingInvertMode
import com.example.ui.WebtoonScaleType

private val ChromeBarColor = Color(0xCC161926)
private val SheetColor = Color(0xFF1B1E2A)
private val CardColor = Color(0x2E3A3F52)
private val Accent = Color(0xFF8AB4F8)
private val OnDark = Color(0xFFEDEDF0)
private val Muted = Color(0xFF9AA0B4)

/**
 * Yomi-style reader chrome ported into Nekoread: a dark top bar with bookmark / overflow /
 * expandable auto-scroll controls, a floating chapter navigator pill with prev/next + page slider,
 * and a 5-button bottom bar (reading mode, orientation, crop borders, chapter list, settings) that
 * opens yomi-style Reading mode / General / Color settings sheets. The chrome is stateless: the
 * screen passes current values in and receives intents out.
 */
/**
 * Photoshop-style real-time color adjustments applied to manga pages via GPU ColorMatrix.
 */
data class ReaderColorAdjust(
    val brightness: Int = 0, // -100..100
    val contrast: Int = 0,   // -100..100
    val saturation: Int = 0, // -100..100
    val exposure: Int = 0,   // -100..100
    val warmth: Int = 0,     // -100..100
    val hue: Int = 0,        // -180..180
) {
    val isDefault: Boolean
        get() = brightness == 0 && contrast == 0 && saturation == 0 &&
            exposure == 0 && warmth == 0 && hue == 0
}

@Composable
fun YomiReaderChrome(
    visible: Boolean,
    mangaTitle: String,
    chapterTitle: String,
    bookmarked: Boolean,
    onToggleBookmarked: () -> Unit,
    onOpenInWebView: (() -> Unit)?,
    onReloadChapter: () -> Unit,
    onBack: () -> Unit,
    isWebtoon: Boolean,
    autoScroll: Boolean,
    autoScrollSpeedDp: Float,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    prevEnabled: Boolean,
    onPrevChapter: () -> Unit,
    nextEnabled: Boolean,
    onNextChapter: () -> Unit,
    // Providers rather than values: the page indicator is the only thing that changes on every page
    // turn, and reading the state here (in the caller's recompose scope) would recompose the whole
    // reader screen once per page. The pill reads these inside its own scope instead.
    currentPage: () -> Int,
    totalPages: () -> Int,
    onSeekPage: (Int) -> Unit,
    readerMode: ReaderMode,
    onSelectReaderMode: (ReaderMode) -> Unit,
    readerFit: ReaderFit,
    onSelectReaderFit: (ReaderFit) -> Unit,
    readerOrientation: ReaderOrientation,
    onSelectReaderOrientation: (ReaderOrientation) -> Unit,
    cropBorders: Boolean,
    onToggleCropBorders: () -> Unit,
    cropBordersPaged: Boolean,
    onToggleCropBordersPaged: () -> Unit,
    cropBordersContinuous: Boolean,
    onToggleCropBordersContinuous: () -> Unit,
    doubleTapZoom: Boolean,
    onToggleDoubleTapZoom: () -> Unit,
    pinchToZoom: Boolean,
    onTogglePinchToZoom: () -> Unit,
    tapToChangePages: Boolean,
    onToggleTapToChangePages: () -> Unit,
    webtoonSidePadding: Int,
    onWebtoonSidePaddingChange: (Int) -> Unit,
    webtoonNavigationMode: Int,
    onWebtoonNavigationModeChange: (Int) -> Unit,
    webtoonNavInverted: TappingInvertMode,
    onWebtoonNavInvertedChange: (TappingInvertMode) -> Unit,
    webtoonSmallerTapZone: Boolean,
    onToggleWebtoonSmallerTapZone: () -> Unit,
    webtoonScaleType: WebtoonScaleType,
    onWebtoonScaleTypeChange: (WebtoonScaleType) -> Unit,
    longStripGapSmartScale: Boolean,
    onToggleLongStripGapSmartScale: () -> Unit,
    webtoonDisableZoomOut: Boolean,
    onToggleWebtoonDisableZoomOut: () -> Unit,
    webtoonPageTransitions: Boolean,
    onToggleWebtoonPageTransitions: () -> Unit,
    webtoonSmoothAutoScroll: Boolean,
    onToggleWebtoonSmoothAutoScroll: () -> Unit,
    alwaysDecodeLongStripWithSSIV: Boolean,
    onToggleAlwaysDecodeLongStripWithSSIV: () -> Unit,
    continuousVerticalTappingByPage: Boolean,
    onToggleContinuousVerticalTappingByPage: () -> Unit,
    readerHideThreshold: ReaderHideThreshold,
    onReaderHideThresholdChange: (ReaderHideThreshold) -> Unit,
    doubleTapAnimDuration: Int,
    onDoubleTapAnimDurationChange: (Int) -> Unit,
    showReadingMode: Boolean,
    onToggleShowReadingMode: () -> Unit,
    customBrightness: Boolean,
    onToggleCustomBrightness: () -> Unit,
    customBrightnessValue: Int,
    onCustomBrightnessValueChange: (Int) -> Unit,
    colorFilter: Boolean,
    onToggleColorFilter: () -> Unit,
    colorFilterValue: Int,
    onColorFilterValueChange: (Int) -> Unit,
    colorFilterMode: Int,
    onColorFilterModeChange: (Int) -> Unit,
    grayscale: Boolean,
    onToggleGrayscale: () -> Unit,
    invertedColors: Boolean,
    onToggleInvertedColors: () -> Unit,
    imageEnhance: Boolean,
    onToggleImageEnhance: () -> Unit,
    colorAdjust: ReaderColorAdjust = ReaderColorAdjust(),
    onColorAdjustChange: (ReaderColorAdjust) -> Unit = {},
    onResetColorAdjust: () -> Unit = {},
    hiddenReaderButtons: Set<String> = emptySet(),
    onToggleReaderButton: (String, Boolean) -> Unit = { _, _ -> },
    readerBg: ReaderBg,
    onSelectReaderBg: (ReaderBg) -> Unit,
    showPageNumber: Boolean,
    onToggleShowPageNumber: () -> Unit,
    keepScreenOn: Boolean,
    onToggleKeepScreenOn: () -> Unit,
    webtoonFade: Boolean,
    onToggleWebtoonFade: () -> Unit,
    readerQuality: Int,
    onSelectReaderQuality: (Int) -> Unit,
    translateUi: MangaTranslateUi? = null,
    onResetSettings: () -> Unit,
    seriesOverrideEnabled: Boolean,
    onToggleSeriesOverride: () -> Unit,
    chapters: List<ChapterEntity>,
    activeChapterId: String,
    onSelectChapter: (String) -> Unit,
    chapterCoverModel: Any? = null,
    modifier: Modifier = Modifier,
) {
    var showSettings by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }
    var showOrientationDialog by remember { mutableStateOf(false) }
    var showChapterList by remember { mutableStateOf(false) }
    var autoScrollExpanded by remember { mutableStateOf(false) }

    // The bottom-bar crop toggle operates on whichever crop setting applies to the current reading
    // mode: webtoon (continuous) â the classic crop setting, webtoon with gaps â its own setting,
    // paged modes (left-to-right / right-to-left / vertical) â the paged crop setting.
    val activeCrop = when (readerMode) {
        ReaderMode.WEBTOON -> cropBorders
        ReaderMode.WEBTOON_GAPS -> cropBordersContinuous
        else -> cropBordersPaged
    }
    val activeToggleCrop = when (readerMode) {
        ReaderMode.WEBTOON -> onToggleCropBorders
        ReaderMode.WEBTOON_GAPS -> onToggleCropBordersContinuous
        else -> onToggleCropBordersPaged
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                TopReaderBar(
                    mangaTitle = mangaTitle,
                    chapterTitle = chapterTitle,
                    bookmarked = bookmarked,
                    onToggleBookmarked = onToggleBookmarked,
                    onOpenInWebView = onOpenInWebView,
                    onReloadChapter = onReloadChapter,
                    onBack = onBack,
                    isWebtoon = isWebtoon,
                    autoScroll = autoScroll,
                    autoScrollSpeedDp = autoScrollSpeedDp,
                    onToggleAutoScroll = onToggleAutoScroll,
                    onAutoScrollSpeedChange = onAutoScrollSpeedChange,
                    autoScrollExpanded = autoScrollExpanded,
                    onToggleExpand = { autoScrollExpanded = !autoScrollExpanded },
                )
            }

            Spacer(Modifier.weight(1f))

            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChapterNavigatorPill(
                        prevEnabled = prevEnabled,
                        onPrevChapter = onPrevChapter,
                        nextEnabled = nextEnabled,
                        onNextChapter = onNextChapter,
                        currentPage = currentPage,
                        totalPages = totalPages,
                        onSeekPage = onSeekPage,
                        showPageNumber = showPageNumber,
                    )
                    BottomReaderBar(
                        showReadingModeButton = showReadingMode && "mode" !in hiddenReaderButtons,
                        showOrientationButton = "rotate" !in hiddenReaderButtons,
                        showCropButton = "crop" !in hiddenReaderButtons,
                        showChaptersButton = "chapters" !in hiddenReaderButtons,
                        showEnhanceButton = "enhance" !in hiddenReaderButtons,
                        onClickReadingMode = { showModeDialog = true },
                        onClickOrientation = { showOrientationDialog = true },
                        cropEnabled = activeCrop,
                        onClickCropBorder = activeToggleCrop,
                        onClickChapterList = { showChapterList = true },
                        enhanceEnabled = imageEnhance,
                        onClickEnhance = onToggleImageEnhance,
                        onClickSettings = { showSettings = true },
                    )
                }
            }
        }

        if (showSettings) {
            ReaderSettingsSheet(
                onDismiss = { showSettings = false },
                readerMode = readerMode,
                onSelectReaderMode = onSelectReaderMode,
                readerFit = readerFit,
                onSelectReaderFit = onSelectReaderFit,
                readerOrientation = readerOrientation,
                onSelectReaderOrientation = onSelectReaderOrientation,
                readerBg = readerBg,
                onSelectReaderBg = onSelectReaderBg,
                showPageNumber = showPageNumber,
                onToggleShowPageNumber = onToggleShowPageNumber,
                keepScreenOn = keepScreenOn,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                showReadingMode = showReadingMode,
                onToggleShowReadingMode = onToggleShowReadingMode,
                webtoonFade = webtoonFade,
                onToggleWebtoonFade = onToggleWebtoonFade,
                readerQuality = readerQuality,
                onSelectReaderQuality = onSelectReaderQuality,
                translateUi = translateUi,
                cropBorders = cropBorders,
                onToggleCropBorders = onToggleCropBorders,
                cropBordersPaged = cropBordersPaged,
                onToggleCropBordersPaged = onToggleCropBordersPaged,
                cropBordersContinuous = cropBordersContinuous,
                onToggleCropBordersContinuous = onToggleCropBordersContinuous,
                doubleTapZoom = doubleTapZoom,
                onToggleDoubleTapZoom = onToggleDoubleTapZoom,
                pinchToZoom = pinchToZoom,
                onTogglePinchToZoom = onTogglePinchToZoom,
                tapToChangePages = tapToChangePages,
                onToggleTapToChangePages = onToggleTapToChangePages,
                webtoonSidePadding = webtoonSidePadding,
                onWebtoonSidePaddingChange = onWebtoonSidePaddingChange,
                webtoonNavigationMode = webtoonNavigationMode,
                onWebtoonNavigationModeChange = onWebtoonNavigationModeChange,
                webtoonNavInverted = webtoonNavInverted,
                onWebtoonNavInvertedChange = onWebtoonNavInvertedChange,
                webtoonSmallerTapZone = webtoonSmallerTapZone,
                onToggleWebtoonSmallerTapZone = onToggleWebtoonSmallerTapZone,
                webtoonScaleType = webtoonScaleType,
                onWebtoonScaleTypeChange = onWebtoonScaleTypeChange,
                longStripGapSmartScale = longStripGapSmartScale,
                onToggleLongStripGapSmartScale = onToggleLongStripGapSmartScale,
                webtoonDisableZoomOut = webtoonDisableZoomOut,
                onToggleWebtoonDisableZoomOut = onToggleWebtoonDisableZoomOut,
                webtoonPageTransitions = webtoonPageTransitions,
                onToggleWebtoonPageTransitions = onToggleWebtoonPageTransitions,
                webtoonSmoothAutoScroll = webtoonSmoothAutoScroll,
                onToggleWebtoonSmoothAutoScroll = onToggleWebtoonSmoothAutoScroll,
                alwaysDecodeLongStripWithSSIV = alwaysDecodeLongStripWithSSIV,
                onToggleAlwaysDecodeLongStripWithSSIV = onToggleAlwaysDecodeLongStripWithSSIV,
                continuousVerticalTappingByPage = continuousVerticalTappingByPage,
                onToggleContinuousVerticalTappingByPage = onToggleContinuousVerticalTappingByPage,
                readerHideThreshold = readerHideThreshold,
                onReaderHideThresholdChange = onReaderHideThresholdChange,
                doubleTapAnimDuration = doubleTapAnimDuration,
                onDoubleTapAnimDurationChange = onDoubleTapAnimDurationChange,
                customBrightness = customBrightness,
                onToggleCustomBrightness = onToggleCustomBrightness,
                customBrightnessValue = customBrightnessValue,
                onCustomBrightnessValueChange = onCustomBrightnessValueChange,
                colorFilter = colorFilter,
                onToggleColorFilter = onToggleColorFilter,
                colorFilterValue = colorFilterValue,
                onColorFilterValueChange = onColorFilterValueChange,
                colorFilterMode = colorFilterMode,
                onColorFilterModeChange = onColorFilterModeChange,
                grayscale = grayscale,
                onToggleGrayscale = onToggleGrayscale,
                invertedColors = invertedColors,
                onToggleInvertedColors = onToggleInvertedColors,
                colorAdjust = colorAdjust,
                onColorAdjustChange = onColorAdjustChange,
                onResetColorAdjust = onResetColorAdjust,
                hiddenReaderButtons = hiddenReaderButtons,
                onToggleReaderButton = onToggleReaderButton,
                autoScroll = autoScroll,
                autoScrollSpeedDp = autoScrollSpeedDp,
                onToggleAutoScroll = onToggleAutoScroll,
                onAutoScrollSpeedChange = onAutoScrollSpeedChange,
                onResetSettings = onResetSettings,
                seriesOverrideEnabled = seriesOverrideEnabled,
                onToggleSeriesOverride = onToggleSeriesOverride,
            )
        }

        if (showModeDialog) {
            ReadingModeDialog(
                onDismiss = { showModeDialog = false },
                readerMode = readerMode,
                onSelectReaderMode = onSelectReaderMode,
            )
        }

        if (showOrientationDialog) {
            OrientationDialog(
                onDismiss = { showOrientationDialog = false },
                readerOrientation = readerOrientation,
                onSelectReaderOrientation = onSelectReaderOrientation,
            )
        }

        if (showChapterList) {
            ChapterListSheet(
                onDismiss = { showChapterList = false },
                chapters = chapters,
                activeChapterId = activeChapterId,
                onSelectChapter = onSelectChapter,
                chapterCoverModel = chapterCoverModel,
            )
        }
    }
}

@Composable
private fun TopReaderBar(
    mangaTitle: String,
    chapterTitle: String,
    bookmarked: Boolean,
    onToggleBookmarked: () -> Unit,
    onOpenInWebView: (() -> Unit)?,
    onReloadChapter: () -> Unit,
    onBack: () -> Unit,
    isWebtoon: Boolean,
    autoScroll: Boolean,
    autoScrollSpeedDp: Float,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    autoScrollExpanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    Surface(
        color = Color.Transparent,
        contentColor = OnDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("reader_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OnDark)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = mangaTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = OnDark
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = chapterTitle,
                        style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                        maxLines = 1,
                    )
                }
                IconButton(onClick = onToggleBookmarked) {
                    Icon(
                        imageVector = if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (bookmarked) "Remove bookmark" else "Bookmark",
                        tint = if (bookmarked) Accent else OnDark,
                    )
                }
                var overflowOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { overflowOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = OnDark)
                    }
                    DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                        onOpenInWebView?.let { open ->
                            DropdownMenuItem(
                                text = { Text("Open in WebView") },
                                leadingIcon = { Icon(Icons.Outlined.Public, contentDescription = null) },
                                onClick = {
                                    overflowOpen = false
                                    open()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Reload chapter") },
                            leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onReloadChapter()
                            },
                        )
                    }
                }
            }

            if (isWebtoon) {
                AnimatedVisibility(
                    visible = autoScrollExpanded,
                    enter = expandVertically() + slideInVertically { -it / 2 },
                    exit = shrinkVertically() + slideOutVertically { -it / 2 },
                ) {
                    AutoScrollControlsPanel(
                        autoScroll = autoScroll,
                        autoScrollSpeedDp = autoScrollSpeedDp,
                        onToggleAutoScroll = onToggleAutoScroll,
                        onAutoScrollSpeedChange = onAutoScrollSpeedChange,
                    )
                }
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            imageVector = if (autoScrollExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (autoScrollExpanded) "Collapse auto-scroll" else "Expand auto-scroll",
                            tint = OnDark.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoScrollControlsPanel(
    autoScroll: Boolean,
    autoScrollSpeedDp: Float,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
) {
    // Nekoread stores the speed in dp/s (20..200); the slider shows yomi's 1..100 scale.
    val sliderValue = remember(autoScrollSpeedDp) {
        ((autoScrollSpeedDp - 20f) / 180f * 99f + 1f).coerceIn(1f, 100f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Auto-scroll speed",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = Accent),
            )
            Text(
                text = "${autoScrollSpeedDp.toInt()} dp/s",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = OnDark),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(OnDark.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        Slider(
            value = sliderValue,
            onValueChange = { v -> onAutoScrollSpeedChange((v - 1f) / 99f * 180f + 20f) },
            valueRange = 1f..100f,
            colors = sliderAccentColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (autoScroll) Accent else Accent.copy(alpha = 0.18f))
                .clickable { onToggleAutoScroll() }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = if (autoScroll) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = if (autoScroll) Color(0xFF11131A) else Accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (autoScroll) "Pause" else "Start",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = if (autoScroll) Color(0xFF11131A) else Accent
                ),
            )
        }
    }
}

@Composable
private fun ChapterNavigatorPill(
    prevEnabled: Boolean,
    onPrevChapter: () -> Unit,
    nextEnabled: Boolean,
    onNextChapter: () -> Unit,
    currentPage: () -> Int,
    totalPages: () -> Int,
    onSeekPage: (Int) -> Unit,
    showPageNumber: Boolean,
) {
    // Read the page state ONCE here, inside this composable's own scope: a page change then
    // invalidates only this pill (the enclosing chrome and the whole reader screen stay put).
    val curPage = currentPage()
    val pageCount = totalPages().coerceAtLeast(1)
    val buttonColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent,
        contentColor = OnDark,
        disabledContentColor = Muted,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .height(52.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledIconButton(
            onClick = onPrevChapter,
            enabled = prevEnabled,
            colors = buttonColors,
        ) {
            Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous chapter")
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.Transparent)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showPageNumber) {
                Box(contentAlignment = Alignment.CenterEnd) {
                    Text(
                        text = "$curPage",
                        style = MaterialTheme.typography.bodyMedium.copy(color = OnDark),
                    )
                    // Occupies the space of the total count so the slider doesn't shift as the
                    // current page length changes.
                    Text(
                        text = "$pageCount",
                        color = Color.Transparent,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Slider(
                value = curPage.toFloat().coerceIn(1f, pageCount.toFloat()),
                onValueChange = { v -> onSeekPage(v.toInt() - 1) },
                valueRange = 1f..pageCount.toFloat(),
                colors = sliderAccentColors(),
                // One tick dot per page (yomi-style), so tapping/dragging shows exactly how far
                // the chapter's pages stretch and how much a jump skips.
                steps = (pageCount - 2).coerceAtLeast(0),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .testTag("reader_page_slider"),
            )
            if (showPageNumber) {
                Text(
                    text = "$pageCount",
                    style = MaterialTheme.typography.bodyMedium.copy(color = OnDark),
                )
            }
        }
        FilledIconButton(
            onClick = onNextChapter,
            enabled = nextEnabled,
            colors = buttonColors,
        ) {
            Icon(Icons.Outlined.SkipNext, contentDescription = "Next chapter")
        }
    }
}

@Composable
private fun BottomReaderBar(
    showReadingModeButton: Boolean,
    showOrientationButton: Boolean,
    showCropButton: Boolean,
    showChaptersButton: Boolean,
    showEnhanceButton: Boolean,
    onClickReadingMode: () -> Unit,
    onClickOrientation: () -> Unit,
    cropEnabled: Boolean,
    onClickCropBorder: () -> Unit,
    onClickChapterList: () -> Unit,
    enhanceEnabled: Boolean,
    onClickEnhance: () -> Unit,
    onClickSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = Color.Transparent)
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showReadingModeButton) {
            IconButton(onClick = onClickReadingMode) {
                Icon(Icons.Outlined.ViewComfy, contentDescription = "Reading mode", tint = OnDark)
            }
        }
        if (showOrientationButton) {
            IconButton(onClick = onClickOrientation) {
                Icon(Icons.Outlined.ScreenRotation, contentDescription = "Orientation", tint = OnDark)
            }
        }
        if (showCropButton) {
            IconButton(onClick = onClickCropBorder) {
                Icon(
                    Icons.Outlined.Crop,
                    contentDescription = "Crop borders",
                    tint = if (cropEnabled) Accent else OnDark,
                )
            }
        }
        if (showChaptersButton) {
            IconButton(onClick = onClickChapterList) {
                Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = "Chapter list", tint = OnDark)
            }
        }
        if (showEnhanceButton) {
            IconButton(onClick = onClickEnhance) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "Enhance image",
                    tint = if (enhanceEnabled) Accent else OnDark,
                )
            }
        }
        IconButton(onClick = onClickSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = OnDark)
        }
    }
}

@Composable
private fun ReaderSettingsSheet(
    onDismiss: () -> Unit,
    readerMode: ReaderMode,
    onSelectReaderMode: (ReaderMode) -> Unit,
    readerFit: ReaderFit,
    onSelectReaderFit: (ReaderFit) -> Unit,
    readerOrientation: ReaderOrientation,
    onSelectReaderOrientation: (ReaderOrientation) -> Unit,
    readerBg: ReaderBg,
    onSelectReaderBg: (ReaderBg) -> Unit,
    showPageNumber: Boolean,
    onToggleShowPageNumber: () -> Unit,
    keepScreenOn: Boolean,
    onToggleKeepScreenOn: () -> Unit,
    showReadingMode: Boolean,
    onToggleShowReadingMode: () -> Unit,
    webtoonFade: Boolean,
    onToggleWebtoonFade: () -> Unit,
    readerQuality: Int,
    onSelectReaderQuality: (Int) -> Unit,
    translateUi: MangaTranslateUi? = null,
    cropBorders: Boolean,
    onToggleCropBorders: () -> Unit,
    cropBordersPaged: Boolean,
    onToggleCropBordersPaged: () -> Unit,
    cropBordersContinuous: Boolean,
    onToggleCropBordersContinuous: () -> Unit,
    doubleTapZoom: Boolean,
    onToggleDoubleTapZoom: () -> Unit,
    pinchToZoom: Boolean,
    onTogglePinchToZoom: () -> Unit,
    tapToChangePages: Boolean,
    onToggleTapToChangePages: () -> Unit,
    webtoonSidePadding: Int,
    onWebtoonSidePaddingChange: (Int) -> Unit,
    webtoonNavigationMode: Int,
    onWebtoonNavigationModeChange: (Int) -> Unit,
    webtoonNavInverted: TappingInvertMode,
    onWebtoonNavInvertedChange: (TappingInvertMode) -> Unit,
    webtoonSmallerTapZone: Boolean,
    onToggleWebtoonSmallerTapZone: () -> Unit,
    webtoonScaleType: WebtoonScaleType,
    onWebtoonScaleTypeChange: (WebtoonScaleType) -> Unit,
    longStripGapSmartScale: Boolean,
    onToggleLongStripGapSmartScale: () -> Unit,
    webtoonDisableZoomOut: Boolean,
    onToggleWebtoonDisableZoomOut: () -> Unit,
    webtoonPageTransitions: Boolean,
    onToggleWebtoonPageTransitions: () -> Unit,
    webtoonSmoothAutoScroll: Boolean,
    onToggleWebtoonSmoothAutoScroll: () -> Unit,
    alwaysDecodeLongStripWithSSIV: Boolean,
    onToggleAlwaysDecodeLongStripWithSSIV: () -> Unit,
    continuousVerticalTappingByPage: Boolean,
    onToggleContinuousVerticalTappingByPage: () -> Unit,
    readerHideThreshold: ReaderHideThreshold,
    onReaderHideThresholdChange: (ReaderHideThreshold) -> Unit,
    doubleTapAnimDuration: Int,
    onDoubleTapAnimDurationChange: (Int) -> Unit,
    customBrightness: Boolean,
    onToggleCustomBrightness: () -> Unit,
    customBrightnessValue: Int,
    onCustomBrightnessValueChange: (Int) -> Unit,
    colorFilter: Boolean,
    onToggleColorFilter: () -> Unit,
    colorFilterValue: Int,
    onColorFilterValueChange: (Int) -> Unit,
    colorFilterMode: Int,
    onColorFilterModeChange: (Int) -> Unit,
    grayscale: Boolean,
    onToggleGrayscale: () -> Unit,
    invertedColors: Boolean,
    onToggleInvertedColors: () -> Unit,
    colorAdjust: ReaderColorAdjust,
    onColorAdjustChange: (ReaderColorAdjust) -> Unit,
    onResetColorAdjust: () -> Unit,
    hiddenReaderButtons: Set<String>,
    onToggleReaderButton: (String, Boolean) -> Unit,
    autoScroll: Boolean,
    autoScrollSpeedDp: Float,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    onResetSettings: () -> Unit,
    seriesOverrideEnabled: Boolean,
    onToggleSeriesOverride: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    val tabs = if (translateUi != null) {
        listOf("Mode", "General", "Color", "Translate")
    } else {
        listOf("Reading mode", "General", "Color")
    }
    val sheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.62f).dp

    // Open fully expanded: with the default half-expanded sheet the first drag only
    // expands the sheet and chapter scrolling starts on the second gesture.
    val chapterSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = chapterSheetState,
        containerColor = SheetColor,
        contentColor = OnDark,
    ) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
            contentColor = OnDark,
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title) },
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight)
                .padding(vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when (tab) {
                0 -> SettingsReadingModeTab(
                    readerMode = readerMode,
                    onSelectReaderMode = onSelectReaderMode,
                    readerFit = readerFit,
                    onSelectReaderFit = onSelectReaderFit,
                    seriesOverrideEnabled = seriesOverrideEnabled,
                    onToggleSeriesOverride = onToggleSeriesOverride,
                    cropBorders = cropBorders,
                    onToggleCropBorders = onToggleCropBorders,
                    cropBordersPaged = cropBordersPaged,
                    onToggleCropBordersPaged = onToggleCropBordersPaged,
                    cropBordersContinuous = cropBordersContinuous,
                    onToggleCropBordersContinuous = onToggleCropBordersContinuous,
                    doubleTapZoom = doubleTapZoom,
                    onToggleDoubleTapZoom = onToggleDoubleTapZoom,
                    pinchToZoom = pinchToZoom,
                    onTogglePinchToZoom = onTogglePinchToZoom,
                    tapToChangePages = tapToChangePages,
                    onToggleTapToChangePages = onToggleTapToChangePages,
                    webtoonSidePadding = webtoonSidePadding,
                    onWebtoonSidePaddingChange = onWebtoonSidePaddingChange,
                    webtoonNavigationMode = webtoonNavigationMode,
                    onWebtoonNavigationModeChange = onWebtoonNavigationModeChange,
                    webtoonNavInverted = webtoonNavInverted,
                    onWebtoonNavInvertedChange = onWebtoonNavInvertedChange,
                    webtoonSmallerTapZone = webtoonSmallerTapZone,
                    onToggleWebtoonSmallerTapZone = onToggleWebtoonSmallerTapZone,
                    webtoonScaleType = webtoonScaleType,
                    onWebtoonScaleTypeChange = onWebtoonScaleTypeChange,
                    longStripGapSmartScale = longStripGapSmartScale,
                    onToggleLongStripGapSmartScale = onToggleLongStripGapSmartScale,
                    webtoonDisableZoomOut = webtoonDisableZoomOut,
                    onToggleWebtoonDisableZoomOut = onToggleWebtoonDisableZoomOut,
                    webtoonPageTransitions = webtoonPageTransitions,
                    onToggleWebtoonPageTransitions = onToggleWebtoonPageTransitions,
                    webtoonSmoothAutoScroll = webtoonSmoothAutoScroll,
                    onToggleWebtoonSmoothAutoScroll = onToggleWebtoonSmoothAutoScroll,
                    alwaysDecodeLongStripWithSSIV = alwaysDecodeLongStripWithSSIV,
                    onToggleAlwaysDecodeLongStripWithSSIV = onToggleAlwaysDecodeLongStripWithSSIV,
                    continuousVerticalTappingByPage = continuousVerticalTappingByPage,
                    onToggleContinuousVerticalTappingByPage = onToggleContinuousVerticalTappingByPage,
                )
                1 -> SettingsGeneralTab(
                    readerBg = readerBg,
                    onSelectReaderBg = onSelectReaderBg,
                    showPageNumber = showPageNumber,
                    onToggleShowPageNumber = onToggleShowPageNumber,
                    keepScreenOn = keepScreenOn,
                    onToggleKeepScreenOn = onToggleKeepScreenOn,
                    showReadingMode = showReadingMode,
                    onToggleShowReadingMode = onToggleShowReadingMode,
                    hiddenReaderButtons = hiddenReaderButtons,
                    onToggleReaderButton = onToggleReaderButton,
                    webtoonFade = webtoonFade,
                    onToggleWebtoonFade = onToggleWebtoonFade,
                    readerQuality = readerQuality,
                    onSelectReaderQuality = onSelectReaderQuality,
                    cropBorders = cropBorders,
                    onToggleCropBorders = onToggleCropBorders,
                    doubleTapZoom = doubleTapZoom,
                    onToggleDoubleTapZoom = onToggleDoubleTapZoom,
                    tapToChangePages = tapToChangePages,
                    onToggleTapToChangePages = onToggleTapToChangePages,
                    readerHideThreshold = readerHideThreshold,
                    onReaderHideThresholdChange = onReaderHideThresholdChange,
                    doubleTapAnimDuration = doubleTapAnimDuration,
                    onDoubleTapAnimDurationChange = onDoubleTapAnimDurationChange,
                    autoScroll = autoScroll,
                    autoScrollSpeedDp = autoScrollSpeedDp,
                    onToggleAutoScroll = onToggleAutoScroll,
                    onAutoScrollSpeedChange = onAutoScrollSpeedChange,
                )
                2 -> SettingsColorTab(
                    readerBg = readerBg,
                    onSelectReaderBg = onSelectReaderBg,
                    customBrightness = customBrightness,
                    onToggleCustomBrightness = onToggleCustomBrightness,
                    customBrightnessValue = customBrightnessValue,
                    onCustomBrightnessValueChange = onCustomBrightnessValueChange,
                    colorFilter = colorFilter,
                    onToggleColorFilter = onToggleColorFilter,
                    colorFilterValue = colorFilterValue,
                    onColorFilterValueChange = onColorFilterValueChange,
                    colorFilterMode = colorFilterMode,
                    onColorFilterModeChange = onColorFilterModeChange,
                    grayscale = grayscale,
                    onToggleGrayscale = onToggleGrayscale,
                    invertedColors = invertedColors,
                    onToggleInvertedColors = onToggleInvertedColors,
                    colorAdjust = colorAdjust,
                    onColorAdjustChange = onColorAdjustChange,
                    onResetColorAdjust = onResetColorAdjust,
                )
                3 -> if (translateUi != null) SettingsTranslateTab(translateUi)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            OutlinedButton(
                onClick = onResetSettings,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
            ) {
                Text("Reset to defaults")
            }
            Spacer(Modifier.width(12.dp))
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Accent),
            ) {
                Text("Done")
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ColumnScope.SettingsReadingModeTab(
    readerMode: ReaderMode,
    onSelectReaderMode: (ReaderMode) -> Unit,
    readerFit: ReaderFit,
    onSelectReaderFit: (ReaderFit) -> Unit,
    seriesOverrideEnabled: Boolean,
    onToggleSeriesOverride: () -> Unit,
    cropBorders: Boolean,
    onToggleCropBorders: () -> Unit,
    cropBordersPaged: Boolean,
    onToggleCropBordersPaged: () -> Unit,
    cropBordersContinuous: Boolean,
    onToggleCropBordersContinuous: () -> Unit,
    doubleTapZoom: Boolean,
    onToggleDoubleTapZoom: () -> Unit,
    pinchToZoom: Boolean,
    onTogglePinchToZoom: () -> Unit,
    tapToChangePages: Boolean,
    onToggleTapToChangePages: () -> Unit,
    webtoonSidePadding: Int,
    onWebtoonSidePaddingChange: (Int) -> Unit,
    webtoonNavigationMode: Int,
    onWebtoonNavigationModeChange: (Int) -> Unit,
    webtoonNavInverted: TappingInvertMode,
    onWebtoonNavInvertedChange: (TappingInvertMode) -> Unit,
    webtoonSmallerTapZone: Boolean,
    onToggleWebtoonSmallerTapZone: () -> Unit,
    webtoonScaleType: WebtoonScaleType,
    onWebtoonScaleTypeChange: (WebtoonScaleType) -> Unit,
    longStripGapSmartScale: Boolean,
    onToggleLongStripGapSmartScale: () -> Unit,
    webtoonDisableZoomOut: Boolean,
    onToggleWebtoonDisableZoomOut: () -> Unit,
    webtoonPageTransitions: Boolean,
    onToggleWebtoonPageTransitions: () -> Unit,
    webtoonSmoothAutoScroll: Boolean,
    onToggleWebtoonSmoothAutoScroll: () -> Unit,
    alwaysDecodeLongStripWithSSIV: Boolean,
    onToggleAlwaysDecodeLongStripWithSSIV: () -> Unit,
    continuousVerticalTappingByPage: Boolean,
    onToggleContinuousVerticalTappingByPage: () -> Unit,
) {
    SectionCard("For this series") {
        ToggleRow(
            label = "Apply to this manga only",
            subtitle = if (seriesOverrideEnabled) {
                "Editing settings for this series"
            } else {
                "Changes apply to every series"
            },
            checked = seriesOverrideEnabled,
            onCheckedChange = { onToggleSeriesOverride() },
        )
    }
    SectionCard("Reading mode") {
        val modes = listOf(
            "Paged left-to-right" to ReaderMode.LEFT_TO_RIGHT,
            "Paged right-to-left" to ReaderMode.RIGHT_TO_LEFT,
            "Paged vertical" to ReaderMode.VERTICAL,
            "Long strip" to ReaderMode.WEBTOON,
            "Long strip with gaps" to ReaderMode.WEBTOON_GAPS,
        )
        modes.chunked(2).forEach { rowModes ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowModes.forEach { (label, mode) ->
                    ModeCard(
                        selected = mode == readerMode,
                        label = label,
                        onClick = { onSelectReaderMode(mode) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowModes.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    SectionCard("Page fit") {
        val fits = listOf(
            "Fit Screen" to ReaderFit.FIT,
            "Stretch" to ReaderFit.STRETCH,
            "Fit Width" to ReaderFit.FIT_WIDTH,
            "Fit Height" to ReaderFit.FIT_HEIGHT,
            "Original Size" to ReaderFit.ORIGINAL_SIZE,
            "Smart Fit" to ReaderFit.SMART_FIT,
        )
        fits.chunked(3).forEach { rowFits ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowFits.forEach { (label, fit) ->
                    ChoiceChip(
                        label = label,
                        selected = fit == readerFit,
                        onClick = { onSelectReaderFit(fit) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowFits.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (readerMode == ReaderMode.WEBTOON) {
        WebtoonSettingsSection(
            cropBorders = cropBorders,
            onToggleCropBorders = onToggleCropBorders,
            doubleTapZoom = doubleTapZoom,
            onToggleDoubleTapZoom = onToggleDoubleTapZoom,
            pinchToZoom = pinchToZoom,
            onTogglePinchToZoom = onTogglePinchToZoom,
            webtoonSidePadding = webtoonSidePadding,
            onWebtoonSidePaddingChange = onWebtoonSidePaddingChange,
            webtoonNavigationMode = webtoonNavigationMode,
            onWebtoonNavigationModeChange = onWebtoonNavigationModeChange,
            webtoonNavInverted = webtoonNavInverted,
            onWebtoonNavInvertedChange = onWebtoonNavInvertedChange,
            webtoonSmallerTapZone = webtoonSmallerTapZone,
            onToggleWebtoonSmallerTapZone = onToggleWebtoonSmallerTapZone,
            webtoonScaleType = webtoonScaleType,
            onWebtoonScaleTypeChange = onWebtoonScaleTypeChange,
            longStripGapSmartScale = longStripGapSmartScale,
            onToggleLongStripGapSmartScale = onToggleLongStripGapSmartScale,
            webtoonDisableZoomOut = webtoonDisableZoomOut,
            onToggleWebtoonDisableZoomOut = onToggleWebtoonDisableZoomOut,
            webtoonPageTransitions = webtoonPageTransitions,
            onToggleWebtoonPageTransitions = onToggleWebtoonPageTransitions,
            webtoonSmoothAutoScroll = webtoonSmoothAutoScroll,
            onToggleWebtoonSmoothAutoScroll = onToggleWebtoonSmoothAutoScroll,
            alwaysDecodeLongStripWithSSIV = alwaysDecodeLongStripWithSSIV,
            onToggleAlwaysDecodeLongStripWithSSIV = onToggleAlwaysDecodeLongStripWithSSIV,
        )
    }
    if (readerMode == ReaderMode.WEBTOON_GAPS) {
        SectionCard("Gaps") {
            ToggleRow(
                label = "Crop borders",
                checked = cropBordersContinuous,
                onCheckedChange = { onToggleCropBordersContinuous() },
            )
            ToggleRow(
                label = "Tap to change pages",
                subtitle = "Tap zones flip a page instead of scrolling",
                checked = continuousVerticalTappingByPage,
                onCheckedChange = { onToggleContinuousVerticalTappingByPage() },
            )
        }
    }
    if (readerMode == ReaderMode.LEFT_TO_RIGHT || readerMode == ReaderMode.RIGHT_TO_LEFT || readerMode == ReaderMode.VERTICAL) {
        SectionCard("Paged") {
            ToggleRow(
                label = "Crop borders",
                checked = cropBordersPaged,
                onCheckedChange = { onToggleCropBordersPaged() },
            )
            ToggleRow(
                label = "Tap to change pages",
                checked = tapToChangePages,
                onCheckedChange = { onToggleTapToChangePages() },
            )
        }
    }
}

@Composable
private fun ColumnScope.WebtoonSettingsSection(
    cropBorders: Boolean,
    onToggleCropBorders: () -> Unit,
    doubleTapZoom: Boolean,
    onToggleDoubleTapZoom: () -> Unit,
    pinchToZoom: Boolean,
    onTogglePinchToZoom: () -> Unit,
    webtoonSidePadding: Int,
    onWebtoonSidePaddingChange: (Int) -> Unit,
    webtoonNavigationMode: Int,
    onWebtoonNavigationModeChange: (Int) -> Unit,
    webtoonNavInverted: TappingInvertMode,
    onWebtoonNavInvertedChange: (TappingInvertMode) -> Unit,
    webtoonSmallerTapZone: Boolean,
    onToggleWebtoonSmallerTapZone: () -> Unit,
    webtoonScaleType: WebtoonScaleType,
    onWebtoonScaleTypeChange: (WebtoonScaleType) -> Unit,
    longStripGapSmartScale: Boolean,
    onToggleLongStripGapSmartScale: () -> Unit,
    webtoonDisableZoomOut: Boolean,
    onToggleWebtoonDisableZoomOut: () -> Unit,
    webtoonPageTransitions: Boolean,
    onToggleWebtoonPageTransitions: () -> Unit,
    webtoonSmoothAutoScroll: Boolean,
    onToggleWebtoonSmoothAutoScroll: () -> Unit,
    alwaysDecodeLongStripWithSSIV: Boolean,
    onToggleAlwaysDecodeLongStripWithSSIV: () -> Unit,
) {
    SectionCard("Webtoon") {
        Text(
            text = "Tap zones",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
        )
        val zones = listOf(
            "Default" to 0,
            "L" to 1,
            "Kindle" to 2,
            "Edge" to 3,
            "Right & Left" to 4,
            "Disabled" to 5,
        )
        zones.chunked(3).forEach { rowZones ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowZones.forEach { (label, value) ->
                    ChoiceChip(
                        label = label,
                        selected = webtoonNavigationMode == value,
                        onClick = { onWebtoonNavigationModeChange(value) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowZones.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(
            text = "Invert tap zones",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
        )
        val inverts = listOf(
            "Default" to TappingInvertMode.NONE,
            "Horizontal" to TappingInvertMode.HORIZONTAL,
            "Vertical" to TappingInvertMode.VERTICAL,
            "Both" to TappingInvertMode.BOTH,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            inverts.forEach { (label, value) ->
                ChoiceChip(
                    label = label,
                    selected = webtoonNavInverted == value,
                    onClick = { onWebtoonNavInvertedChange(value) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ToggleRow(
            label = "Smaller tap zones",
            subtitle = "25% zones instead of 33%",
            checked = webtoonSmallerTapZone,
            onCheckedChange = { onToggleWebtoonSmallerTapZone() },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Webtoon scale type",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
        )
        val scales = listOf(
            "Fit" to WebtoonScaleType.FIT,
            "4:3" to WebtoonScaleType.R4_3,
            "3:2" to WebtoonScaleType.R3_2,
            "16:9" to WebtoonScaleType.R16_9,
            "20:9" to WebtoonScaleType.R20_9,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            scales.forEach { (label, value) ->
                ChoiceChip(
                    label = label,
                    selected = webtoonScaleType == value,
                    onClick = { onWebtoonScaleTypeChange(value) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ToggleRow(
            label = "Smart scale in gaps mode",
            subtitle = "Sizes each page to the chosen scale type",
            checked = longStripGapSmartScale,
            onCheckedChange = { onToggleLongStripGapSmartScale() },
        )
        ToggleRow(
            label = "Crop borders",
            checked = cropBorders,
            onCheckedChange = { onToggleCropBorders() },
        )
        ToggleRow(
            label = "Pinch to zoom",
            checked = pinchToZoom,
            onCheckedChange = { onTogglePinchToZoom() },
        )
        ToggleRow(
            label = "Double tap to zoom",
            checked = doubleTapZoom,
            onCheckedChange = { onToggleDoubleTapZoom() },
        )
        ToggleRow(
            label = "Disable zoom out",
            subtitle = "Stops zooming below the page's fit width",
            checked = webtoonDisableZoomOut,
            onCheckedChange = { onToggleWebtoonDisableZoomOut() },
        )
        ToggleRow(
            label = "Page transitions",
            subtitle = "Smoothly animate tap-zone scrolling",
            checked = webtoonPageTransitions,
            onCheckedChange = { onToggleWebtoonPageTransitions() },
        )
        ToggleRow(
            label = "Smooth auto-scroll",
            checked = webtoonSmoothAutoScroll,
            onCheckedChange = { onToggleWebtoonSmoothAutoScroll() },
        )
        ToggleRow(
            label = "Always use subsampling view",
            subtitle = "Region-decode every page (heavier, smoother on very tall strips)",
            checked = alwaysDecodeLongStripWithSSIV,
            onCheckedChange = { onToggleAlwaysDecodeLongStripWithSSIV() },
        )
        Text(
            text = "Side padding",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                value = webtoonSidePadding.toFloat(),
                onValueChange = { onWebtoonSidePaddingChange(it.toInt()) },
                valueRange = 0f..25f,
                colors = sliderAccentColors(),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$webtoonSidePadding%",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = OnDark),
            )
        }
    }
}

@Composable
private fun ColumnScope.SettingsGeneralTab(
    readerBg: ReaderBg,
    onSelectReaderBg: (ReaderBg) -> Unit,
    showPageNumber: Boolean,
    onToggleShowPageNumber: () -> Unit,
    keepScreenOn: Boolean,
    onToggleKeepScreenOn: () -> Unit,
    showReadingMode: Boolean,
    onToggleShowReadingMode: () -> Unit,
    hiddenReaderButtons: Set<String>,
    onToggleReaderButton: (String, Boolean) -> Unit,
    webtoonFade: Boolean,
    onToggleWebtoonFade: () -> Unit,
    readerQuality: Int,
    onSelectReaderQuality: (Int) -> Unit,
    cropBorders: Boolean,
    onToggleCropBorders: () -> Unit,
    doubleTapZoom: Boolean,
    onToggleDoubleTapZoom: () -> Unit,
    tapToChangePages: Boolean,
    onToggleTapToChangePages: () -> Unit,
    readerHideThreshold: ReaderHideThreshold,
    onReaderHideThresholdChange: (ReaderHideThreshold) -> Unit,
    doubleTapAnimDuration: Int,
    onDoubleTapAnimDurationChange: (Int) -> Unit,
    autoScroll: Boolean,
    autoScrollSpeedDp: Float,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
) {
    SectionCard("Display") {
        ToggleRow(
            label = "Show page number",
            checked = showPageNumber,
            onCheckedChange = { onToggleShowPageNumber() },
        )
        ToggleRow(
            label = "Keep screen on",
            checked = keepScreenOn,
            onCheckedChange = { onToggleKeepScreenOn() },
        )
        ToggleRow(
            label = "Show reading mode",
            subtitle = "Show the reading mode button in the bottom bar",
            checked = showReadingMode,
            onCheckedChange = { onToggleShowReadingMode() },
        )
    }
    SectionCard("Long strip") {
        ToggleRow(
            label = "Fade pages in",
            checked = webtoonFade,
            onCheckedChange = { onToggleWebtoonFade() },
        )
        ToggleRow(
            label = "Crop borders",
            checked = cropBorders,
            onCheckedChange = { onToggleCropBorders() },
        )
        ToggleRow(
            label = "Auto-scroll",
            checked = autoScroll,
            onCheckedChange = { onToggleAutoScroll() },
        )
        if (autoScroll) {
            Text(
                text = "Auto-scroll speed: ${autoScrollSpeedDp.toInt()} dp/s",
                style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
            val sliderValue = remember(autoScrollSpeedDp) {
                ((autoScrollSpeedDp - 20f) / 180f * 99f + 1f).coerceIn(1f, 100f)
            }
            Slider(
                value = sliderValue,
                onValueChange = { v -> onAutoScrollSpeedChange((v - 1f) / 99f * 180f + 20f) },
                valueRange = 1f..100f,
                colors = sliderAccentColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )
        }
        Text(
            text = "Image quality",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QualityChip("Low (fast)", readerQuality == 50) { onSelectReaderQuality(50) }
            QualityChip("Medium", readerQuality == 75) { onSelectReaderQuality(75) }
            QualityChip("High (sharp)", readerQuality == 100) { onSelectReaderQuality(100) }
            QualityChip("Ultra", readerQuality == 150) { onSelectReaderQuality(150) }
            QualityChip("4K", readerQuality == 200) { onSelectReaderQuality(200) }
        }
    }
    SectionCard("Gestures") {
        ToggleRow(
            label = "Double tap to zoom",
            checked = doubleTapZoom,
            onCheckedChange = { onToggleDoubleTapZoom() },
        )
        ToggleRow(
            label = "Tap to change pages",
            checked = tapToChangePages,
            onCheckedChange = { onToggleTapToChangePages() },
        )
        Text(
            text = "Double-tap animation speed",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                value = doubleTapAnimDuration.toFloat(),
                onValueChange = { onDoubleTapAnimDurationChange(it.toInt()) },
                valueRange = 100f..1000f,
                colors = sliderAccentColors(),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${doubleTapAnimDuration}ms",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = OnDark),
            )
        }
    }
    SectionCard("Reader bottom buttons") {
        val btnOptions = listOf(
            "mode" to "Reading mode icon",
            "rotate" to "Rotation icon",
            "crop" to "Crop borders icon",
            "chapters" to "Chapters list icon",
            "enhance" to "Enhance icon",
        )
        btnOptions.forEach { (id, label) ->
            ToggleRow(
                label = label,
                checked = id !in hiddenReaderButtons,
                onCheckedChange = { onToggleReaderButton(id, it) },
            )
        }
    }
    SectionCard("Reader menu") {
        Text(
            text = "Hide menu after scrolling",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
        )
        val thresholds = listOf(
            "Very fast" to ReaderHideThreshold.HIGHEST,
            "Fast" to ReaderHideThreshold.HIGH,
            "Normal" to ReaderHideThreshold.LOW,
            "Slow" to ReaderHideThreshold.LOWEST,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            thresholds.forEach { (label, value) ->
                ChoiceChip(
                    label = label,
                    selected = readerHideThreshold == value,
                    onClick = { onReaderHideThresholdChange(value) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.SettingsColorTab(
    readerBg: ReaderBg,
    onSelectReaderBg: (ReaderBg) -> Unit,
    customBrightness: Boolean,
    onToggleCustomBrightness: () -> Unit,
    customBrightnessValue: Int,
    onCustomBrightnessValueChange: (Int) -> Unit,
    colorFilter: Boolean,
    onToggleColorFilter: () -> Unit,
    colorFilterValue: Int,
    onColorFilterValueChange: (Int) -> Unit,
    colorFilterMode: Int,
    onColorFilterModeChange: (Int) -> Unit,
    grayscale: Boolean,
    onToggleGrayscale: () -> Unit,
    invertedColors: Boolean,
    onToggleInvertedColors: () -> Unit,
    colorAdjust: ReaderColorAdjust,
    onColorAdjustChange: (ReaderColorAdjust) -> Unit,
    onResetColorAdjust: () -> Unit,
) {
    SectionCard("Color adjustments (Live)") {
        AdjustSliderRow(
            label = "Brightness",
            value = colorAdjust.brightness,
            range = -100f..100f,
            onValueChange = { onColorAdjustChange(colorAdjust.copy(brightness = it)) },
        )
        AdjustSliderRow(
            label = "Contrast",
            value = colorAdjust.contrast,
            range = -100f..100f,
            onValueChange = { onColorAdjustChange(colorAdjust.copy(contrast = it)) },
        )
        AdjustSliderRow(
            label = "Saturation",
            value = colorAdjust.saturation,
            range = -100f..100f,
            onValueChange = { onColorAdjustChange(colorAdjust.copy(saturation = it)) },
        )
        AdjustSliderRow(
            label = "Exposure",
            value = colorAdjust.exposure,
            range = -100f..100f,
            onValueChange = { onColorAdjustChange(colorAdjust.copy(exposure = it)) },
        )
        AdjustSliderRow(
            label = "Warmth",
            value = colorAdjust.warmth,
            range = -100f..100f,
            onValueChange = { onColorAdjustChange(colorAdjust.copy(warmth = it)) },
        )
        AdjustSliderRow(
            label = "Hue",
            value = colorAdjust.hue,
            range = -180f..180f,
            suffix = "°",
            onValueChange = { onColorAdjustChange(colorAdjust.copy(hue = it)) },
        )
        if (!colorAdjust.isDefault) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onResetColorAdjust) {
                    Text("Reset color", color = Accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    SectionCard("Reader background") {
        Row(
            modifier = Modifier.padding(start = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BgChip("OLED Black", Color.Black, readerBg == ReaderBg.PURE_BLACK) { onSelectReaderBg(ReaderBg.PURE_BLACK) }
            BgChip("Dark", Color(0xFF181A24), readerBg == ReaderBg.DARK_GRAY) { onSelectReaderBg(ReaderBg.DARK_GRAY) }
            BgChip("Cream", Color(0xFFFBF0D9), readerBg == ReaderBg.CREAM) { onSelectReaderBg(ReaderBg.CREAM) }
            BgChip("White", Color.White, readerBg == ReaderBg.WHITE) { onSelectReaderBg(ReaderBg.WHITE) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "The reader background doubles as the color scheme.",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    SectionCard("Custom brightness") {
        ToggleRow(
            label = "Custom brightness",
            subtitle = "Negative dims the screen, positive brightens it",
            checked = customBrightness,
            onCheckedChange = { onToggleCustomBrightness() },
        )
        if (customBrightness) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Slider(
                    value = customBrightnessValue.toFloat(),
                    onValueChange = { onCustomBrightnessValueChange(it.toInt()) },
                    valueRange = -75f..100f,
                    colors = sliderAccentColors(),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$customBrightnessValue%",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = OnDark),
                )
            }
        }
    }
    SectionCard("Color filter") {
        ToggleRow(
            label = "Color filter",
            subtitle = "Tint the page with a blend-mode color",
            checked = colorFilter,
            onCheckedChange = { onToggleColorFilter() },
        )
        if (colorFilter) {
            val a = (colorFilterValue ushr 24) and 0xFF
            val r = (colorFilterValue ushr 16) and 0xFF
            val g = (colorFilterValue ushr 8) and 0xFF
            val b = colorFilterValue and 0xFF
            ColorChannelSlider("R", r) { nv ->
                onColorFilterValueChange((a shl 24) or (nv shl 16) or (g shl 8) or b)
            }
            ColorChannelSlider("G", g) { nv ->
                onColorFilterValueChange((a shl 24) or (r shl 16) or (nv shl 8) or b)
            }
            ColorChannelSlider("B", b) { nv ->
                onColorFilterValueChange((a shl 24) or (r shl 16) or (g shl 8) or nv)
            }
            ColorChannelSlider("A", a) { nv ->
                onColorFilterValueChange((nv shl 24) or (r shl 16) or (g shl 8) or b)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Blend mode",
                style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
            )
            val modes = listOf("Normal", "Multiply", "Screen", "Overlay", "Lighten", "Darken")
            modes.chunked(3).forEach { rowModes ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowModes.forEachIndexed { i, label ->
                        val value = modes.indexOf(label)
                        ChoiceChip(
                            label = label,
                            selected = colorFilterMode == value,
                            onClick = { onColorFilterModeChange(value) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - rowModes.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    SectionCard("Grayscale & invert") {
        ToggleRow(
            label = "Grayscale",
            subtitle = "Renders pages in black & white",
            checked = grayscale,
            onCheckedChange = { onToggleGrayscale() },
        )
        ToggleRow(
            label = "Inverted colors",
            subtitle = "Light becomes dark and vice versa",
            checked = invertedColors,
            onCheckedChange = { onToggleInvertedColors() },
        )
    }
}

@Composable
private fun AdjustSliderRow(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    suffix: String = "",
    onValueChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(color = OnDark, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = (if (value > 0) "+$value" else "$value") + suffix,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (value == 0) Muted else Accent,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            valueRange = range,
            colors = sliderAccentColors(),
            modifier = Modifier.fillMaxWidth().height(30.dp),
        )
    }
}

@Composable
private fun ReadingModeDialog(
    onDismiss: () -> Unit,
    readerMode: ReaderMode,
    onSelectReaderMode: (ReaderMode) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetColor,
        title = {
            Text(
                text = "Reading mode",
                fontWeight = FontWeight.Bold,
                color = OnDark,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val modes = listOf(
                    "Paged left-to-right" to ReaderMode.LEFT_TO_RIGHT,
                    "Paged right-to-left" to ReaderMode.RIGHT_TO_LEFT,
                    "Paged vertical" to ReaderMode.VERTICAL,
                    "Long strip" to ReaderMode.WEBTOON,
                    "Long strip with gaps" to ReaderMode.WEBTOON_GAPS,
                )
                modes.chunked(2).forEach { rowModes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowModes.forEach { (label, mode) ->
                            ModeCard(
                                selected = mode == readerMode,
                                label = label,
                                onClick = { onSelectReaderMode(mode); onDismiss() },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowModes.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Long strip renders the whole chapter as one continuous scroll.",
                    style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Accent),
            ) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun OrientationDialog(
    onDismiss: () -> Unit,
    readerOrientation: ReaderOrientation,
    onSelectReaderOrientation: (ReaderOrientation) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetColor,
        title = {
            Text(
                text = "Orientation",
                fontWeight = FontWeight.Bold,
                color = OnDark,
            )
        },
        text = {
            Column {
                OptionRow(
                    label = "Auto (follow system)",
                    selected = readerOrientation == ReaderOrientation.AUTO,
                    onClick = { onSelectReaderOrientation(ReaderOrientation.AUTO) },
                )
                OptionRow(
                    label = "Portrait",
                    selected = readerOrientation == ReaderOrientation.PORTRAIT,
                    onClick = { onSelectReaderOrientation(ReaderOrientation.PORTRAIT) },
                )
                OptionRow(
                    label = "Landscape",
                    selected = readerOrientation == ReaderOrientation.LANDSCAPE,
                    onClick = { onSelectReaderOrientation(ReaderOrientation.LANDSCAPE) },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Accent),
            ) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun ChapterListSheet(
    onDismiss: () -> Unit,
    chapters: List<ChapterEntity>,
    activeChapterId: String,
    onSelectChapter: (String) -> Unit,
    chapterCoverModel: Any? = null,
) {
    val ctx = LocalContext.current
    // Open fully expanded: with the default half-expanded sheet the first drag only
    // expands the sheet and chapter scrolling starts on the second gesture.
    val chapterSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = chapterSheetState,
        containerColor = SheetColor,
        contentColor = OnDark,
    ) {
        Text(
            text = "Chapters",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        // Open scrolled to the chapter being read (a couple of rows above it for
        // context), so picking a nearby chapter never means scrolling down from the top.
        val activeIndex = remember(chapters, activeChapterId) {
            chapters.indexOfFirst { it.id == activeChapterId }
        }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (activeIndex - 2).coerceAtLeast(0)
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            state = listState,
        ) {
            items(chapters, key = { it.id }) { ch ->
                val active = ch.id == activeChapterId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Accent.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable {
                            onSelectChapter(ch.id)
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (chapterCoverModel != null) {
                        // Chimahon-style row: a small cover thumbnail on every chapter row (fades in
                        // smoothly like chimahon's image loading; served from Coil's disk cache after
                        // the first open, so it appears instantly on later visits).
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 60.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(CardColor)
                        ) {
                            // Plain `AsyncImage` over a tinted Box — no per-row SubcomposeLayout
                            // (same fix as the series chapter list; this picker janked the same way).
                            AsyncImage(
                                model = ImageRequest.Builder(ctx).data(chapterCoverModel).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = ch.name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (active) Accent else OnDark,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = if (ch.read) "Read" else "Unread",
                            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                        )
                    }
                    if (active) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Accent)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardColor)
            .padding(vertical = 12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = Accent),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        content()
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(color = OnDark),
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun ModeCard(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Accent.copy(alpha = 0.18f) else CardColor)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) Accent else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.ViewComfy,
            contentDescription = null,
            tint = if (selected) Accent else Muted,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) Accent else OnDark,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) Accent else Muted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(color = OnDark),
        )
    }
}

@Composable
private fun BgChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Accent.copy(alpha = 0.18f) else CardColor)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) Accent else OnDark
            ),
        )
    }
}

@Composable
private fun QualityChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            color = if (selected) Accent else OnDark
        ),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Accent.copy(alpha = 0.18f) else CardColor)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            color = if (selected) Accent else OnDark,
            textAlign = TextAlign.Center,
        ),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Accent.copy(alpha = 0.18f) else CardColor)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) Accent else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 8.dp),
    )
}

@Composable
private fun ColorChannelSlider(
    name: String,
    value: Int,
    onValue: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium.copy(color = Muted),
            modifier = Modifier.width(16.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValue(it.toInt()) },
            valueRange = 0f..255f,
            colors = sliderAccentColors(),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$value",
            style = MaterialTheme.typography.labelMedium.copy(color = OnDark),
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun sliderAccentColors() = SliderDefaults.colors(
    thumbColor = Accent,
    activeTrackColor = Accent,
    inactiveTrackColor = Muted.copy(alpha = 0.25f),
)

@Composable
private fun ColumnScope.SettingsTranslateTab(t: MangaTranslateUi) {
    val scope = rememberCoroutineScope()
    val st = t.settings
    var showOrigDialog by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    val modelRev by MangaTranslateRuntime.modelRev().collectAsState()
    var downloadedMlCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(modelRev) {
        downloadedMlCount = runCatching {
            MangaTranslateRuntime.listOfflineModels().count { it.downloaded }
        }.getOrDefault(0)
    }

    val modeIndex = when (t.engine) {
        MangaTranslateEngine.GOOGLE -> 0
        MangaTranslateEngine.MLKIT -> 1
        else -> 2
    }
    val rim = Color.White.copy(alpha = 0.14f)

    SectionCard("Live Page Translation") {
        ToggleRow(
            label = "Translate manga pages",
            subtitle = "Auto-detect speech bubbles & overlay translation",
            checked = t.enabled,
            onCheckedChange = { t.onToggle() },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = { showOrigDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, rim),
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("From", style = MaterialTheme.typography.labelSmall.copy(color = Muted))
                    Text(
                        text = t.orig.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium.copy(color = OnDark, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
            Surface(
                onClick = {
                    val matchedOrig = MangaOrigLang.entries.firstOrNull { it.code == t.target.code }
                    val matchedTarget = MangaTargetLang.entries.firstOrNull { it.code == t.orig.code }
                    if (matchedOrig != null && matchedTarget != null) {
                        t.onSaveSettings(st.copy(orig = matchedOrig, target = matchedTarget))
                    }
                },
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, rim),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⇄", color = OnDark, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            Surface(
                onClick = { showTargetDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, rim),
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("To", style = MaterialTheme.typography.labelSmall.copy(color = Muted))
                    Text(
                        text = t.target.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium.copy(color = OnDark, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        Text(
            text = "Translation engine",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp),
        )
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.04f),
            border = BorderStroke(1.dp, rim),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Online", "Offline (ML Kit)", "My AI key").forEachIndexed { idx, label ->
                    val sel = modeIndex == idx
                    Surface(
                        onClick = {
                            val nextEngine = when (idx) {
                                0 -> MangaTranslateEngine.GOOGLE
                                1 -> MangaTranslateEngine.MLKIT
                                else -> if (t.engine.isAi) t.engine else MangaTranslateEngine.GEMINI
                            }
                            t.onEngine(nextEngine)
                        },
                        shape = CircleShape,
                        color = if (sel) Accent else Color.Transparent,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) Color(0xFF0E1117) else OnDark,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (modeIndex == 1) {
            Spacer(Modifier.height(10.dp))
            Surface(
                onClick = { showOfflineDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, rim),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "ML Kit Language Packs ($downloadedMlCount ready)",
                            style = MaterialTheme.typography.bodyMedium.copy(color = OnDark, fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Instant offline translation (~30 MB per language)",
                            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
                        )
                    }
                    Text(
                        text = "Manage",
                        style = MaterialTheme.typography.labelMedium.copy(color = Accent, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        if (modeIndex == 2) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    MangaTranslateEngine.GEMINI to "Gemini",
                    MangaTranslateEngine.OPENAI to "ChatGPT",
                    MangaTranslateEngine.CLAUDE to "Claude",
                    MangaTranslateEngine.GROK to "Grok",
                    MangaTranslateEngine.CUSTOM to "Custom",
                ).forEach { (eng, label) ->
                    QualityChip(label, t.engine == eng) { t.onEngine(eng) }
                }
            }

            var keyDraft by remember(t.engine, st.activeKey()) { mutableStateOf(st.activeKey()) }
            var modelDraft by remember(t.engine, st.activeModel()) { mutableStateOf(st.activeModel()) }
            var baseUrlDraft by remember(st.customBaseUrl) { mutableStateOf(st.customBaseUrl) }
            var testStatus by remember(t.engine) { mutableStateOf<String?>(null) }
            var testing by remember(t.engine) { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (t.engine == MangaTranslateEngine.CUSTOM) {
                    OutlinedTextField(
                        value = baseUrlDraft,
                        onValueChange = { baseUrlDraft = it },
                        label = { Text("Base URL (OpenAI-compatible)") },
                        placeholder = { Text("https://api.deepseek.com/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text(MangaTranslateSettings.keyHintFor(t.engine).ifBlank { "API Key" }) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = modelDraft,
                    onValueChange = { modelDraft = it },
                    label = { Text("Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val presets = MangaTranslateSettings.modelPresetsFor(t.engine)
                if (presets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        presets.forEach { preset ->
                            QualityChip(preset, modelDraft == preset) {
                                modelDraft = preset
                                t.onSaveSettings(
                                    st.withKey(keyDraft.trim())
                                        .withModel(preset)
                                        .copy(customBaseUrl = baseUrlDraft.trim()),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            t.onSaveSettings(
                                st.withKey(keyDraft.trim())
                                    .withModel(modelDraft.trim())
                                    .copy(customBaseUrl = baseUrlDraft.trim()),
                            )
                            testStatus = "Saved"
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Save")
                    }
                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            val candidate = st.withKey(keyDraft.trim())
                                .withModel(modelDraft.trim())
                                .copy(customBaseUrl = baseUrlDraft.trim())
                            t.onSaveSettings(candidate)
                            testing = true
                            testStatus = "Testing…"
                            scope.launch {
                                try {
                                    val r = MangaTranslateRuntime.testApiConnection(candidate)
                                    testStatus = r.fold(
                                        onSuccess = { msg -> "OK: $msg" },
                                        onFailure = { e -> "Failed: ${e.message ?: e.javaClass.simpleName}" },
                                    )
                                } catch (e: Exception) {
                                    testStatus = "Failed: ${e.message ?: e.javaClass.simpleName}"
                                } finally {
                                    testing = false
                                }
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OnDark),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (testing) "Testing…" else "Test API")
                    }
                }
                if (testStatus != null) {
                    Text(
                        text = testStatus!!,
                        style = MaterialTheme.typography.bodySmall.copy(color = Accent),
                    )
                }
                ToggleRow(
                    label = "Vision OCR",
                    subtitle = "Send page image to AI for better vertical/handwritten text",
                    checked = st.visionOcr,
                    onCheckedChange = { t.onSaveSettings(st.copy(visionOcr = !st.visionOcr)) },
                )
            }
        }
    }

    SectionCard("Overlay & Display") {
        Text(
            text = "Manga lettering font",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QualityChip("Manga Comic", st.letterFont == 0) { t.onSaveSettings(st.copy(letterFont = 0)) }
            QualityChip("Comic Neue", st.letterFont == 1) { t.onSaveSettings(st.copy(letterFont = 1)) }
            QualityChip("Clean Bold", st.letterFont == 2) { t.onSaveSettings(st.copy(letterFont = 2)) }
            QualityChip("Serif", st.letterFont == 3) { t.onSaveSettings(st.copy(letterFont = 3)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Letter case",
            style = MaterialTheme.typography.bodySmall.copy(color = Muted),
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QualityChip("ALL CAPS (Manga)", st.letterCase == 0) { t.onSaveSettings(st.copy(letterCase = 0)) }
            QualityChip("Normal", st.letterCase == 1) { t.onSaveSettings(st.copy(letterCase = 1)) }
        }
        Spacer(Modifier.height(6.dp))
        ToggleRow(
            label = "Adaptive speech bubbles",
            subtitle = "Match bubble background color automatically",
            checked = st.adaptiveBubble,
            onCheckedChange = { t.onSaveSettings(st.copy(adaptiveBubble = !st.adaptiveBubble)) },
        )
        ToggleRow(
            label = "Tap bubble to peek original",
            subtitle = "Tap a translated bubble to view the raw text",
            checked = st.tapPeekOriginal,
            onCheckedChange = { t.onSaveSettings(st.copy(tapPeekOriginal = !st.tapPeekOriginal)) },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Text scale", style = MaterialTheme.typography.bodyMedium.copy(color = OnDark))
            Text("${(st.overlayScale * 100).toInt()}%", style = MaterialTheme.typography.bodySmall.copy(color = Accent))
        }
        Slider(
            value = st.overlayScale,
            onValueChange = { t.onSaveSettings(st.copy(overlayScale = it)) },
            valueRange = 0.7f..1.5f,
            colors = sliderAccentColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            OutlinedButton(
                onClick = { t.onRetranslate() },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
            ) {
                Text("Re-translate page")
            }
        }
    }

    if (showOrigDialog) {
        AlertDialog(
            onDismissRequest = { showOrigDialog = false },
            containerColor = SheetColor,
            titleContentColor = OnDark,
            textContentColor = OnDark,
            title = { Text("Source language") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(MangaOrigLang.entries) { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    t.onOrig(lang)
                                    showOrigDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = lang.label,
                                color = if (lang == t.orig) Accent else OnDark,
                                fontWeight = if (lang == t.orig) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (lang == t.orig) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOrigDialog = false }) { Text("Close", color = Accent) }
            },
        )
    }

    if (showTargetDialog) {
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            containerColor = SheetColor,
            titleContentColor = OnDark,
            textContentColor = OnDark,
            title = { Text("Translate to") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(MangaTargetLang.entries) { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    t.onTarget(lang)
                                    showTargetDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = lang.label,
                                color = if (lang == t.target) Accent else OnDark,
                                fontWeight = if (lang == t.target) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (lang == t.target) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTargetDialog = false }) { Text("Close", color = Accent) }
            },
        )
    }

    if (showOfflineDialog) {
        OfflineMlKitDialog(
            targetLang = t.target,
            onDismiss = { showOfflineDialog = false },
        )
    }
}

@Composable
private fun OfflineMlKitDialog(
    targetLang: MangaTargetLang,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val modelRev by MangaTranslateRuntime.modelRev().collectAsState()
    var models by remember { mutableStateOf<List<OfflineLangModel>>(emptyList()) }
    var busyCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(modelRev) {
        models = runCatching { MangaTranslateRuntime.listOfflineModels() }.getOrDefault(emptyList())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetColor,
        titleContentColor = OnDark,
        textContentColor = OnDark,
        title = { Text("Offline Language Packs") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        statusMsg = "Downloading manga pack (JP/KR/ZH/EN + ${targetLang.label})…"
                        scope.launch {
                            val r = MangaTranslateRuntime.downloadMangaPack(targetLang.code)
                            statusMsg = r.fold(
                                onSuccess = { n -> "Pack ready ($n models)!" },
                                onFailure = { e -> "Download failed: ${e.message ?: e.javaClass.simpleName}" },
                            )
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Download Manga Pack (JP/KR/ZH/EN + ${targetLang.label})")
                }
                if (statusMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(statusMsg!!, style = MaterialTheme.typography.bodySmall.copy(color = Accent))
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(models, key = { it.code }) { item ->
                        val isBusy = busyCodes.contains(item.code) || item.downloading
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.label, color = OnDark, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = when {
                                        isBusy -> "Downloading…"
                                        item.downloaded -> "Downloaded"
                                        else -> "~30 MB"
                                    },
                                    color = if (item.downloaded) Accent else Muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Accent,
                                )
                            } else if (item.downloaded) {
                                TextButton(onClick = {
                                    scope.launch { MangaTranslateRuntime.deleteOfflineModel(item.code) }
                                }) {
                                    Text("Delete", color = Muted)
                                }
                            } else {
                                TextButton(onClick = {
                                    busyCodes = busyCodes + item.code
                                    scope.launch {
                                        val r = MangaTranslateRuntime.downloadOfflineModel(item.code)
                                        r.onFailure { e -> statusMsg = "Failed: ${e.message ?: e.javaClass.simpleName}" }
                                        busyCodes = busyCodes - item.code
                                    }
                                }) {
                                    Text("Download", color = Accent)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = Accent) }
        },
    )
}
