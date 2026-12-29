package com.hussein.mawaqit.presentation.onboarding

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.batoulapps.adhan2.CalculationMethod
import com.hussein.core.LocationRepository
import com.hussein.core.models.UserLocation
import com.hussein.mawaqit.domain.location.RefreshLocationUseCase
import com.hussein.mawaqit.infrastructure.connectivity.NetworkObserver
import com.hussein.mawaqit.infrastructure.settings.AppSettings
import com.hussein.mawaqit.infrastructure.settings.AppTheme
import com.hussein.mawaqit.infrastructure.settings.NotificationSound
import com.hussein.mawaqit.infrastructure.settings.SettingsRepository
import com.hussein.mawaqit.infrastructure.workers.prayer.PrayerSchedulerManager
import com.hussein.mawaqit.presentation.onboarding.components.OnboardingPage
import com.hussein.mawaqit.presentation.onboarding.components.PermissionState
import com.hussein.mawaqit.presentation.util.canScheduleExactAlarms
import com.hussein.mawaqit.presentation.util.hasLocationPermission
import com.hussein.mawaqit.presentation.util.hasNotificationPermission
import com.hussein.mawaqit.presentation.util.isIgnoringBatteryOptimizations
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val page: OnboardingPage = OnboardingPage.WELCOME,
    val isLoadingLocation: Boolean = false,
    val userLocation: UserLocation? = null,
    val errorMessage: String? = null,
    val locationPermissionState: PermissionState = PermissionState.NOT_REQUESTED,
    val notificationPermissionState: PermissionState = PermissionState.NOT_REQUESTED,
    val exactAlarmPermissionState: PermissionState = PermissionState.NOT_REQUESTED,
    val batteryOptimizationState: PermissionState = PermissionState.NOT_REQUESTED,
    val isOffline: Boolean = false,
    val settings: AppSettings? = null
) {
    val canNavigate: Boolean get() = !isLoadingLocation && settings != null
    val canGoBack: Boolean get() = page.previous() != null && canNavigate
    val isPrimaryActionEnabled: Boolean get() = !isLoadingLocation && !isOffline
}

class OnboardingViewModel(
    private val locationRepo: LocationRepository,
    private val settingsRepository: SettingsRepository,
    private val prayerSchedulerManager: PrayerSchedulerManager,
    private val networkObserver: NetworkObserver,
    private val refreshLocationUseCase: RefreshLocationUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        observeNetwork()
        observeSettings()
    }

    private fun observeNetwork() {
        viewModelScope.launch {
            networkObserver.networkAvailableFlow().collect { isAvailable ->
                _uiState.update { it.copy(isOffline = !isAvailable) }
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun refreshPermissionStatuses(context: Context) {
        val locationGranted = context.hasLocationPermission()
        val notificationGranted = context.hasNotificationPermission()
        val exactAlarmGranted = context.canScheduleExactAlarms()
        val batteryIgnored = context.isIgnoringBatteryOptimizations()

        _uiState.update { state ->
            state.copy(
                locationPermissionState = state.locationPermissionState.resolve(locationGranted),
                notificationPermissionState = state.notificationPermissionState.resolve(notificationGranted),
                exactAlarmPermissionState = state.exactAlarmPermissionState.resolve(exactAlarmGranted),
                batteryOptimizationState = state.batteryOptimizationState.resolve(batteryIgnored)
            )
        }
    }

    fun onNextPage() {
        _uiState.value.page.next()?.let(::navigateTo)
    }

    fun onPreviousPage() {
        _uiState.value.page.previous()?.let(::navigateTo)
    }

    fun onPageSwiped(page: OnboardingPage) {
        navigateTo(page)
    }

    fun onLocationPermissionResult(granted: Boolean, permanentlyDenied: Boolean = false) {
        val newState = PermissionState.fromResult(granted, permanentlyDenied)
        val errorMessage = when (newState) {
            PermissionState.GRANTED -> null
            PermissionState.PERMANENTLY_DENIED ->
                "Location permanently denied. Please enable it in Settings."
            else -> "Location denied. You can update this in Settings later."
        }
        _uiState.update {
            it.copy(
                locationPermissionState = newState,
                errorMessage = errorMessage
            )
        }
        if (granted) {
            fetchLocation()
        }
    }

    fun onNotificationPermissionResult(granted: Boolean, permanentlyDenied: Boolean = false) {
        _uiState.update {
            it.copy(
                notificationPermissionState = PermissionState.fromResult(granted, permanentlyDenied)
            )
        }
    }

    fun onExactAlarmResult(context: Context) {
        val isGranted = context.canScheduleExactAlarms()
        _uiState.update {
            it.copy(exactAlarmPermissionState = PermissionState.fromResult(isGranted))
        }
    }

    fun onBatteryOptimizationResult(context: Context) {
        val isIgnored = context.isIgnoringBatteryOptimizations()
        _uiState.update {
            it.copy(batteryOptimizationState = PermissionState.fromResult(isIgnored))
        }
    }

    fun onCalculationMethodChanged(method: CalculationMethod) {
        viewModelScope.launch {
            settingsRepository.setCalculationMethod(method)
            prayerSchedulerManager.enqueueImmediate()
        }
    }

    fun onNotificationSoundChanged(sound: NotificationSound) {
        viewModelScope.launch {
            settingsRepository.setNotificationSound(sound)
        }
    }

    fun onAppThemeChanged(theme: AppTheme) {
        viewModelScope.launch {
            settingsRepository.setAppTheme(theme)
        }
    }

    fun onOnboardingComplete() {
        prayerSchedulerManager.enqueueImmediate()
        viewModelScope.launch {
            settingsRepository.setOnboardingDone()
        }
    }

    private fun navigateTo(page: OnboardingPage) {
        _uiState.update { it.copy(page = page) }
        if (page == OnboardingPage.DONE) {
            checkAndFetchLocationIfMissing()
        }
    }

    private fun checkAndFetchLocationIfMissing() {
        viewModelScope.launch {
            val hasLocation = locationRepo.hasLocation()
            if (!hasLocation && !_uiState.value.isOffline) {
                Log.d(TAG, "Location missing on Done page, attempting auto-fetch via IP...")
                fetchLocation()
            }
        }
    }

    private fun fetchLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLocation = true, errorMessage = null) }
            val result = refreshLocationUseCase.execute(fallbackToIp = true)
            _uiState.update { state ->
                result.fold(
                    onSuccess = { location ->
                        state.copy(
                            isLoadingLocation = false,
                            userLocation = location
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            isLoadingLocation = false,
                            errorMessage = error.message
                        )
                    }
                )
            }
        }
    }

    companion object {
        private const val TAG = "OnboardingViewModel"
    }
}
