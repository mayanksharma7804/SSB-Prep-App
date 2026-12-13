package com.ssbprep.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import androidx.glance.unit.ColorProvider
import com.ssbprep.MainActivity
import com.ssbprep.R
import com.ssbprep.core.data.prefs.AppPrefs
import com.ssbprep.core.data.prefs.Countdown
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun prefs(): AppPrefs
}

/** Home-screen countdown to the user's SSB date (set on the Home tab). */
class CountdownWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java).prefs()
        val countdown = prefs.settings.first().countdown
        provideContent { CountdownContent(countdown) }
    }

    companion object {
        /** Re-renders every placed widget, e.g. after the date is edited. */
        suspend fun refresh(context: Context) = runCatching { CountdownWidget().updateAll(context) }

        /** Asks the launcher to pin the widget (Android 8+, launcher permitting). Returns false if unsupported. */
        fun requestPin(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
            if (!manager.isRequestPinAppWidgetSupported) return false
            return manager.requestPinAppWidget(ComponentName(context, CountdownWidgetReceiver::class.java), null, null)
        }
    }
}

class CountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}

private val white = ColorProvider(Color.White)
private val whiteMuted = ColorProvider(Color.White.copy(alpha = 0.8f))

@androidx.compose.runtime.Composable
private fun CountdownContent(countdown: Countdown?) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg))
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (countdown == null) {
            Text("SSB Prep", style = TextStyle(color = white, fontSize = 16.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(4.dp))
            Text("Tap to set your SSB date", style = TextStyle(color = whiteMuted, fontSize = 12.sp))
            return@Column
        }
        val date = LocalDate.ofEpochDay(countdown.epochDay)
        val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
        Text(countdown.label.uppercase(Locale.ENGLISH), style = TextStyle(color = whiteMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Spacer(GlanceModifier.height(2.dp))
        when {
            days > 0 -> {
                Text("$days", style = TextStyle(color = white, fontSize = 40.sp, fontWeight = FontWeight.Bold))
                Text(if (days == 1L) "day to go" else "days to go", style = TextStyle(color = white, fontSize = 13.sp))
            }
            days == 0L -> Text("Today! Jai Hind", style = TextStyle(color = white, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            else -> Text("Set your next date", style = TextStyle(color = white, fontSize = 14.sp, fontWeight = FontWeight.Medium))
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), style = TextStyle(color = whiteMuted, fontSize = 11.sp))
    }
}
