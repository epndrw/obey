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
import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.core.app.NotificationManagerCompat
import com.obey.app.notification.MaintenanceWorker
import com.obey.app.notification.VerseAlarmScheduler
import com.obey.app.notification.VerseNotifications
import com.obey.app.reader.ReaderActivity
import com.obey.app.reader.SavedVersesScreen
import com.obey.app.settings.AppearanceScreen
import com.obey.app.settings.NotificationSettingsScreen
import com.obey.app.limits.LimitPermissions
import com.obey.app.limits.UsageMonitorService
import com.obey.app.settings.AboutScreen
import com.obey.app.settings.DataScreen
import com.obey.app.settings.FocusScreen
import com.obey.app.settings.shareExport
import com.obey.app.settings.LauncherRole
import com.obey.app.settings.OffRampScreen
import com.obey.app.settings.PermissionsScreen
import com.obey.app.settings.SettingsScreen
import com.obey.app.settings.VersePrioritiesScreen
import com.obey.app.theme.BackgroundSource
import com.obey.app.theme.BackgroundSurface
import com.obey.app.theme.ObeyTheme
import com.obey.app.theme.grayscale
import com.obey.app.verse.ShareableVerse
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
    val shareWordmark by viewModel.shareWordmark.collectAsStateWithLifecycle()
    val savedVerses by viewModel.savedVerses.collectAsStateWithLifecycle()
    val savedQuery by viewModel.savedQuery.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val notificationTimes by viewModel.notificationTimes.collectAsStateWithLifecycle()
    val limitStatuses by viewModel.limitStatuses.collectAsStateWithLifecycle()
    val focusSettings by viewModel.focusSettings.collectAsStateWithLifecycle()

    val scheduler = remember(context) { VerseAlarmScheduler(context) }
    val canScheduleExact = remember(resumeTick) { scheduler.canScheduleExact() }
    val notificationPermissionGranted = remember(resumeTick) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* onResume re-reads the state. */ }

    // Arming alarms lives here, not in the ViewModel: it needs a Context and is
    // a platform side effect, not app state.
    val reschedule: (Boolean, List<Int>) -> Unit = remember(scheduler) {
        { enabled, times ->
            if (enabled) {
                VerseNotifications.ensureChannel(context)
                scheduler.scheduleAll(times)
                MaintenanceWorker.enqueue(context)
            } else {
                scheduler.cancelAll(times)
            }
        }
    }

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
            onShare = {
                // Themed render: same background and the same legibility plan
                // the home screen is using, so a shared image can never be
                // less readable than the app itself.
                VerseShare.shareImage(
                    context = context,
                    verse = ShareableVerse(target.reference, target.fullText),
                    background = background,
                    plan = legibility,
                    includeWordmark = shareWordmark,
                )
            },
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
            onVerseClick = {
                verse?.let { current ->
                    viewModel.openReaderFor(current) { book, chapter, verseNumber ->
                        context.startActivity(
                            ReaderActivity.intent(context, book, chapter, verseNumber),
                        )
                    }
                }
            },
            onVerseLongClick = viewModel::showVerseActions,
            onOpenSettings = viewModel::openSettings,
            modifier = Modifier.homeGestures { gesture ->
                when (gesture) {
                    // Left opens the camera, right opens the dialler.
                    HomeGesture.SwipeLeft -> LauncherIntents.openCamera(context)
                    HomeGesture.SwipeRight -> LauncherIntents.openDialer(context)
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
            onOpenSaved = viewModel::openSavedVerses,
            onOpenNotifications = viewModel::openNotificationSettings,
            onOpenFocus = viewModel::openFocus,
            onOpenPermissions = viewModel::openPermissions,
            onOpenOffRamp = viewModel::openOffRamp,
            onOpenData = viewModel::openData,
            onOpenAbout = viewModel::openAbout,
            onClose = viewModel::returnToIdle,
        )

        HomeMode.SavedVerses -> SavedVersesScreen(
            verses = savedVerses,
            query = savedQuery,
            onQueryChange = viewModel::onSavedQueryChange,
            onOpen = { saved ->
                context.startActivity(
                    ReaderActivity.intent(
                        context, saved.bookNumber, saved.chapter, saved.verseStart,
                    ),
                )
            },
            onDelete = viewModel::deleteSaved,
            onNoteChange = viewModel::setSavedNote,
            onClose = viewModel::openSettings,
        )

        HomeMode.Data -> DataScreen(
            onExportSavedVerses = {
                viewModel.exportSavedVerses { json -> shareExport(context, json) }
            },
            onClearVerseHistory = viewModel::clearVerseHistory,
            onResetOnboarding = viewModel::resetOnboarding,
            onClose = viewModel::returnToIdle,
        )

        HomeMode.About -> AboutScreen(onClose = viewModel::returnToIdle)

        HomeMode.Focus -> FocusScreen(
            limits = limitStatuses,
            focus = focusSettings,
            allApps = allApps,
            labelFor = viewModel::labelFor,
            onSetLimit = { pkg, seconds ->
                viewModel.setLimit(pkg, seconds) { hasLimits ->
                    if (hasLimits) UsageMonitorService.start(context)
                    else UsageMonitorService.stop(context)
                }
            },
            onRemoveLimit = { pkg ->
                viewModel.removeLimit(pkg) { hasLimits ->
                    if (!hasLimits) UsageMonitorService.stop(context)
                }
            },
            onFocusChange = viewModel::setFocusSettings,
            onClose = viewModel::returnToIdle,
        )

        HomeMode.Permissions -> PermissionsScreen(
            status = remember(resumeTick) { LimitPermissions.status(context) },
            onClose = viewModel::returnToIdle,
        )

        HomeMode.OffRamp -> OffRampScreen(
            launcherEnabled = remember(resumeTick) { LauncherRole.isLauncherEnabled(context) },
            onSetLauncherEnabled = { enabled ->
                LauncherRole.setLauncherEnabled(context, enabled)
                viewModel.returnToIdle()
            },
            onClose = viewModel::returnToIdle,
        )

        HomeMode.Notifications -> NotificationSettingsScreen(
            enabled = notificationsEnabled,
            times = notificationTimes,
            canScheduleExact = canScheduleExact,
            shareWordmark = shareWordmark,
            onEnabledChange = { wanted ->
                // Ask for POST_NOTIFICATIONS here rather than at launch: this is
                // the moment the user has actually said they want notifications,
                // so the system dialog has obvious context.
                if (wanted &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !notificationPermissionGranted
                ) {
                    notificationPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS,
                    )
                }
                viewModel.setNotificationsEnabled(wanted, reschedule)
            },
            onTimesChange = { viewModel.setNotificationTimes(it, reschedule) },
            onRequestExactAlarms = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM),
                        )
                    }
                }
            },
            onShareWordmarkChange = viewModel::setShareWordmark,
            onClose = viewModel::openSettings,
        )

        HomeMode.Appearance -> AppearanceScreen(
            family = themeFamily,
            mode = backgroundMode,
            availableSlugs = viewModel.availableBackgrounds(themeFamily),
            availableSlugsFor = viewModel::availableBackgrounds,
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
