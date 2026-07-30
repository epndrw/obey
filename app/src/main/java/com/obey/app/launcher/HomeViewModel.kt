package com.obey.app.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.obey.app.data.AppContainer
import com.obey.app.data.apps.AppItem
import com.obey.app.data.apps.AppRepository
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.data.weather.Temperature
import com.obey.app.data.weather.WeatherProvider
import com.obey.app.launcher.search.AppMatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** What the home surface is currently showing. */
sealed interface HomeMode {
    data object Idle : HomeMode
    data object Search : HomeMode
    data object Drawer : HomeMode
    data object Settings : HomeMode
}

class HomeViewModel(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
    weatherProvider: WeatherProvider,
) : ViewModel() {

    private val _mode = MutableStateFlow<HomeMode>(HomeMode.Idle)
    val mode: StateFlow<HomeMode> = _mode.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** The app whose action sheet is open, if any. */
    private val _sheetTarget = MutableStateFlow<AppItem?>(null)
    val sheetTarget: StateFlow<AppItem?> = _sheetTarget.asStateFlow()

    private val _transientMessage = MutableStateFlow<Int?>(null)
    val transientMessage: StateFlow<Int?> = _transientMessage.asStateFlow()

    val favourites: StateFlow<List<AppItem>> =
        appRepository.favourites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allApps: StateFlow<List<AppItem>> =
        appRepository.visibleApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchResults: StateFlow<List<AppItem>> =
        combine(allApps, _query) { apps, query ->
            if (query.isBlank()) apps
            else AppMatcher.rank(
                candidates = apps,
                query = query,
                labelOf = { it.displayLabel },
                launchCountOf = { it.launchCount },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ticks on each minute boundary rather than every second: nothing shows seconds. */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            val current = LocalDateTime.now()
            emit(current)
            delay(millisUntilNextMinute(current))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalDateTime.now())

    /** Null in v1 — there is no weather source yet, so the UI hides the slot. */
    val temperature: StateFlow<Temperature?> = flow {
        emit(weatherProvider.currentTemperature())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val autoLaunchSingleResult: StateFlow<Boolean> = settingsRepository.autoLaunchSingleResult
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val doubleTapToLock: StateFlow<Boolean> = settingsRepository.doubleTapToLock
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ---- navigation --------------------------------------------------------

    fun openSearch() {
        _query.value = ""
        _mode.value = HomeMode.Search
    }

    fun openDrawer() {
        _mode.value = HomeMode.Drawer
    }

    fun openSettings() {
        _mode.value = HomeMode.Settings
    }

    /** Back / Escape / a launch all funnel through here. */
    fun returnToIdle() {
        _query.value = ""
        _sheetTarget.value = null
        _mode.value = HomeMode.Idle
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    // ---- app actions -------------------------------------------------------

    fun launch(item: AppItem) {
        appRepository.launch(item)
        returnToIdle()
    }

    fun showActions(item: AppItem) {
        _sheetTarget.value = item
    }

    fun dismissActions() {
        _sheetTarget.value = null
    }

    fun rename(item: AppItem, newLabel: String?) = viewModelScope.launch {
        appRepository.rename(item.componentKey, newLabel)
        dismissActions()
    }

    fun setHidden(item: AppItem, hidden: Boolean) = viewModelScope.launch {
        appRepository.setHidden(item.componentKey, hidden)
        dismissActions()
    }

    fun setFavourite(item: AppItem, favourite: Boolean) = viewModelScope.launch {
        val applied = appRepository.setFavourite(item.componentKey, favourite)
        if (!applied) _transientMessage.value = com.obey.app.R.string.favourites_full
        dismissActions()
    }

    fun openAppInfo(item: AppItem) {
        appRepository.openAppInfo(item)
        dismissActions()
    }

    fun requestUninstall(item: AppItem) {
        appRepository.requestUninstall(item)
        dismissActions()
    }

    fun consumeMessage() {
        _transientMessage.value = null
    }

    fun setDoubleTapToLock(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setDoubleTapToLock(enabled)
    }

    fun setAutoLaunchSingleResult(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setAutoLaunchSingleResult(enabled)
    }

    fun markOnboardingSeen() = viewModelScope.launch {
        settingsRepository.setOnboardingSeen(true)
    }

    private fun millisUntilNextMinute(from: LocalDateTime): Long =
        60_000L - (from.second * 1_000L + from.nano / 1_000_000L)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    appRepository = container.appRepository,
                    settingsRepository = container.settingsRepository,
                    weatherProvider = container.weatherProvider,
                )
            }
        }
    }
}
