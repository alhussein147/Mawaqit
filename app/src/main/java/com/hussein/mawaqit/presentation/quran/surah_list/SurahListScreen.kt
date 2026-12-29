package com.hussein.mawaqit.presentation.quran.surah_list

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hussein.mawaqit.R
import com.hussein.mawaqit.domain.models.Surah
import com.hussein.mawaqit.infrastructure.services.PlaybackSource
import com.hussein.mawaqit.presentation.quran.components.SurahMediaPlayerBar
import com.hussein.mawaqit.presentation.quran.components.SurahReciterPickerSheet
import com.hussein.mawaqit.presentation.quran.surah_list.components.QuranEmptyState
import com.hussein.mawaqit.presentation.shared.FastScrollableLayout
import com.hussein.mawaqit.presentation.shared.LoadingContent
import com.hussein.mawaqit.presentation.shared.RootScreenWrapper
import com.hussein.mawaqit.presentation.util.GlobalPlayerViewModel
import com.hussein.mawaqit.presentation.util.SurahItemState
import com.hussein.mawaqit.ui.theme.MawaqitTheme
import com.hussein.mawaqit.ui.theme.quranFontFamily
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.util.UUID

private val LIST_BOTTOM_PADDING = 24.dp
private val LIST_BOTTOM_PADDING_WITH_PLAYER = 160.dp
private val PLAYER_BAR_BOTTOM_OFFSET = 80.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SurahListScreen(
    modifier: Modifier = Modifier,
    onSurahSelected: (surahIndex: Int, scrollToAyah: Int?) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToBookmarks: () -> Unit,
    surahListViewModel: SurahListViewModel = koinViewModel(),
    globalPlayerViewModel: GlobalPlayerViewModel = koinInject()
) {
    val uiState by surahListViewModel.uiState.collectAsStateWithLifecycle()
    val surahStates by globalPlayerViewModel.surahStates.collectAsStateWithLifecycle()
    val selectedReciter by globalPlayerViewModel.selectedReciter.collectAsStateWithLifecycle()
    val playbackState by globalPlayerViewModel.playbackState.collectAsStateWithLifecycle()

    var showReciterPicker by remember { mutableStateOf(false) }
    var surahToDownload by remember { mutableStateOf<Int?>(null) }

    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    if (showReciterPicker) {
        SurahReciterPickerSheet(
            current = selectedReciter,
            available = playbackState.availableReciters,
            onSelect = { reciter ->
                globalPlayerViewModel.selectReciter(reciter)
                surahToDownload?.let { surahNumber ->
                    globalPlayerViewModel.downloadSurah(surahNumber)
                    surahToDownload = null
                }
                showReciterPicker = false
            },
            onDismiss = {
                showReciterPicker = false
                surahToDownload = null
            }
        )
    }

    RootScreenWrapper(
        modifier = Modifier.navigationBarsPadding(),
        topAppBar = {
            if (!uiState.isLoading && uiState.surahs.isNotEmpty()) {
                SurahListTopAppBar(
                    scrollBehavior = topAppBarScrollBehavior,
                    onNavigateToBookmarks = onNavigateToBookmarks,
                    onNavigateToSearch = onNavigateToSearch
                )
            }
        },
        content = {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    uiState.isLoading -> LoadingContent(Modifier.fillMaxSize())

                    uiState.surahs.isEmpty() -> {
                        QuranEmptyState(
                            syncStatus = uiState.syncStatus,
                            availableTafsirSources = uiState.availableTafsirSources,
                            selectedTafsirSource = uiState.selectedTafsirSource,
                            onTafsirSourceSelected = surahListViewModel::selectTafsirSource,
                            onSyncClick = surahListViewModel::syncQuranData,
                        )
                    }

                    else -> {
                        SurahListContent(
                            surahs = uiState.surahs,
                            lastRead = uiState.lastRead,
                            surahStates = surahStates,
                            isSurahPlaying = playbackState.source is PlaybackSource.Surah,
                            modifier = Modifier
                                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                                .then(modifier),
                            onSurahClick = { surahNumber -> onSurahSelected(surahNumber, null) },
                            onContinueReadingClick = { lastRead ->
                                onSurahSelected(lastRead.surahNumber, lastRead.ayahNumber)
                            },
                            onPlayPauseClick = { surahNumber, itemState ->
                                when (itemState) {
                                    SurahItemState.Playing,
                                    SurahItemState.Paused -> globalPlayerViewModel.togglePlayPause()

                                    SurahItemState.Downloaded -> globalPlayerViewModel.playSurah(
                                        surahNumber
                                    )

                                    else -> Unit
                                }
                            },
                            onDownloadClick = { surahNumber ->
                                if (playbackState.availableReciters.isNotEmpty()) {
                                    surahToDownload = surahNumber
                                    showReciterPicker = true
                                } else {
                                    surahListViewModel.syncAudioSources()
                                }
                            },
                            onCancelDownload = globalPlayerViewModel::cancelDownload
                        )
                    }
                }

                SurahMediaPlayerBar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = PLAYER_BAR_BOTTOM_OFFSET),
                    playbackState = playbackState,
                    selectedReciter = selectedReciter,
                    onPlayPause = globalPlayerViewModel::togglePlayPause,
                    onSeek = globalPlayerViewModel::seekTo,
                    onClose = globalPlayerViewModel::stop,
                    onPrevious = globalPlayerViewModel::playPreviousSurah,
                    onNext = globalPlayerViewModel::playNextSurah,
                    onClickSurah = { surahNumber -> onSurahSelected(surahNumber, null) }
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SurahListTopAppBar(
    scrollBehavior: TopAppBarScrollBehavior,
    onNavigateToBookmarks: () -> Unit,
    onNavigateToSearch: () -> Unit
) {
    LargeTopAppBar(
        scrollBehavior = scrollBehavior,
        title = {
            Text(
                text = stringResource(R.string.alQuran),
                fontWeight = FontWeight.Black
            )
        },
        actions = {
            IconButton(onClick = onNavigateToBookmarks) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_bookmark),
                    contentDescription = null
                )
            }
            IconButton(onClick = onNavigateToSearch) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_search),
                    contentDescription = null
                )
            }
        }
    )
}

@Composable
private fun SurahListContent(
    surahs: List<Surah>,
    lastRead: LastRead?,
    surahStates: Map<Int, SurahItemState>,
    isSurahPlaying: Boolean,
    modifier: Modifier = Modifier,
    onSurahClick: (surahNumber: Int) -> Unit,
    onContinueReadingClick: (LastRead) -> Unit,
    onPlayPauseClick: (surahNumber: Int, itemState: SurahItemState) -> Unit,
    onDownloadClick: (surahNumber: Int) -> Unit,
    onCancelDownload: (UUID) -> Unit
) {
    val bottomPadding = if (isSurahPlaying) LIST_BOTTOM_PADDING_WITH_PLAYER else LIST_BOTTOM_PADDING
    val lazyListState = rememberLazyListState()

    FastScrollableLayout(
        lazyListState = lazyListState,
        indicatorText = { index ->
            val surahIndex = if (lastRead != null) index - 1 else index
            surahs.getOrNull(surahIndex)?.let { surah ->
                "${surah.number}. ${surah.nameTransliterated}"
            }
        }
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = bottomPadding
            )
        ) {
            lastRead?.let { last ->
                item(key = "continue_reading") {
                    ContinueReadingCard(
                        lastRead = last,
                        onClick = { onContinueReadingClick(last) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            }

            items(
                items = surahs,
                key = { it.number }
            ) { surah ->
                val itemState = surahStates[surah.number] ?: SurahItemState.NotDownloaded
                SurahRow(
                    modifier = Modifier.fillMaxWidth(),
                    surah = surah,
                    itemState = itemState,
                    onClick = { onSurahClick(surah.number) },
                    onPlayPause = { onPlayPauseClick(surah.number, itemState) },
                    onDownload = { onDownloadClick(surah.number) },
                    onCancel = onCancelDownload
                )
            }
        }
    }
}

@Composable
private fun SurahRow(
    modifier: Modifier = Modifier,
    surah: Surah,
    itemState: SurahItemState,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onCancel: (UUID) -> Unit,
    onPlayPause: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MawaqitTheme.appShapes.medium,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = MawaqitTheme.appShapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = surah.number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = surah.nameArabic,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleLargeEmphasized.copy(
                        textAlign = TextAlign.End,
                        fontFamily = quranFontFamily
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = surah.nameTransliterated,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${surah.numberOfAyahs} Ayahs",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.width(12.dp))

            ActionIcon(
                itemState = itemState,
                onDownload = onDownload,
                onCancel = onCancel,
                onPlayPause = onPlayPause
            )
        }
    }
}

@Composable
private fun ActionIcon(
    itemState: SurahItemState,
    onDownload: () -> Unit,
    onCancel: (UUID) -> Unit,
    onPlayPause: () -> Unit,
) {
    when (itemState) {
        SurahItemState.NotDownloaded -> SurahActionButton(
            iconRes = R.drawable.ic_download,
            contentDescription = "Download",
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onDownload
        )

        is SurahItemState.Downloading -> {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { itemState.progress },
                    modifier = Modifier.size(40.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                IconButton(
                    onClick = { onCancel(itemState.workId) },
                    modifier = Modifier.size(IconButtonDefaults.smallContainerSize())
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_close),
                        contentDescription = "Cancel",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        SurahItemState.Downloaded -> SurahActionButton(
            iconRes = R.drawable.ic_play,
            contentDescription = "Play",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onPlayPause
        )

        SurahItemState.Playing -> SurahActionButton(
            iconRes = R.drawable.ic_pause,
            contentDescription = "Pause",
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            onClick = onPlayPause
        )

        SurahItemState.Paused -> SurahActionButton(
            iconRes = R.drawable.ic_resume,
            contentDescription = "Resume",
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onPlayPause
        )
    }
}

@Composable
private fun SurahActionButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.background(containerColor, CircleShape)
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = contentDescription,
            tint = contentColor
        )
    }
}

@Composable
private fun ContinueReadingCard(
    lastRead: LastRead,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MawaqitTheme.appShapes.medium,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.continue_reading),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${lastRead.surahName} • Ayah ${lastRead.ayahNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                    )
                }
            }
        }
    }
}
