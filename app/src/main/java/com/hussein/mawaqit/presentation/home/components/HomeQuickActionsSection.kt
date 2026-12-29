package com.hussein.mawaqit.presentation.home.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hussein.mawaqit.R
import com.hussein.mawaqit.ui.theme.MawaqitTheme

@Composable
fun HomeQuickActionsSection(
    onNavigateToAzkar: () -> Unit,
    onNavigateToRadio: () -> Unit,
    onNavigateToQiblah: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ActionTile(
            modifier = Modifier.fillMaxWidth(),
            onClick = onNavigateToAzkar,
            title = stringResource(R.string.azkar),
            subtitle = stringResource(R.string.daily_zikr),
            icon = R.drawable.ic_tasbih,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionTile(
                modifier = Modifier.weight(1f),
                onClick = onNavigateToQiblah,
                title = stringResource(R.string.qiblah),
                subtitle = stringResource(R.string.find_qiblah_direction),
                icon = R.drawable.ic_kabaa,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            ActionTile(
                modifier = Modifier.weight(1f),
                onClick = onNavigateToRadio,
                title = stringResource(R.string.radio),
                subtitle = stringResource(R.string.live_quran_radio),
                icon = R.drawable.ic_radio,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun ActionTile(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        modifier = modifier.height(100.dp),
        shape = MawaqitTheme.appShapes.large,
        color = containerColor,
        contentColor = contentColor,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = MawaqitTheme.appShapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(icon),
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
