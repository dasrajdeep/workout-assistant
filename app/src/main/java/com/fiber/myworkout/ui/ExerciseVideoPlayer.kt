package com.fiber.myworkout.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fiber.myworkout.data.ExerciseItem
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

@Composable
fun ExerciseVideoPlayer(
    exercise: ExerciseItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val videoId = remember(exercise.name) { getYouTubeVideoId(exercise.name) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var isBuffering by remember { mutableStateOf(true) }

    fun openInYouTubeApp() {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId"))
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId"))
        try {
            context.startActivity(appIntent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(webIntent)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Embedded Native YouTube Player View (16:9 widescreen)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (playbackError == null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            YouTubePlayerView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                lifecycleOwner.lifecycle.addObserver(this)
                                enableAutomaticInitialization = false

                                // In android-youtube-player v13, IFramePlayerOptions.Builder requires context
                                val options = IFramePlayerOptions.Builder(ctx)
                                    .controls(1)
                                    .rel(0)
                                    .ivLoadPolicy(3)
                                    .fullscreen(0)
                                    .build()

                                initialize(
                                    youTubePlayerListener = object : AbstractYouTubePlayerListener() {
                                        override fun onReady(youTubePlayer: YouTubePlayer) {
                                            isBuffering = false
                                            youTubePlayer.loadVideo(videoId, 0f)
                                        }

                                        override fun onError(
                                            youTubePlayer: YouTubePlayer,
                                            error: PlayerConstants.PlayerError
                                        ) {
                                            isBuffering = false
                                            playbackError = "Playback restricted by YouTube ($error)"
                                        }
                                    },
                                    handleNetworkEvents = true,
                                    playerOptions = options
                                )
                            }
                        },
                        update = { playerView ->
                            playerView.getYouTubePlayerWhenReady(object : com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.YouTubePlayerCallback {
                                override fun onYouTubePlayer(youTubePlayer: YouTubePlayer) {
                                    youTubePlayer.loadVideo(videoId, 0f)
                                }
                            })
                        },
                        onRelease = { playerView ->
                            lifecycleOwner.lifecycle.removeObserver(playerView)
                            playerView.release()
                        }
                    )

                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                } else {
                    // Fallback UI when YouTube blocks embedder origins in emulator
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Playback restricted by YouTube in embedded view",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        OutlinedButton(onClick = { openInYouTubeApp() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Watch on YouTube", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Action Row: Clean Title + Compact Open in YouTube Icon Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.PlayCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Form Demonstration Video",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Compact icon button to launch in YouTube app if desired
            IconButton(
                onClick = { openInYouTubeApp() },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open in YouTube",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Concise, verified technique videos and tutorials.
 */
fun getYouTubeVideoId(exerciseName: String): String {
    val name = exerciseName.lowercase().trim()
    return when {
        name.contains("pull-up") || name.contains("chin-up") -> "eGo4IYlbE5g" // FitnessFAQs Perfect Pull-up
        name.contains("dip") -> "2z8JmcrW-As" // Calisthenicmovement Perfect Dips
        name.contains("deficit push-up") -> "WqK890t685g" // Deficit push-up form
        name.contains("push-up") -> "IODxDxX7oi4" // Calisthenicmovement Perfect Push-up
        name.contains("row") -> "dvkIaarnf0g" // Inverted row / Bodyweight row
        name.contains("pike push-up") || name.contains("handstand") -> "sposDXWEB0A" // Pike push-up tutorial
        name.contains("l-sit") || name.contains("tuck") -> "YdAq-dQ_pLE" // L-sit progression tutorial
        name.contains("bulgarian") || name.contains("split squat") -> "2C-uNgKwPLE" // Bulgarian split squat form
        name.contains("squat") -> "gcNh17Ckjgg" // Squat technique guide
        name.contains("deadlift") || name.contains("hinge") -> "Xqk4y4z9s0E" // Banded RDL / Hip Hinge
        name.contains("knee raise") || name.contains("leg raise") -> "hdng3Nm1x_E" // Hanging leg/knee raise
        name.contains("face pull") || name.contains("pulldown") -> "V8dZ3pBc1gA" // Face pulls / Banded pulling
        name.contains("calf") -> "gwLzMXqqEHY" // Calf raises
        name.contains("plank") || name.contains("core") -> "ASdvN_XEl_c" // Proper plank form
        else -> "eGo4IYlbE5g"
    }
}
