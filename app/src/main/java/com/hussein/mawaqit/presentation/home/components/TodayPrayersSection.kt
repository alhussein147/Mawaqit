package com.hussein.mawaqit.presentation.home.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hussein.mawaqit.R
import com.hussein.mawaqit.presentation.home.PrayerStatus
import com.hussein.mawaqit.presentation.home.PrayerUiModel
import com.hussein.mawaqit.presentation.util.formatTime
import com.hussein.mawaqit.ui.theme.MawaqitTheme

@Composable
fun TodayPrayersSection(
    prayers: List<PrayerUiModel>,
    hijriDate: String,
    modifier: Modifier = Modifier,
) {
    if (prayers.isEmpty()) return
    val completedCount = prayers.count { it.status == PrayerStatus.PASSED }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MawaqitTheme.appShapes.listShapes.topItem,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = hijriDate,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.StartEllipsis,
                )
                Text(
                    text = stringResource(R.string.prayers_completed, completedCount, prayers.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MawaqitTheme.appShapes.listShapes.bottomItem,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                prayers.forEachIndexed { index, prayer ->
                    PrayerScheduleRow(
                        prayer = prayer,
                        isFirst = index == 0,
                        isLast = index == prayers.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerScheduleRow(
    prayer: PrayerUiModel,
    isFirst: Boolean,
    isLast: Boolean,
) {
    val isCurrent = prayer.status == PrayerStatus.CURRENT
    val isPassed = prayer.status == PrayerStatus.PASSED
    val contentAlpha = if (isPassed) 0.5f else 1f
    val backgroundColor = if (isCurrent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(MawaqitTheme.appShapes.medium)
            .background(backgroundColor)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrayerStepIndicator(
            status = prayer.status,
            isFirst = isFirst,
            isLast = isLast,
        )

        Spacer(Modifier.width(16.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .alpha(contentAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = prayer.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                if (isCurrent) {
                    Text(
                        text = stringResource(R.string.current_prayer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
            Text(
                text = prayer.time.formatTime(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Black else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PrayerStepIndicator(
    status: PrayerStatus,
    isFirst: Boolean,
    isLast: Boolean,
) {
    val indicatorColor = when (status) {
        PrayerStatus.CURRENT -> MaterialTheme.colorScheme.primary
        PrayerStatus.PASSED -> MaterialTheme.colorScheme.outline
        PrayerStatus.UPCOMING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
    }
    val connectorColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier.size(width = 24.dp, height = 64.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!isFirst) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(width = 2.dp, height = 32.dp)
                    .background(connectorColor),
            )
        }
        if (!isLast) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(width = 2.dp, height = 32.dp)
                    .background(connectorColor),
            )
        }

        Surface(
            modifier = Modifier.size(if (status == PrayerStatus.CURRENT) 20.dp else 12.dp),
            shape = CircleShape,
            color = if (status == PrayerStatus.CURRENT) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(3.dp, indicatorColor),
        ) {}
    }
}
