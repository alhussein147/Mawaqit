package com.hussein.mawaqit.presentation.quran.reading

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hussein.mawaqit.R
import com.hussein.mawaqit.data.db.entities.AudioSourceEntity
import com.hussein.mawaqit.domain.models.Ayah
import com.hussein.mawaqit.domain.models.Bookmark
import com.hussein.mawaqit.infrastructure.services.PlaybackSource
import com.hussein.mawaqit.infrastructure.settings.QuranTextAlignment
import com.hussein.mawaqit.presentation.quran.components.SurahMediaPlayerBar
import com.hussein.mawaqit.presentation.shared.BackButton
import com.hussein.mawaqit.presentation.shared.ErrorContent
import com.hussein.mawaqit.presentation.shared.LoadingContent
import com.hussein.mawaqit.presentation.util.GlobalPlayerViewModel
import com.hussein.mawaqit.ui.theme.MawaqitTheme
import com.hussein.mawaqit.ui.theme.quranFontFamily
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.time.Duration.Companion.milliseconds

private const val AYAH_TAG = "AYAH"
private val HIGHLIGHT_DURATION = 3_000.milliseconds
private val SCROLL_DEBOUNCE = 500.milliseconds
private val MINI_PLAYER_BOTTOM_PADDING = 120.dp
private val DEFAULT_BOTTOM_PADDING = 32.dp
private val VIEWPORT_CENTER_PADDING = 8.dp

@OptIn(FlowPreview::class)
@Composable
fun QuranReadingScreen(
    surahIndex: Int,
    onBack: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToTafsir: (String) -> Unit,
    scrollToAyah: Int? = null,
    viewModel: QuranReadingViewModel = koinViewModel(),
    globalPlayerViewModel: GlobalPlayerViewModel = koinInject(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val globalPlaybackState by globalPlayerViewModel.playbackState.collectAsStateWithLifecycle()
    val globalSelectedReciter by globalPlayerViewModel.selectedReciter.collectAsStateWithLifecycle()

    var highlightedAyah by remember { mutableStateOf<Int?>(null) }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var lastScrolledAyah by remember(surahIndex) { mutableStateOf<Int?>(null) }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val surahName = (uiState.readerState as? QuranReaderUiState.Success)?.surah?.nameArabic.orEmpty()
    val isAyahPlaying = uiState.recitationState is AyahRecitationState.Playing

    val stopAyahAndNavigateBack = {
        if (isAyahPlaying) viewModel.stopAyah()
        onBack()
    }

    LaunchedEffect(surahIndex) {
        viewModel.loadSurah(surahIndex)
    }

    LaunchedEffect(uiState.readerState, scrollToAyah, textLayoutResult) {
        val layout = textLayoutResult ?: return@LaunchedEffect
        val targetAyah = scrollToAyah ?: return@LaunchedEffect
        if (targetAyah == lastScrolledAyah || uiState.readerState !is QuranReaderUiState.Success) {
            return@LaunchedEffect
        }

        val annotatedString = layout.layoutInput.text
        val annotation = annotatedString
            .getStringAnnotations(AYAH_TAG, 0, annotatedString.length)
            .find { it.item == targetAyah.toString() }

        annotation?.let {
            val line = layout.getLineForOffset(it.start)
            val top = layout.getLineTop(line)
            listState.animateScrollToItem(index = 0, scrollOffset = top.toInt())
            lastScrolledAyah = targetAyah
        }
    }

    LaunchedEffect(scrollToAyah) {
        if (scrollToAyah != null) {
            highlightedAyah = scrollToAyah
            delay(HIGHLIGHT_DURATION)
            highlightedAyah = null
        }
    }

    LifecycleResumeEffect(Unit) {
        onPauseOrDispose {
            if (viewModel.uiState.value.playingAyah != null) {
                viewModel.stopAyah()
            }
        }
    }

    // Track center ayah for "continue reading" feature
    LaunchedEffect(listState, textLayoutResult, density, surahIndex) {
        val paddingPx = with(density) { VIEWPORT_CENTER_PADDING.toPx() }
        snapshotFlow {
            val layout = textLayoutResult ?: return@snapshotFlow null
            val viewportHeight = listState.layoutInfo.viewportSize.height
            if (viewportHeight <= 0) return@snapshotFlow null

            val centerY = listState.firstVisibleItemScrollOffset + (viewportHeight / 2f) - paddingPx
            if (centerY < 0f || centerY > layout.size.height) return@snapshotFlow null

            val charOffset = try {
                layout.getOffsetForPosition(Offset(layout.size.width / 2f, centerY))
            } catch (_: Exception) {
                return@snapshotFlow null
            }

            layout.layoutInput.text
                .getStringAnnotations(AYAH_TAG, charOffset, charOffset)
                .firstOrNull()
                ?.item
                ?.toIntOrNull()
        }
            .filterNotNull()
            .distinctUntilChanged()
            .debounce(SCROLL_DEBOUNCE)
            .collect { ayahIndex ->
                if (!listState.isScrollInProgress) {
                    viewModel.updateLastRead(surahIndex, ayahIndex)
                }
            }
    }

    uiState.selectedAyah?.let { ayah ->
        val isBookmarked = uiState.bookmarks.any {
            it.surahNumber == surahIndex && it.ayahNumber == ayah.numberInSurah
        }
        val isThisAyahPlaying =
            uiState.playingAyah == ayah.numberInSurah && uiState.recitationState is AyahRecitationState.Playing

        AyahBottomSheet(
            ayah = ayah,
            tafsirState = uiState.tafsirState,
            isBookmarked = isBookmarked,
            isPlaying = isThisAyahPlaying,
            currentReciter = uiState.selectedReciter,
            availableReciters = uiState.availableReciters,
            playEnabled = uiState.isNetworkAvailable,
            onTafsir = { viewModel.fetchTafsir(surahIndex, ayah) },
            onBookmark = {
                viewModel.toggleBookmark(
                    surahNumber = surahIndex,
                    ayahNumber = ayah.numberInSurah,
                    surahName = surahName,
                )
            },
            onPlayPause = {
                if (globalPlaybackState.isPlaying) {
                    globalPlayerViewModel.togglePlayPause()
                }
                if (uiState.playingAyah == ayah.numberInSurah && uiState.recitationState !is AyahRecitationState.Idle) {
                    viewModel.stopAyah()
                } else {
                    viewModel.playAyah(surahIndex, ayah.numberInSurah)
                }
            },
            onReciterSelect = viewModel::selectReciter,
            onDismiss = viewModel::dismissTafsir,
            onAyahCopy = {
                coroutineScope.launch {
                    val clipData = ClipData.newPlainText("Ayah ${ayah.numberInSurah}", ayah.text)
                    clipboardManager.setClipEntry(ClipEntry(clipData))
                }
            },
        )
    }

    BackHandler(enabled = isAyahPlaying, onBack = stopAyahAndNavigateBack)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            QuranReadingTopBar(
                surahName = surahName,
                scrollBehavior = scrollBehavior,
                onBack = stopAyahAndNavigateBack,
                onNavigateToTafsir = { onNavigateToTafsir(surahName) },
                onNavigateToSettings = onNavigateToSettings,
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when (val readerState = uiState.readerState) {
                is QuranReaderUiState.Success -> {
                    val isSurahPlaying = globalPlaybackState.source is PlaybackSource.Surah
                    val bottomPadding = if (isSurahPlaying) MINI_PLAYER_BOTTOM_PADDING else DEFAULT_BOTTOM_PADDING

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPadding, start = 6.dp, end = 6.dp),
                        state = listState,
                    ) {
                        item {
                            FlowingAyahBlock(
                                ayahs = readerState.surah.ayahs,
                                fontSize = uiState.fontSize,
                                bookmarks = uiState.bookmarks,
                                surahIndex = surahIndex,
                                highlightedAyah = highlightedAyah,
                                textAlignment = uiState.textAlignment,
                                onTap = viewModel::selectAyah,
                                onTextLayout = { layout -> textLayoutResult = layout },
                            )
                        }
                    }
                }

                QuranReaderUiState.Idle, QuranReaderUiState.Loading -> {
                    LoadingContent(
                        modifier = Modifier.fillMaxSize(),
                        backgroundColor = Color.Transparent,
                    )
                }

                is QuranReaderUiState.Error -> {
                    ErrorContent(
                        message = readerState.message,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            SurahMediaPlayerBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
                playbackState = globalPlaybackState,
                selectedReciter = globalSelectedReciter,
                onPlayPause = globalPlayerViewModel::togglePlayPause,
                onSeek = globalPlayerViewModel::seekTo,
                onClose = globalPlayerViewModel::stop,
                onPrevious = globalPlayerViewModel::playPreviousSurah,
                onNext = globalPlayerViewModel::playNextSurah,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuranReadingTopBar(
    surahName: String,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    onBack: () -> Unit,
    onNavigateToTafsir: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    CenterAlignedTopAppBar(
        title = {
            if (surahName.isNotEmpty()) {
                Text(
                    text = surahName,
                    fontFamily = quranFontFamily,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        navigationIcon = {
            BackButton(onClick = onBack)
        },
        actions = {
            IconButton(onClick = onNavigateToTafsir) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_placeholder),
                    contentDescription = stringResource(R.string.tafsir),
                )
            }
            IconButton(onClick = onNavigateToSettings) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_settings),
                    contentDescription = "Reading Options",
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun FlowingAyahBlock(
    ayahs: List<Ayah>,
    fontSize: Float,
    bookmarks: List<Bookmark>,
    surahIndex: Int,
    highlightedAyah: Int?,
    textAlignment: QuranTextAlignment,
    onTap: (Ayah) -> Unit,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val bookmarkColor = MaterialTheme.colorScheme.tertiary
    val highlightColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)

    val bookmarkedAyahNumbers = remember(bookmarks, surahIndex) {
        bookmarks.asSequence()
            .filter { it.surahNumber == surahIndex }
            .map { it.ayahNumber }
            .toSet()
    }

    val annotated = remember(
        ayahs,
        bookmarkedAyahNumbers,
        highlightedAyah,
        fontSize,
        primary,
        onSurface,
        bookmarkColor,
        highlightColor,
    ) {
        buildAnnotatedString {
            ayahs.forEach { ayah ->
                val isBookmarked = ayah.numberInSurah in bookmarkedAyahNumbers
                val isHighlighted = ayah.numberInSurah == highlightedAyah

                pushStringAnnotation(AYAH_TAG, ayah.numberInSurah.toString())

                withStyle(
                    SpanStyle(
                        color = if (isBookmarked) bookmarkColor else onSurface,
                        fontSize = fontSize.sp,
                        background = if (isHighlighted) highlightColor else Color.Transparent,
                    ),
                ) {
                    append(ayah.text)
                }

                withStyle(
                    SpanStyle(
                        color = primary.copy(alpha = 0.8f),
                        fontSize = (fontSize * 0.7).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(ayahMarker(ayah.numberInSurah))
                }

                pop()
            }
        }
    }

    var localLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(annotated, ayahs) {
                detectTapGestures { position ->
                    val layout = localLayoutResult ?: return@detectTapGestures
                    val charOffset = layout.getOffsetForPosition(position)
                    annotated.getStringAnnotations(AYAH_TAG, charOffset, charOffset)
                        .firstOrNull()
                        ?.item
                        ?.toIntOrNull()
                        ?.let { ayahNumber ->
                            ayahs.find { it.numberInSurah == ayahNumber }?.let(onTap)
                        }
                }
            },
        style = MaterialTheme.typography.titleMedium.copy(
            fontSize = fontSize.sp,
            textDirection = TextDirection.Rtl,
            lineHeight = (fontSize * 2).sp,
            textAlign = when (textAlignment) {
                QuranTextAlignment.Center -> TextAlign.Center
                QuranTextAlignment.Justify -> TextAlign.Justify
            },
            fontFamily = quranFontFamily,
        ),
        onTextLayout = { layout ->
            localLayoutResult = layout
            onTextLayout(layout)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AyahBottomSheet(
    ayah: Ayah,
    tafsirState: TafsirState,
    isBookmarked: Boolean,
    isPlaying: Boolean,
    playEnabled: Boolean,
    currentReciter: AudioSourceEntity?,
    availableReciters: List<AudioSourceEntity>,
    onTafsir: () -> Unit,
    onBookmark: () -> Unit,
    onPlayPause: () -> Unit,
    onReciterSelect: (AudioSourceEntity) -> Unit,
    onAyahCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LaunchedEffect(ayah) {
            onTafsir()
        }

        var showReciterOptions by remember { mutableStateOf(value = false) }

        AnimatedContent(
            targetState = showReciterOptions,
            label = "ReciterOptionsTransition",
        ) { showReciterPicker ->
            if (!showReciterPicker) {
                AyahActionsContent(
                    ayah = ayah,
                    tafsirState = tafsirState,
                    isBookmarked = isBookmarked,
                    isPlaying = isPlaying,
                    playEnabled = playEnabled,
                    currentReciter = currentReciter,
                    onBookmark = onBookmark,
                    onCopy = { onAyahCopy(ayah.text) },
                    onDismiss = onDismiss,
                    onOpenReciterPicker = { showReciterOptions = true },
                    onPlayPause = onPlayPause,
                )
            } else {
                ReciterPickerContent(
                    currentReciter = currentReciter,
                    availableReciters = availableReciters,
                    onBack = { showReciterOptions = false },
                    onReciterSelect = { reciter ->
                        onReciterSelect(reciter)
                        showReciterOptions = false
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun AyahActionsContent(
    ayah: Ayah,
    tafsirState: TafsirState,
    isBookmarked: Boolean,
    isPlaying: Boolean,
    playEnabled: Boolean,
    currentReciter: AudioSourceEntity?,
    onBookmark: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
    onOpenReciterPicker: () -> Unit,
    onPlayPause: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.ayah_number, ayah.numberInSurah),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                overflow = TextOverflow.MiddleEllipsis,
            )

            SheetActionIconButton(
                iconRes = if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                contentDescription = stringResource(
                    if (isBookmarked) R.string.remove_bookmark else R.string.bookmark,
                ),
                containerColor = if (isBookmarked) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                onClick = onBookmark,
            )

            SheetActionIconButton(
                iconRes = R.drawable.ic_copy,
                contentDescription = stringResource(R.string.copy_ayah),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onClick = onCopy,
            )

            SheetActionIconButton(
                iconRes = R.drawable.ic_close,
                contentDescription = stringResource(R.string.close),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onClick = onDismiss,
            )
        }

        // Ayah Text Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MawaqitTheme.appShapes.medium,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    text = ayah.text,
                    style = MaterialTheme.typography.titleLarge.copy(
                        textDirection = TextDirection.Rtl,
                        lineHeight = 38.sp,
                        fontFamily = quranFontFamily,
                        textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        AyahTafsirSection(tafsirState = tafsirState)

        // Audio Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                onClick = onOpenReciterPicker,
                enabled = playEnabled,
                shape = MawaqitTheme.appShapes.medium,
            ) {
                Text(
                    text = currentReciter?.name ?: stringResource(R.string.pick_a_reciter),
                    modifier = Modifier.basicMarquee(),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Button(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                onClick = onPlayPause,
                enabled = playEnabled,
                shape = MawaqitTheme.appShapes.medium,
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(
                        if (isPlaying) R.drawable.ic_stop else R.drawable.ic_play,
                    ),
                    contentDescription = stringResource(if (isPlaying) R.string.stop else R.string.play),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(if (isPlaying) R.string.stop else R.string.play),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AyahTafsirSection(tafsirState: TafsirState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MawaqitTheme.appShapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.tafsir),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )

            when (tafsirState) {
                is TafsirState.Success -> {
                    Text(
                        text = tafsirState.text,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDirection = TextDirection.Rtl,
                            lineHeight = 38.sp,
                            textAlign = TextAlign.Center,
                            fontFamily = quranFontFamily,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                TafsirState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }
                }

                is TafsirState.Error -> {
                    Text(
                        text = tafsirState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                TafsirState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun ReciterPickerContent(
    currentReciter: AudioSourceEntity?,
    availableReciters: List<AudioSourceEntity>,
    onBack: () -> Unit,
    onReciterSelect: (AudioSourceEntity) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, alignment = Alignment.Start),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                )
            }

            Text(
                text = stringResource(R.string.pick_a_reciter),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        availableReciters.forEach { reciter ->
            val isSelected = reciter.id == currentReciter?.id
            Surface(
                shape = MawaqitTheme.appShapes.small,
                onClick = { onReciterSelect(reciter) },
                modifier = Modifier.fillMaxWidth(),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = reciter.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = quranFontFamily,
                        )
                        reciter.language?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetActionIconButton(
    iconRes: Int,
    contentDescription: String,
    containerColor: Color,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.background(containerColor, MawaqitTheme.appShapes.medium),
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = contentDescription,
        )
    }
}

private fun ayahMarker(number: Int): String {
    val arabicNumber = number.toString().map { ch ->
        if (ch.isDigit()) '٠' + (ch - '0') else ch
    }.joinToString("")
    return " ﴿$arabicNumber﴾ "
}
