package com.hafif.launcher.extended.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.extended.media.ExtendedMediaController
import com.hafif.launcher.extended.weather.WeatherMath
import com.hafif.launcher.extended.weather.WeatherRepository

@Composable
internal fun AtAGlanceWeatherPill(
    weatherRepo: WeatherRepository,
    modifier: Modifier = Modifier,
) {
    val state by weatherRepo.state.collectAsStateWithLifecycle()
    val snap = state.snapshot
    if (!state.enabled || state.location == null || snap == null) return

    val symbol = WeatherMath.wmoSymbol(snap.weatherCode, snap.isDay)
    val tempText = WeatherMath.formatTemp(snap.temperatureC, state.useFahrenheit)

    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.14f),
        contentColor = Color.White,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.26f)),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable { weatherRepo.refresh() },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(text = symbol, style = MaterialTheme.typography.labelMedium)
            Text(
                text = tempText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            )
            if (state.isStale) {
                Text(text = "•", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD166))
            }
        }
    }
}

@Composable
internal fun ControlPanelWeatherCard(
    weatherRepo: WeatherRepository,
    modifier: Modifier = Modifier,
) {
    val state by weatherRepo.state.collectAsStateWithLifecycle()
    if (!state.enabled || state.location == null) return
    val snap = state.snapshot

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.location?.name.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (snap != null) {
                        val condition = stringResource(wmoStringRes(snap.weatherCode))
                        Text(
                            text = if (state.isStale) "$condition · ${stringResource(R.string.ext_weather_stale)}" else condition,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (snap != null) {
                    Text(
                        text = "${WeatherMath.wmoSymbol(snap.weatherCode, snap.isDay)} ${WeatherMath.formatTemp(snap.temperatureC, state.useFahrenheit)}",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            if (snap != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ext_weather_feels, WeatherMath.formatTemp(snap.apparentTemperatureC, state.useFahrenheit)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            R.string.ext_weather_hl,
                            WeatherMath.formatTemp(snap.highC, state.useFahrenheit),
                            WeatherMath.formatTemp(snap.lowC, state.useFahrenheit),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.ext_weather_precip, snap.precipitationProbMax),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.errorMessage ?: stringResource(R.string.ext_weather_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { weatherRepo.refresh() }) {
                        Text(stringResource(R.string.ext_weather_refresh))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ControlPanelMediaCard(
    mediaController: ExtendedMediaController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by mediaController.state.collectAsStateWithLifecycle()
    if (!state.enabled) return

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!state.hasNotificationPermission) {
                Text(
                    text = stringResource(R.string.ext_media_perm_needed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.ext_media_open_access))
                }
                return@Column
            }

            val track = state.active
            if (track == null) {
                Text(
                    text = stringResource(R.string.ext_media_idle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val artBitmap = remember(track.artwork) { track.artwork?.asImageBitmap() }
                if (artBitmap != null) {
                    Image(
                        bitmap = artBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "♫", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (track.artist.isNotBlank()) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (state.sessionCount > 1) {
                    TextButton(onClick = { mediaController.switchSession() }) {
                        Text(
                            stringResource(R.string.ext_media_switch_source, state.activeIndex + 1, state.sessionCount),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            if (track.durationMs > 0L && track.canSeek) {
                val sliderState = rememberSliderState(
                    value = track.positionMs.toFloat().coerceIn(0f, track.durationMs.toFloat()),
                    trackRange = 0f..track.durationMs.toFloat(),
                )
                LaunchedEffect(track.positionMs, track.durationMs) {
                    sliderState.value = track.positionMs.toFloat().coerceIn(0f, track.durationMs.toFloat())
                }
                Slider(
                    state = sliderState,
                    onValueChange = { sliderState.value = it },
                    onValueChangeFinished = { mediaController.seekTo(sliderState.value.toLong()) },
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { mediaController.skipPrevious() }) {
                    Text("⏮", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalButton(
                    onClick = { mediaController.togglePlayPause() },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Text(
                        text = if (track.isPlaying) {
                            "⏸ ${stringResource(R.string.ext_media_pause)}"
                        } else {
                            "▶ ${stringResource(R.string.ext_media_play)}"
                        },
                    )
                }
                TextButton(onClick = { mediaController.skipNext() }) {
                    Text("⏭", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
internal fun DynamicIslandMediaStrip(
    mediaController: ExtendedMediaController,
    modifier: Modifier = Modifier,
) {
    val state by mediaController.state.collectAsStateWithLifecycle()
    val track = state.active
    if (!state.enabled || !state.hasNotificationPermission || track == null) return

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "♫ ${track.title}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .clickable { mediaController.togglePlayPause() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (track.isPlaying) "⏸" else "▶",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
    Spacer(Modifier.height(0.dp))
}

internal fun wmoStringRes(code: Int): Int = when (WeatherMath.wmoLabelKey(code)) {
    "clear" -> R.string.ext_weather_clear
    "partly_cloudy" -> R.string.ext_weather_partly_cloudy
    "cloudy" -> R.string.ext_weather_cloudy
    "fog" -> R.string.ext_weather_fog
    "drizzle" -> R.string.ext_weather_drizzle
    "rain" -> R.string.ext_weather_rain
    "snow" -> R.string.ext_weather_snow
    "thunderstorm" -> R.string.ext_weather_thunderstorm
    else -> R.string.ext_weather_unknown
}
