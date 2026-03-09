package com.richaa2.aiobjectrecognition.data.detector

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.richaa2.aiobjectrecognition.domain.detector.ObjectDetector
import com.richaa2.aiobjectrecognition.domain.model.DetectedObject
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel


class TensorFlowLiteDetector(private val context: Context) : ObjectDetector {

    private var interpreter: Interpreter? = null
    private val labels = mutableListOf<String>()

    private var modelInputSize = INPUT_SIZE_DEFAULT
    private var modelInputChannels = 3

    private var imageProcessor: ImageProcessor

    init {
        try {
            Log.i(TAG, "======================================")
            Log.i(TAG, "Initializing TensorFlow Lite Detector")
            Log.i(TAG, "======================================")

            Log.d(TAG, "Loading model from: $MODEL_PATH")
            val modelBuffer = loadModelFile(MODEL_PATH)
            val modelSizeMB = modelBuffer.capacity() / (1024.0 * 1024.0)
            Log.i(TAG, "Model loaded successfully (size: ${"%.2f".format(modelSizeMB)} MB)")

            val options = Interpreter.Options().apply {
                setNumThreads(NUM_THREADS)
                Log.d(TAG, "Using $NUM_THREADS CPU threads")
            }

            interpreter = Interpreter(modelBuffer, options)
            Log.d(TAG, "TFLite Interpreter created")

            val inputShape = interpreter?.getInputTensor(0)?.shape()

            if (inputShape != null && inputShape.size >= 3) {
                modelInputSize = inputShape[1].coerceAtLeast(inputShape[2])
                modelInputChannels = inputShape[3]
                Log.i(TAG, "  Detected input size: ${modelInputSize}x${modelInputSize}, channels: $modelInputChannels")
            }

            Log.d(TAG, "Loading labels from: $LABELS_PATH")
            labels.addAll(loadLabels(LABELS_PATH))
            Log.i(TAG, "Loaded ${labels.size} class labels: $labels")

            imageProcessor = ImageProcessor.Builder()
                .add(ResizeOp(modelInputSize, modelInputSize, ResizeOp.ResizeMethod.BILINEAR))
                .add(NormalizeOp(0f, 255f))
                .build()
            Log.d(TAG, "Image preprocessor configured (resize to ${modelInputSize}x${modelInputSize}, normalize to [0,1])")

            Log.i(TAG, "Detection parameters:")
            Log.i(TAG, "  Confidence threshold: $CONFIDENCE_THRESHOLD")
            Log.i(TAG, "  IoU threshold (NMS): $IOU_THRESHOLD")
            Log.i(TAG, "======================================")
            Log.i(TAG, "✓ TensorFlowLiteDetector ready!")
            Log.i(TAG, "======================================")
        } catch (e: Exception) {
            Log.e(TAG, "✗ Error initializing TensorFlowLiteDetector", e)
            throw e
        }
    }

    @OptIn(ExperimentalGetImage::class)
    override suspend fun detectObjects(imageProxy: ImageProxy): List<DetectedObject> {
        val interpreter = this.interpreter ?: return emptyList()

        try {
            val startTime = System.currentTimeMillis()

            Log.d(TAG, "=== Starting Detection Frame ===")
            val rotation = imageProxy.imageInfo.rotationDegrees
            Log.d(TAG, "Input image: ${imageProxy.width}x${imageProxy.height}, rotation: ${rotation}°, format: ${imageProxy.format}")

            val preprocessStart = System.currentTimeMillis()
            val inputBuffer = preprocessImage(imageProxy)
            val preprocessTime = System.currentTimeMillis() - preprocessStart
            Log.d(TAG, "Preprocessing completed in ${preprocessTime}ms")


            val numClasses = labels.size
            val numDetections = 8400
            val outputShape = intArrayOf(1, numClasses + 4, numDetections)
            Log.d(TAG, "Output tensor shape: ${outputShape.contentToString()}")

            val outputBuffer = Array(1) {
                Array(numClasses + 4) {
                    FloatArray(numDetections)
                }
            }

            val inferenceStart = System.currentTimeMillis()
            interpreter.run(inputBuffer, outputBuffer)
            val inferenceTime = System.currentTimeMillis() - inferenceStart
            Log.d(TAG, "Inference completed in ${inferenceTime}ms")

            val postprocessStart = System.currentTimeMillis()
            val detectedObjects = postprocessYOLOv8Output(
                output = outputBuffer[0],
                imageWidth = imageProxy.width,
                imageHeight = imageProxy.height,
                modelInputSize = modelInputSize,
                rotation = rotation
            )
            val postprocessTime = System.currentTimeMillis() - postprocessStart
            Log.d(TAG, "Postprocessing completed in ${postprocessTime}ms")

            val totalTime = System.currentTimeMillis() - startTime
            Log.i(TAG, "✓ Detection complete: ${detectedObjects.size} objects found in ${totalTime}ms (preprocess: ${preprocessTime}ms, inference: ${inferenceTime}ms, postprocess: ${postprocessTime}ms)")

            if (detectedObjects.isNotEmpty()) {
                detectedObjects.forEachIndexed { index, obj ->
                    Log.i(TAG, "  Object #${index + 1}: ${obj.label} (${(obj.confidence * 100).toInt()}%) at [${obj.boundingBox.left.toInt()}, ${obj.boundingBox.top.toInt()}, ${obj.boundingBox.right.toInt()}, ${obj.boundingBox.bottom.toInt()}]")
                }
            } else {
                Log.d(TAG, "No objects detected in this frame")
            }

            return detectedObjects

        } catch (e: Exception) {
            Log.e(TAG, "Error during object detection", e)
            return emptyList()
        }
    }

    override fun close() {
        Log.i(TAG, "======================================")
        Log.i(TAG, "Closing TensorFlow Lite Detector")
        interpreter?.close()
        interpreter = null
        Log.i(TAG, "✓ TensorFlowLiteDetector closed")
        Log.i(TAG, "======================================")
    }

    private fun loadModelFile(modelPath: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelPath)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    private fun loadLabels(labelPath: String): List<String> {
        return context.assets.open(labelPath).bufferedReader().readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    private fun preprocessImage(imageProxy: ImageProxy): ByteBuffer {
        val bitmap = convertToBitmap(imageProxy)

        var tensorImage = TensorImage.fromBitmap(bitmap)
        tensorImage = imageProcessor.process(tensorImage)

        return tensorImage.buffer
    }

    private fun postprocessYOLOv8Output(
        output: Array<FloatArray>,
        imageWidth: Int,
        imageHeight: Int,
        modelInputSize: Int,
        rotation: Int
    ): List<DetectedObject> {
        val numClasses = labels.size
        val numDetections = output[0].size
        Log.d(TAG, "Processing ${numDetections} raw detections from model")

        val detections = mutableListOf<Detection>()
        var maxConfidence = 0f
        var totalAboveThreshold = 0

        for (i in 0 until numDetections) {
            val cx = output[0][i]
            val cy = output[1][i]
            val w = output[2][i]
            val h = output[3][i]

            val classScores = FloatArray(numClasses) { classIdx ->
                output[4 + classIdx][i]
            }

            val maxScore = classScores.maxOrNull() ?: 0f
            val classIndex = classScores.indexOfFirst {  it == maxScore }

            if (maxScore > maxConfidence) {
                maxConfidence = maxScore
            }

            if (maxScore >= CONFIDENCE_THRESHOLD) {
                totalAboveThreshold++

                if (totalAboveThreshold == 1) {
                    Log.d(TAG, "Raw model output: cx=$cx, cy=$cy, w=$w, h=$h")
                }

                val x1 = (cx - w / 2f).coerceIn(0f, 1f)
                val y1 = (cy - h / 2f).coerceIn(0f, 1f)
                val x2 = (cx + w / 2f).coerceIn(0f, 1f)
                val y2 = (cy + h / 2f).coerceIn(0f, 1f)

                if (totalAboveThreshold == 1) {
                    Log.d(TAG, "Normalized coords: x1=$x1, y1=$y1, x2=$x2, y2=$y2")
                }

                detections.add(
                    Detection(
                        classIndex = classIndex,
                        score = maxScore,
                        x1 = x1,
                        y1 = y1,
                        x2 = x2,
                        y2 = y2
                    )
                )
            }
        }

        Log.d(TAG, "Found ${detections.size} detections above confidence threshold ${CONFIDENCE_THRESHOLD} (max confidence: ${maxConfidence})")

        val nmsDetections = applyNMS(detections, IOU_THRESHOLD)
        Log.d(TAG, "After NMS: ${nmsDetections.size} detections (removed ${detections.size - nmsDetections.size} overlapping boxes)")

        return nmsDetections.mapIndexed { index, detection ->
            var left = (detection.x1 * imageWidth).coerceIn(0f, imageWidth.toFloat())
            var top = (detection.y1 * imageHeight).coerceIn(0f, imageHeight.toFloat())
            var right = (detection.x2 * imageWidth).coerceIn(0f, imageWidth.toFloat())
            var bottom = (detection.y2 * imageHeight).coerceIn(0f, imageHeight.toFloat())

            if (index == 0) {
                Log.d(TAG, "RAW coords: [$left, $top, $right, $bottom] (${imageWidth}x${imageHeight}, rotation=$rotation°)")
            }

            val (finalLeft, finalTop, finalRight, finalBottom) = when (rotation) {
                90 -> {
                    val rLeft = top
                    val rTop = imageWidth - right
                    val rRight = bottom
                    val rBottom = imageWidth - left
                    if (index == 0) {
                        Log.d(TAG, "After 90° rotation: [$rLeft, $rTop, $rRight, $rBottom] (${imageHeight}x${imageWidth})")
                    }
                    listOf(rLeft, rTop, rRight, rBottom)
                }
                270 -> {
                    val rLeft = imageHeight - bottom
                    val rTop = left
                    val rRight = imageHeight - top
                    val rBottom = right
                    if (index == 0) {
                        Log.d(TAG, "After 270° rotation: [$rLeft, $rTop, $rRight, $rBottom] (${imageHeight}x${imageWidth})")
                    }
                    listOf(rLeft, rTop, rRight, rBottom)
                }
                else -> {
                    if (index == 0) {
                        Log.d(TAG, "No rotation applied (${imageWidth}x${imageHeight})")
                    }
                    listOf(left, top, right, bottom)
                }
            }

            DetectedObject(
                label = labels.getOrElse(detection.classIndex) { "Unknown" },
                confidence = detection.score,
                boundingBox = RectF(finalLeft, finalTop, finalRight, finalBottom)
            )
        }
    }

    private fun applyNMS(detections: List<Detection>, iouThreshold: Float): List<Detection> {
        if (detections.isEmpty()) return emptyList()

        val sortedDetections = detections.sortedByDescending { it.score }.toMutableList()
        val selectedDetections = mutableListOf<Detection>()

        while (sortedDetections.isNotEmpty()) {
            val best = sortedDetections.removeAt(0)
            selectedDetections.add(best)

            sortedDetections.removeAll { detection ->
                calculateIoU(best, detection) > iouThreshold
            }
        }

        return selectedDetections
    }


    private fun calculateIoU(det1: Detection, det2: Detection): Float {
        val intersectionLeft = maxOf(det1.x1, det2.x1)
        val intersectionTop = maxOf(det1.y1, det2.y1)
        val intersectionRight = minOf(det1.x2, det2.x2)
        val intersectionBottom = minOf(det1.y2, det2.y2)

        if (intersectionRight < intersectionLeft || intersectionBottom < intersectionTop) {
            return 0f
        }

        val intersectionArea = (intersectionRight - intersectionLeft) * (intersectionBottom - intersectionTop)
        val det1Area = (det1.x2 - det1.x1) * (det1.y2 - det1.y1)
        val det2Area = (det2.x2 - det2.x1) * (det2.y2 - det2.y1)
        val unionArea = det1Area + det2Area - intersectionArea

        return if (unionArea > 0f) intersectionArea / unionArea else 0f
    }

    @OptIn(ExperimentalGetImage::class)
    private fun convertToBitmap(imageProxy: ImageProxy): Bitmap {
        val image = imageProxy.image ?: throw IllegalStateException("ImageProxy has no image")
        val planes = image.planes
        val yBuffer = planes[0].buffer
        val uBuffer = planes[1].buffer
        val vBuffer = planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)

        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = android.graphics.YuvImage(
            nv21,
            android.graphics.ImageFormat.NV21,
            imageProxy.width,
            imageProxy.height,
            null
        )

        val out = java.io.ByteArrayOutputStream()
        yuvImage.compressToJpeg(android.graphics.Rect(0, 0, imageProxy.width, imageProxy.height), 100, out)
        val imageBytes = out.toByteArray()

        return android.graphics.BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    }

    private data class Detection(
        val classIndex: Int,
        val score: Float,
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float
    )

    companion object {
        private const val TAG = "TFLiteDetector"

        // Model configuration
        private const val MODEL_PATH = "best_float32.tflite"
        private const val LABELS_PATH = "labels.txt"

        // Inference settings
        private const val INPUT_SIZE_DEFAULT = 640
        private const val NUM_THREADS = 4

        // Detection thresholds
        private const val CONFIDENCE_THRESHOLD = 0.05f
        private const val IOU_THRESHOLD = 0.45f
    }
}
