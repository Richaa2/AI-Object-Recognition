package com.richaa2.aiobjectrecognition.domain.model

import android.graphics.RectF

data class DetectedObject(
    val label: String,
    val confidence: Float,
    val boundingBox: RectF,
    val trackingId: Int? = null
)
