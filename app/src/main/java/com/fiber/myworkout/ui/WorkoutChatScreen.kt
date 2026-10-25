package com.fiber.myworkout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fiber.myworkout.data.ExerciseItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutChatScreen(
    viewModel: WorkoutChatViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedExerciseForGuide by remember { mutableStateOf<ExerciseItem?>(null) }
    var selectedDayIdForGuide by remember { mutableStateOf<String?>(null) }

    // Launcher for handling Google Drive OAuth user consent prompt
    val driveConsentLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onDriveConsentResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    // Launch consent prompt as soon as Google Play Services returns UserRecoverableAuthException
    androidx.compose.runtime.LaunchedEffect(uiState.driveConsentIntent) {
        uiState.driveConsentIntent?.let { intent ->
            driveConsentLauncher.launch(intent)
        }
    }

    // If user has not signed in and has not chosen to continue as guest, present Google Sign-In Screen
    if (!uiState.hasPassedAuthGate && uiState.userProfile == null) {
        GoogleSignInScreen(
            isSigningIn = uiState.isSigningIn,
            errorMessage = uiState.errorMessage,
            onSignInClick = { viewModel.signInWithGoogle() },
            onContinueAsGuest = { viewModel.continueAsGuest() }
        )
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FitnessCenter,
                                    contentDescription = "Calisthenics",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Home Calisthenics Coach",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Dynamic Plan • Real-time AI Updates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    // Open AI Coach Feedback & Chat Sheet
                    // Training Session History Dialog
                    IconButton(onClick = { viewModel.toggleSessionHistory(true) }) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Training Session History"
                        )
                    }
                    IconButton(onClick = { viewModel.toggleChatLog(true) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = "Coach Chat & Feedback"
                        )
                    }
                    // Open Schedule & Frequency Settings
                    IconButton(onClick = { viewModel.toggleSettings(true) }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Schedule & Week Settings"
                        )
                    }
                    IconButton(onClick = { viewModel.resetPlanToDefault() }) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset Plan to Default"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Live Status Banner when AI is thinking / adapting plan
            if (uiState.isGenerating) {
                GeneratingStatusBar()
            }

            // Live Garmin HRM-Dual Heart Rate Monitor Strip with Play / Pause / Stop Icon Buttons
            HrmLiveBar(
                hrmState = uiState.hrmState,
                isTrainingActive = uiState.isTrainingActive,
                isTrainingPaused = uiState.isTrainingPaused,
                activeSession = uiState.activeSession,
                onConnectClick = {
                    if (uiState.hrmState.connectionState == com.fiber.myworkout.ble.HrmConnectionState.CONNECTED) {
                        viewModel.disconnectHrm()
                    } else {
                        viewModel.connectHrm()
                    }
                },
                onStartTraining = { viewModel.startTrainingSession() },
                onPauseTraining = { viewModel.pauseTrainingSession() },
                onResumeTraining = { viewModel.resumeTrainingSession() },
                onStopTraining = { viewModel.stopTrainingSession() },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )

            // Main Interactive View: Interactive Workout Plan Card
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Interactive Workout Plan Card with Tables, Accordions & Difficulty Adjusters
                item(key = "interactive_plan_card") {
                    WorkoutPlanInteractiveCard(
                        plan = uiState.currentPlan,
                        onToggleDay = { dayId -> viewModel.toggleDayExpansion(dayId) },
                        onToggleExercise = { dayId, exId -> viewModel.toggleExerciseCompletion(dayId, exId) },
                        onResetDay = { dayId -> viewModel.resetDayCompletion(dayId) },
                        onSelectExercise = { exercise ->
                            val parentDay = uiState.currentPlan.days.firstOrNull { day ->
                                day.exercises.any { it.id == exercise.id }
                            }
                            selectedDayIdForGuide = parentDay?.id
                            selectedExerciseForGuide = exercise
                        },
                        onMakeHarder = { viewModel.makePlanHarder() },
                        onMakeEasier = { viewModel.makePlanEasier() },
                        isGenerating = uiState.isGenerating
                    )
                }
            }
        }
    }

    // Exercise Instruction Guide Popup Dialog with Embedded YouTube Player
    selectedExerciseForGuide?.let { exercise ->
        ExerciseGuideDialog(
            exercise = exercise,
            onDismiss = {
                selectedExerciseForGuide = null
                selectedDayIdForGuide = null
            },
            onToggleCompletion = {
                selectedDayIdForGuide?.let { dayId ->
                    viewModel.toggleExerciseCompletion(dayId, exercise.id)
                }
            }
        )
    }

    // Separate View: Schedule, Reset Day, Equipment & Remote Database Settings Sheet
    if (uiState.showSettings) {
        ScheduleSettingsBottomSheet(
            currentDays = uiState.daysPerWeek,
            onDaysSelected = { days -> viewModel.updateDaysPerWeek(days) },
            currentResetDay = uiState.resetDayOfWeek,
            onResetDaySelected = { resetDay -> viewModel.updateResetDayOfWeek(resetDay) },
            equipmentConfig = uiState.equipmentConfig,
            onEquipmentChange = { hasBands, hasBar, hasBlocks ->
                viewModel.updateEquipment(hasBands, hasBar, hasBlocks)
            },
            useLocalDebugServer = uiState.useLocalDebugServer,
            onToggleUseLocalDebugServer = { useLocal -> viewModel.toggleUseLocalDebugServer(useLocal) },
            customDebugServerUrl = uiState.customDebugServerUrl,
            onCustomDebugServerUrlChange = { url -> viewModel.updateCustomDebugServerUrl(url) },
            onTriggerSync = { viewModel.triggerRemoteSync() },
            isSyncing = uiState.isSyncing,
            lastSyncStatus = uiState.lastSyncStatus,
            isDriveSyncing = uiState.isDriveSyncing,
            lastDriveSyncStatus = uiState.lastDriveSyncStatus,
            onSyncToGoogleDrive = { viewModel.syncToGoogleDrive() },
            onRestoreFromGoogleDrive = { viewModel.restoreFromGoogleDrive() },
            userProfile = uiState.userProfile,
            isSigningIn = uiState.isSigningIn,
            onSignInWithGoogle = { viewModel.signInWithGoogle() },
            onSignOut = { viewModel.signOut() },
            onStartNewWeek = { viewModel.startNewTrainingWeek() },
            isGenerating = uiState.isGenerating,
            onDismiss = { viewModel.toggleSettings(false) }
        )
    }

    // Separate View: Model prompt & feedback conversation sheet
    if (uiState.showChatLog) {
        AiCoachLogBottomSheet(
            messages = uiState.messages,
            isGenerating = uiState.isGenerating,
            onSendFeedback = { feedbackText ->
                viewModel.sendUserFeedback(feedbackText)
            },
            onDismiss = { viewModel.toggleChatLog(false) }
        )
    }

    // Separate View: Training Session History Dialog
    if (uiState.showSessionHistory) {
        TrainingSessionHistoryDialog(
            sessions = uiState.sessionHistory,
            onDismiss = { viewModel.toggleSessionHistory(false) }
        )
    }
}

@Composable
fun GeneratingStatusBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "AI is dynamically restructuring your workout plan...",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
