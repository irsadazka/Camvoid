package com.example.camvoid.camera

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlin.math.hypot

enum class PoseReactionType(val emoji: String, val label: String) {
    HEART("❤️", "Love"),
    THUMBS_DOWN("👎", "Dislike"),
    ROCK("🤘", "Rock")
}

class PoseReactionDetector(context: Context) {

    private var handLandmarker: HandLandmarker? = null

    init {
        runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.55f)
                .setMinHandPresenceConfidence(0.55f)
                .build()
            handLandmarker = HandLandmarker.createFromOptions(context, options)
        }.onFailure {
            Log.e("PoseReactionDetector", "Failed to init HandLandmarker: ${it.message}")
        }
    }

    fun detect(bitmap: Bitmap): PoseReactionType? {
        val landmarker = handLandmarker ?: return null
        val result: HandLandmarkerResult = runCatching {
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detect(mpImage)
        }.getOrNull() ?: return null

        val hands = result.landmarks()
        if (hands.isEmpty()) return null

        // 1. Two-hand Heart pose ❤️
        if (hands.size >= 2) {
            val h1 = hands[0]
            val h2 = hands[1]
            val indexDist = hypot((h1[8].x() - h2[8].x()).toDouble(), (h1[8].y() - h2[8].y()).toDouble())
            val thumbDist = hypot((h1[4].x() - h2[4].x()).toDouble(), (h1[4].y() - h2[4].y()).toDouble())
            if (indexDist < 0.15 && thumbDist < 0.15 && h1[8].y() < h1[4].y() && h2[8].y() < h2[4].y()) {
                return PoseReactionType.HEART
            }
        }

        // Single-hand poses
        for (lm in hands) {
            val wrist = lm[0]
            val thumbMcp = lm[2]
            val thumbIp = lm[3]
            val thumbTip = lm[4]

            val indexPip = lm[6]
            val indexTip = lm[8]
            val middlePip = lm[10]
            val middleTip = lm[12]
            val ringPip = lm[14]
            val ringTip = lm[16]
            val pinkyPip = lm[18]
            val pinkyTip = lm[20]

            val indexExtended = indexTip.y() < indexPip.y() - 0.02f
            val middleCurled = middleTip.y() > middlePip.y()
            val ringCurled = ringTip.y() > ringPip.y()
            val pinkyExtended = pinkyTip.y() < pinkyPip.y() - 0.02f
            val pinkyCurled = pinkyTip.y() > pinkyPip.y()
            val indexCurled = indexTip.y() > indexPip.y()

            // 2. Rock / Metal Horns 🤘 (Index + Pinky up, Middle + Ring curled)
            if (indexExtended && pinkyExtended && middleCurled && ringCurled) {
                return PoseReactionType.ROCK
            }

            // 3. One-hand Finger Heart ❤️ (Thumb tip + Index tip pinched, other fingers curled)
            val pinchDist = hypot((thumbTip.x() - indexTip.x()).toDouble(), (thumbTip.y() - indexTip.y()).toDouble())
            if (pinchDist < 0.065 && middleCurled && ringCurled && pinkyCurled && thumbTip.y() < wrist.y()) {
                return PoseReactionType.HEART
            }

            // 4. Thumbs Down 👎 (Thumb pointing clearly downward, other fingers curled)
            val thumbPointingDown = thumbTip.y() > thumbIp.y() + 0.03f &&
                thumbTip.y() > thumbMcp.y() + 0.06f &&
                thumbTip.y() > wrist.y() + 0.03f
            val othersClosed = isFingerClosed(indexTip.x(), indexTip.y(), lm[5].x(), lm[5].y(), wrist.x(), wrist.y()) &&
                isFingerClosed(middleTip.x(), middleTip.y(), lm[9].x(), lm[9].y(), wrist.x(), wrist.y()) &&
                isFingerClosed(ringTip.x(), ringTip.y(), lm[13].x(), lm[13].y(), wrist.x(), wrist.y()) &&
                isFingerClosed(pinkyTip.x(), pinkyTip.y(), lm[17].x(), lm[17].y(), wrist.x(), wrist.y())

            if (thumbPointingDown && (othersClosed || (indexCurled && middleCurled && ringCurled && pinkyCurled))) {
                return PoseReactionType.THUMBS_DOWN
            }
        }

        return null
    }

    private fun isFingerClosed(
        tipX: Float, tipY: Float,
        mcpX: Float, mcpY: Float,
        wristX: Float, wristY: Float
    ): Boolean {
        val tipToWrist = hypot((tipX - wristX).toDouble(), (tipY - wristY).toDouble())
        val mcpToWrist = hypot((mcpX - wristX).toDouble(), (mcpY - wristY).toDouble())
        return tipToWrist < mcpToWrist * 1.28
    }

    fun close() {
        handLandmarker?.close()
        handLandmarker = null
    }
}
