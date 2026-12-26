package com.iremindme.app.presentation.screen.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.screen.compatibility.UpcomingAppsScreen
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.theme.Spacing

@Preview(name = "UpcomingApps Light", showBackground = true)
@Composable
fun UpcomingAppsLightPreview() {
    IRemindMeTheme(darkTheme = false, dynamicColor = false) {
        UpcomingAppsScreen(onNavigateBack = {})
    }
}

@Preview(name = "UpcomingApps Dark", showBackground = true)
@Composable
fun UpcomingAppsDarkPreview() {
    IRemindMeTheme(darkTheme = true, dynamicColor = false) {
        UpcomingAppsScreen(onNavigateBack = {})
    }
}

@Preview(name = "Past Empty State Light", showBackground = true)
@Composable
fun PastEmptyStateLightPreview() {
    IRemindMeTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            ExpressiveEmptyState(
                title = "No past or completed items",
                subtitle = "Items marked past or completed appear here so you can review or reopen them anytime.",
                iconPainter = painterResource(R.drawable.round_calendar_clock_24),
            )
        }
    }
}

@Preview(name = "Payments Privacy Banner", showBackground = true)
@Composable
fun PaymentsPrivacyBannerPreview() {
    IRemindMeTheme(darkTheme = false, dynamicColor = false) {
        Surface(modifier = Modifier.padding(Spacing.lg)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_security_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            text = "Local-only tracking",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Manually track renewals on this device. Never stores card numbers, CVVs, PINs, or OTPs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}
