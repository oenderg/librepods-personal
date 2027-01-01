package me.kavishdevar.librepods.presentation.screens.settings.proxcard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.presentation.components.primitives.StyledList
import me.kavishdevar.librepods.presentation.components.primitives.StyledScaffold
import me.kavishdevar.librepods.presentation.components.primitives.styledListItem

/** The card's two pages, for "Customize Card" in the new design. */
@Composable
fun ProximityCardSettingsScreen(
    navigateBack: (() -> Unit)?,
    navigateToSizeAndPosition: () -> Unit,
    navigateToCustomize: () -> Unit,
) {
    StyledScaffold(
        title = stringResource(R.string.proximity_card),
        navigateBack = navigateBack
    ) { topPadding, bottomPadding ->
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(topPadding))
            StyledList {
                styledListItem(
                    contentText = stringResource(R.string.size_and_position),
                    onClick = navigateToSizeAndPosition
                )
                styledListItem(
                    contentText = stringResource(R.string.customize),
                    onClick = navigateToCustomize
                )
            }
            Spacer(modifier = Modifier.height(bottomPadding))
        }
    }
}
