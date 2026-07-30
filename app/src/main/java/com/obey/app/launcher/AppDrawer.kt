package com.obey.app.launcher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.apps.AppItem
import com.obey.app.theme.OverlayLineStyle

/** The full alphabetical list, reached by swiping up. */
@Composable
fun AppDrawer(
    apps: List<AppItem>,
    onLaunch: (AppItem) -> Unit,
    onLongPress: (AppItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.drawer_title),
            style = OverlayLineStyle,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
            modifier = Modifier.padding(vertical = 16.dp),
        )

        LazyColumn(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            items(items = apps, key = { it.componentKey }) { app ->
                AppRow(
                    app = app,
                    onClick = { onLaunch(app) },
                    onLongClick = { onLongPress(app) },
                )
            }
        }
    }
}
