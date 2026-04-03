package com.aumento.blindstick;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Blind-Friendly OCR + Currency Reader
 *
 * FLOW (zero UI needed):
 *   1. Launched by voice command "scan" / "read" / "currency" from MainActivity
 *   2. TTS says "Point camera at text or currency"
 *   3. Camera opens → waits 1.2s for focus → auto-scans once
 *   4. TTS speaks the result (e.g. "Five hundred rupee note" or "Text: Milk ₹45")
 *   5. Auto-closes 3s after speaking → returns to MainActivity
 *
 * GESTURES (for manual use):
 *   Single tap  → scan again right now
 *   Double tap  → go back immediately
 */
public class OCRCurrencyActivity extends AppCompatActivity {

    private static final String TAG = "OCRCurrency";
    private static final int CAMERA_PERMISSION_CODE = 101;

    private static final long INITIAL_SCAN_DELAY_MS = 1200; // let camera focus
    private static final long CLOSE_AFTER_SPEAK_MS  = 3000; // pause before closing

    private PreviewView previewView;
    private ImageCapture imageCapture;
    private TextRecognizer textRecognizer;
    private TextToSpeech tts;
    private boolean ttsReady   = false;
    private boolean hasScanned = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private GestureDetector gestureDetector;

    // Indian currency denominations
    private static final Pattern CURRENCY_PATTERN = Pattern.compile(
            "(₹\\s?\\d+[,\\d]*(\\.\\d+)?|Rs\\.?\\s?\\d+[,\\d]*|\\b(10|20|50|100|200|500|2000)\\b)"
    );

    // =========================================================================
    // LIFECYCLE
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // Full-screen camera, no buttons
        previewView = new PreviewView(this);
        setContentView(previewView);

        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        // ── Gestures ─────────────────────────────────────────────────────────
        gestureDetector = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {

                    // Single tap → scan again
                    @Override
                    public boolean onSingleTapConfirmed(MotionEvent e) {
                        hasScanned = false;
                        handler.removeCallbacksAndMessages(null);
                        speak("Scanning", false);
                        handler.postDelayed(() -> captureAndRecognize(), 600);
                        return true;
                    }

                    // Double tap → go back
                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        handler.removeCallbacksAndMessages(null);
                        speak("Going back", false);
                        handler.postDelayed(OCRCurrencyActivity.this::finish, 1200);
                        return true;
                    }
                });

        previewView.setOnTouchListener((v, event) -> {
            gestureDetector.onTouchEvent(event);
            return true;
        });

        // ── TTS ───────────────────────────────────────────────────────────────
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
                tts.setSpeechRate(0.95f);
                ttsReady = true;
                speak("Point camera at text or currency", false);
            }
            initCamera();
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    // =========================================================================
    // CAMERA
    // =========================================================================

    private void initCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_CODE);
            return;
        }
        startCamera();
    }

    private void startCamera() {
        ProcessCameraProvider.getInstance(this).addListener(() -> {
            try {
                ProcessCameraProvider provider =
                        ProcessCameraProvider.getInstance(this).get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                provider.unbindAll();
                provider.bindToLifecycle(
                        this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture);

                // Auto-scan once after camera stabilizes
                handler.postDelayed(() -> {
                    if (!hasScanned) captureAndRecognize();
                }, INITIAL_SCAN_DELAY_MS);

            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Camera failed: " + e.getMessage());
                speakAndClose("Camera not available");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    // =========================================================================
    // CAPTURE + OCR
    // =========================================================================

    private void captureAndRecognize() {
        if (imageCapture == null) {
            speakAndClose("Camera not ready");
            return;
        }

        imageCapture.takePicture(ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageCapturedCallback() {

                    @androidx.camera.core.ExperimentalGetImage
                    @Override
                    public void onCaptureSuccess(@NonNull ImageProxy imageProxy) {
                        hasScanned = true;
                        android.media.Image mediaImage = imageProxy.getImage();

                        if (mediaImage != null) {
                            InputImage input = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.getImageInfo().getRotationDegrees());

                            textRecognizer.process(input)
                                    .addOnSuccessListener(result -> {
                                        imageProxy.close();
                                        handleResult(result.getText().trim());
                                    })
                                    .addOnFailureListener(e -> {
                                        imageProxy.close();
                                        speakAndClose("Could not read. Please try again.");
                                    });
                        } else {
                            imageProxy.close();
                            speakAndClose("No image captured");
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException e) {
                        speakAndClose("Capture failed. Please try again.");
                    }
                });
    }

    // =========================================================================
    // RESULT
    // =========================================================================

    private void handleResult(String text) {
        if (text.isEmpty()) {
            speakAndClose("No text found. Please point camera clearly and try again.");
            return;
        }

        String result;
        if (looksLikeCurrency(text)) {
            result = describeCurrency(text);
        } else {
            String cleaned = text.replaceAll("\\s+", " ").trim();
            if (cleaned.length() > 200) cleaned = cleaned.substring(0, 200);
            result = "Text detected. " + cleaned;
        }

        speakAndClose(result);
    }

    // =========================================================================
    // CURRENCY
    // =========================================================================

    private boolean looksLikeCurrency(String text) {
        return CURRENCY_PATTERN.matcher(text).find();
    }

    private String describeCurrency(String text) {
        Matcher m = CURRENCY_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            switch (m.group().trim()) {
                case "10":   sb.append("Ten rupee note. ");           break;
                case "20":   sb.append("Twenty rupee note. ");        break;
                case "50":   sb.append("Fifty rupee note. ");         break;
                case "100":  sb.append("One hundred rupee note. ");   break;
                case "200":  sb.append("Two hundred rupee note. ");   break;
                case "500":  sb.append("Five hundred rupee note. ");  break;
                case "2000": sb.append("Two thousand rupee note. ");  break;
                default:     sb.append("Currency: ").append(m.group().trim()).append(". "); break;
            }
        }
        return sb.length() > 0 ? sb.toString().trim()
                : "Currency detected but could not identify denomination.";
    }

    // =========================================================================
    // TTS HELPERS
    // =========================================================================

    private void speak(String text, boolean closeAfter) {
        if (!ttsReady || tts == null) {
            if (closeAfter) handler.postDelayed(this::finish, 1000);
            return;
        }
        String id = closeAfter ? "close_after" : "normal_" + System.currentTimeMillis();

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String uttId) {}
            @Override
            public void onDone(String uttId) {
                if ("close_after".equals(uttId)) {
                    handler.postDelayed(OCRCurrencyActivity.this::finish, CLOSE_AFTER_SPEAK_MS);
                }
            }
            @Override
            public void onError(String uttId) {
                if ("close_after".equals(uttId)) {
                    handler.postDelayed(OCRCurrencyActivity.this::finish, 1000);
                }
            }
        });

        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id);
    }

    private void speakAndClose(String text) {
        speak(text, true);
    }

    // =========================================================================
    // PERMISSIONS
    // =========================================================================

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                speakAndClose("Camera permission denied.");
            }
        }
    }
}