package com.iremindme.app.presentation.screen.license

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.iremindme.app.presentation.components.SplitThemeContainer
import com.iremindme.app.presentation.screen.license.components.LicenseContent

@Composable
fun LicenseScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LicenseContent(
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )
}

@Preview(
    showSystemUi = true,
    device = "id:pixel_10",
)
@Composable
private fun LicenseContentPreview() {
    SplitThemeContainer {
        LicenseContent(onNavigateBack = {})
    }
}