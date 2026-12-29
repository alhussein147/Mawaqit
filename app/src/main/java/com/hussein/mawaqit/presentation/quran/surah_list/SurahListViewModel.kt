package com.hussein.mawaqit.presentation.quran.surah_list

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.hussein.mawaqit.data.db.entities.TafsirSourceEntity
import com.hussein.mawaqit.data.db.repo.QuranDatabaseRepository
import com.hussein.mawaqit.data.db.repo.TafsirRepository
import com.hussein.mawaqit.domain.models.Surah
import com.hussein.mawaqit.infrastructure.settings.QuranReaderPreferences
import com.hussein.mawaqit.infrastructure.workers.population_workers.GenericPopulationWorker
import com.hussein.mawaqit.presentation.shared.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LastRead(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahName: String
)

@Stable
data class SurahListUiState(
    val isLoading: Boolean = true,
    val surahs: List<Surah> = emptyList(),
    val lastRead: LastRead? = null,
    val syncStatus: SyncStatus = SyncStatus(),
    val availableTafsirSources: List<TafsirSourceEntity> = emptyList(),
    val selectedTafsirSource: TafsirSourceEntity? = null,
    val quranLanguages: List<String> = listOf("Arabic"), // Hardcoded for now
    val selectedQuranLanguage: String = "Arabic"
)

class SurahListViewModel(
    quranDatabaseRepository: QuranDatabaseRepository,
    private val tafsirRepository: TafsirRepository,
    quranReaderPreferences: QuranReaderPreferences,
    private val workerManager: WorkManager
) : ViewModel() {

    private val _isLoading = MutableStateFlow(true)
    private val _syncStatus = MutableStateFlow(SyncStatus())
    private val _availableTafsirSources = MutableStateFlow<List<TafsirSourceEntity>>(emptyList())
    private val _selectedTafsirSource = MutableStateFlow<TafsirSourceEntity?>(null)

    private val surahsFlow: Flow<List<Surah>> = quranDatabaseRepository.getAllSurahs()
        .onEach { _isLoading.value = false }

    private val lastReadFlow: Flow<LastRead?> = combine(
        surahsFlow,
        quranReaderPreferences.lastReadSurah,
        quranReaderPreferences.lastReadAyah
    ) { surahs, lastSurahNumber, lastAyahNumber ->
        if (lastSurahNumber == null || lastAyahNumber == null) return@combine null
        surahs.find { it.number == lastSurahNumber }?.let { surah ->
            LastRead(lastSurahNumber, lastAyahNumber, surah.nameTransliterated)
        }
    }

    private val tafsirSelectionFlow: Flow<Pair<List<TafsirSourceEntity>, TafsirSourceEntity?>> =
        combine(_availableTafsirSources, _selectedTafsirSource, ::Pair)

    val uiState: StateFlow<SurahListUiState> = combine(
        _isLoading,
        surahsFlow,
        lastReadFlow,
        _syncStatus,
        tafsirSelectionFlow
    ) { isLoading, surahs, lastRead, syncStatus, (availableSources, selectedSource) ->
        SurahListUiState(
            isLoading = isLoading,
            surahs = surahs,
            lastRead = lastRead,
            syncStatus = syncStatus,
            availableTafsirSources = availableSources,
            selectedTafsirSource = selectedSource
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SurahListUiState()
    )

    init {
        observeSyncProgress()
        observeTafsirSources()
        observeSelectedTafsirSource()
    }

    fun selectTafsirSource(source: TafsirSourceEntity) {
        _selectedTafsirSource.value = source
        viewModelScope.launch {
            tafsirRepository.setSelectedTafsirSourceId(source.id)
        }
    }

    fun syncQuranData() {
        viewModelScope.launch {
            _syncStatus.update { it.copy(isSyncing = true, error = null, progress = 0f) }

            val sourceId = tafsirRepository.selectedTafsirSourceId.first()
            val quranRequest = buildSyncWorkRequest(QURAN_SYNC_TAG, STRATEGY_QURAN)
            val tafsirRequest = buildSyncWorkRequest(TAFSIR_SYNC_TAG, STRATEGY_TAFSIR, sourceId)
            val audioSourceRequest = buildSyncWorkRequest(AUDIO_SOURCE_SYNC_TAG, STRATEGY_AUDIO_SOURCE)

            workerManager.beginUniqueWork(
                QURAN_TAFSIR_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                quranRequest
            ).then(tafsirRequest)
                .then(audioSourceRequest)
                .enqueue()
        }
    }

    fun syncAudioSources() {
        val audioSourceRequest = buildSyncWorkRequest(AUDIO_SOURCE_SYNC_TAG, STRATEGY_AUDIO_SOURCE)

        workerManager.enqueueUniqueWork(
            AUDIO_SOURCE_SYNC_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            audioSourceRequest
        )
    }

    private fun observeTafsirSources() {
        viewModelScope.launch {
            tafsirRepository.getAvailableTafsirSources().collect { entities ->
                if (entities.isEmpty()) {
                    tafsirRepository.syncTafsirSources()
                } else {
                    _availableTafsirSources.value = entities
                    _selectedTafsirSource.value = entities.find { it.isActive }
                }
            }
        }
    }

    private fun observeSelectedTafsirSource() {
        viewModelScope.launch {
            tafsirRepository.selectedTafsirSourceId.collect { id ->
                _selectedTafsirSource.value = _availableTafsirSources.value.find { it.id == id }
            }
        }
    }

    private fun observeSyncProgress() {
        viewModelScope.launch {
            workerManager.getWorkInfosForUniqueWorkFlow(QURAN_TAFSIR_WORK_NAME)
                .collect { infos ->
                    if (infos.isEmpty()) return@collect
                    val newStatus = mapWorkInfosToSyncStatus(infos) ?: return@collect
                    _syncStatus.value = newStatus
                }
        }
    }

    private fun mapWorkInfosToSyncStatus(infos: List<WorkInfo>): SyncStatus? {
        val isAnyActive = infos.any {
            it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
        }
        if (isAnyActive) {
            return SyncStatus(
                isSyncing = true,
                progress = calculateSyncProgress(infos),
                error = null
            )
        }

        val failedInfo = infos.find {
            it.state == WorkInfo.State.FAILED || it.state == WorkInfo.State.CANCELLED
        }
        if (failedInfo != null) {
            val error = failedInfo.outputData.getString(KEY_ERROR)
                ?: failedInfo.progress.getString(KEY_ERROR)
                ?: DEFAULT_SYNC_ERROR
            return SyncStatus(isSyncing = false, error = error)
        }

        if (infos.all { it.state == WorkInfo.State.SUCCEEDED }) {
            return SyncStatus(isSyncing = false, progress = 1f, error = null)
        }

        return null
    }

    private fun calculateSyncProgress(infos: List<WorkInfo>): Float =
        SYNC_TAGS.fold(0f) { total, tag ->
            val info = infos.find { tag in it.tags } ?: return@fold total
            val stepProgress = if (info.state == WorkInfo.State.SUCCEEDED) {
                1f
            } else {
                info.progress.getFloat(GenericPopulationWorker.KEY_PROGRESS, 0f)
            }
            total + stepProgress / SYNC_TAGS.size
        }.coerceIn(0f, 1f)

    private fun buildSyncWorkRequest(
        tag: String,
        strategyName: String,
        sourceId: String? = null
    ): OneTimeWorkRequest {
        val inputData = if (sourceId != null) {
            workDataOf(
                GenericPopulationWorker.KEY_STRATEGY_NAME to strategyName,
                GenericPopulationWorker.KEY_SOURCE_ID to sourceId
            )
        } else {
            workDataOf(GenericPopulationWorker.KEY_STRATEGY_NAME to strategyName)
        }

        return OneTimeWorkRequestBuilder<GenericPopulationWorker>()
            .addTag(tag)
            .setInputData(inputData)
            .build()
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val QURAN_TAFSIR_WORK_NAME = "quran_tafsir_population"
        private const val AUDIO_SOURCE_SYNC_WORK_NAME = "audio_source_population_sync"
        private const val QURAN_SYNC_TAG = "quran_sync"
        private const val TAFSIR_SYNC_TAG = "tafsir_sync"
        private const val AUDIO_SOURCE_SYNC_TAG = "audio_source_sync"
        private const val STRATEGY_QURAN = "Quran"
        private const val STRATEGY_TAFSIR = "Tafsir"
        private const val STRATEGY_AUDIO_SOURCE = "AudioSource"
        private const val KEY_ERROR = "error"
        private const val DEFAULT_SYNC_ERROR =
            "Failed to download Quran data. Please check your network connection and try again."

        private val SYNC_TAGS = listOf(QURAN_SYNC_TAG, TAFSIR_SYNC_TAG, AUDIO_SOURCE_SYNC_TAG)
    }
}
