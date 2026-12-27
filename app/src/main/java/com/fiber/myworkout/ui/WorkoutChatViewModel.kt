package com.fiber.myworkout.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fiber.myworkout.ble.GarminHrmManager
import com.fiber.myworkout.ble.HeartRateSample
import com.fiber.myworkout.ble.HrmUiState
import com.fiber.myworkout.ble.TrainingSession
import com.fiber.myworkout.data.ApiChatMessage
import com.fiber.myworkout.data.EquipmentConfig
import com.fiber.myworkout.data.ExerciseItem
import com.fiber.myworkout.data.OpenAiRepository
import com.fiber.myworkout.data.RemoteSyncClient
import com.fiber.myworkout.data.SyncPayload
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
    val hrmState: HrmUiState = HrmUiState(),
    val activeSession: TrainingSession? = null,
    val isTrainingActive: Boolean = false,
    val isTrainingPaused: Boolean = false,
    val lastCompletedSession: TrainingSession? = null,
    val sessionHistory: List<TrainingSession> = emptyList(),
    val showSessionHistory: Boolean = false,
    val messages: List<ChatUiMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val showChatLog: Boolean = false,
    val showSettings: Boolean = false,
    val userProfile: com.fiber.myworkout.auth.UserProfile? = null,
    val isSigningIn: Boolean = false,
    val hasPassedAuthGate: Boolean = false,
    val useLocalDebugServer: Boolean = false,
    val customDebugServerUrl: String = WorkoutPlanStorage.DEFAULT_LOCAL_DEBUG_SERVER_URL,
    val isSyncing: Boolean = false,
    val lastSyncStatus: String? = null,
    val isDriveSyncing: Boolean = false,
    val lastDriveSyncStatus: String? = null,
    val driveConsentIntent: android.content.Intent? = null,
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
                        name = "Bulgarian Split Squats",
                        sets = "3",
                        reps = "8–10 reps/leg",
                        equipment = "Bodyweight (Chair, couch, or block)",
                        notes = "Elevate rear foot on any chair, couch, step, or block"
                    ),
                    ExerciseItem(
                        name = "Heavy Banded Romanian Deadlifts",
                        sets = "3",
                        reps = "10–12 reps",
                        equipment = "Resistance Band (or single-leg bodyweight)",
                        notes = "Hinge hips backward; keep spine neutral"
                    ),
                    ExerciseItem(
                        name = "Deep Bodyweight Squats / Jump Squats",
                        sets = "3",
                        reps = "12–15 reps",
                        equipment = "Bodyweight",
                        notes = "Full depth, explosive extension at the top"
                    ),
                    ExerciseItem(
                        name = "Elevated Calf Raises",
                        sets = "3",
                        reps = "15 reps",
                        equipment = "Any Step / Ledge",
                        notes = "Balls of feet on a step, book, or ledge for full calf stretch"
                    ),
                    ExerciseItem(
                        name = "Diagonal Woodchops & Plank",
                        sets = "3",
                        reps = "10 reps/side + 45s",
                        equipment = "Resistance Band (or floor)",
                        notes = "Core anti-rotational strength and isometric stability"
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
    private val hrmManager = GarminHrmManager(application)
    private val repository = OpenAiRepository()
    private val syncClient = RemoteSyncClient()
    private val authManager = com.fiber.myworkout.auth.GoogleAuthManager(application)
    private val driveSyncManager = com.fiber.myworkout.auth.GoogleDriveSyncManager(application)
    private val gson = Gson()

    private val _uiState = MutableStateFlow(
        WorkoutChatUiState(
            currentPlan = storage.loadWorkoutPlan() ?: createDefaultWorkoutPlan(),
            equipmentConfig = storage.loadEquipmentConfig(),
            daysPerWeek = storage.loadDaysPerWeek(),
            resetDayOfWeek = storage.loadResetDayOfWeek(),
            useLocalDebugServer = storage.loadUseLocalDebugServer(),
            customDebugServerUrl = storage.loadCustomDebugServerUrl(),
            sessionHistory = storage.loadTrainingSessions(),
            userProfile = storage.loadUserProfile(),
            hasPassedAuthGate = storage.loadUserProfile() != null,
            apiKey = com.fiber.myworkout.data.LlmConfigStorage.loadApiKey(application),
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
        storage.saveUseLocalDebugServer(_uiState.value.useLocalDebugServer)
        storage.saveCustomDebugServerUrl(_uiState.value.customDebugServerUrl)

        // Observe Garmin HRM Dual state changes and sample heart rate during active workouts
        viewModelScope.launch {
            hrmManager.hrmState.collect { hrm ->
                _uiState.update { state ->
                    val bpm = hrm.heartRateBpm
                    val updatedSession = if (state.isTrainingActive && state.activeSession != null && bpm != null) {
                        state.activeSession.copy(
                            samples = state.activeSession.samples + HeartRateSample(bpm = bpm)
                        )
                    } else {
                        state.activeSession
                    }
                    state.copy(hrmState = hrm, activeSession = updatedSession)
                }
            }
        }
    }

    fun startTrainingSession() {
        val newSession = _uiState.value.activeSession ?: TrainingSession(startTime = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                isTrainingActive = true,
                isTrainingPaused = false,
                activeSession = newSession
            )
        }
        // If not connected, start connecting immediately
        if (_uiState.value.hrmState.connectionState == com.fiber.myworkout.ble.HrmConnectionState.DISCONNECTED) {
            connectHrm()
        }
    }

    fun pauseTrainingSession() {
        _uiState.update { it.copy(isTrainingPaused = true) }
    }

    fun resumeTrainingSession() {
        _uiState.update { it.copy(isTrainingPaused = false) }
    }

    fun stopTrainingSession() {
        val currentSession = _uiState.value.activeSession
        val completedSession = currentSession?.copy(endTime = System.currentTimeMillis())

        if (completedSession != null) {
            storage.saveTrainingSession(completedSession)
        }

        _uiState.update {
            it.copy(
                isTrainingActive = false,
                isTrainingPaused = false,
                activeSession = null,
                lastCompletedSession = completedSession,
                sessionHistory = storage.loadTrainingSessions()
            )
        }

        // When HR samples are collected, adapt the remaining days of the week based on cardiovascular strain
        completedSession?.let { session ->
            if (session.samples.isNotEmpty()) {
                val avg = session.avgBpm ?: 0
                val max = session.maxBpm ?: 0
                val min = session.minBpm ?: 0
                val mins = session.durationSeconds / 60
                val secs = session.durationSeconds % 60
                val durationStr = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"

                val prompt = "TRAINING SESSION COMPLETED & HEART RATE STATS COLLECTED (Garmin HRM-Dual):\n" +
                        "- Duration: $durationStr\n" +
                        "- Average Heart Rate: $avg BPM\n" +
                        "- Peak Heart Rate: $max BPM\n" +
                        "- Min Heart Rate: $min BPM\n" +
                        "- Total Data Samples: ${session.samples.size}\n\n" +
                        "ACTION REQUIRED: Analyze this cardiovascular and intensity strain:\n" +
                        "1. If average/peak HR indicates very high strain/fatigue (e.g. sustained high heart rate near threshold), dynamically adjust only the FUTURE UNCOMPLETED days of the week by slightly lowering volume/intensity, prioritizing active recovery, or adjusting rep/rest periods.\n" +
                        "2. If heart rate was low/moderate and comfortably within aerobic recovery ranges, adjust upcoming days to progressively challenge strength and muscular endurance.\n" +
                        "3. CRITICAL: Strictly leave any completed workouts and completed days untouched (DO NOT change or reset completed workouts).\n" +
                        "4. Provide coaching feedback explaining how the future workouts were calibrated based on these HR stats, and return the updated WorkoutPlan JSON."
                sendMessage(prompt)
            }
        }

        // Trigger background sync to remote server when training session finishes
        triggerRemoteSync()
    }

    fun toggleUseLocalDebugServer(useLocal: Boolean) {
        storage.saveUseLocalDebugServer(useLocal)
        _uiState.update { it.copy(useLocalDebugServer = useLocal) }
    }

    fun updateCustomDebugServerUrl(url: String) {
        val clean = url.trim()
        storage.saveCustomDebugServerUrl(clean)
        _uiState.update { it.copy(customDebugServerUrl = clean) }
    }

    fun triggerRemoteSync() {
        val state = _uiState.value
        val serverUrl = if (state.useLocalDebugServer) {
            state.customDebugServerUrl.trim()
        } else {
            WorkoutPlanStorage.DEFAULT_PRODUCTION_SERVER_URL
        }

        if (serverUrl.isEmpty()) return

        _uiState.update { it.copy(isSyncing = true, lastSyncStatus = "Syncing...") }

        viewModelScope.launch {
            val state = _uiState.value
            // Send all locally stored sessions that the remote database may not have yet
            val sessionsToSync = state.sessionHistory
            val userId = state.userProfile?.email ?: state.userProfile?.id ?: "default_user"
            // The server only accepts Google-authenticated syncs, so guests cannot sync remotely.
            val profile = state.userProfile
            val idToken = profile?.let { authManager.refreshIdToken().getOrNull() ?: it.idToken }
            if (idToken == null) {
                _uiState.update { it.copy(isSyncing = false, lastSyncStatus = "Sign in with Google to sync") }
                return@launch
            }
            val payload = SyncPayload(
                userId = userId,
                workoutPlan = state.currentPlan,
                equipmentConfig = state.equipmentConfig,
                daysPerWeek = state.daysPerWeek,
                resetDayOfWeek = state.resetDayOfWeek,
                trainingSessions = sessionsToSync
            )

            val result = syncClient.sync(serverUrl, payload, idToken)
            result.onSuccess { response ->
                // Merge sessions from server into local history safely handling any null lists
                val serverSessions = response.allSessions ?: emptyList()
                val localSessions = state.sessionHistory ?: emptyList()
                val mergedSessions = (serverSessions + localSessions)
                    .distinctBy { it.id }
                    .sortedByDescending { it.startTime }

                mergedSessions.forEach { storage.saveTrainingSession(it) }

                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        sessionHistory = mergedSessions,
                        lastSyncStatus = "Synced at ${java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(response.serverTimestamp))}"
                    )
                }
            }.onFailure { err ->
                val errorMsg = err.localizedMessage ?: "Network error"
                val displayMsg = if (errorMsg.contains("403", ignoreCase = true)) {
                    "Sync denied: Account is not on the authorized whitelist"
                } else {
                    "Sync failed: $errorMsg"
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        lastSyncStatus = displayMsg
                    )
                }
            }
        }
    }

    fun syncToGoogleDrive() {
        val user = _uiState.value.userProfile
        if (user == null) {
            _uiState.update { it.copy(lastDriveSyncStatus = "Sign in with Google required") }
            return
        }

        _uiState.update { it.copy(isDriveSyncing = true, lastDriveSyncStatus = "Backing up to Drive...") }

        viewModelScope.launch {
            val state = _uiState.value
            val backupPayload = com.fiber.myworkout.data.DriveBackupPayload(
                version = 1,
                exportedAt = System.currentTimeMillis(),
                workoutPlan = state.currentPlan,
                equipmentConfig = state.equipmentConfig,
                daysPerWeek = state.daysPerWeek,
                resetDayOfWeek = state.resetDayOfWeek,
                trainingSessions = state.sessionHistory
            )

            val result = driveSyncManager.backupToGoogleDrive(user.email, backupPayload)
            result.onSuccess { timestamp ->
                val timeStr = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
                _uiState.update {
                    it.copy(
                        isDriveSyncing = false,
                        lastDriveSyncStatus = "Backed up to Drive at $timeStr"
                    )
                }
            }.onFailure { err ->
                if (err is com.fiber.myworkout.auth.DriveConsentRequiredException) {
                    _uiState.update {
                        it.copy(
                            isDriveSyncing = false,
                            driveConsentIntent = err.consentIntent,
                            lastDriveSyncStatus = "Google Drive authorization required"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isDriveSyncing = false,
                            lastDriveSyncStatus = "Drive sync failed: ${err.localizedMessage ?: "Permission / network error"}"
                        )
                    }
                }
            }
        }
    }

    fun onDriveConsentResult(granted: Boolean) {
        _uiState.update { it.copy(driveConsentIntent = null) }
        if (granted) {
            syncToGoogleDrive()
        } else {
            _uiState.update { it.copy(lastDriveSyncStatus = "Drive permission was not granted") }
        }
    }

    fun restoreFromGoogleDrive() {
        val user = _uiState.value.userProfile
        if (user == null) {
            _uiState.update { it.copy(lastDriveSyncStatus = "Sign in with Google required") }
            return
        }

        _uiState.update { it.copy(isDriveSyncing = true, lastDriveSyncStatus = "Restoring from Drive...") }

        viewModelScope.launch {
            val result = driveSyncManager.restoreFromGoogleDrive(user.email)
            result.onSuccess { restored ->
                storage.saveWorkoutPlan(restored.workoutPlan)
                storage.saveEquipmentConfig(restored.equipmentConfig)
                storage.saveDaysPerWeek(restored.daysPerWeek)
                storage.saveResetDayOfWeek(restored.resetDayOfWeek)
                restored.trainingSessions.forEach { storage.saveTrainingSession(it) }

                _uiState.update {
                    it.copy(
                        isDriveSyncing = false,
                        currentPlan = restored.workoutPlan,
                        equipmentConfig = restored.equipmentConfig,
                        daysPerWeek = restored.daysPerWeek,
                        resetDayOfWeek = restored.resetDayOfWeek,
                        sessionHistory = storage.loadTrainingSessions(),
                        lastDriveSyncStatus = "Restored successfully from Drive"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDriveSyncing = false,
                        lastDriveSyncStatus = "Restore failed: ${err.localizedMessage ?: "No backup found"}"
                    )
                }
            }
        }
    }

    fun signInWithGoogle() {
        _uiState.update { it.copy(isSigningIn = true) }
        viewModelScope.launch {
            val result = authManager.signInWithGoogle()
            result.onSuccess { profile ->
                storage.saveUserProfile(profile)
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        userProfile = profile,
                        hasPassedAuthGate = true
                    )
                }
                // Trigger sync immediately with user profile id
                triggerRemoteSync()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        errorMessage = "Google sign-in cancelled or failed: ${err.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun continueAsGuest() {
        _uiState.update { it.copy(hasPassedAuthGate = true) }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager.signOut()
            storage.saveUserProfile(null)
            _uiState.update { it.copy(userProfile = null, hasPassedAuthGate = false) }
        }
    }

    fun connectHrm() {
        hrmManager.startScan()
    }

    fun disconnectHrm() {
        hrmManager.disconnect()
    }

    override fun onCleared() {
        super.onCleared()
        hrmManager.disconnect()
    }

    fun toggleChatLog(show: Boolean? = null) {
        _uiState.update { it.copy(showChatLog = show ?: !it.showChatLog) }
    }

    fun toggleSessionHistory(show: Boolean? = null) {
        _uiState.update { it.copy(showSessionHistory = show ?: !it.showSessionHistory) }
    }

    fun toggleSettings(show: Boolean? = null) {
        _uiState.update { it.copy(showSettings = show ?: !it.showSettings) }
    }

    fun toggleDayExpansion(dayId: String) {
        _uiState.update { state ->
            val updatedDays = state.currentPlan.days.map { day ->
                if (day.id == dayId) {
                    day.copy(isExpanded = !day.isExpanded)
                } else {
                    day
                }
            }
            val updatedPlan = state.currentPlan.copy(days = updatedDays)
            storage.saveWorkoutPlan(updatedPlan)
            state.copy(currentPlan = updatedPlan)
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

EQUIPMENT FLEXIBILITY & REALISM RULES (CRITICAL):
1. EQUIPMENT IS OPTIONAL & HOME-FLEXIBLE:
   - Specific branded equipment is ALWAYS optional. Do NOT force unnatural or rigid equipment assignments.
   - For example:
     * Never specify "Bulgarian split squats with base blocks" — any common elevated household platform will do (chair, couch, ottoman, bed edge, stair step, or block). Simply label equipment as "Bodyweight (Chair, step, or couch)".
     * Calf raises only require any step, stair, ledge, or flat floor.
     * Dips can be performed on the Base Bar, parallel surfaces, between sturdy chairs, or on a bench.
     * Deficit push-ups can use blocks, books, or standard floor push-ups.

2. BASE BLOCKS DEFINITION:
   - Base Blocks are low, compact elevation blocks (similar to yoga blocks).
   - They are primarily for hands elevation in push-ups or optional foot elevation.
   - FORBIDDEN: NEVER assign hanging, pulling, or body-suspension exercises on Base Blocks (e.g. NEVER "Inverted Rows on Base Blocks" or "Pull-ups on Base Blocks").

3. STRICT EQUIPMENT FEASIBILITY & OMISSION RULES:
   - If an exercise cannot be safely, realistically, and effectively performed without equipment that is unchecked in the user's settings ($equipDesc), OMIT IT and replace with a bodyweight or available-gear alternative.
   - IF BASE BAR IS UNCHECKED:
     * OMIT ALL pull-ups, chin-ups, hanging knee/leg raises, and bar dips.
     * Substitute with band-anchored rows, bent-over rows, prone Y-T-W floor raises, floor push-ups, or floor hollow-body holds.
   - IF RESISTANCE BANDS ARE UNCHECKED:
     * OMIT band-assisted exercises, band pull-aparts, face pulls, and band lat pulldowns.
     * Use bodyweight-only equivalents (e.g. scapular shrugs on bar, prone Y-T-W raises on the floor).
   - IF NO EQUIPMENT SELECTED (Pure Bodyweight):
     * Strictly use floor, wall, and common home surfaces (push-ups, squats, lunges, pike push-ups, planks, hollow holds, superman/Y-T-W back extensions).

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
                        // PRESERVE COMPLETED DAYS: Keep completed exercises, checkmarks & timestamps intact
                        val mergedDays = parsedPlan.days.mapIndexed { index, newDay ->
                            val existingDay = currentState.currentPlan.days.getOrNull(index)
                            val isExistingDayCompleted = existingDay != null &&
                                    existingDay.exercises.isNotEmpty() &&
                                    existingDay.exercises.all { it.isCompleted }

                            if (isExistingDayCompleted) {
                                // Strictly keep the already completed day as-is
                                existingDay
                            } else {
                                // For upcoming/uncompleted days, preserve any individual completed exercises if names match
                                val updatedExercises = newDay.exercises.map { newEx ->
                                    val match = existingDay?.exercises?.firstOrNull {
                                        it.name.equals(newEx.name, ignoreCase = true)
                                    }
                                    if (match?.isCompleted == true) {
                                        newEx.copy(
                                            isCompleted = true,
                                            completedAtTimestamp = match.completedAtTimestamp
                                        )
                                    } else {
                                        newEx
                                    }
                                }
                                newDay.copy(exercises = updatedExercises)
                            }
                        }

                        val finalPlan = parsedPlan.copy(days = mergedDays)
                        storage.saveWorkoutPlan(finalPlan)

                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                currentPlan = finalPlan,
                                messages = it.messages + ChatUiMessage(
                                    sender = MessageSender.ASSISTANT,
                                    text = chatReply.ifEmpty { "Future workouts adjusted based on your heart rate stats!" }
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
                val errorMsg = "Error: ${err.localizedMessage ?: "Failed to reach AI service."}"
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
