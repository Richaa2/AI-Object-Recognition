package com.richaa2.aiobjectrecognition.presentation

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.ViewState
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.ViewIntent
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.DetectionStrategy
import com.richaa2.aiobjectrecognition.presentation.components.CameraPreview
import com.richaa2.aiobjectrecognition.presentation.components.ObjectOverlay

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ObjectDetectionScreen(
    viewModel: ObjectDetectionViewModel = viewModel()
) {
    val viewState by viewModel.viewState.collectAsStateWithLifecycle()
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)

    LaunchedEffect(Unit) {
        if (!cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (cameraPermissionState.status.isGranted) {
            CameraPreview(
                modifier = Modifier.fillMaxSize(),
                onFrame = { imageProxy ->
                    viewModel.processFrame(imageProxy)
                }
            )

            ObjectOverlay(
                detectedObjects = viewState.detectedObjects,
                modifier = Modifier.fillMaxSize(),
                sourceImageWidth = viewState.sourceImageWidth,
                sourceImageHeight = viewState.sourceImageHeight
            )

            TopControls(
                viewState = viewState,
                onIntent = viewModel::handleIntent,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            BottomStats(
                viewState = viewState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else {
            PermissionRequestScreen(
                onRequestPermission = { cameraPermissionState.launchPermissionRequest() }
            )
        }
    }
}

@Composable
fun TopControls(
    viewState: ViewState,
    onIntent: (ViewIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "AI OBJECT RECOGNITION",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StrategyButton(
                text = "ML KIT",
                isSelected = viewState.detectionStrategy == DetectionStrategy.ML_KIT,
                onClick = { onIntent(ViewIntent.SwitchStrategy(DetectionStrategy.ML_KIT)) }
            )

            StrategyButton(
                text = "TENSORFLOW LITE",
                isSelected = viewState.detectionStrategy == DetectionStrategy.TENSOR_FLOW_LITE,
                onClick = { onIntent(ViewIntent.SwitchStrategy(DetectionStrategy.TENSOR_FLOW_LITE)) }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (viewState.isDetecting) {
                    onIntent(ViewIntent.StopDetection)
                } else {
                    onIntent(ViewIntent.StartDetection)
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (viewState.isDetecting) Color.White else Color.Black,
                contentColor = if (viewState.isDetecting) Color.Black else Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .border(2.dp, Color.White, RoundedCornerShape(8.dp)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = if (viewState.isDetecting) "STOP DETECTION" else "START DETECTION",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StrategyButton(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .border(
                width = 2.dp,
                color = if (isSelected) Color.White else Color.Gray,
                shape = RoundedCornerShape(8.dp)
            )
            .background(
                color = if (isSelected) Color.White else Color.Black,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (isSelected) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun BottomStats(
    viewState: ViewState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(start = 16.dp, end = 16.dp)
            .navigationBarsPadding()

    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatItem(
                label = "OBJECTS",
                value = viewState.detectedObjects.size.toString()
            )

            StatItem(
                label = "FPS",
                value = viewState.fps.toString()
            )

            StatItem(
                label = "STATUS",
                value = if (viewState.isDetecting) "ACTIVE" else "IDLE"
            )
        }

        if (viewState.detectedObjects.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = Color.White, thickness = 1.dp)
            Spacer(modifier = Modifier.height(8.dp))

            viewState.detectedObjects.take(3).forEach { obj ->
                Text(
                    text = "${obj.label}: ${(obj.confidence * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = Color.Gray,
            fontSize = 10.sp
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun PermissionRequestScreen(onRequestPermission: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "CAMERA PERMISSION REQUIRED",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "GRANT PERMISSION",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
