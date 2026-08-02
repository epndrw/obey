package com.obey.app.launcher

import android.content.Intent
import android.content.Context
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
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
import com.obey.app.data.calendar.Agenda
import com.obey.app.data.calendar.AgendaEvent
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
import com.obey.app.settings.BlockingScreen
import com.obey.app.settings.ClockScreen
import com.obey.app.settings.CommunityScreen
import com.obey.app.settings.LanguageScreen
import com.obey.app.settings.formatBytes
import androidx.activity.compose.LocalActivity
import com.obey.app.settings.FocusScreen
import com.obey.app.settings.HomeSettingsSheet
import com.obey.app.settings.HomeSheetActions
import com.obey.app.settings.HomeSheetState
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
import com.obey.app.verse.VerseShareSaveSheet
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

    /**
     * Bumped when we were opened from the app drawer rather than by the HOME
     * button. Tapping "Obey" in a list of apps should mean "let me configure
     * this", because "go home" already has a hardware gesture.
     */
    private var settingsRequest by mutableIntStateOf(0)

    /**
     * HOME arrives on the alias and carries CATEGORY_HOME; a drawer tap arrives
     * on this Activity with CATEGORY_LAUNCHER. That is the only reliable way to
     * tell "the user pressed home" from "the user chose our icon".
     */
    private fun isDrawerLaunch(intent: Intent): Boolean =
        !intent.hasCategory(Intent.CATEGORY_HOME) &&
            intent.hasCategory(Intent.CATEGORY_LAUNCHER)

    /** Resources must resolve in the chosen language before anything inflates. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (isDrawerLaunch(intent)) settingsRequest += 1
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
                            HomeRoot(
                                viewModel = viewModel,
                                resumeTick = resumeTick,
                                settingsRequest = settingsRequest,
                            )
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
        if (isDrawerLaunch(intent)) settingsRequest += 1 else viewModel.returnToIdle()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeRoot(viewModel: HomeViewModel, resumeTick: Int, settingsRequest: Int) {
    val context = LocalContext.current

    // Keyed on the counter, not a boolean, so a second tap re-opens settings
    // after the user has navigated away.
    LaunchedEffect(settingsRequest) {
        if (settingsRequest > 0) viewModel.openSettings()
    }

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
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val selectedFolder by viewModel.selectedFolder.collectAsStateWithLifecycle()
    val savedQuery by viewModel.savedQuery.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val notificationTimes by viewModel.notificationTimes.collectAsStateWithLifecycle()
    val limitStatuses by viewModel.limitStatuses.collectAsStateWithLifecycle()
    val focusSettings by viewModel.focusSettings.collectAsStateWithLifecycle()
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    val showCalendar by viewModel.showCalendar.collectAsStateWithLifecycle()
    val showBattery by viewModel.showBattery.collectAsStateWithLifecycle()
    val use24HourClock by viewModel.use24HourClock.collectAsStateWithLifecycle()
    val languageRows by viewModel.languageRows.collectAsStateWithLifecycle()
    val storageUsed by viewModel.storageUsed.collectAsStateWithLifecycle()
    val batteryPercent by rememberBatteryPercent()

    // Re-read on the minute tick so an event that has just started drops off,
    // and after a permission grant so the line appears without a restart.
    var nextEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    LaunchedEffect(showCalendar, now.minute, resumeTick) {
        nextEvent = if (showCalendar) Agenda.nextEvent(context) else null
    }

    val calendarPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setShowCalendar(granted)
        if (!granted) {
            Toast.makeText(context, R.string.calendar_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    var sheetOpen by remember { mutableStateOf(false) }
    val homeSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
        VerseShareSaveSheet(
            verse = target,
            isSaved = sheetVerseSaved,
            onDismiss = viewModel::dismissVerseActions,
            onSave = viewModel::toggleSaveCurrentVerse,
            onShare = {
                VerseShare.shareImage(
                    context = context,
                    verse = ShareableVerse(target.reference, target.fullText),
                    background = background,
                    plan = legibility,
                    includeWordmark = shareWordmark,
                )
                viewModel.dismissVerseActions()
            },
        )
    }

    // The home settings sheet: long-press anywhere empty, or open Settings from
    // the app list. Two thirds of the screen, dismissed by dragging down.
    if (sheetOpen) {
        HomeSettingsSheet(
            state = HomeSheetState(
                calendarEnabled = showCalendar,
                batteryEnabled = showBattery,
            ),
            actions = HomeSheetActions(
                onOpenBible = {
                    sheetOpen = false
                    context.startActivity(ReaderActivity.intent(context, -1, -1, null))
                },
                onOpenSaved = { sheetOpen = false; viewModel.openSavedVerses() },
                onOpenBackgrounds = { sheetOpen = false; viewModel.openAppearance() },
                onOpenQuoteThemes = { sheetOpen = false; viewModel.openVersePriorities() },
                onOpenBlocking = { sheetOpen = false; viewModel.openBlocking() },
                onOpenClock = { sheetOpen = false; viewModel.openClock() },
                onOpenLanguage = { sheetOpen = false; viewModel.openLanguage() },
                onOpenSettings = { sheetOpen = false; viewModel.openSettings() },
                onOpenCommunity = { sheetOpen = false; viewModel.openCommunity() },
                onSwitchLauncher = {
                    sheetOpen = false
                    runCatching { context.startActivity(LauncherRole.homeSettingsIntent()) }
                },
                onCalendarChange = { wanted ->
                    // Turning it on is meaningless without the grant, so ask
                    // at the moment the user asks for the feature.
                    when {
                        !wanted -> viewModel.setShowCalendar(false)
                        Agenda.hasPermission(context) -> viewModel.setShowCalendar(true)
                        else -> calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                    }
                },
                onBatteryChange = viewModel::setShowBattery,
            ),
            sheetState = homeSheetState,
            onDismiss = { sheetOpen = false },
        )
    }

    sheetTarget?.let { target ->
        AppActionsSheet(
            app = target,
            onDismiss = viewModel::dismissActions,
            onChange = { viewModel.changeSlotOf(target) },
            onRename = { viewModel.rename(target, it) },
            onHide = { viewModel.setHidden(target, it) },
            onFavourite = { viewModel.setFavourite(target, it) },
            onAppInfo = { viewModel.openAppInfo(target) },
            onUninstall = { viewModel.requestUninstall(target) },
        )
    }

    // Only the idle home is meant to sit on the wallpaper. Every other surface
    // is a page of text, and over a photo its headings were near-unreadable, so
    // they all get an opaque background rather than each remembering to.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (mode == HomeMode.Idle) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
    ) {
    when (mode) {
        HomeMode.Idle -> IdleHome(
            now = now,
            batteryPercent = batteryPercent.takeIf { showBattery },
            use24Hour = use24HourClock,
            nextEvent = nextEvent,
            slots = slots,
            verse = verse,
            legibility = legibility,
            onAppClick = viewModel::launch,
            onAppLongClick = viewModel::showActions,
            onEmptySlotClick = viewModel::openSlotPicker,
            onVerseClick = {
                verse?.let { current ->
                    viewModel.openReaderFor(current) { book, chapter, verseNumber ->
                        context.startActivity(
                            ReaderActivity.intent(context, book, chapter, verseNumber),
                        )
                    }
                }
            },
            onVerseLongClick = { verse?.let(viewModel::showVerseSheet) },
            onOpenSettings = { sheetOpen = true },
            modifier = Modifier.homeGestures { gesture ->
                when (gesture) {
                    // Left opens the camera, right opens the dialler.
                    HomeGesture.SwipeLeft -> LauncherIntents.openCamera(context)
                    HomeGesture.SwipeRight -> LauncherIntents.openDialer(context)
                    // Both vertical swipes reach the same surface. It lists
                    // every app when the query is empty, so it is a superset of
                    // the old plain drawer, and the keyboard is already up.
                    HomeGesture.SwipeDown -> viewModel.openSearch()
                    HomeGesture.SwipeUp -> viewModel.openSearch()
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

        is HomeMode.SlotPicker -> SearchSurface(
            query = query,
            results = searchResults,
            // Never auto-launch while assigning: the tap means "put this here".
            autoLaunchSingleResult = false,
            onQueryChange = viewModel::onQueryChange,
            onLaunch = { app ->
                viewModel.assignToSlot((mode as HomeMode.SlotPicker).slotIndex, app)
            },
            onLongPress = {},
            onDismiss = viewModel::returnToIdle,
        )

        HomeMode.Blocking -> BlockingScreen(
            limits = limitStatuses,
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
            onClose = viewModel::returnToIdle,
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
            folders = folders,
            selectedFolder = selectedFolder,
            onSelectFolder = viewModel::selectFolder,
            onCreateFolder = viewModel::createFolder,
            onRenameFolder = viewModel::renameFolder,
            onDeleteFolder = viewModel::deleteFolder,
            onMoveToFolder = viewModel::moveToFolder,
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

        HomeMode.Clock -> ClockScreen(
            use24Hour = use24HourClock,
            onUse24HourChange = viewModel::setUse24HourClock,
            onClose = viewModel::returnToIdle,
        )

        HomeMode.Community -> CommunityScreen(onClose = viewModel::returnToIdle)

        HomeMode.Language -> {
            val activity = LocalActivity.current
            LaunchedEffect(Unit) { viewModel.refreshStorageUsed() }
            LanguageScreen(
                rows = languageRows,
                storageUsed = formatBytes(storageUsed),
                onSelect = { pack ->
                    // Recreating is what makes the whole interface, and every
                    // date on it, redraw in the new language.
                    viewModel.selectLanguage(pack) { activity?.recreate() }
                },
                onDelete = viewModel::deleteLanguage,
                onClose = viewModel::returnToIdle,
            )
        }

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
}
