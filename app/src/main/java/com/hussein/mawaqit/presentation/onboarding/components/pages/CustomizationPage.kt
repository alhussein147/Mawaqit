package com.hussein.mawaqit.presentation.onboarding.components.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.batoulapps.adhan2.CalculationMethod
import com.hussein.mawaqit.R
import com.hussein.mawaqit.infrastructure.settings.AppSettings
import com.hussein.mawaqit.infrastructure.settings.AppTheme
import com.hussein.mawaqit.infrastructure.settings.NotificationSound
import com.hussein.mawaqit.presentation.shared.LoadingContent
import com.hussein.mawaqit.presentation.shared.SettingPickerRow
import com.hussein.mawaqit.presentation.util.displayName
import com.hussein.mawaqit.ui.theme.MawaqitTheme

private val supportedCalculationMethods =
    CalculationMethod.entries.filter { it != CalculationMethod.OTHER }

@Composable
fun OptionsPage(
    settings: AppSettings?,
    onCalculationMethodChanged: (CalculationMethod) -> Unit,
    onNotificationSoundChanged: (NotificationSound) -> Unit,
    onAppThemeChanged: (AppTheme) -> Unit
) {
    if (settings == null) {
        LoadingContent(modifier = Modifier.fillMaxSize())
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.onboarding_options_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.personalize_your_experience_before_we_begin),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingPickerRow(
                shape = MawaqitTheme.appShapes.large,
                label = stringResource(R.string.calculation_method),
                currentValue = settings.calculationMethod.displayName(),
                options = supportedCalculationMethods.map { it.displayName() },
                onOptionSelected = { name ->
                    supportedCalculationMethods
                        .firstOrNull { it.displayName() == name }
                        ?.let(onCalculationMethodChanged)
                }
            )

            SettingPickerRow(
                shape = MawaqitTheme.appShapes.large,
                label = stringResource(R.string.notification_style),
                currentValue = settings.notificationSound.displayName,
                options = NotificationSound.entries.map { it.displayName },
                onOptionSelected = { name ->
                    NotificationSound.entries
                        .firstOrNull { it.displayName == name }
                        ?.let(onNotificationSoundChanged)
                }
            )

            SettingPickerRow(
                shape = MawaqitTheme.appShapes.large,
                label = stringResource(R.string.app_theme),
                currentValue = settings.appTheme.displayName,
                options = AppTheme.entries.map { it.displayName },
                onOptionSelected = { name ->
                    AppTheme.entries
                        .firstOrNull { it.displayName == name }
                        ?.let(onAppThemeChanged)
                }
            )
        }
    }
}
