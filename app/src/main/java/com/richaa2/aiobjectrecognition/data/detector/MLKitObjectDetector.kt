package com.richaa2.aiobjectrecognition.data.detector

import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.DetectedObject as MLKitDetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.richaa2.aiobjectrecognition.domain.detector.ObjectDetector
import com.richaa2.aiobjectrecognition.domain.model.DetectedObject
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class MLKitObjectDetector : ObjectDetector {
    companion object {
        private const val TAG = "MLKitDetector"
    }

    private val options = ObjectDetectorOptions.Builder()
        .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
        .enableMultipleObjects()
        .enableClassification()
        .build()

    private val detector = ObjectDetection.getClient(options)

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    override suspend fun detectObjects(imageProxy: ImageProxy): List<DetectedObject> {
        val mediaImage = imageProxy.image ?: return emptyList()
        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        return try {
            val results = detector.process(inputImage).await()
            results.forEachIndexed { index, mlKitObject ->
                val labelsInfo = mlKitObject.labels.joinToString(", ") { label ->
                    "${label.text}(${String.format("%.2f", label.confidence)})"
                }
                val bbox = mlKitObject.boundingBox
                Log.d(
                    TAG,
                    "Object $index: [$labelsInfo] bbox=(${bbox.left.toInt()},${bbox.top.toInt()},${bbox.right.toInt()},${bbox.bottom.toInt()}) trackingId=${mlKitObject.trackingId}"
                )
            }

            if (results.isEmpty()) {
                Log.d(TAG, "No objects detected in this frame")
            }

        results.map { it.toDetectedObject() }
    } catch (e: Exception)
    {
        emptyList()
    }
}

private fun MLKitDetectedObject.toDetectedObject(): DetectedObject {
    val label = labels.firstOrNull()?.text ?: "Unknown"
    val confidence = labels.firstOrNull()?.confidence ?: 0f

    return DetectedObject(
        label = label,
        confidence = confidence,
        boundingBox = RectF(boundingBox),
        trackingId = trackingId
    )
}

override fun close() {
    detector.close()
}
}
