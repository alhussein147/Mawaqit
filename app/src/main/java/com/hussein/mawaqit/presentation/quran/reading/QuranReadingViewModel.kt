package com.hussein.mawaqit.presentation.quran.reading

import android.util.Log
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hussein.mawaqit.data.RecitationRepository
import com.hussein.mawaqit.data.db.entities.AudioSourceEntity
import com.hussein.mawaqit.data.db.repo.QuranDatabaseRepository
import com.hussein.mawaqit.data.db.repo.TafsirRepository
import com.hussein.mawaqit.domain.models.Ayah
import com.hussein.mawaqit.domain.models.Bookmark
import com.hussein.mawaqit.domain.models.SurahDetail
import com.hussein.mawaqit.infrastructure.connectivity.NetworkObserver
import com.hussein.mawaqit.infrastructure.media.AyahPlayer
import com.hussein.mawaqit.infrastructure.settings.QuranReaderPreferences
import com.hussein.mawaqit.infrastructure.settings.QuranTextAlignment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Stable
sealed interface AyahRecitationState {
    data object Idle : AyahRecitationState
    data object Buffering : AyahRecitationState
    data object Playing : AyahRecitationState
}

@Stable
sealed interface TafsirState {
    data object Idle : TafsirState
    data object Loading : TafsirState
    data class Success(val text: String) : TafsirState
    data class Error(val message: String) : TafsirState
}

@Stable
sealed interface QuranReaderUiState {
    data object Idle : QuranReaderUiState
    data object Loading : QuranReaderUiState
    data class Success(val surah: SurahDetail) : QuranReaderUiState
    data class Error(val message: String) : QuranReaderUiState
}

@Stable
data class QuranReaderScreenState(
    val readerState: QuranReaderUiState = QuranReaderUiState.Idle,
    val fontSize: Float = 18f,
    val textAlignment: QuranTextAlignment = QuranTextAlignment.Center,
    val bookmarks: List<Bookmark> = emptyList(),
    val selectedAyah: Ayah? = null,
    val tafsirState: TafsirState = TafsirState.Idle,
    val recitationState: AyahRecitationState = AyahRecitationState.Idle,
    val playingAyah: Int? = null,
    val selectedReciter: AudioSourceEntity? = null,
    val availableReciters: List<AudioSourceEntity> = emptyList(),
    val isNetworkAvailable: Boolean = true,
)

private data class ReaderPreferencesSnapshot(
    val fontSize: Float,
    val textAlignment: QuranTextAlignment,
    val isNetworkAvailable: Boolean,
)

private data class RecitationSnapshot(
    val recitationState: AyahRecitationState,
    val playingAyah: Int?,
    val selectedReciter: AudioSourceEntity?,
    val availableReciters: List<AudioSourceEntity>,
)

private data class AyahSheetSnapshot(
    val selectedAyah: Ayah?,
    val tafsirState: TafsirState,
)

class QuranReadingViewModel(
    private val recitationRepository: RecitationRepository,
    private val tafsirRepository: TafsirRepository,
    private val quranReaderPreferences: QuranReaderPreferences,
    networkObserver: NetworkObserver,
    private val ayahPlayer: AyahPlayer,
    private val quranDatabaseRepository: QuranDatabaseRepository,
) : ViewModel() {

    private val _readerState = MutableStateFlow<QuranReaderUiState>(QuranReaderUiState.Idle)
    private val _selectedReciter = MutableStateFlow<AudioSourceEntity?>(null)
    private val _tafsirState = MutableStateFlow<TafsirState>(TafsirState.Idle)
    private val _selectedAyah = MutableStateFlow<Ayah?>(null)

    private val availableReciters = recitationRepository.getAyahReciters()
    private val bookmarks = quranDatabaseRepository.getAllBookmarks()

    private val preferencesFlow = combine(
        quranReaderPreferences.fontSizeFlow,
        quranReaderPreferences.quranTextAlignment,
        networkObserver.networkAvailableFlow(),
        ::ReaderPreferencesSnapshot,
    )

    private val recitationFlow = combine(
        ayahPlayer.state,
        ayahPlayer.playingAyah,
        _selectedReciter,
        availableReciters,
        ::RecitationSnapshot,
    )

    private val ayahSheetFlow = combine(
        _selectedAyah,
        _tafsirState,
        ::AyahSheetSnapshot,
    )

    val uiState: StateFlow<QuranReaderScreenState> = combine(
        _readerState,
        bookmarks,
        preferencesFlow,
        recitationFlow,
        ayahSheetFlow,
    ) { readerState, bookmarksList, preferences, recitation, ayahSheet ->
        QuranReaderScreenState(
            readerState = readerState,
            fontSize = preferences.fontSize,
            textAlignment = preferences.textAlignment,
            bookmarks = bookmarksList,
            selectedAyah = ayahSheet.selectedAyah,
            tafsirState = ayahSheet.tafsirState,
            recitationState = recitation.recitationState,
            playingAyah = recitation.playingAyah,
            selectedReciter = recitation.selectedReciter,
            availableReciters = recitation.availableReciters,
            isNetworkAvailable = preferences.isNetworkAvailable,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = QuranReaderScreenState(),
    )

    private var loadedSurahIndex = UNLOADED_SURAH_INDEX

    init {
        selectDefaultReciterIfNeeded()
    }

    private fun selectDefaultReciterIfNeeded() {
        viewModelScope.launch {
            val reciters = availableReciters.first { it.isNotEmpty() }
            if (_selectedReciter.value == null) {
                _selectedReciter.value = reciters.firstOrNull {
                    it.name.contains(DEFAULT_RECITER_KEYWORD)
                } ?: reciters.firstOrNull()
            }
        }
    }

    fun loadSurah(index: Int) {
        if ((loadedSurahIndex == index) && (_readerState.value is QuranReaderUiState.Success)) {
            return
        }

        viewModelScope.launch {
            _readerState.value = QuranReaderUiState.Loading
            try {
                val surah = quranDatabaseRepository.loadSurah(index)
                loadedSurahIndex = index
                _readerState.value = QuranReaderUiState.Success(surah)
                quranReaderPreferences.setLastReadSurah(index)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _readerState.value = QuranReaderUiState.Error("Failed to load surah: ${e.message}")
            }
        }
    }

    fun toggleBookmark(surahNumber: Int, ayahNumber: Int, surahName: String) {
        viewModelScope.launch {
            quranDatabaseRepository.toggleBookmark(
                surahName = surahName,
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
            )
        }
    }

    fun playAyah(surahNumber: Int, ayahNumber: Int) {
        val reciter = _selectedReciter.value ?: return
        val url = recitationRepository.ayahUrl(reciter, surahNumber, ayahNumber)
        if (url == null) {
            Log.e(TAG, "playAyah: URL is null for reciter ${reciter.name}")
            return
        }
        Log.d(TAG, "playAyah: $url")
        ayahPlayer.play(
            url = url,
            ayahNumber = ayahNumber,
        )
        updateLastRead(surahNumber, ayahNumber)
    }

    fun stopAyah() {
        ayahPlayer.stop()
    }

    fun selectReciter(reciter: AudioSourceEntity) {
        stopAyah()
        _selectedReciter.value = reciter
    }

    fun fetchTafsir(surahIndex: Int, ayah: Ayah) {
        viewModelScope.launch {
            _tafsirState.value = TafsirState.Loading
            val sourceId = tafsirRepository.selectedTafsirSourceId.first() ?: DEFAULT_TAFSIR_SOURCE
            val tafsir = tafsirRepository.fetchTafsirForAyah(sourceId, surahIndex, ayah.numberInSurah)
            _tafsirState.value = if (tafsir != null) {
                TafsirState.Success(tafsir.text)
            } else {
                TafsirState.Error("Failed to fetch tafsir")
            }
        }
    }

    fun selectAyah(ayah: Ayah) {
        _selectedAyah.value = ayah
        _tafsirState.value = TafsirState.Idle
        updateLastRead(loadedSurahIndex, ayah.numberInSurah)
    }

    fun updateLastRead(surahIndex: Int, ayahIndex: Int) {
        viewModelScope.launch {
            quranReaderPreferences.setLastRead(surahIndex, ayahIndex)
            Log.d(TAG, "saved last read ayah: $ayahIndex surah: $surahIndex")
        }
    }

    fun dismissTafsir() {
        _tafsirState.value = TafsirState.Idle
        _selectedAyah.value = null
    }

    override fun onCleared() {
        ayahPlayer.release()
    }

    private companion object {
        const val TAG = "QuranReadingViewModel"
        const val DEFAULT_TAFSIR_SOURCE = "mukhtasar"
        const val DEFAULT_RECITER_KEYWORD = "ياسر"
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val UNLOADED_SURAH_INDEX = -1
    }
}
