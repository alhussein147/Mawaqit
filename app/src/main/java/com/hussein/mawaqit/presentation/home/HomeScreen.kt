package com.hussein.mawaqit.presentation.home

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hussein.mawaqit.R
import com.hussein.mawaqit.presentation.home.components.AyahOfTheDayCard
import com.hussein.mawaqit.presentation.home.components.CountdownBadge
import com.hussein.mawaqit.presentation.home.components.HomeHeaderSection
import com.hussein.mawaqit.presentation.home.components.HomeQuickActionsSection
import com.hussein.mawaqit.presentation.home.components.NoLocationContent
import com.hussein.mawaqit.presentation.home.components.TodayPrayersSection
import com.hussein.mawaqit.presentation.shared.ErrorContent
import com.hussein.mawaqit.presentation.shared.LoadingContent
import com.hussein.mawaqit.presentation.shared.RootScreenWrapper
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import kotlin.time.Duration.Companion.minutes

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onNavigateToAzkar: () -> Unit = {},
    onNavigateToRadio: () -> Unit = {},
    onNavigateToReader: (surahIndex: Int, ayahIndex: Int) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToQiblah: () -> Unit = {},
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.refreshEvents.collect { result ->
            val message = when (result) {
                is RefreshLocationResult.Success ->
                    resources.getString(R.string.location_set_to, result.cityName)

                is RefreshLocationResult.Error ->
                    result.message ?: resources.getString(R.string.unknown_error)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(viewModel) {
        while (true) {
            viewModel.tick()
            delay(1.minutes)
        }
    }

    val screenState = when {
        state.isLoading -> HomeScreenState.Loading
        state.error == HomeError.LocationNotSet -> HomeScreenState.NoLocation
        state.error != null -> HomeScreenState.Error(state.error!!)
        else -> HomeScreenState.Content
    }

    RootScreenWrapper(
        modifier = Modifier.systemBarsPadding(),
        content = {
            AnimatedContent(
            targetState = screenState,
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
            transitionSpec = {
                val enter = fadeIn(
                    animationSpec = tween(
                        durationMillis = HOME_STATE_ENTER_DURATION,
                        easing = HomeStateEnterEasing,
                    ),
                ) + scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(
                        durationMillis = HOME_STATE_ENTER_DURATION,
                        easing = HomeStateEnterEasing,
                    ),
                    transformOrigin = TransformOrigin.Center,
                )
                val exit = fadeOut(
                    animationSpec = tween(
                        durationMillis = HOME_STATE_EXIT_DURATION,
                        easing = HomeStateExitEasing,
                    ),
                ) + scaleOut(
                    targetScale = 0.96f,
                    animationSpec = tween(
                        durationMillis = HOME_STATE_EXIT_DURATION,
                        easing = HomeStateExitEasing,
                    ),
                    transformOrigin = TransformOrigin.Center,
                )
                enter togetherWith exit using SizeTransform(clip = false)
            },
            label = "HomeScreenStateTransition",
        ) { targetState ->
            when (targetState) {
                HomeScreenState.Loading -> LoadingContent(
                    modifier = Modifier.fillMaxSize(),
                    backgroundColor = Color.Transparent,
                )

                HomeScreenState.NoLocation -> NoLocationContent(
                    modifier = Modifier.fillMaxSize(),
                    onNavigateToSettings = onNavigateToSettings,
                )

                is HomeScreenState.Error -> ErrorContent(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.prayer_calculation_error),
                )

                HomeScreenState.Content -> HomeScreenContent(
                    modifier = modifier,
                    state = state,
                    countdownBadge = {
                        val countdown by viewModel.countdown.collectAsStateWithLifecycle()
                        CountdownBadge(countdown = countdown)
                    },
                    onNavigateToAzkar = onNavigateToAzkar,
                    onNavigateToRadio = onNavigateToRadio,
                    onNavigateToReader = onNavigateToReader,
                    onNavigateToQiblah = onNavigateToQiblah,
                    onRefresh = viewModel::refreshLocation,
                )
            }
        }
        },
    )
}

@Composable
private fun HomeScreenContent(
    state: HomeUiState,
    countdownBadge: @Composable () -> Unit,
    onNavigateToAzkar: () -> Unit,
    onNavigateToRadio: () -> Unit,
    onNavigateToQiblah: () -> Unit,
    onRefresh: () -> Unit,
    onNavigateToReader: (surahIndex: Int, ayahIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(
        modifier = Modifier.fillMaxSize(),
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
    ) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                HomeHeaderSection(
                    cityName = state.cityName,
                    nextPrayer = state.nextPrayer,
                    countdownBadge = countdownBadge,
                )
            }
            item(key = "prayers") {
                TodayPrayersSection(
                    prayers = state.prayers,
                    hijriDate = state.hijriDate,
                )
            }
            item(key = "quick_actions") {
                HomeQuickActionsSection(
                    onNavigateToAzkar = onNavigateToAzkar,
                    onNavigateToRadio = onNavigateToRadio,
                    onNavigateToQiblah = onNavigateToQiblah,
                )
            }
            item(key = "ayah_of_the_day") {
                AnimatedVisibility(
                    visible = state.ayahOfTheDay != null,
                    enter = fadeIn(
                        animationSpec = tween(
                            durationMillis = HOME_STATE_ENTER_DURATION,
                            easing = HomeStateEnterEasing,
                        ),
                    ) + expandVertically(
                        animationSpec = tween(
                            durationMillis = HOME_STATE_ENTER_DURATION,
                            easing = HomeStateEnterEasing,
                        ),
                    ) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = tween(
                            durationMillis = HOME_STATE_ENTER_DURATION,
                            easing = HomeStateEnterEasing,
                        ),
                        transformOrigin = TransformOrigin.Center,
                    ),
                ) {
                    state.ayahOfTheDay?.let { ayah ->
                        AyahOfTheDayCard(
                            ayah = ayah,
                            onClick = onNavigateToReader,
                        )
                    }
                }
            }
        }
    }
}

private val HomeStateEnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val HomeStateExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val HOME_STATE_ENTER_DURATION = 360
private const val HOME_STATE_EXIT_DURATION = 180

private sealed interface HomeScreenState {
    data object Loading : HomeScreenState
    data object NoLocation : HomeScreenState
    data class Error(val error: HomeError) : HomeScreenState
    data object Content : HomeScreenState
}
