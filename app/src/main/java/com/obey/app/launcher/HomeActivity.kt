package com.obey.app.launcher

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obey.app.ObeyApplication
import com.obey.app.R
import androidx.compose.ui.graphics.Color
import com.obey.app.settings.AppearanceScreen
import com.obey.app.settings.SettingsScreen
import com.obey.app.settings.VersePrioritiesScreen
import com.obey.app.theme.BackgroundSource
import com.obey.app.theme.BackgroundSurface
import com.obey.app.theme.ObeyTheme
import com.obey.app.theme.grayscale
import com.obey.app.verse.VerseActionsSheet
import com.obey.app.verse.VerseShare

/**
 * The launcher itself.
 *
 * Manifest carries launchMode=singleTask + stateNotNeeded + excludeFromRecents +
 * clearTaskOnLaunch, and declares configChanges so rotation doesn't tear the
 * whole surface down. State lives in [HomeViewModel], which survives regardless.
 */
class HomeActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels {
        HomeViewModel.factory((application as ObeyApplication).container)
    }

    /** Bumped on resume so we re-read permission/default-launcher state. */
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ObeyTheme {
                val background by viewModel.background.collectAsStateWithLifecycle()
                val grayscale by viewModel.grayscale.collectAsStateWithLifecycle()

                // Grayscale wraps everything -- background image included --
                // because a colourful photo behind grey text would defeat it.
                Box(modifier = Modifier.fillMaxSize().grayscale(grayscale)) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = if (background is BackgroundSource.Pure) {
                            MaterialTheme.colorScheme.background
                        } else {
                            Color.Transparent
                        },
                    ) {
                        BackgroundSurface(source = background) {
                            HomeRoot(viewModel = viewModel, resumeTick = resumeTick)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
    }

    /**
     * With singleTask, pressing HOME while we are already the foreground
     * launcher delivers a new intent instead of recreating us. That press should
     * feel like "go back to the calm state", so collapse search/drawer.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.returnToIdle()
    }
}

@Composable
private fun HomeRoot(viewModel: HomeViewModel, resumeTick: Int) {
    val context = LocalContext.current

    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val allApps by viewModel.allApps.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val temperature by viewModel.temperature.collectAsStateWithLifecycle()
    val sheetTarget by viewModel.sheetTarget.collectAsStateWithLifecycle()
    val autoLaunchSingle by viewModel.autoLaunchSingleResult.collectAsStateWithLifecycle()
    val doubleTapToLock by viewModel.doubleTapToLock.collectAsStateWithLifecycle()
    val message by viewModel.transientMessage.collectAsStateWithLifecycle()
    val onboardingComplete by viewModel.onboardingComplete.collectAsStateWithLifecycle()
    val verse by viewModel.verse.collectAsStateWithLifecycle()
    val verseSettings by viewModel.verseSettings.collectAsStateWithLifecycle()
    val rawWeights by viewModel.rawWeights.collectAsStateWithLifecycle()
    val background by viewModel.background.collectAsStateWithLifecycle()
    val legibility by viewModel.legibility.collectAsStateWithLifecycle()
    val grayscale by viewModel.grayscale.collectAsStateWithLifecycle()
    val themeFamily by viewModel.themeFamily.collectAsStateWithLifecycle()
    val backgroundMode by viewModel.backgroundMode.collectAsStateWithLifecycle()
    val fixedSlug by viewModel.fixedSlug.collectAsStateWithLifecycle()
    val sheetVerse by viewModel.sheetVerse.collectAsStateWithLifecycle()
    val sheetVerseSaved by viewModel.sheetVerseSaved.collectAsStateWithLifecycle()

    // Re-read on every resume: both can change while we're in the background.
    val isDefaultLauncher = remember(resumeTick) { DefaultLauncher.isDefault(context) }
    val deviceAdminGranted = remember(resumeTick) { ScreenLock.isGranted(context) }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { /* onResume re-checks; no need to read the result. */ }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { /* onResume re-checks. */ }

    message?.let { resId ->
        LaunchedEffect(resId) {
            Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }

    // Back NEVER exits the launcher. It collapses whatever is open and otherwise
    // does nothing at all -- enabled is unconditionally true so the default
    // "finish the activity" behaviour can never run.
    BackHandler(enabled = true) { viewModel.returnToIdle() }

    // Gate on onboarding completion, NOT on launcher status. Gating on the
    // latter made "Not now" a dead button: skipping left the user on the same
    // screen forever because nothing about being default had changed.
    when (onboardingComplete) {
        null -> return // DataStore not read yet; show nothing rather than flash.
        false -> {
            OnboardingFlow(
                isDefaultLauncher = isDefaultLauncher,
                onFinish = viewModel::completeOnboarding,
            )
            return
        }
        else -> Unit
    }

    sheetVerse?.let { target ->
        VerseActionsSheet(
            verse = target,
            isSaved = sheetVerseSaved,
            onDismiss = viewModel::dismissVerseActions,
            onToggleSave = viewModel::toggleSaveVerse,
            onShare = { VerseShare.share(context, target) },
            onNextVerse = viewModel::nextVerse,
        )
    }

    sheetTarget?.let { target ->
        AppActionsSheet(
            app = target,
            onDismiss = viewModel::dismissActions,
            onRename = { viewModel.rename(target, it) },
            onHide = { viewModel.setHidden(target, it) },
            onFavourite = { viewModel.setFavourite(target, it) },
            onAppInfo = { viewModel.openAppInfo(target) },
            onUninstall = { viewModel.requestUninstall(target) },
        )
    }

    when (mode) {
        HomeMode.Idle -> IdleHome(
            now = now,
            temperature = temperature,
            favourites = favourites,
            verse = verse,
            legibility = legibility,
            onAppClick = viewModel::launch,
            onAppLongClick = viewModel::showActions,
            onVerseClick = { /* TODO(prompt-4): open the chapter reader */ },
            onVerseLongClick = viewModel::showVerseActions,
            onOpenSettings = viewModel::openSettings,
            modifier = Modifier.homeGestures { gesture ->
                when (gesture) {
                    HomeGesture.SwipeRight -> LauncherIntents.openCamera(context)
                    HomeGesture.SwipeLeft -> LauncherIntents.openContacts(context)
                    HomeGesture.SwipeDown -> viewModel.openSearch()
                    HomeGesture.SwipeUp -> viewModel.openDrawer()
                    HomeGesture.DoubleTap -> {
                        if (doubleTapToLock && !ScreenLock.lockNow(context)) {
                            Toast.makeText(
                                context,
                                R.string.gesture_lock_needs_permission,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            },
        )

        HomeMode.Search -> SearchSurface(
            query = query,
            results = searchResults,
            autoLaunchSingleResult = autoLaunchSingle,
            onQueryChange = viewModel::onQueryChange,
            onLaunch = viewModel::launch,
            onLongPress = viewModel::showActions,
            onDismiss = viewModel::returnToIdle,
        )

        HomeMode.Drawer -> AppDrawer(
            apps = allApps,
            onLaunch = viewModel::launch,
            onLongPress = viewModel::showActions,
        )

        HomeMode.Settings -> SettingsScreen(
            autoLaunchSingleResult = autoLaunchSingle,
            doubleTapToLock = doubleTapToLock,
            deviceAdminGranted = deviceAdminGranted,
            onAutoLaunchChange = viewModel::setAutoLaunchSingleResult,
            onDoubleTapLockChange = viewModel::setDoubleTapToLock,
            onGrantDeviceAdmin = {
                deviceAdminLauncher.launch(ScreenLock.requestIntent(context))
            },
            onOpenVersePriorities = viewModel::openVersePriorities,
            onOpenAppearance = viewModel::openAppearance,
            onClose = viewModel::returnToIdle,
        )

        HomeMode.Appearance -> AppearanceScreen(
            family = themeFamily,
            mode = backgroundMode,
            availableSlugs = viewModel.availableBackgrounds(themeFamily),
            fixedSlug = fixedSlug,
            grayscale = grayscale,
            contrastRatio = legibility.contrastRatio,
            onFamilyChange = viewModel::setThemeFamily,
            onModeChange = viewModel::setBackgroundMode,
            onFixedSlugChange = viewModel::setFixedBackground,
            onGrayscaleChange = viewModel::setGrayscale,
            onClose = viewModel::openSettings,
        )

        HomeMode.VersePriorities -> VersePrioritiesScreen(
            weights = rawWeights,
            struggles = verseSettings.struggleTags,
            rotation = verseSettings.rotation,
            cooldown = verseSettings.cooldown,
            perSurfaceCooldown = verseSettings.perSurfaceCooldown,
            onWeightsChange = viewModel::setWeights,
            onStrugglesChange = viewModel::setStruggleTags,
            onRotationChange = viewModel::setRotation,
            onCooldownChange = viewModel::setCooldown,
            onPerSurfaceChange = viewModel::setPerSurfaceCooldown,
            onClose = viewModel::openSettings,
        )
    }
}
