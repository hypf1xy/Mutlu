package com.hafif.launcher.extended

import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.HttpFetcher
import com.hafif.launcher.extended.core.HttpResponse
import com.hafif.launcher.extended.core.TokenVault
import com.hafif.launcher.extended.media.MediaSessionDescriptor
import com.hafif.launcher.extended.media.MediaSessionSelector
import com.hafif.launcher.extended.weather.OpenMeteoClient
import com.hafif.launcher.extended.weather.WeatherLocation
import com.hafif.launcher.extended.weather.WeatherMath
import com.hafif.launcher.extended.weather.WeatherRepository
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedWeatherAndMediaTest {

    @Test
    fun coordinateValidationAndUnitConversion() {
        assertTrue(WeatherMath.isValidCoordinates(41.0082, 28.9784))
        assertTrue(WeatherMath.isValidCoordinates(-90.0, -180.0))
        assertTrue(WeatherMath.isValidCoordinates(90.0, 180.0))
        assertFalse(WeatherMath.isValidCoordinates(90.1, 28.0))
        assertFalse(WeatherMath.isValidCoordinates(41.0, 181.0))
        assertFalse(WeatherMath.isValidCoordinates(Double.NaN, 0.0))

        assertEquals("0°C", WeatherMath.formatTemp(0.0, false))
        assertEquals("32°F", WeatherMath.formatTemp(0.0, true))
        assertEquals("68°F", WeatherMath.formatTemp(20.0, true))
    }

    @Test
    fun openMeteoGeocodingAndForecastParsing() {
        val geoJson = """
            {"results":[{"name":"Istanbul","admin1":"Istanbul","country":"Turkey","latitude":41.01,"longitude":28.97,"timezone":"Europe/Istanbul"}]}
        """.trimIndent()
        val cities = OpenMeteoClient.parseGeocodingJson(geoJson)
        assertEquals(1, cities.size)
        assertEquals("Istanbul, Istanbul, Turkey", cities[0].displayName)

        val forecastJson = """
            {
              "current":{"temperature_2m":18.4,"apparent_temperature":17.0,"relative_humidity_2m":62,"weather_code":2,"wind_speed_10m":14.5,"is_day":1},
              "hourly":{"time":["2026-12-28T12:00"],"temperature_2m":[18.4],"precipitation_probability":[20],"weather_code":[2]},
              "daily":{"temperature_2m_max":[21.0],"temperature_2m_min":[11.0],"precipitation_probability_max":[35]}
            }
        """.trimIndent()
        val snap = OpenMeteoClient.parseForecastJson(
            WeatherLocation("Istanbul", 41.01, 28.97, "Europe/Istanbul"),
            forecastJson,
            1_000L,
        )
        assertEquals(18.4, snap.temperatureC, 0.01)
        assertEquals(21.0, snap.highC, 0.01)
        assertEquals(11.0, snap.lowC, 0.01)
        assertEquals(35, snap.precipitationProbMax)
        assertEquals(1, snap.hourly.size)
    }

    @Test
    fun weatherRepositoryKeepsCacheAndMarksStaleOnFailureAndTogglesUnitsOffline() = runBlocking {
        var shouldFail = false
        val forecastJson = """
            {
              "current":{"temperature_2m":10.0,"apparent_temperature":9.0,"relative_humidity_2m":55,"weather_code":0,"wind_speed_10m":8.0,"is_day":1},
              "daily":{"temperature_2m_max":[15.0],"temperature_2m_min":[5.0],"precipitation_probability_max":[10]}
            }
        """.trimIndent()
        val client = OpenMeteoClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int): HttpResponse {
                if (shouldFail) throw IOException("offline")
                return HttpResponse(200, forecastJson)
            }
        }) { 10_000L }

        val store = InMemoryKeyValueStore()
        val prefs = ExtendedPreferences(store, TokenVault(store, FakeTokenCipher))
        val repo = WeatherRepository(prefs, client) { 10_000L }
        assertFalse(repo.saveManualCoordinates("Bad", "123.0", "10.0"))
        assertTrue(repo.saveManualCoordinates("Ankara", "39.93", "32.85"))
        repo.setEnabled(true)

        val loc = repo.state.value.location!!
        val first = repo.refreshSuspend(loc)
        assertTrue(first.isSuccess)
        assertNotNull(repo.state.value.snapshot)
        assertFalse(repo.state.value.isStale)

        // Fail refresh: cached snapshot remains, marked stale
        shouldFail = true
        val second = repo.refreshSuspend(loc)
        assertTrue(second.isFailure)
        assertNotNull(repo.state.value.snapshot)
        assertTrue(repo.state.value.isStale)

        // Switch °C -> °F offline without refetching
        repo.setUseFahrenheit(true)
        assertTrue(repo.state.value.useFahrenheit)
        assertEquals("50°F", WeatherMath.formatTemp(repo.state.value.snapshot!!.temperatureC, true))
    }

    @Test
    fun mediaSessionSelectorPrefersPlayingAndDownscalesArtwork() {
        val pausedA = MediaSessionDescriptor("pkg.a", "pkg.a", "Track A", "Artist A", 180_000, 10_000, false, true)
        val playingB = MediaSessionDescriptor("pkg.b", "pkg.b", "Track B", "Artist B", 240_000, 20_000, true, true)
        assertEquals(1, MediaSessionSelector.pickPreferredIndex(listOf(pausedA, playingB), "pkg.a"))
        assertEquals(0, MediaSessionSelector.nextIndex(1, 2))

        val (w, h) = MediaSessionSelector.downscaleDimensions(1024, 512, 256)
        assertEquals(256, w)
        assertEquals(128, h)
    }
}
