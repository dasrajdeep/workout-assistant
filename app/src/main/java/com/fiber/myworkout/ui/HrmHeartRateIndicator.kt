package com.fiber.myworkout.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fiber.myworkout.ble.HrmConnectionState
import com.fiber.myworkout.ble.HrmUiState
import com.fiber.myworkout.ble.TrainingSession
import kotlinx.coroutines.delay

@Composable
fun HrmLiveBar(
    hrmState: HrmUiState,
    isTrainingActive: Boolean,
    isTrainingPaused: Boolean,
    activeSession: TrainingSession?,
    onConnectClick: () -> Unit,
    onStartTraining: () -> Unit,
    onPauseTraining: () -> Unit,
    onResumeTraining: () -> Unit,
    onStopTraining: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heartScale = remember { Animatable(1f) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isTrainingActive, isTrainingPaused, activeSession?.startTime) {
        if (isTrainingActive && activeSession != null && !isTrainingPaused) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - activeSession.startTime) / 1000).coerceAtLeast(0)
                delay(1000)
            }
        }
    }

    LaunchedEffect(hrmState.heartRateBpm) {
        if (hrmState.heartRateBpm != null) {
            heartScale.animateTo(
                targetValue = 1.25f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            heartScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // HR Information Card
        Surface(
            color = when (hrmState.connectionState) {
                HrmConnectionState.CONNECTED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                HrmConnectionState.CONNECTING, HrmConnectionState.SCANNING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                HrmConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainer
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onConnectClick() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Device Icon & Status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = when (hrmState.connectionState) {
                            HrmConnectionState.CONNECTED -> MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when (hrmState.connectionState) {
                                HrmConnectionState.CONNECTED -> {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = "Heart Rate",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .scale(heartScale.value)
                                    )
                                }
                                HrmConnectionState.SCANNING, HrmConnectionState.CONNECTING -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HrmConnectionState.DISCONNECTED -> {
                                    Icon(
                                        imageVector = Icons.Default.Bluetooth,
                                        contentDescription = "Connect HRM",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column {
                        Text(
                            text = when (hrmState.connectionState) {
                                HrmConnectionState.CONNECTED -> hrmState.deviceName ?: "Garmin HRM-Dual"
                                HrmConnectionState.CONNECTING -> "Connecting..."
                                HrmConnectionState.SCANNING -> "Scanning HRM..."
                                HrmConnectionState.DISCONNECTED -> "Garmin HRM-Dual"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subtitle = if (isTrainingActive) {
                            val mins = elapsedSeconds / 60
                            val secs = elapsedSeconds % 60
                            val timerStr = "%02d:%02d".format(mins, secs)
                            if (isTrainingPaused) "Paused • $timerStr" else "Training • $timerStr"
                        } else {
                            when (hrmState.connectionState) {
                                HrmConnectionState.CONNECTED -> {
                                    val battery = hrmState.batteryLevel?.let { " • $it%" } ?: ""
                                    "Connected$battery"
                                }
                                HrmConnectionState.CONNECTING -> "Pairing..."
                                HrmConnectionState.SCANNING -> "Wear strap..."
                                HrmConnectionState.DISCONNECTED -> "Tap to connect"
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isTrainingActive && !isTrainingPaused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // BPM Number
                if (hrmState.connectionState == HrmConnectionState.CONNECTED) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = hrmState.heartRateBpm?.toString() ?: "--",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp
                            ),
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "BPM",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
            }
        }

        // Training Controls Button Group Located Beside the HR Card
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!isTrainingActive) {
                // Single Simple Play Icon Button to Start
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onStartTraining() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Start Training",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else {
                // Pause / Resume Icon Button
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (isTrainingPaused) onResumeTraining() else onPauseTraining()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isTrainingPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (isTrainingPaused) "Resume Training" else "Pause Training",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Stop Icon Button
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onStopTraining() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop Training",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
