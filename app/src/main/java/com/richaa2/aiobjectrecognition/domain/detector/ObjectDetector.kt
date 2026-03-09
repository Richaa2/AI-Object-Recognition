package com.richaa2.aiobjectrecognition.domain.detector

import androidx.camera.core.ImageProxy
import com.richaa2.aiobjectrecognition.domain.model.DetectedObject

interface ObjectDetector {
    suspend fun detectObjects(imageProxy: ImageProxy): List<DetectedObject>
    fun close()
}
