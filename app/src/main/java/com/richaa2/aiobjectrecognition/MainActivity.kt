package com.richaa2.aiobjectrecognition

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionScreen
import com.richaa2.aiobjectrecognition.ui.theme.AIObjectRecognitionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AIObjectRecognitionTheme() {
                ObjectDetectionScreen()
            }
        }
    }
}