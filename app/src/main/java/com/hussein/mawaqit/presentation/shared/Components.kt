package com.hussein.mawaqit.presentation.shared

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.hussein.mawaqit.R

@Composable
fun BackButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    @DrawableRes icon: Int = R.drawable.ic_arrow_back,
) {
    FilledTonalIconButton(
        modifier = Modifier
            .size(IconButtonDefaults.smallContainerSize())
            .then(modifier),
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(
            shape = IconButtonDefaults.filledShape,
            pressedShape = IconButtonDefaults.mediumPressedShape,
        ),
    ) {
        Icon(
            modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
            imageVector = ImageVector.vectorResource(icon),
            contentDescription = stringResource(R.string.back),
        )
    }
}
