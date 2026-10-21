package com.fiber.myworkout.data

import com.google.gson.annotations.SerializedName
import java.util.UUID

data class ExerciseItem(
    @SerializedName("id") val id: String = UUID.randomUUID().toString(),
    @SerializedName("name") val name: String,
    @SerializedName("sets") val sets: String,
    @SerializedName("reps") val reps: String,
    @SerializedName("equipment") val equipment: String,
    @SerializedName("notes") val notes: String = "",
    @SerializedName("isCompleted") val isCompleted: Boolean = false,
    @SerializedName("completedAtTimestamp") val completedAtTimestamp: Long? = null
)

data class WorkoutDay(
    @SerializedName("id") val id: String = UUID.randomUUID().toString(),
    @SerializedName("dayTitle") val dayTitle: String, // e.g. "Day 1: Upper Body Pull & Core"
    @SerializedName("focus") val focus: String, // e.g. "Back, Biceps & Hanging Core"
    @SerializedName("exercises") val exercises: List<ExerciseItem> = emptyList(),
    @SerializedName("isExpanded") val isExpanded: Boolean = true
)

data class WorkoutPlan(
    @SerializedName("title") val title: String = "3-Day Calisthenics Strength & Fitness Routine",
    @SerializedName("subtitle") val subtitle: String = "Base Bar • Base Blocks • Resistance Bands",
    @SerializedName("days") val days: List<WorkoutDay> = emptyList(),
    @SerializedName("coachTips") val coachTips: String = "Focus on form, full range of motion, and progressive overload with leverage and band tension."
)
