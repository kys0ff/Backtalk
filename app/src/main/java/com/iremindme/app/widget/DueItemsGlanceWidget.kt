package com.iremindme.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.presentation.activity.MainActivity
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DueItemsGlanceWidget : GlanceAppWidget(), KoinComponent {

    private val reminderPolicyDao: ReminderPolicyDao by inject()

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val now = System.currentTimeMillis()
        val dueCount = runCatching {
            reminderPolicyDao.getDuePoliciesSync(now + 86_400_000L).size
        }.getOrDefault(0)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel.EXTRA_NAV_ACTION,
                com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel.NAV_ACTION_OPEN_REVIEW
            )
        }

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.primaryContainer)
                        .padding(14.dp)
                        .clickable(actionStartActivity(launchIntent)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Due Today",
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = if (dueCount == 0) "All caught up" else "$dueCount item(s) ready for review",
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

class DueItemsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DueItemsGlanceWidget()
}
