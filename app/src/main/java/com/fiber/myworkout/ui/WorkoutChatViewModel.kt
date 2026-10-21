package com.fiber.myworkout.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fiber.myworkout.data.ApiChatMessage
import com.fiber.myworkout.data.EquipmentConfig
import com.fiber.myworkout.data.ExerciseImageStorage
import com.fiber.myworkout.data.ExerciseItem
import com.fiber.myworkout.data.OpenAiRepository
import com.fiber.myworkout.data.WorkoutDay
import com.fiber.myworkout.data.WorkoutPlan
import com.fiber.myworkout.data.WorkoutPlanStorage
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class MessageSender {
    USER,
    ASSISTANT
}

data class ChatUiMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

data class WorkoutChatUiState(
    val currentPlan: WorkoutPlan = createDefaultWorkoutPlan(),
    val equipmentConfig: EquipmentConfig = EquipmentConfig(),
    val daysPerWeek: Int = 3,
    val resetDayOfWeek: String = "Monday",
    val messages: List<ChatUiMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val showChatLog: Boolean = false,
    val showSettings: Boolean = false,
    val apiKey: String = "",
    val errorMessage: String? = null
)

private fun createDefaultWorkoutPlan(): WorkoutPlan {
    return WorkoutPlan(
        title = "3-Day Calisthenics Strength & Fitness Routine",
        subtitle = "Base Bar • Base Blocks • Resistance Bands",
        coachTips = "Track repetitions and focus on controlled eccentrics (negatives). Adjust band resistance and leverage as you build strength.",
        days = listOf(
            WorkoutDay(
                id = "day_1",
                dayTitle = "Day 1: Upper Body Pull & Core",
                focus = "Back, Biceps & Core Control (Base Bar & Bands)",
                isExpanded = true,
                exercises = listOf(
                    ExerciseItem(
                        name = "Base Bar Pull-ups",
                        sets = "4",
                        reps = "5–8 reps",
                        equipment = "Base Bar",
                        notes = "Use band assistance under knee or foot if building up"
                    ),
                    ExerciseItem(
                        name = "Banded Lat Pulldowns",
                        sets = "3",
                        reps = "10–12 reps",
                        equipment = "Resistance Band + Base Bar",
                        notes = "Anchor high on bar; squeeze lats at the bottom"
                    ),
                    ExerciseItem(
                        name = "Base Bar Inverted Rows",
                        sets = "3",
                        reps = "8–10 reps",
                        equipment = "Base Bar",
                        notes = "Keep torso straight; elevate feet on block to increase difficulty"
                    ),
                    ExerciseItem(
                        name = "Hanging Knee / Leg Raises",
                        sets = "3",
                        reps = "8–12 reps",
                        equipment = "Base Bar",
                        notes = "Avoid swinging; curl hips slightly at the top"
                    ),
                    ExerciseItem(
                        name = "Banded Face Pulls",
                        sets = "3",
                        reps = "15 reps",
                        equipment = "Resistance Band",
                        notes = "Rear delts and rotator cuff health; external rotation"
                    )
                )
            ),
            WorkoutDay(
                id = "day_2",
                dayTitle = "Day 2: Upper Body Push & Stability",
                focus = "Chest, Shoulders & Triceps (Base Blocks & Bar)",
                isExpanded = true,
                exercises = listOf(
                    ExerciseItem(
                        name = "Base Bar or Block Dips",
                        sets = "4",
                        reps = "6–8 reps",
                        equipment = "Base Bar / Blocks",
                        notes = "Slight forward lean for chest; band assistance if needed"
                    ),
                    ExerciseItem(
                        name = "Base Block Deficit Push-ups",
                        sets = "3",
                        reps = "8–12 reps",
                        equipment = "Base Blocks",
                        notes = "Deep stretch at chest level; full lockout"
                    ),
                    ExerciseItem(
                        name = "Base Block Pike Push-ups",
                        sets = "3",
                        reps = "6–10 reps",
                        equipment = "Base Blocks",
                        notes = "Shoulder vertical pressing progression towards handstand"
                    ),
                    ExerciseItem(
                        name = "Base Block L-Sit / Tuck Hold",
                        sets = "3–4",
                        reps = "15–20 sec",
                        equipment = "Base Blocks",
                        notes = "Depress shoulders; engage hip flexors and core"
                    ),
                    ExerciseItem(
                        name = "Overhead Band Triceps Extensions",
                        sets = "3",
                        reps = "12 reps",
                        equipment = "Resistance Band",
                        notes = "Anchor under feet; keep elbows tucked"
                    )
                )
            ),
            WorkoutDay(
                id = "day_3",
                dayTitle = "Day 3: Lower Body & Total Conditioning",
                focus = "Legs, Posterior Chain & Full Body Stamina",
                isExpanded = true,
                exercises = listOf(
                    ExerciseItem(
                        name = "Base Block Bulgarian Split Squats",
                        sets = "3",
                        reps = "8–10 reps/leg",
                        equipment = "Base Blocks",
                        notes = "Rear foot elevated on block; loop band for added load"
                    ),
                    ExerciseItem(
                        name = "Heavy Banded Romanian Deadlifts",
                        sets = "3",
                        reps = "10–12 reps",
                        equipment = "Resistance Band",
                        notes = "Step on band loop; hinge back at hips"
                    ),
                    ExerciseItem(
                        name = "Banded Deep Squats / Jump Squats",
                        sets = "3",
                        reps = "12–15 reps",
                        equipment = "Resistance Band",
                        notes = "Explosive hip extension on the way up"
                    ),
                    ExerciseItem(
                        name = "Elevated Deficit Calf Raises",
                        sets = "3",
                        reps = "15 reps",
                        equipment = "Base Blocks",
                        notes = "Balls of feet on edge of block for full stretch"
                    ),
                    ExerciseItem(
                        name = "Band Diagonal Woodchops & Plank",
                        sets = "3",
                        reps = "10 reps/side + 45s",
                        equipment = "Resistance Band + Blocks",
                        notes = "Rotational core strength and isometric stability"
                    )
                )
            )
        )
    )
}

class WorkoutChatViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val storage = WorkoutPlanStorage(application)
    private val imageStorage = ExerciseImageStorage(application)
    private val repository = OpenAiRepository()
    private val gson = Gson()

    private val _uiState = MutableStateFlow(
        WorkoutChatUiState(
            currentPlan = storage.loadWorkoutPlan() ?: createDefaultWorkoutPlan(),
            equipmentConfig = storage.loadEquipmentConfig(),
            daysPerWeek = storage.loadDaysPerWeek(),
            resetDayOfWeek = storage.loadResetDayOfWeek(),
            messages = listOf(
                ChatUiMessage(
                    sender = MessageSender.ASSISTANT,
                    text = "Welcome to your Calisthenics Strength & Fitness Coach. Your interactive routine is ready below."
                )
            )
        )
    )
    val uiState: StateFlow<WorkoutChatUiState> = _uiState.asStateFlow()

    init {
        storage.saveWorkoutPlan(_uiState.value.currentPlan)
        storage.saveEquipmentConfig(_uiState.value.equipmentConfig)
        storage.saveDaysPerWeek(_uiState.value.daysPerWeek)
        storage.saveResetDayOfWeek(_uiState.value.resetDayOfWeek)

        // Preload any day that is initially open on startup
        _uiState.value.currentPlan.days.firstOrNull { it.isExpanded }?.let { openDay ->
            preloadDayExerciseImages(openDay)
        }
    }

    fun toggleChatLog(show: Boolean? = null) {
        _uiState.update { it.copy(showChatLog = show ?: !it.showChatLog) }
    }

    fun toggleSettings(show: Boolean? = null) {
        _uiState.update { it.copy(showSettings = show ?: !it.showSettings) }
    }

    fun toggleDayExpansion(dayId: String) {
        var newlyOpenedDay: WorkoutDay? = null
        _uiState.update { state ->
            val updatedDays = state.currentPlan.days.map { day ->
                if (day.id == dayId) {
                    val nextExpanded = !day.isExpanded
                    if (nextExpanded) newlyOpenedDay = day
                    day.copy(isExpanded = nextExpanded)
                } else {
                    day
                }
            }
            val updatedPlan = state.currentPlan.copy(days = updatedDays)
            storage.saveWorkoutPlan(updatedPlan)
            state.copy(currentPlan = updatedPlan)
        }

        // Pre-fetch images in background for all workouts in the newly opened day
        newlyOpenedDay?.let { day ->
            preloadDayExerciseImages(day)
        }
    }

    fun preloadDayExerciseImages(day: WorkoutDay) {
        val apiKey = _uiState.value.apiKey.trim()
        if (apiKey.isEmpty()) return

        viewModelScope.launch {
            for (exercise in day.exercises) {
                // Skip if image is already generated and cached on disk
                if (imageStorage.loadExerciseImage(exercise.name) != null) continue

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
                }
            }
        }
    }

    fun toggleExerciseCompletion(dayId: String, exerciseId: String) {
        _uiState.update { state ->
            val updatedDays = state.currentPlan.days.map { day ->
                if (day.id == dayId) {
                    val updatedExercises = day.exercises.map { ex ->
                        if (ex.id == exerciseId) {
                            val nextCompleted = !ex.isCompleted
                            val timestamp = if (nextCompleted) System.currentTimeMillis() else null
                            ex.copy(isCompleted = nextCompleted, completedAtTimestamp = timestamp)
                        } else {
                            ex
                        }
                    }
                    day.copy(exercises = updatedExercises)
                } else {
                    day
                }
            }
            val updatedPlan = state.currentPlan.copy(days = updatedDays)
            storage.saveWorkoutPlan(updatedPlan)
            state.copy(currentPlan = updatedPlan)
        }
    }

    fun resetDayCompletion(dayId: String) {
        _uiState.update { state ->
            val updatedDays = state.currentPlan.days.map { day ->
                if (day.id == dayId) {
                    val clearedExercises = day.exercises.map {
                        it.copy(isCompleted = false, completedAtTimestamp = null)
                    }
                    day.copy(exercises = clearedExercises)
                } else {
                    day
                }
            }
            val updatedPlan = state.currentPlan.copy(days = updatedDays)
            storage.saveWorkoutPlan(updatedPlan)
            state.copy(currentPlan = updatedPlan)
        }
    }

    fun resetPlanToDefault() {
        val defaultPlan = createDefaultWorkoutPlan()
        val defaultEquipment = EquipmentConfig()
        storage.saveWorkoutPlan(defaultPlan)
        storage.saveEquipmentConfig(defaultEquipment)
        storage.saveDaysPerWeek(3)
        storage.saveResetDayOfWeek("Monday")
        imageStorage.clearAllImages()
        _uiState.update {
            it.copy(
                currentPlan = defaultPlan,
                equipmentConfig = defaultEquipment,
                daysPerWeek = 3,
                resetDayOfWeek = "Monday",
                messages = it.messages + ChatUiMessage(
                    sender = MessageSender.ASSISTANT,
                    text = "Plan reset to the default 3-day Base Bar, Base Blocks & Resistance Bands routine."
                ),
                errorMessage = null
            )
        }
    }

    fun updateResetDayOfWeek(newResetDay: String) {
        if (newResetDay == _uiState.value.resetDayOfWeek) return
        storage.saveResetDayOfWeek(newResetDay)
        _uiState.update { it.copy(resetDayOfWeek = newResetDay) }

        val days = _uiState.value.daysPerWeek
        val equip = _uiState.value.equipmentConfig.toEquipmentDescription()
        val prompt = "The user has set their training week RESET DAY to $newResetDay (this is the day each training week begins, and workouts do NOT roll over from the previous week). " +
                "Please dynamically align and schedule the $days workout sessions starting from $newResetDay onwards across the week, providing appropriate rest days and recovery between sessions. " +
                "Equip available: $equip. Return the complete updated WorkoutPlan JSON."
        sendMessage(prompt)
    }

    fun startNewTrainingWeek() {
        val currentPlan = _uiState.value.currentPlan
        val completedDaysCount = currentPlan.days.count { day -> day.exercises.all { it.isCompleted } && day.exercises.isNotEmpty() }
        val incompleteDaysCount = currentPlan.days.size - completedDaysCount
        val resetDay = _uiState.value.resetDayOfWeek
        val days = _uiState.value.daysPerWeek
        val equip = _uiState.value.equipmentConfig.toEquipmentDescription()

        // Uncompleted workouts do NOT roll over. Clear all completions and dynamically adjust the new week with AI.
        val clearedDays = currentPlan.days.map { day ->
            day.copy(exercises = day.exercises.map { it.copy(isCompleted = false) })
        }
        val clearedPlan = currentPlan.copy(days = clearedDays)
        storage.saveWorkoutPlan(clearedPlan)
        imageStorage.clearAllImages()
        _uiState.update { it.copy(currentPlan = clearedPlan) }

        val prompt = "NEW TRAINING WEEK STARTING (Reset Day: $resetDay). " +
                "In the previous week, the user completed $completedDaysCount of $days sessions ($incompleteDaysCount sessions were missed and are NOT rolled over). " +
                "Dynamically adapt and freshen up the $days-day workout routine for the new week starting on $resetDay. " +
                "If workouts were missed, adjust progression smoothly without overcompensating. " +
                "Strictly use available equipment: $equip. " +
                "Return the complete updated WorkoutPlan JSON with fresh progression."
        sendMessage(prompt)
    }

    fun updateDaysPerWeek(days: Int) {
        if (days == _uiState.value.daysPerWeek) return
        storage.saveDaysPerWeek(days)
        _uiState.update { it.copy(daysPerWeek = days) }

        val equip = _uiState.value.equipmentConfig.toEquipmentDescription()
        val prompt = "The user has adjusted their training frequency to $days DAYS PER WEEK. " +
                "Please regenerate and restructure the entire workout plan specifically into exactly $days distinct workout days. " +
                "Distribute muscle groups and exercise volume intelligently across $days days. " +
                "Strictly use only the user's available equipment: $equip. " +
                "Return the complete updated WorkoutPlan JSON with exactly $days items in the 'days' array."
        sendMessage(prompt)
    }

    fun updateEquipment(hasBands: Boolean, hasBar: Boolean, hasBlocks: Boolean) {
        val newConfig = EquipmentConfig(
            hasResistanceBands = hasBands,
            hasBaseBar = hasBar,
            hasBaseBlocks = hasBlocks
        )
        storage.saveEquipmentConfig(newConfig)
        _uiState.update { it.copy(equipmentConfig = newConfig) }

        val desc = newConfig.toEquipmentDescription()
        val days = _uiState.value.daysPerWeek
        val prompt = "The user has adjusted their available home equipment checkboxes to: $desc. " +
                "Please dynamically adapt and regenerate the entire $days-day workout plan. " +
                "Do NOT use any equipment that was unchecked. If an item is disabled, substitute with exercises that only use the remaining checked equipment or pure bodyweight (floor/wall). " +
                "Return the complete updated WorkoutPlan JSON."
        sendMessage(prompt)
    }

    fun makePlanHarder() {
        val equip = _uiState.value.equipmentConfig.toEquipmentDescription()
        sendMessage(
            "Please scale UP the difficulty of the entire workout plan to make it HARDER, strictly using only the user's available equipment: $equip. " +
                    "Use more challenging calisthenics progressions (e.g. archer push-ups, chest-to-bar pull-ups, deeper deficit dips, pistol squats, longer holds, higher band tension, or additional volume). " +
                    "Return the complete updated WorkoutPlan JSON."
        )
    }

    fun makePlanEasier() {
        val equip = _uiState.value.equipmentConfig.toEquipmentDescription()
        sendMessage(
            "Please scale DOWN the difficulty of the entire workout plan to make it EASIER and more accessible, strictly using only the user's available equipment: $equip. " +
                    "Provide regressions and beginner/intermediate friendly variations (e.g. heavier band assistance for pull-ups & dips, incline push-ups, knee raises, manageable rep ranges and generous rest). " +
                    "Return the complete updated WorkoutPlan JSON."
        )
    }

    fun sendUserFeedback(feedback: String) {
        val equip = _uiState.value.equipmentConfig.toEquipmentDescription()
        sendMessage(
            "USER FEEDBACK: \"$feedback\"\n\n" +
                    "Please adapt and update the workout plan to directly address and incorporate this feedback. " +
                    "Ensure all exercises strictly comply with the user's available equipment: $equip. " +
                    "Explain your coaching adjustments and return the updated WorkoutPlan JSON."
        )
    }

    fun sendMessage(userPrompt: String) {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty()) return

        val userMessage = ChatUiMessage(
            sender = MessageSender.USER,
            text = trimmed
        )

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                isGenerating = true,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            val currentState = _uiState.value
            val currentPlanJson = gson.toJson(currentState.currentPlan)
            val equipDesc = currentState.equipmentConfig.toEquipmentDescription()

            val days = currentState.daysPerWeek
            val systemInstruction = """
You are an expert calisthenics coach and workout designer.
The user is following a $days-day per week home calisthenics routine.
Current user equipment: $equipDesc.

EQUIPMENT CAPABILITY & SAFETY REALISM RULES (CRITICAL):
1. BASE BLOCKS DEFINITION:
   - Base Blocks are low, compact elevation blocks (similar to yoga blocks).
   - VALID Base Block exercises: Deficit push-ups (hands on blocks for deeper chest stretch), pike push-ups (hands on blocks), elevating rear foot in Bulgarian split squats, or elevating toes for calf raises.
   - FORBIDDEN: NEVER assign hanging, pulling, or body-suspension exercises on Base Blocks. For example, NEVER assign "Inverted Rows on Base Blocks", "Pull-ups on Base Blocks", or full bar dips on blocks. A block cannot hang or support suspended pulling.

2. STRICT EQUIPMENT FEASIBILITY & OMISSION RULES:
   - If an exercise cannot be safely, realistically, and effectively performed with the currently selected equipment ($equipDesc), you MUST OMIT IT and replace it with a feasible movement.
   - IF BASE BAR IS UNCHECKED / MISSING:
     * OMIT ALL pull-ups, chin-ups, hanging knee/leg raises, and bar dips.
     * DO NOT substitute with unrealistic alternatives like "rows on blocks".
     * Replace with band-anchored rows (stepping on band or anchored to a door/post), bent-over band rows, reverse snow angels on the floor, floor push-ups, or floor hollow-body holds / leg flutters.
   - IF RESISTANCE BANDS ARE UNCHECKED / MISSING:
     * OMIT band-assisted exercises, band pull-aparts, face pulls, and band lat pulldowns.
     * Use bodyweight-only equivalents (e.g. scapular shrugs on bar, prone Y-T-W raises on the floor).
   - IF BASE BLOCKS ARE UNCHECKED / MISSING:
     * OMIT deficit push-ups or block-elevated split squats; use standard floor push-ups and floor split squats.
   - IF NO EQUIPMENT SELECTED (Pure Bodyweight):
     * Strictly use floor and wall calisthenics (push-ups, squats, lunges, pike push-ups, planks, hollow holds, superman/Y-T-W back extensions).

CRITICAL RESPONSE FORMAT:
Respond with TWO parts separated by the delimiter `===WORKOUT_PLAN_JSON===`:

PART 1: A concise summary of the adjustments made and coaching advice (this is logged in the user's AI coach log).
PART 2: Exactly `===WORKOUT_PLAN_JSON===` followed by the complete updated valid JSON object representing the modified WorkoutPlan.

The WorkoutPlan JSON schema is:
{
  "title": "String",
  "subtitle": "String",
  "coachTips": "String",
  "days": [
    {
      "id": "String",
      "dayTitle": "String",
      "focus": "String",
      "isExpanded": true,
      "exercises": [
        {
          "id": "String",
          "name": "String",
          "sets": "String",
          "reps": "String",
          "equipment": "String",
          "notes": "String",
          "isCompleted": false
        }
      ]
    }
  ]
}

Current WorkoutPlan JSON for reference:
$currentPlanJson
            """.trimIndent()

            val apiMessages = mutableListOf<ApiChatMessage>()
            apiMessages.add(ApiChatMessage(role = "system", content = systemInstruction))

            // Keep conversation context
            val history = currentState.messages.takeLast(10)
            for (msg in history) {
                if (msg.isError) continue
                when (msg.sender) {
                    MessageSender.USER -> apiMessages.add(ApiChatMessage(role = "user", content = msg.text))
                    MessageSender.ASSISTANT -> apiMessages.add(ApiChatMessage(role = "assistant", content = msg.text))
                }
            }

            val result = repository.getChatCompletion(
                apiKey = currentState.apiKey,
                messages = apiMessages
            )

            result.onSuccess { responseText ->
                if (responseText.contains("===WORKOUT_PLAN_JSON===")) {
                    val parts = responseText.split("===WORKOUT_PLAN_JSON===")
                    val chatReply = parts[0].trim()
                    val rawJson = parts.getOrNull(1)?.trim() ?: ""
                    val cleanedJson = rawJson.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()

                    val parsedPlan = try {
                        gson.fromJson(cleanedJson, WorkoutPlan::class.java)
                    } catch (_: Exception) {
                        null
                    }

                    if (parsedPlan != null && parsedPlan.days.isNotEmpty()) {
                        storage.saveWorkoutPlan(parsedPlan)
                        // Workout plan has been updated by OpenAI; clear cached images of old workouts
                        imageStorage.clearAllImages()
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                currentPlan = parsedPlan,
                                messages = it.messages + ChatUiMessage(
                                    sender = MessageSender.ASSISTANT,
                                    text = chatReply.ifEmpty { "Plan updated successfully according to your preferences!" }
                                )
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                messages = it.messages + ChatUiMessage(
                                    sender = MessageSender.ASSISTANT,
                                    text = responseText
                                )
                            )
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            messages = it.messages + ChatUiMessage(
                                sender = MessageSender.ASSISTANT,
                                text = responseText
                            )
                        )
                    }
                }
            }.onFailure { err ->
                val errorMsg = "Error: ${err.localizedMessage ?: "Failed to reach OpenAI."}"
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = errorMsg,
                        messages = it.messages + ChatUiMessage(
                            sender = MessageSender.ASSISTANT,
                            text = errorMsg,
                            isError = true
                        )
                    )
                }
            }
        }
    }
}
