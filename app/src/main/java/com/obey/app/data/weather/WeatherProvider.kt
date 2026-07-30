package com.obey.app.data.weather

/**
 * Temperature source for the status line.
 *
 * v1 has NO network access and no weather API. This interface exists purely so
 * the home screen can already render the slot correctly, and so adding a real
 * provider later touches nothing in the UI.
 */
interface WeatherProvider {
    /** @return null when no temperature is known; the UI then hides the slot. */
    suspend fun currentTemperature(): Temperature?
}

data class Temperature(val degrees: Int, val unit: Unit) {

    enum class Unit(val suffix: String) {
        CELSIUS("°C"),
        FAHRENHEIT("°F"),
    }

    fun format(): String = "$degrees${unit.suffix}"
}

/** The only implementation in v1. Always null, so the slot stays empty. */
class NullWeatherProvider : WeatherProvider {
    override suspend fun currentTemperature(): Temperature? = null
}
