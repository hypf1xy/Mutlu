package com.hafif.launcher.extended.weather

import com.hafif.launcher.extended.core.HttpFetcher
import com.hafif.launcher.extended.core.MAX_HTTP_BODY_BYTES
import com.hafif.launcher.extended.core.MiniJson
import com.hafif.launcher.extended.core.optBoolean
import com.hafif.launcher.extended.core.optDouble
import com.hafif.launcher.extended.core.optInt
import com.hafif.launcher.extended.core.optList
import com.hafif.launcher.extended.core.optLong
import com.hafif.launcher.extended.core.optObject
import com.hafif.launcher.extended.core.optString
import java.net.URLEncoder
import kotlin.math.roundToInt

internal data class WeatherLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String = "auto",
)

internal data class GeocodingCity(
    val name: String,
    val admin1: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
) {
    val displayName: String
        get() = listOfNotNull(
            name.takeIf { it.isNotBlank() },
            admin1?.takeIf { it.isNotBlank() },
            country?.takeIf { it.isNotBlank() },
        ).joinToString(", ")
}

internal data class WeatherHourlyPoint(
    val timeIso: String,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val weatherCode: Int,
)

internal data class WeatherSnapshot(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val fetchedAtMs: Long,
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val highC: Double,
    val lowC: Double,
    val precipitationProbMax: Int,
    val hourly: List<WeatherHourlyPoint>,
)

internal object WeatherMath {
    fun isValidCoordinates(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

    fun celsiusToFahrenheit(c: Double): Double = c * 9.0 / 5.0 + 32.0

    fun displayTemp(tempC: Double, useFahrenheit: Boolean): Int =
        (if (useFahrenheit) celsiusToFahrenheit(tempC) else tempC).roundToInt()

    fun formatTemp(tempC: Double, useFahrenheit: Boolean): String =
        "${displayTemp(tempC, useFahrenheit)}°${if (useFahrenheit) "F" else "C"}"

    fun wmoSymbol(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "☀" else "☾"
        1, 2 -> if (isDay) "⛅" else "☁"
        3 -> "☁"
        45, 48 -> "≋"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "☔"
        71, 73, 75, 77, 85, 86 -> "❄"
        95, 96, 99 -> "⚡"
        else -> "☁"
    }

    fun wmoLabelKey(code: Int): String = when (code) {
        0 -> "clear"
        1, 2 -> "partly_cloudy"
        3 -> "cloudy"
        45, 48 -> "fog"
        51, 53, 55, 56, 57 -> "drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "rain"
        71, 73, 75, 77, 85, 86 -> "snow"
        95, 96, 99 -> "thunderstorm"
        else -> "unknown"
    }
}

internal object WeatherCacheCodec {
    fun encode(snapshot: WeatherSnapshot): String {
        val map = linkedMapOf<String, Any?>(
            "locationName" to snapshot.locationName,
            "latitude" to snapshot.latitude,
            "longitude" to snapshot.longitude,
            "fetchedAtMs" to snapshot.fetchedAtMs,
            "temperatureC" to snapshot.temperatureC,
            "apparentTemperatureC" to snapshot.apparentTemperatureC,
            "humidityPercent" to snapshot.humidityPercent,
            "windSpeedKmh" to snapshot.windSpeedKmh,
            "weatherCode" to snapshot.weatherCode,
            "isDay" to snapshot.isDay,
            "highC" to snapshot.highC,
            "lowC" to snapshot.lowC,
            "precipitationProbMax" to snapshot.precipitationProbMax,
            "hourly" to snapshot.hourly.take(12).map { h ->
                linkedMapOf<String, Any?>(
                    "t" to h.timeIso,
                    "temp" to h.temperatureC,
                    "p" to h.precipitationProbability,
                    "c" to h.weatherCode,
                )
            },
        )
        return MiniJson.stringify(map)
    }

    fun decode(raw: String?): WeatherSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = MiniJson.parseObject(raw)
            val hourly = obj.optList("hourly").orEmpty().mapNotNull { item ->
                @Suppress("UNCHECKED_CAST")
                val m = item as? Map<String, Any?> ?: return@mapNotNull null
                WeatherHourlyPoint(
                    timeIso = m.optString("t") ?: return@mapNotNull null,
                    temperatureC = m.optDouble("temp") ?: return@mapNotNull null,
                    precipitationProbability = m.optInt("p") ?: 0,
                    weatherCode = m.optInt("c") ?: 0,
                )
            }
            WeatherSnapshot(
                locationName = obj.optString("locationName") ?: return null,
                latitude = obj.optDouble("latitude") ?: return null,
                longitude = obj.optDouble("longitude") ?: return null,
                fetchedAtMs = obj.optLong("fetchedAtMs") ?: 0L,
                temperatureC = obj.optDouble("temperatureC") ?: return null,
                apparentTemperatureC = obj.optDouble("apparentTemperatureC") ?: return null,
                humidityPercent = obj.optInt("humidityPercent") ?: 0,
                windSpeedKmh = obj.optDouble("windSpeedKmh") ?: 0.0,
                weatherCode = obj.optInt("weatherCode") ?: 0,
                isDay = obj.optBoolean("isDay") ?: true,
                highC = obj.optDouble("highC") ?: return null,
                lowC = obj.optDouble("lowC") ?: return null,
                precipitationProbMax = obj.optInt("precipitationProbMax") ?: 0,
                hourly = hourly,
            )
        }.getOrNull()
    }
}

internal class OpenMeteoClient(
    private val fetcher: HttpFetcher,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    fun searchCities(query: String, language: String = "en"): Result<List<GeocodingCity>> = runCatching {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@runCatching emptyList()
        val lang = if (language.lowercase().startsWith("tr")) "tr" else "en"
        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=$lang&format=json"
        val resp = fetcher.get(url, mapOf("Accept" to "application/json"), MAX_HTTP_BODY_BYTES)
        if (resp.code !in 200..299) error("Geocoding HTTP ${resp.code}")
        parseGeocodingJson(resp.body)
    }

    fun fetchForecast(location: WeatherLocation): Result<WeatherSnapshot> = runCatching {
        require(WeatherMath.isValidCoordinates(location.latitude, location.longitude)) {
            "Coordinates out of range"
        }
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=").append(location.latitude)
            append("&longitude=").append(location.longitude)
            append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day")
            append("&hourly=temperature_2m,precipitation_probability,weather_code")
            append("&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max")
            append("&forecast_days=1&timezone=auto")
        }
        val resp = fetcher.get(url, mapOf("Accept" to "application/json"), MAX_HTTP_BODY_BYTES)
        if (resp.code !in 200..299) error("Forecast HTTP ${resp.code}")
        parseForecastJson(location, resp.body, clockMs())
    }

    companion object {
        fun parseGeocodingJson(json: String): List<GeocodingCity> {
            val root = MiniJson.parseObject(json)
            val results = root.optList("results") ?: return emptyList()
            return results.mapNotNull { item ->
                @Suppress("UNCHECKED_CAST")
                val m = item as? Map<String, Any?> ?: return@mapNotNull null
                val name = m.optString("name") ?: return@mapNotNull null
                val lat = m.optDouble("latitude") ?: return@mapNotNull null
                val lon = m.optDouble("longitude") ?: return@mapNotNull null
                if (!WeatherMath.isValidCoordinates(lat, lon)) return@mapNotNull null
                GeocodingCity(
                    name = name,
                    admin1 = m.optString("admin1"),
                    country = m.optString("country"),
                    latitude = lat,
                    longitude = lon,
                    timezone = m.optString("timezone") ?: "auto",
                )
            }
        }

        fun parseForecastJson(
            location: WeatherLocation,
            json: String,
            fetchedAtMs: Long,
        ): WeatherSnapshot {
            val root = MiniJson.parseObject(json)
            val current = root.optObject("current") ?: error("Missing 'current' field")
            val daily = root.optObject("daily")
            val hourlyObj = root.optObject("hourly")

            val temp = current.optDouble("temperature_2m") ?: error("Missing temperature_2m")
            val apparent = current.optDouble("apparent_temperature") ?: temp
            val humidity = current.optInt("relative_humidity_2m") ?: 0
            val weatherCode = current.optInt("weather_code") ?: 0
            val wind = current.optDouble("wind_speed_10m") ?: 0.0
            val isDay = (current.optInt("is_day") ?: 1) == 1

            val high = daily?.optList("temperature_2m_max")?.firstOrNull()
                ?.let { (it as? Number)?.toDouble() } ?: temp
            val low = daily?.optList("temperature_2m_min")?.firstOrNull()
                ?.let { (it as? Number)?.toDouble() } ?: temp
            val precipMax = daily?.optList("precipitation_probability_max")?.firstOrNull()
                ?.let { (it as? Number)?.toInt() } ?: 0

            val times = hourlyObj?.optList("time").orEmpty()
            val temps = hourlyObj?.optList("temperature_2m").orEmpty()
            val precips = hourlyObj?.optList("precipitation_probability").orEmpty()
            val codes = hourlyObj?.optList("weather_code").orEmpty()
            val count = minOf(times.size, temps.size, 24)
            val hourly = ArrayList<WeatherHourlyPoint>(count)
            for (i in 0 until count) {
                val tStr = times[i] as? String ?: continue
                val tVal = (temps[i] as? Number)?.toDouble() ?: continue
                val pVal = (precips.getOrNull(i) as? Number)?.toInt() ?: 0
                val cVal = (codes.getOrNull(i) as? Number)?.toInt() ?: 0
                hourly.add(WeatherHourlyPoint(tStr, tVal, pVal, cVal))
            }

            return WeatherSnapshot(
                locationName = location.name,
                latitude = location.latitude,
                longitude = location.longitude,
                fetchedAtMs = fetchedAtMs,
                temperatureC = temp,
                apparentTemperatureC = apparent,
                humidityPercent = humidity,
                windSpeedKmh = wind,
                weatherCode = weatherCode,
                isDay = isDay,
                highC = high,
                lowC = low,
                precipitationProbMax = precipMax,
                hourly = hourly,
            )
        }
    }
}
