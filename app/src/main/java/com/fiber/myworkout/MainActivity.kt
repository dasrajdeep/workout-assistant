package com.fiber.myworkout

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.fiber.myworkout.ui.WorkoutChatScreen
import com.fiber.myworkout.ui.theme.MyWorkoutTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyWorkoutTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    WorkoutChatScreen()
                }
            }
        }
    }
}