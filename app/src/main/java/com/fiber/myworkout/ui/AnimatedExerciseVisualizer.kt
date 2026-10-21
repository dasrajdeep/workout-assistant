package com.fiber.myworkout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.fiber.myworkout.data.ExerciseImageStorage
import com.fiber.myworkout.data.ExerciseItem
import com.fiber.myworkout.data.OpenAiRepository
import kotlinx.coroutines.launch

@Composable
fun ExerciseImagesGallery(
    exercise: ExerciseItem,
    apiKey: String,
    modifier: Modifier = Modifier
) {
    val repository = remember { OpenAiRepository() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val imageStorage = remember { ExerciseImageStorage(context) }

    var imagesList by remember(exercise.name) {
        val onDisk = imageStorage.loadExerciseImage(exercise.name)
        mutableStateOf(if (onDisk != null) listOf(onDisk) else emptyList())
    }
    var isLoading by remember(exercise.name) {
        mutableStateOf(imagesList.isEmpty())
    }
    var errorMessage by remember(exercise.name) {
        mutableStateOf<String?>(null)
    }

    fun loadImages() {
        if (apiKey.isBlank()) {
            errorMessage = "OpenAI API key is missing."
            isLoading = false
            return
        }

        isLoading = true
        errorMessage = null

        coroutineScope.launch {
            val prompt = "Clear, instructional fitness illustration showing how to perform the calisthenics exercise: ${exercise.name}. " +
                    "Equipment used: ${exercise.equipment}. Proper form and posture demonstration, clean athletic studio lighting, photorealistic fitness guide."

            val result = repository.generateExerciseImages(
                apiKey = apiKey,
                prompt = prompt,
                count = 1
            )

            result.onSuccess { bytesList ->
                val first = bytesList.firstOrNull()
                if (first != null) {
                    imageStorage.saveExerciseImage(exercise.name, first)
                }
                imagesList = bytesList
                isLoading = false
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: "Failed to generate images from OpenAI."
                isLoading = false
            }
        }
    }

    LaunchedEffect(exercise.name, apiKey) {
        val diskImage = imageStorage.loadExerciseImage(exercise.name)
        if (diskImage != null) {
            imagesList = listOf(diskImage)
            isLoading = false
        } else {
            loadImages()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Section Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Form Illustrations (OpenAI Sunburst)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!isLoading && imagesList.isNotEmpty()) {
                IconButton(
                    onClick = { loadImages() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Regenerate Images",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Image Container or Loading/Error State
        if (isLoading) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Generating form images with OpenAI...",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Visualizing ${exercise.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        } else if (errorMessage != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage ?: "Error loading images",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { loadImages() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Generation", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            // Centered card displaying the entire uncropped image
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f), // Matches OpenAI's 1024x1024 square aspect ratio
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val firstImage = imagesList.firstOrNull()
                    if (firstImage != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(firstImage)
                                .crossfade(true)
                                .build(),
                            contentDescription = "${exercise.name} form demonstration",
                            contentScale = ContentScale.Fit, // Fits entirely without cropping
                            alignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }

                    // Badge in corner
                    Surface(
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = "Form Demonstration",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
