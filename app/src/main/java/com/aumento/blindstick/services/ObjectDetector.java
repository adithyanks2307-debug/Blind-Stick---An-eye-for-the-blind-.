package com.aumento.blindstick.services;

import android.content.Context;
import android.graphics.Bitmap;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;

import com.aumento.blindstick.Utils.ImageUtil;
import com.aumento.blindstick.Utils.OverlayView;
import com.aumento.blindstick.Utils.TFLiteUtil;

import org.tensorflow.lite.Interpreter;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

public class ObjectDetector implements ImageAnalysis.Analyzer {

    private Interpreter tflite;
    private OverlayView overlay;
    private boolean isProcessing = false;
    private long lastRun = 0;

    public ObjectDetector(Context context, OverlayView overlay) {
        this.overlay = overlay;
        tflite = TFLiteUtil.loadModel(context, "detect.tflite");
    }

    @Override
    public void analyze(@NonNull ImageProxy image) {
        if (isProcessing ||
                System.currentTimeMillis() - lastRun < 120) {
            image.close();
            return;
        }

        isProcessing = true;
        lastRun = System.currentTimeMillis();

        Bitmap bitmap = ImageUtil.toBitmap(image);
        runDetection(bitmap, image.getWidth(), image.getHeight());

        image.close();
        isProcessing = false;
    }

    private void runDetection(Bitmap bitmap, int w, int h) {
        Bitmap resized = Bitmap.createScaledBitmap(bitmap, 300, 300, true);
        ByteBuffer input = ImageUtil.bitmapToBuffer(resized);

        float[][][] boxes = new float[1][10][4];
        float[][] scores = new float[1][10];
        float[][] classes = new float[1][10];

        Map<Integer, Object> outputs = new HashMap<>();
        outputs.put(0, boxes);
        outputs.put(1, classes);
        outputs.put(2, scores);

        tflite.runForMultipleInputsOutputs(new Object[]{input}, outputs);

        overlay.setResults(boxes[0], scores[0], classes[0], w, h);
    }
}