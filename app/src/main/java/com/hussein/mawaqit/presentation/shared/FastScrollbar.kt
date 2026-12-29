package com.hussein.mawaqit.presentation.shared

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private object ScrollbarDefaults {
    val IdleWidth = 6.dp
    val DraggingWidth = 10.dp
    val MinThumbHeight = 44.dp
    val TrackPaddingEnd = 4.dp
    val TrackPaddingVertical = 8.dp
    val BadgeOffsetX = (-24).dp
    val BadgeHalfHeight = 20.dp
    val BadgeCornerRadius = 12.dp
    val BadgePaddingHorizontal = 12.dp
    val BadgePaddingVertical = 6.dp
    val BadgeTonalElevation = 6.dp
    val BadgeShadowElevation = 4.dp

    val AutoHideDelay = 1500.milliseconds
    const val FADE_DURATION_MS = 300
    const val WIDTH_ANIMATION_DURATION_MS = 150

    const val MIN_HEIGHT_FRACTION = 0.08f
    const val MAX_HEIGHT_FRACTION = 0.4f
    const val TRACK_ALPHA = 0.08f
    const val IDLE_THUMB_ALPHA = 0.7f
    const val INVISIBLE_ALPHA_THRESHOLD = 0.01f
}

@Immutable
private data class ScrollbarMetrics(
    val totalItems: Int,
    val firstVisibleIndex: Int,
    val scrollFraction: Float,
    val heightFraction: Float,
)

/**
 * A wrapper layout for any screen containing a list.
 * Overlays a fast scrollbar handle on top of [content].
 *
 * @param lazyListState The state of the LazyColumn inside [content].
 * @param modifier Modifier for the layout wrapper.
 * @param enabled Whether the scrollbar is active.
 * @param minItemsThreshold Minimum number of items required before showing the scrollbar.
 * @param indicatorText Optional lambda returning text to display in a floating indicator while dragging.
 * @param content The screen / list content.
 */
@Composable
fun FastScrollableLayout(
    lazyListState: LazyListState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minItemsThreshold: Int = 5,
    indicatorText: ((index: Int) -> String?)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        content()

        if (enabled) {
            FastScrollbar(
                state = lazyListState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(
                        end = ScrollbarDefaults.TrackPaddingEnd,
                        top = ScrollbarDefaults.TrackPaddingVertical,
                        bottom = ScrollbarDefaults.TrackPaddingVertical,
                    ),
                minItemsThreshold = minItemsThreshold,
                indicatorText = indicatorText,
            )
        }
    }
}

/**
 * Interactive fast scrollbar handle component for [LazyListState].
 */
@Composable
fun FastScrollbar(
    state: LazyListState,
    modifier: Modifier = Modifier,
    minItemsThreshold: Int = 5,
    indicatorText: ((index: Int) -> String?)? = null,
) {
    val metrics by remember(state, minItemsThreshold) {
        derivedStateOf {
            val layoutInfo = state.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleCount = layoutInfo.visibleItemsInfo.size
            if ((totalItems < minItemsThreshold) || (visibleCount == 0)) {
                null
            } else {
                val maxScrollIndex = (totalItems - visibleCount).coerceAtLeast(1)
                val firstVisibleIndex = state.firstVisibleItemIndex
                ScrollbarMetrics(
                    totalItems = totalItems,
                    firstVisibleIndex = firstVisibleIndex,
                    scrollFraction = (firstVisibleIndex.toFloat() / maxScrollIndex.toFloat()).coerceIn(0f, 1f),
                    heightFraction = (visibleCount.toFloat() / totalItems.toFloat())
                        .coerceIn(ScrollbarDefaults.MIN_HEIGHT_FRACTION, ScrollbarDefaults.MAX_HEIGHT_FRACTION),
                )
            }
        }
    }

    val currentMetrics = metrics ?: return

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(value = false) }
    var isVisible by remember { mutableStateOf(value = false) }

    val isScrolling = state.isScrollInProgress
    LaunchedEffect(isScrolling, isDragging) {
        if (isScrolling || isDragging) {
            isVisible = true
        } else {
            delay(ScrollbarDefaults.AutoHideDelay)
            isVisible = false
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = ScrollbarDefaults.FADE_DURATION_MS),
        label = "ScrollbarAlpha",
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) ScrollbarDefaults.DraggingWidth else ScrollbarDefaults.IdleWidth,
        animationSpec = tween(durationMillis = ScrollbarDefaults.WIDTH_ANIMATION_DURATION_MS),
        label = "ScrollbarWidth",
    )

    val minThumbHeightPx = remember(density) { with(density) { ScrollbarDefaults.MinThumbHeight.toPx() } }
    val thumbHeightPx = (trackHeightPx * currentMetrics.heightFraction).coerceAtLeast(minThumbHeightPx)
    val movableTrackHeightPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
    val thumbOffsetYPx = currentMetrics.scrollFraction * movableTrackHeightPx

    val latestTotalItems by rememberUpdatedState(currentMetrics.totalItems)
    val latestThumbHeightPx by rememberUpdatedState(thumbHeightPx)
    val latestMovableTrackHeightPx by rememberUpdatedState(movableTrackHeightPx)

    if ((alpha <= ScrollbarDefaults.INVISIBLE_ALPHA_THRESHOLD) && !isDragging) return

    Box(
        modifier = modifier
            .alpha(alpha)
            .onGloballyPositioned { coordinates ->
                val newHeight = coordinates.size.height.toFloat()
                if (trackHeightPx != newHeight) {
                    trackHeightPx = newHeight
                }
            }
            .pointerInput(state) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                ) { change, _ ->
                    change.consume()
                    val total = latestTotalItems
                    if (total <= 0) return@detectVerticalDragGestures

                    val maxOffset = latestMovableTrackHeightPx
                    val targetOffsetY = (change.position.y - (latestThumbHeightPx / 2f)).coerceIn(0f, maxOffset)
                    val targetFraction = targetOffsetY / maxOffset
                    val targetIndex = (targetFraction * (total - 1)).roundToInt().coerceIn(0, total - 1)

                    coroutineScope.launch {
                        state.scrollToItem(targetIndex)
                    }
                }
            },
    ) {
        // Scrollbar track
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(thumbWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = ScrollbarDefaults.TRACK_ALPHA)),
        )

        // Scrollbar thumb handle
        val thumbHeightDp = with(density) { thumbHeightPx.toDp() }
        val thumbOffsetYInt = thumbOffsetYPx.roundToInt()

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(x = 0, y = thumbOffsetYInt) }
                .width(thumbWidth)
                .height(thumbHeightDp)
                .clip(CircleShape)
                .background(
                    if (isDragging) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = ScrollbarDefaults.IDLE_THUMB_ALPHA)
                    },
                ),
        )

        // Floating indicator badge while dragging
        if (isDragging && indicatorText != null) {
            val label = indicatorText(currentMetrics.firstVisibleIndex)
            if (!label.isNullOrBlank()) {
                ScrollbarIndicatorBadge(
                    label = label,
                    thumbCenterYPx = thumbOffsetYPx + thumbHeightPx / 2f,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
private fun ScrollbarIndicatorBadge(
    label: String,
    thumbCenterYPx: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val badgeOffsetXPx = remember(density) { with(density) { ScrollbarDefaults.BadgeOffsetX.roundToPx() } }
    val badgeHalfHeightPx = remember(density) { with(density) { ScrollbarDefaults.BadgeHalfHeight.toPx() } }

    Surface(
        modifier = modifier.offset {
            IntOffset(
                x = badgeOffsetXPx,
                y = (thumbCenterYPx - badgeHalfHeightPx).roundToInt(),
            )
        },
        shape = RoundedCornerShape(ScrollbarDefaults.BadgeCornerRadius),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = ScrollbarDefaults.BadgeTonalElevation,
        shadowElevation = ScrollbarDefaults.BadgeShadowElevation,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(
                horizontal = ScrollbarDefaults.BadgePaddingHorizontal,
                vertical = ScrollbarDefaults.BadgePaddingVertical,
            ),
        )
    }
}
