package com.hussein.mawaqit.presentation.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.batoulapps.adhan2.CalculationMethod
import com.hussein.core.LocationRepository
import com.hussein.core.PrayerTimeCalculator
import com.hussein.core.models.UserLocation
import com.hussein.core.utils.HijriDateCalculator
import com.hussein.mawaqit.data.db.repo.QuranDatabaseRepository
import com.hussein.mawaqit.domain.location.RefreshLocationUseCase
import com.hussein.mawaqit.domain.models.AyahOfTheDay
import com.hussein.mawaqit.infrastructure.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import com.hussein.core.models.Prayer as AppPrayer

sealed interface HomeError {
    data object LocationNotSet : HomeError
    data object PrayerCalculationFailed : HomeError
}

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val error: HomeError? = null,
    val cityName: String = "",
    val prayers: List<PrayerUiModel> = emptyList(),
    val nextPrayer: PrayerUiModel? = null,
    val hijriDate: String = "",
    val ayahOfTheDay: AyahOfTheDay? = null,
    val isRefreshing: Boolean = false,
)

sealed interface RefreshLocationResult {
    data class Success(val cityName: String) : RefreshLocationResult
    data class Error(val message: String?) : RefreshLocationResult
}

@Immutable
@OptIn(ExperimentalTime::class)
data class PrayerUiModel(
    val name: String,
    val time: Instant,
    val status: PrayerStatus,
)

@Immutable
data class CountdownTime(val hours: Long, val minutes: Long) {
    override fun toString(): String =
        if (hours > 0) String.format(Locale.getDefault(), "%d H %02d Min", hours, minutes)
        else String.format(Locale.getDefault(), "%d Min", minutes)
}

enum class PrayerStatus { PASSED, CURRENT, UPCOMING }

@OptIn(ExperimentalTime::class)
class HomeViewModel(
    private val locationRepo: LocationRepository,
    private val settingsRepository: SettingsRepository,
    private val quranDatabaseRepository: QuranDatabaseRepository,
    private val refreshLocationUseCase: RefreshLocationUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _countdown = MutableStateFlow<CountdownTime?>(null)
    val countdown: StateFlow<CountdownTime?> = _countdown.asStateFlow()

    private val _refreshEvents = Channel<RefreshLocationResult>(Channel.BUFFERED)
    val refreshEvents: Flow<RefreshLocationResult> = _refreshEvents.receiveAsFlow()

    private var rawPrayers: List<AppPrayer> = emptyList()
    private var lastKnownDate: LocalDate? = null

    private val reloadTrigger = MutableSharedFlow<Unit>(replay = 1).also {
        it.tryEmit(Unit)
    }

    init {
        observePrayerSchedule()
        loadAyahOfTheDay()
    }

    private fun observePrayerSchedule() {
        viewModelScope.launch {
            combine(
                locationRepo.locationFlow,
                settingsRepository.settingsFlow,
                reloadTrigger,
            ) { location, settings, _ ->
                location to settings.calculationMethod
            }.collectLatest { (location, method) ->
                loadPrayers(location, method)
            }
        }
    }

    private fun loadAyahOfTheDay() {
        viewModelScope.launch {
            try {
                val ayah = quranDatabaseRepository.getAyahOfTheDay()
                _uiState.update { it.copy(ayahOfTheDay = ayah) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep ayahOfTheDay null so the card stays hidden gracefully.
            }
        }
    }

    private fun loadPrayers(location: UserLocation?, calculationMethod: CalculationMethod) {
        if (location == null) {
            rawPrayers = emptyList()
            lastKnownDate = null
            _countdown.value = null
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = HomeError.LocationNotSet,
                    cityName = "",
                    prayers = emptyList(),
                    nextPrayer = null,
                    hijriDate = "",
                )
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, error = null) }

        try {
            val now = Clock.System.now()
            val schedule = PrayerTimeCalculator.calculate(
                latitude = location.latitude,
                longitude = location.longitude,
                instant = now,
                method = calculationMethod,
            )
            lastKnownDate = now.toLocalDateTime(TimeZone.currentSystemDefault()).date
            rawPrayers = schedule.prayers

            val hijriDate = HijriDateCalculator.toHijriDateString(now, calculationMethod)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    cityName = location.cityName,
                    hijriDate = hijriDate,
                )
            }
            tick(now)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            rawPrayers = emptyList()
            _countdown.value = null
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = HomeError.PrayerCalculationFailed,
                )
            }
        }
    }

    fun tick(now: Instant = Clock.System.now()) {
        val today = now.toLocalDateTime(TimeZone.currentSystemDefault()).date

        if (lastKnownDate != null && today != lastKnownDate) {
            lastKnownDate = today
            reloadTrigger.tryEmit(Unit)
            return
        }

        if (rawPrayers.isEmpty()) return

        val classified = classifyPrayers(rawPrayers, now)
        val next = classified.firstOrNull { it.status == PrayerStatus.UPCOMING }
            ?: classified.firstOrNull { it.status == PrayerStatus.CURRENT }

        _uiState.update { current ->
            if (classified == current.prayers && next == current.nextPrayer) {
                current
            } else {
                current.copy(prayers = classified, nextPrayer = next)
            }
        }

        _countdown.value = next
            ?.takeIf { it.status == PrayerStatus.UPCOMING }
            ?.let { buildCountdown(it.time, now) }
    }

    private fun classifyPrayers(
        prayers: List<AppPrayer>,
        now: Instant,
    ): List<PrayerUiModel> {
        val currentIndex = prayers.indexOfLast { it.time <= now }
        return prayers.mapIndexed { index, prayer ->
            val status = when {
                index < currentIndex -> PrayerStatus.PASSED
                index == currentIndex -> PrayerStatus.CURRENT
                else -> PrayerStatus.UPCOMING
            }
            PrayerUiModel(name = prayer.name, time = prayer.time, status = status)
        }
    }

    private fun buildCountdown(target: Instant, now: Instant): CountdownTime {
        val diff = (target - now).coerceAtLeast(Duration.ZERO)
        val totalSeconds = diff.inWholeSeconds
        return CountdownTime(
            hours = totalSeconds / 3600,
            minutes = (totalSeconds % 3600) / 60,
        )
    }

    fun refreshLocation() {
        if (_uiState.value.isRefreshing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                val result = refreshLocationUseCase.execute(fallbackToIp = false)
                val event = result.fold(
                    onSuccess = { location -> RefreshLocationResult.Success(location.cityName) },
                    onFailure = { error -> RefreshLocationResult.Error(error.message) },
                )
                _refreshEvents.send(event)
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }
}
