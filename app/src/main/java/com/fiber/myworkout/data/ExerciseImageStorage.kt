package com.fiber.myworkout.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

class ExerciseImageStorage(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, "exercise_images").apply {
            if (!exists()) mkdirs()
        }

    private fun getFileNameForExercise(exerciseName: String): String {
        val cleanName = exerciseName.lowercase().trim()
        val hash = MessageDigest.getInstance("MD5")
            .digest(cleanName.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "ex_$hash.png"
    }

    fun saveExerciseImage(exerciseName: String, imageBytes: ByteArray) {
        try {
            val file = File(imagesDir, getFileNameForExercise(exerciseName))
            file.writeBytes(imageBytes)
        } catch (_: Exception) {}
    }

    fun loadExerciseImage(exerciseName: String): ByteArray? {
        return try {
            val file = File(imagesDir, getFileNameForExercise(exerciseName))
            if (file.exists() && file.length() > 0) {
                file.readBytes()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun clearAllImages() {
        try {
            imagesDir.listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {}
    }
}
