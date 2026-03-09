package com.richaa2.aiobjectrecognition.presentation

import com.richaa2.aiobjectrecognition.domain.model.DetectedObject

object ObjectDetectionContract {

    data class ViewState(
        val detectedObjects: List<DetectedObject> = emptyList(),
        val isDetecting: Boolean = false,
        val detectionStrategy: DetectionStrategy = DetectionStrategy.ML_KIT,
        val error: String? = null,
        val fps: Int = 0,
        val sourceImageWidth: Int = 0,
        val sourceImageHeight: Int = 0
    )

    sealed class ViewIntent {
        data object StartDetection : ViewIntent()
        data object StopDetection : ViewIntent()
        data class SwitchStrategy(val strategy: DetectionStrategy) : ViewIntent()
        data object ClearError : ViewIntent()
    }

    sealed class ViewEffect {
        data class ShowError(val message: String) : ViewEffect()
        data object RequestCameraPermission : ViewEffect()
    }

    enum class DetectionStrategy {
        ML_KIT,
        TENSOR_FLOW_LITE
    }
}
