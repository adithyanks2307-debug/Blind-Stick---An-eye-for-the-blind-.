package com.aumento.blindstick.objectdetection

object Constants {
    const val MODEL_PATH = "model123.tflite"
    val FALLBACK_MODEL_PATHS = listOf(
        MODEL_PATH,
        "yolov8n_float32.tflite",
        "model.tflite"
    )
    const val LABELS_PATH = "labels.txt"
}
