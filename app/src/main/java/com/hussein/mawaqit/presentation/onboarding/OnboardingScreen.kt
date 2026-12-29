package com.hussein.mawaqit.presentation.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hussein.mawaqit.presentation.onboarding.components.OnboardingActions
import com.hussein.mawaqit.presentation.onboarding.components.OnboardingPage
import com.hussein.mawaqit.presentation.onboarding.components.StepIndicator
import com.hussein.mawaqit.presentation.onboarding.components.pages.DonePage
import com.hussein.mawaqit.presentation.onboarding.components.pages.OptionsPage
import com.hussein.mawaqit.presentation.onboarding.components.pages.PermissionsPage
import com.hussein.mawaqit.presentation.onboarding.components.pages.WelcomePage
import com.hussein.mawaqit.presentation.shared.RootScreenWrapper
import com.hussein.mawaqit.presentation.util.arePermissionsPermanentlyDenied
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pages = OnboardingPage.entries
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.page) {
        if (pagerState.currentPage != state.page.ordinal) {
            pagerState.animateScrollToPage(state.page.ordinal)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val settledPage = pages[pagerState.settledPage]
        if (settledPage != state.page) {
            viewModel.onPageSwiped(settledPage)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionStatuses(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionCallbacks = rememberOnboardingPermissionCallbacks(
        context = context,
        viewModel = viewModel
    )

    RootScreenWrapper(
        modifier = Modifier
            .padding(16.dp)
            .navigationBarsPadding(),
        topAppBar = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                StepIndicator(
                    pagerState = pagerState,
                    pageCount = pages.size,
                    modifier = Modifier.statusBarsPadding()
                )
            }
        },
        bottomBar = {
            OnboardingActions(
                page = state.page,
                onPrimaryClick = {
                    if (state.page == OnboardingPage.DONE) {
                        viewModel.onOnboardingComplete()
                        onFinished()
                    } else {
                        viewModel.onNextPage()
                    }
                },
                onBackClick = viewModel::onPreviousPage,
                primaryButtonEnabled = state.isPrimaryActionEnabled,
                showBackButton = state.canGoBack
            )
        },
        content = {
            BackHandler(
                enabled = state.canGoBack,
                onBack = viewModel::onPreviousPage
            )

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = state.canNavigate,
                modifier = Modifier.fillMaxSize(),
                key = { pages[it].name },
                contentPadding = PaddingValues(0.dp)
            ) { pageIndex ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    when (pages[pageIndex]) {
                        OnboardingPage.WELCOME -> WelcomePage()
                        OnboardingPage.PERMISSIONS -> PermissionsPage(
                            locationState = state.locationPermissionState,
                            notificationState = state.notificationPermissionState,
                            exactAlarmState = state.exactAlarmPermissionState,
                            batteryOptimizationState = state.batteryOptimizationState,
                            onLocationClick = permissionCallbacks.onRequestLocation,
                            onNotificationClick = permissionCallbacks.onRequestNotification,
                            onExactAlarmClick = permissionCallbacks.onRequestExactAlarm,
                            onBatteryClick = permissionCallbacks.onRequestBatteryOptimization,
                            isLoadingLocation = state.isLoadingLocation
                        )
                        OnboardingPage.OPTIONS -> OptionsPage(
                            settings = state.settings,
                            onCalculationMethodChanged = viewModel::onCalculationMethodChanged,
                            onNotificationSoundChanged = viewModel::onNotificationSoundChanged,
                            onAppThemeChanged = viewModel::onAppThemeChanged
                        )
                        OnboardingPage.DONE -> DonePage()
                    }
                }
            }
        }
    )
}

private class OnboardingPermissionCallbacks(
    val onRequestLocation: () -> Unit,
    val onRequestNotification: () -> Unit,
    val onRequestExactAlarm: () -> Unit,
    val onRequestBatteryOptimization: () -> Unit
)

@Composable
private fun rememberOnboardingPermissionCallbacks(
    context: Context,
    viewModel: OnboardingViewModel
): OnboardingPermissionCallbacks {
    val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val permanentlyDenied = !granted &&
                context.arePermissionsPermanentlyDenied(*locationPermissions)
        viewModel.onLocationPermissionResult(granted, permanentlyDenied)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val permanentlyDenied = !granted &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.arePermissionsPermanentlyDenied(Manifest.permission.POST_NOTIFICATIONS)
        viewModel.onNotificationPermissionResult(granted, permanentlyDenied)
    }

    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.onExactAlarmResult(context) }

    val batteryOptLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.onBatteryOptimizationResult(context) }

    return OnboardingPermissionCallbacks(
        onRequestLocation = { locationLauncher.launch(locationPermissions) },
        onRequestNotification = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.onNotificationPermissionResult(granted = true)
            }
        },
        onRequestExactAlarm = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                exactAlarmLauncher.launch(
                    context.packageSettingsIntent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                )
            }
        },
        onRequestBatteryOptimization = {
            batteryOptLauncher.launch(
                context.packageSettingsIntent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            )
        }
    )
}

private fun Context.packageSettingsIntent(action: String): Intent =
    Intent(action).apply {
        data = "package:$packageName".toUri()
    }
