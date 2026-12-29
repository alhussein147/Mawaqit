package com.hussein.mawaqit.presentation.onboarding.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.hussein.mawaqit.R

enum class OnboardingPage(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int? = null,
    @DrawableRes val iconRes: Int,
    @StringRes val primaryButtonLabelRes: Int
) {
    WELCOME(
        titleRes = R.string.onboarding_welcome_title,
        subtitleRes = R.string.onboarding_welcome_subtitle,
        iconRes = R.drawable.ic_new_logo,
        primaryButtonLabelRes = R.string.get_started
    ),
    PERMISSIONS(
        titleRes = R.string.onboarding_permissions_title,
        iconRes = R.drawable.ic_bell,
        primaryButtonLabelRes = R.string.continue_
    ),
    OPTIONS(
        titleRes = R.string.onboarding_options_title,
        iconRes = R.drawable.ic_settings,
        primaryButtonLabelRes = R.string.continue_
    ),
    DONE(
        titleRes = R.string.onboarding_done_title,
        subtitleRes = R.string.onboarding_done_page_subtitle,
        iconRes = R.drawable.ic_check,
        primaryButtonLabelRes = R.string.finish
    );

    fun next(): OnboardingPage? = entries.getOrNull(ordinal + 1)

    fun previous(): OnboardingPage? = entries.getOrNull(ordinal - 1)
}
