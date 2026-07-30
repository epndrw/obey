package com.obey.app.launcher

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.obey.app.theme.AppListItemStyle
import com.obey.app.theme.ObeyTheme
import com.obey.app.theme.OverlayLineStyle
import com.obey.app.theme.WordmarkStyle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

class HomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ObeyTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    HomeScreen()
                }
            }
        }
    }
}

// Static placeholder app list; a later phase replaces this with the real
// installed-app query (PackageManager) and tap-to-launch behavior.
private val placeholderApps = listOf("Messages", "Camera", "Phone", "Notes")

@Composable
private fun HomeScreen() {
    val today = LocalDate.now()
    val dayLabel = today.dayOfWeek
        .getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())
        .uppercase(Locale.getDefault())
    val dateLabel = today
        .format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
        .uppercase(Locale.getDefault())
    val timeLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))

    Column(modifier = Modifier.fillMaxSize()) {
        // Upper-middle third: the wordmark with the time/date/temp line overlaid.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = dayLabel, style = WordmarkStyle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = timeLabel, style = OverlayLineStyle)
                Text(text = dateLabel, style = OverlayLineStyle)
                Text(text = "--°", style = OverlayLineStyle)
            }
        }

        // Middle third: the plain-text app list, no icons.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(48.dp),
        ) {
            placeholderApps.forEach { appName ->
                Text(text = appName, style = AppListItemStyle)
            }
        }

        // Bottom third: left empty on purpose. A later phase renders the verse here.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(),
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenPreview() {
    ObeyTheme {
        HomeScreen()
    }
}
