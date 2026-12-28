package com.hafif.launcher.extended.weather

import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.HttpsUrlConnectionFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WeatherUiState(
    val enabled: Boolean = false,
    val useFahrenheit: Boolean = false,
    val location: WeatherLocation? = null,
    val snapshot: WeatherSnapshot? = null,
    val loading: Boolean = false,
    val isStale: Boolean = false,
    val errorMessage: String? = null,
    val cityResults: List<GeocodingCity> = emptyList(),
    val searchingCities: Boolean = false,
)

internal class WeatherRepository(
    private val prefs: ExtendedPreferences,
    private val client: OpenMeteoClient = OpenMeteoClient(HttpsUrlConnectionFetcher()),
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()

    private fun loadInitial(): WeatherUiState {
        val lat = prefs.weatherLat
        val lon = prefs.weatherLon
        val name = prefs.weatherCityName
        val loc = if (lat != null && lon != null && !name.isNullOrBlank() && WeatherMath.isValidCoordinates(lat, lon)) {
            WeatherLocation(name = name, latitude = lat, longitude = lon, timezone = prefs.weatherTimezone ?: "auto")
        } else {
            null
        }
        val cached = WeatherCacheCodec.decode(prefs.weatherCacheJson)
        val stale = cached != null && (clockMs() - cached.fetchedAtMs) > STALE_AFTER_MS
        return WeatherUiState(
            enabled = prefs.weatherEnabled,
            useFahrenheit = prefs.weatherUseFahrenheit,
            location = loc,
            snapshot = cached,
            isStale = stale,
        )
    }

    fun setEnabled(enabled: Boolean) {
        prefs.weatherEnabled = enabled
        _state.value = _state.value.copy(enabled = enabled, errorMessage = null)
        if (enabled && _state.value.location != null) {
            refreshIfStale()
        }
    }

    fun setUseFahrenheit(useFahrenheit: Boolean) {
        prefs.weatherUseFahrenheit = useFahrenheit
        _state.value = _state.value.copy(useFahrenheit = useFahrenheit)
    }

    fun selectCity(city: GeocodingCity) {
        val loc = WeatherLocation(
            name = city.displayName,
            latitude = city.latitude,
            longitude = city.longitude,
            timezone = city.timezone,
        )
        saveLocation(loc)
    }

    fun saveManualCoordinates(name: String, latRaw: String, lonRaw: String): Boolean {
        val lat = latRaw.trim().replace(',', '.').toDoubleOrNull() ?: return false
        val lon = lonRaw.trim().replace(',', '.').toDoubleOrNull() ?: return false
        if (!WeatherMath.isValidCoordinates(lat, lon)) return false
        val label = name.trim().ifBlank { "%.2f, %.2f".format(lat, lon) }
        saveLocation(WeatherLocation(name = label, latitude = lat, longitude = lon, timezone = "auto"))
        return true
    }

    private fun saveLocation(loc: WeatherLocation) {
        prefs.weatherCityName = loc.name
        prefs.weatherLat = loc.latitude
        prefs.weatherLon = loc.longitude
        prefs.weatherTimezone = loc.timezone
        _state.value = _state.value.copy(location = loc, cityResults = emptyList(), errorMessage = null)
        if (prefs.weatherEnabled) {
            refresh()
        }
    }

    fun searchCities(query: String, language: String) {
        if (query.trim().length < 2) {
            _state.value = _state.value.copy(cityResults = emptyList(), searchingCities = false)
            return
        }
        scope.launch {
            _state.value = _state.value.copy(searchingCities = true)
            val res = client.searchCities(query, language)
            _state.value = _state.value.copy(
                searchingCities = false,
                cityResults = res.getOrDefault(emptyList()),
                errorMessage = res.exceptionOrNull()?.message,
            )
        }
    }

    fun refreshIfStale() {
        val st = _state.value
        if (!st.enabled || st.location == null) return
        val cached = st.snapshot
        if (cached == null || (clockMs() - cached.fetchedAtMs) > STALE_AFTER_MS) {
            refresh()
        }
    }

    fun refresh() {
        val loc = _state.value.location ?: return
        if (!_state.value.enabled || _state.value.loading) return
        scope.launch {
            refreshSuspend(loc)
        }
    }

    suspend fun refreshSuspend(loc: WeatherLocation): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(loading = true, errorMessage = null)
        val result = client.fetchForecast(loc)
        result.onSuccess { snap ->
            prefs.weatherCacheJson = WeatherCacheCodec.encode(snap)
            prefs.weatherCacheTimestampMs = snap.fetchedAtMs
            _state.value = _state.value.copy(
                snapshot = snap,
                loading = false,
                isStale = false,
                errorMessage = null,
            )
        }.onFailure { err ->
            val currentSnap = _state.value.snapshot
            _state.value = _state.value.copy(
                loading = false,
                isStale = currentSnap != null,
                errorMessage = err.message ?: "Weather unavailable",
            )
        }
        result
    }

    companion object {
        const val STALE_AFTER_MS = 30L * 60L * 1000L
    }
}
