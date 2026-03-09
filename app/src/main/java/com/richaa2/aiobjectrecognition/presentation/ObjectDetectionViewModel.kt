package com.richaa2.aiobjectrecognition.presentation

import android.app.Application
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.richaa2.aiobjectrecognition.data.detector.MLKitObjectDetector
import com.richaa2.aiobjectrecognition.data.detector.TensorFlowLiteDetector
import com.richaa2.aiobjectrecognition.domain.detector.ObjectDetector
import com.richaa2.aiobjectrecognition.domain.model.DetectedObject
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.ViewState
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.ViewIntent
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.ViewEffect
import com.richaa2.aiobjectrecognition.presentation.ObjectDetectionContract.DetectionStrategy
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ObjectDetectionViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        private const val TAG = "ObjectDetectionVM"
    }

    private val _viewState = MutableStateFlow(ViewState())
    val viewState: StateFlow<ViewState> = _viewState.asStateFlow()

    private val _viewEffect = MutableSharedFlow<ViewEffect>()
    val viewEffect: SharedFlow<ViewEffect> = _viewEffect.asSharedFlow()

    private var currentDetector: ObjectDetector? = null
    private var lastFrameTime = System.currentTimeMillis()
    private var frameCount = 0

    init {
        initializeDetector(DetectionStrategy.ML_KIT)
    }

    fun handleIntent(intent: ViewIntent) {
        when (intent) {
            is ViewIntent.StartDetection -> startDetection()
            is ViewIntent.StopDetection -> stopDetection()
            is ViewIntent.SwitchStrategy -> switchStrategy(intent.strategy)
            is ViewIntent.ClearError -> clearError()
        }
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    fun processFrame(imageProxy: ImageProxy) {
        if (!_viewState.value.isDetecting) {
            imageProxy.close()
            return
        }

        viewModelScope.launch {
            try {
                val rotation = imageProxy.imageInfo.rotationDegrees
                val width = imageProxy.width
                val height = imageProxy.height

                val (sourceWidth, sourceHeight) = if (rotation == 90 || rotation == 270) {
                    height to width
                } else {
                    width to height
                }

                Log.d(
                    TAG,
                    "Image dimensions: ${width}x${height}, rotation: $rotation°, adjusted: ${sourceWidth}x${sourceHeight}"
                )
                val objects = currentDetector?.detectObjects(imageProxy) ?: emptyList()
                updateFps()
                _viewState.update { it.copy(detectedObjects = objects, sourceImageWidth = sourceWidth, sourceImageHeight = sourceHeight) }
            } catch (e: Exception) {
                _viewState.update { it.copy(error = e.message) }
                _viewEffect.emit(ViewEffect.ShowError(e.message ?: "Unknown error"))
            } finally {
                imageProxy.close()
            }
        }
    }

    private fun startDetection() {
        Log.i(TAG, "Starting object detection")
        _viewState.update { it.copy(isDetecting = true, error = null) }
    }

    private fun stopDetection() {
        Log.i(TAG, "Stopping object detection")
        _viewState.update { it.copy(isDetecting = false, detectedObjects = emptyList()) }
    }

    private fun switchStrategy(strategy: DetectionStrategy) {
        Log.i(TAG, "Switching detection strategy to: $strategy")
        stopDetection()
        currentDetector?.close()
        initializeDetector(strategy)
        _viewState.update { it.copy(detectionStrategy = strategy) }
        Log.i(TAG, "Detection strategy switched successfully")
    }

    private fun initializeDetector(strategy: DetectionStrategy) {
        Log.d(TAG, "Initializing detector: $strategy")
        currentDetector = when (strategy) {
            DetectionStrategy.ML_KIT -> {
                Log.d(TAG, "Creating ML Kit Object Detector")
                MLKitObjectDetector()
            }
            DetectionStrategy.TENSOR_FLOW_LITE -> {
                Log.d(TAG, "Creating TensorFlow Lite Detector (Custom YOLOv8)")
                TensorFlowLiteDetector(getApplication())
            }
        }
        Log.i(TAG, "Detector initialized: $strategy")
    }

    private fun clearError() {
        _viewState.update { it.copy(error = null) }
    }

    private fun updateFps() {
        frameCount++
        val currentTime = System.currentTimeMillis()
        val elapsed = currentTime - lastFrameTime

        if (elapsed >= 1000) {
            val fps = (frameCount * 1000 / elapsed).toInt()
            _viewState.update { it.copy(fps = fps) }
            frameCount = 0
            lastFrameTime = currentTime
        }
    }

    override fun onCleared() {
        super.onCleared()
        currentDetector?.close()
    }
}
