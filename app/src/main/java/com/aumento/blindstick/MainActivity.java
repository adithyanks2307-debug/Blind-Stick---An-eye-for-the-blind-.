package com.aumento.blindstick;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.telephony.SmsManager;
import android.util.Log;
import android.view.MotionEvent;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.AspectRatio;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.aumento.blindstick.Utils.GlobalPreference;
import com.aumento.blindstick.databinding.ActivityMainBinding;
import com.aumento.blindstick.objectdetection.BoundingBox;
import com.aumento.blindstick.objectdetection.Constants;
import com.aumento.blindstick.objectdetection.Detector;
import com.aumento.blindstick.services.BackgroundLocationsService;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;

// ✅ ML Kit OCR imports
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import com.google.common.util.concurrent.ListenableFuture;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity
        implements Detector.DetectorListener {

    // ── TTS ──────────────────────────────────────────────────────────────────
    private TextToSpeech tts;
    private boolean isTtsSpeaking = false;

    // ── Speech Recognition ───────────────────────────────────────────────────
    private SpeechRecognizer speechRecognizer;
    private Intent speechIntent;
    private boolean isListening = false;

    // ── Object Detection ─────────────────────────────────────────────────────
    private String lastSpokenLabel = null;
    private long lastSpokenTime = 0;
    private int lastSpokenUrgencyLevel = 0;

    // ✅ FIX: detection cooldown after TTS finishes
    private long detectionResumeTime = 0;
    private static final long DETECTION_RESUME_DELAY_MS = 1500;

    // ── Obstacle Warning ─────────────────────────────────────────────────────
    private String lastObstacleWarning = null;
    private long lastObstacleTime = 0;
    private static final long OBSTACLE_COOLDOWN_MS = 3000;

    // ✅ ML Kit OCR ────────────────────────────────────────────────────────────
    private TextRecognizer textRecognizer;
    private boolean isOcrMode = false;           // when true, next frame runs OCR
    private boolean isOcrProcessing = false;     // prevent multiple simultaneous scans

    // ── Permissions ──────────────────────────────────────────────────────────
    private static final int LOCATION_PERMISSION_REQUEST_CODE = 1001;
    private static final int SMS_PERMISSION_CODE = 200;
    private static final int CALL_PERMISSION_CODE = 300;
    private static final int REQUEST_CODE_PERMISSIONS = 10;
    private static final String[] REQUIRED_PERMISSIONS =
            new String[]{Manifest.permission.CAMERA};

    // ── Location Service ─────────────────────────────────────────────────────
    private BackgroundLocationsService myService;
    private boolean isBound = false;

    // ── Camera ───────────────────────────────────────────────────────────────
    private ActivityMainBinding binding;
    private static final boolean isFrontCamera = false;
    private Preview preview;
    private ImageAnalysis imageAnalyzer;
    private Camera camera;
    private ProcessCameraProvider cameraProvider;
    private Detector detector;
    private ExecutorService cameraExecutor;

    // ── Network ──────────────────────────────────────────────────────────────
    private RequestQueue requestQueue;
    private boolean apiCheckRunner = false;
    private boolean alertShowing = false;
    private String ip, uid, emg_contact;
    private String BACKEND_URL;
    private String USER_ID;

    private FusedLocationProviderClient fusedLocationClient;
    private OkHttpClient httpClient = new OkHttpClient();
    private LocationCallback locationCallback;
    private VoiceMessageHelper voiceMessageHelper;
    private static final String TAG = "BlindAssist";
    private boolean isVoiceRecording = false;
    private final Handler touchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingHoldAction;
    private boolean touchRecordingTriggered = false;
    private String pendingDetectedLabel = null;
    private int pendingDetectedCount = 0;
    private static final long HOLD_TO_RECORD_DELAY_MS = 450L;
    private static final int REQUIRED_LABEL_CONFIRMATIONS = 2;

    // =========================================================================
    // LIFECYCLE
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        EdgeToEdge.enable(this);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.camera_container), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // ✅ Touch to activate voice OR OCR depending on mode
        binding.getRoot().setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    scheduleHoldToRecord();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    clearPendingHoldAction();
                    if (touchRecordingTriggered) {
                        touchRecordingTriggered = false;
                        stopVoiceMessage();
                    } else if (!isListening && !isTtsSpeaking && !isVoiceRecording) {
                        speakThenListen("Listening");
                    }
                    return true;
                default:
                    return true;
            }
        });

        requestQueue = Volley.newRequestQueue(this);

        GlobalPreference globalPreference = new GlobalPreference(this);
        emg_contact = globalPreference.RetriveEmgContact();
        ip          = globalPreference.RetriveIP();
        uid         = globalPreference.RetriveUID();
        voiceMessageHelper = new VoiceMessageHelper(this, ip, uid);
        BACKEND_URL = "http://" + ip + "/blindstick/log_location.php";
        USER_ID     = uid;

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        if (checkAndRequestPermissions()) startLocationService();

        detector = new Detector(getBaseContext(), Constants.MODEL_PATH,
                Constants.LABELS_PATH, MainActivity.this);
        detector.setup();

        // ✅ Init ML Kit OCR recognizer
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        if (allPermissionsGranted()) startCamera();
        else ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS);

        cameraExecutor = Executors.newSingleThreadExecutor();

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
                tts.setSpeechRate(0.9f);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) {}
                    @Override
                    public void onDone(String utteranceId) {
                        runOnUiThread(() -> {
                            isTtsSpeaking = false;
                            // ✅ FIX: delay before detection resumes after speaking
                            detectionResumeTime = System.currentTimeMillis() + DETECTION_RESUME_DELAY_MS;
                        });
                    }
                    @Override
                    public void onError(String utteranceId) {
                        runOnUiThread(() -> isTtsSpeaking = false);
                    }
                });
            }
        });

        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.SEND_SMS
        }, 101);
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, BackgroundLocationsService.class),
                serviceConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isBound) { unbindService(serviceConnection); isBound = false; }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter("LOCATION_UPDATE");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            registerReceiver(locationReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(locationReceiver, filter);
        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        apiCheckRunner = true;
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(locationReceiver);
        unregisterReceiver(batteryReceiver);
        clearPendingHoldAction();
        destroySpeechRecognizer();
        isListening = false;
        isOcrMode = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detector.clear();
        cameraExecutor.shutdown();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        destroySpeechRecognizer();
        if (requestQueue != null) requestQueue.stop();
        if (textRecognizer != null) textRecognizer.close();
        if (fusedLocationClient != null && locationCallback != null)
            fusedLocationClient.removeLocationUpdates(locationCallback);
        apiCheckRunner = false;

        if (voiceMessageHelper != null) voiceMessageHelper.release();
        clearPendingHoldAction();

    }

    // =========================================================================
    // CAMERA
    // =========================================================================

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try { cameraProvider = future.get(); bindCameraUseCases(); }
            catch (Exception e) { Log.e(TAG, "Camera error", e); }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases() {
        if (cameraProvider == null) throw new IllegalStateException("Camera init failed.");
        int rotation = binding.viewFinder.getDisplay().getRotation();

        CameraSelector cameraSelector = new CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_BACK).build();

        preview = new Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .setTargetRotation(rotation).build();

        imageAnalyzer = new ImageAnalysis.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(rotation)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build();

        imageAnalyzer.setAnalyzer(cameraExecutor, imageProxy -> {
            try {
                Bitmap bitmapBuffer = Bitmap.createBitmap(
                        imageProxy.getWidth(), imageProxy.getHeight(), Bitmap.Config.ARGB_8888);
                bitmapBuffer.copyPixelsFromBuffer(imageProxy.getPlanes()[0].getBuffer());

                Matrix matrix = new Matrix();
                matrix.postRotate(imageProxy.getImageInfo().getRotationDegrees());
                if (isFrontCamera)
                    matrix.postScale(-1f, 1f, imageProxy.getWidth(), imageProxy.getHeight());

                Bitmap rotatedBitmap = Bitmap.createBitmap(bitmapBuffer, 0, 0,
                        bitmapBuffer.getWidth(), bitmapBuffer.getHeight(), matrix, true);

                // ✅ FIX: skip detection during listening OR during resume delay
                boolean detectionReady = System.currentTimeMillis() > detectionResumeTime;

                if (isOcrMode && !isOcrProcessing) {
                    // ✅ OCR MODE: scan this frame for text
                    runOcrOnBitmap(rotatedBitmap, imageProxy.getImageInfo().getRotationDegrees());
                }else if (!isListening && !isTtsSpeaking && !isVoiceRecording && detectionReady) {
                    detector.detect(rotatedBitmap);
                }

            } finally { imageProxy.close(); }
        });

        cameraProvider.unbindAll();
        try {
            camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalyzer);
            preview.setSurfaceProvider(binding.viewFinder.getSurfaceProvider());
        } catch (Exception e) { Log.e(TAG, "Binding failed", e); }
    }

    // =========================================================================
    // ✅ ML Kit OCR — runs on camera frame
    // =========================================================================

    private void runOcrOnBitmap(Bitmap bitmap, int rotation) {
        isOcrProcessing = true;

        InputImage image = InputImage.fromBitmap(bitmap, rotation);

        textRecognizer.process(image)
                .addOnSuccessListener(visionText -> {
                    isOcrProcessing = false;
                    isOcrMode = false; // ✅ done scanning, go back to normal mode

                    String result = visionText.getText().trim();

                    if (result.isEmpty()) {
                        speakImmediate("No text found. Point camera at text and try again.");
                    } else {
                        // ✅ Try to detect Indian currency notes
                        String currencyResult = detectIndianCurrency(result);
                        if (currencyResult != null) {
                            speakImmediate(currencyResult);
                            logActivityToServer("Currency detected: " + currencyResult);
                        } else {
                            // Just read the text aloud
                            String toSpeak = result.length() > 200
                                    ? result.substring(0, 200) : result;
                            speakImmediate("Text found: " + toSpeak);
                            logActivityToServer("OCR text read");
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    isOcrProcessing = false;
                    isOcrMode = false;
                    speakImmediate("Could not read text. Please try again.");
                    Log.e(TAG, "OCR failed", e);
                });
    }

    // ✅ START recording voice message (call when user says "voice message")
    private void startVoiceMessage() {
        if (voiceMessageHelper.isRecording()) {
            return;
        }

        isVoiceRecording = true;
        if (tts != null) tts.stop();
        isTtsSpeaking = false;
        destroySpeechRecognizer();
        isListening = false;

        voiceMessageHelper.startRecording(new VoiceMessageHelper.VoiceMessageCallback() {
            @Override
            public void onRecordingStarted() {}

            @Override
            public void onRecordingStopped() {
                runOnUiThread(() -> speak("Sending voice message"));
            }

            @Override
            public void onUploadSuccess() {
                runOnUiThread(() -> {
                    isVoiceRecording = false;
                    speak("Voice message sent");
                });
                logActivityToServer("Voice message sent");
            }
            @Override
            public void onUploadFailed(String error) {
                runOnUiThread(() -> {
                    isVoiceRecording = false;
                    speak("Could not send voice message. Please try again.");
                });
            }
        });
    }
    // ✅ STOP recording and send
    private void stopVoiceMessage() {
        if (!voiceMessageHelper.isRecording()) {
            isVoiceRecording = false;
            return;
        }
        voiceMessageHelper.stopRecordingAndUpload(new VoiceMessageHelper.VoiceMessageCallback() {
            @Override public void onRecordingStarted() {}
            @Override
            public void onRecordingStopped() {
                runOnUiThread(() -> speak("Sending voice message"));
            }
            @Override
            public void onUploadSuccess() {
                runOnUiThread(() -> {
                    isVoiceRecording = false;
                    speak("Voice message sent");
                });
                logActivityToServer("Voice message sent");
            }
            @Override
            public void onUploadFailed(String error) {
                runOnUiThread(() -> {
                    isVoiceRecording = false;
                    speak("Could not send voice message. Please try again.");
                });
            }
        });
    }




    /**
     * ✅ Detect Indian currency denomination from OCR text.
     * Looks for keywords printed on Indian notes.
     */
    private String detectIndianCurrency(String ocrText) {
        String text = ocrText.toLowerCase();

        if (text.contains("2000")) return "This is a two thousand rupee note";
        if (text.contains("500"))  return "This is a five hundred rupee note";
        if (text.contains("200"))  return "This is a two hundred rupee note";
        if (text.contains("100"))  return "This is a one hundred rupee note";
        if (text.contains("50"))   return "This is a fifty rupee note";
        if (text.contains("20"))   return "This is a twenty rupee note";
        if (text.contains("10"))   return "This is a ten rupee note";

        // Also check for "भारत" or "reserve bank" as currency markers
        if (text.contains("reserve bank") || text.contains("india") || text.contains("rupee"))
            return "This appears to be an Indian currency note";

        return null; // not a currency note
    }

    // =========================================================================
    // DETECTION CALLBACKS
    // =========================================================================

    @Override
    public void onEmptyDetect() {
        pendingDetectedLabel = null;
        pendingDetectedCount = 0;
        lastSpokenUrgencyLevel = 0;
        binding.overlay.invalidate();
    }

    @Override
    public void onDetect(@NonNull List<BoundingBox> boundingBoxes, long inferenceTime) {
        runOnUiThread(() -> {
            if (!boundingBoxes.isEmpty()) {
                BoundingBox primaryBox = selectPrimaryBox(boundingBoxes);
                if (primaryBox != null) {
                    checkObstacleWarning(primaryBox);
                    speakStableLabel(primaryBox);
                }
            }
            binding.inferenceTime.setText(inferenceTime + "ms");
            binding.overlay.setResults(boundingBoxes);
            binding.overlay.invalidate();
        });
    }

    // =========================================================================
    // OBSTACLE WARNING
    // =========================================================================

    private void checkObstacleWarning(BoundingBox box) {
        // ✅ FIX: don't warn during listening or resume delay
        if (isListening || isVoiceRecording) return;
        if (System.currentTimeMillis() < detectionResumeTime) return;

        float boxArea = (box.getX2() - box.getX1()) * (box.getY2() - box.getY1());
        long now = System.currentTimeMillis();
        String warning;

        if (boxArea > 0.50f) {
            warning = "Warning! " + box.getClsName() + " very close!";
        } else if (boxArea > 0.25f) {
            warning = box.getClsName() + " ahead, be careful";
        } else {
            return;
        }

        if (warning.equals(lastObstacleWarning) && (now - lastObstacleTime) < OBSTACLE_COOLDOWN_MS)
            return;

        lastObstacleWarning = warning;
        lastObstacleTime = now;
        speakImmediate(warning);
        logEventToServer("obstacle_warning", box.getClsName());
    }

    // =========================================================================
    // TTS HELPERS
    // =========================================================================

    private void speak(String text) {
        if (tts == null || isTtsSpeaking) return;
        isTtsSpeaking = true;
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, text);
    }

    private void speakImmediate(String text) {
        if (tts == null) return;
        isTtsSpeaking = true;
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text);
    }

    private void speakThenListen(String text) {
        if (tts == null) return;
        isTtsSpeaking = true;
        isListening = false;

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override
            public void onDone(String id) {
                if ("listen_trigger".equals(id)) {
                    runOnUiThread(() -> {
                        isTtsSpeaking = false;
                        startVoiceRecognition();
                    });
                } else {
                    runOnUiThread(() -> {
                        isTtsSpeaking = false;
                        detectionResumeTime = System.currentTimeMillis() + DETECTION_RESUME_DELAY_MS;
                    });
                }
            }
            @Override
            public void onError(String id) {
                runOnUiThread(() -> { isTtsSpeaking = false; isListening = false; });
            }
        });

        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "listen_trigger");
    }

    private void speakLabel(String label, int urgencyLevel) {
        if (isListening || isTtsSpeaking || isVoiceRecording) return;
        if (System.currentTimeMillis() < detectionResumeTime) return;

        long now = System.currentTimeMillis();
        boolean sameLabel = label.equals(lastSpokenLabel);
        boolean cooldownActive = (now - lastSpokenTime) < 2500;
        boolean gettingCloser = urgencyLevel > lastSpokenUrgencyLevel;

        if (sameLabel && cooldownActive && !gettingCloser) return;

        lastSpokenLabel = label;
        lastSpokenTime = now;
        lastSpokenUrgencyLevel = urgencyLevel;
        speak(label);
    }

    private int getUrgencyLevel(BoundingBox box) {
        float area = box.getW() * box.getH();
        if (area > 0.50f) return 3;
        if (area > 0.25f) return 2;
        if (area > 0.10f) return 1;
        return 0;
    }

    private void speakTime() {
        speak("The time is " +
                new java.text.SimpleDateFormat("hh:mm a", Locale.US).format(new java.util.Date()));
    }

    private void speakLocation() {
        if (myService != null)
            speak("Your location is latitude " + myService.getLastLat() +
                    " and longitude " + myService.getLastLon());
        else speak("Location not available");
    }

    private void speakBattery() {
        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        int battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        speak("Battery is at " + battery + " percent");
    }

    // =========================================================================
    // ✅ VOICE COMMANDS — fixed call detection + added OCR trigger
    // =========================================================================

    private void handleVoiceCommand(String command) {
        Log.d(TAG, "Command received: " + command);

        String normalized = normalizeCommand(command);

        if (isVoiceMessageCommand(normalized)) {
            speak("Hold the screen to record a voice message. Release to send.");
        } else if (isSosCommand(normalized)) {
            speak("Sending emergency message");
            send_Sos();
        } else if (isCallCommand(normalized)) {
            speak("Calling caretaker");
            callCaretaker();
        } else if (containsAnyPhrase(normalized, "time", "clock", "hour")) {
            speakTime();
        } else if (containsAnyPhrase(normalized, "navigate", "map", "direction", "route")) {
            speak("Opening navigation");
            openNavigation();
        } else if (containsAnyPhrase(normalized, "location", "where", "place", "position")) {
            speakLocation();
        } else if (containsAnyPhrase(normalized, "battery", "charge", "power")) {
            speakBattery();
        } else if (isScanCommand(normalized)) {
            speak("Scanning. Point camera at text or currency note.");
            isOcrMode = true;
            logEventToServer("ocr_scan", "Voice triggered OCR");
        } else {
            speak("Say: call, scan, time, location, navigate, S O S, or battery");
        }
    }
    // =========================================================================
    // CALL CARETAKER
    // =========================================================================

    private void callCaretaker() {
        if (emg_contact == null || emg_contact.isEmpty()) {
            speak("No caretaker number saved");
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CALL_PHONE}, CALL_PERMISSION_CODE);
            return;
        }
        try {
            Intent callIntent = new Intent(Intent.ACTION_CALL);
            callIntent.setData(Uri.parse("tel:" + emg_contact));
            startActivity(callIntent);
            logActivityToServer("Called caretaker");
            logEventToServer("call_caretaker", "Caretaker: " + emg_contact);
        } catch (Exception e) {
            speak("Could not make call");
            Log.e(TAG, "Call failed", e);
        }
    }

    // =========================================================================
    // SPEECH RECOGNITION
    // =========================================================================

    private void startVoiceRecognition() {
        if (isListening) return;
        destroySpeechRecognizer();

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("Speech recognition not available");
            return;
        }

        isListening = true;
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        String languageTag = Locale.getDefault().toLanguageTag();
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag);
        speechIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);

        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onResults(Bundle results) {
                isListening = false;
                ArrayList<String> data =
                        results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (data != null && !data.isEmpty()) {
                    boolean handled = false;
                    for (String result : data) {
                        String cmd = normalizeCommand(result);
                        Log.d(TAG, "Result option: " + cmd);
                        if (matchesAnyCommand(cmd)) {
                            handleVoiceCommand(cmd);
                            handled = true;
                            break;
                        }
                    }
                    if (!handled) {
                        handleVoiceCommand(normalizeCommand(data.get(0)));
                    }
                }
                destroySpeechRecognizer();
            }

            @Override
            public void onError(int error) {
                isListening = false;
                destroySpeechRecognizer();
                if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    speak("Could not hear you, please try again");
            }

            @Override public void onReadyForSpeech(Bundle p) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float r) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onPartialResults(Bundle p) {}
            @Override public void onEvent(int t, Bundle p) {}
        });

        speechRecognizer.startListening(speechIntent);
    }

    private boolean matchesAnyCommand(String text) {
        return isVoiceMessageCommand(text) ||
                isCallCommand(text) ||
                isSosCommand(text) ||
                isScanCommand(text) ||
                containsAnyPhrase(text, "time", "clock", "hour",
                        "navigate", "map", "direction", "route",
                        "location", "where", "place", "position",
                        "battery", "charge", "power");
    }

    private void destroySpeechRecognizer() {
        if (speechRecognizer != null) { speechRecognizer.destroy(); speechRecognizer = null; }
    }

    private void scheduleHoldToRecord() {
        clearPendingHoldAction();
        pendingHoldAction = () -> {
            if (!isListening && !isTtsSpeaking && !isVoiceRecording) {
                touchRecordingTriggered = true;
                startVoiceMessage();
            }
        };
        touchHandler.postDelayed(pendingHoldAction, HOLD_TO_RECORD_DELAY_MS);
    }

    private void clearPendingHoldAction() {
        if (pendingHoldAction != null) {
            touchHandler.removeCallbacks(pendingHoldAction);
            pendingHoldAction = null;
        }
    }

    private BoundingBox selectPrimaryBox(List<BoundingBox> boundingBoxes) {
        BoundingBox bestBox = null;
        float bestScore = Float.MIN_VALUE;

        for (BoundingBox box : boundingBoxes) {
            float area = box.getW() * box.getH();
            float centerDistance = Math.abs(box.getCx() - 0.5f) + Math.abs(box.getCy() - 0.5f);
            float centerScore = Math.max(0f, 1f - centerDistance);
            float score = (box.getCnf() * 0.55f) + (area * 0.35f) + (centerScore * 0.10f);
            if (score > bestScore) {
                bestScore = score;
                bestBox = box;
            }
        }

        return bestBox;
    }

    private void speakStableLabel(BoundingBox box) {
        String label = box.getClsName();

        if (!label.equals(pendingDetectedLabel)) {
            pendingDetectedLabel = label;
            pendingDetectedCount = 1;
            return;
        }

        if (pendingDetectedCount < REQUIRED_LABEL_CONFIRMATIONS) {
            pendingDetectedCount++;
        }

        if (pendingDetectedCount >= REQUIRED_LABEL_CONFIRMATIONS) {
            speakLabel(label, getUrgencyLevel(box));
        }
    }

    private String normalizeCommand(String text) {
        return text.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean containsAnyPhrase(String text, String... phrases) {
        for (String phrase : phrases) {
            if (text.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private boolean isVoiceMessageCommand(String text) {
        return containsAnyPhrase(text, "voice message", "voice note", "record",
                "start recording", "voice mail", "send message");
    }

    private boolean isSosCommand(String text) {
        return containsAnyPhrase(text, "sos", "help me", "emergency", "send sms",
                "send location", "danger");
    }

    private boolean isCallCommand(String text) {
        return containsAnyPhrase(text, "call", "phone", "ring", "dial", "caretaker",
                "contact", "cold", "coal", "tall", "wall", "fall", "hall", "col", "kal");
    }

    private boolean isScanCommand(String text) {
        return containsAnyPhrase(text, "scan", "scan it", "scan this", "scan now",
                "read", "read it", "read this", "text", "currency", "money", "note",
                "rupee", "scanner", "identify");
    }

    // =========================================================================
    // SOS
    // =========================================================================

    public void send_Sos() {
        if (isBound && myService != null) {
            double lat = myService.getLastLat();
            double lon = myService.getLastLon();
            sendSms(emg_contact,
                    "SOS! I need help. Location: https://www.google.com/maps?q=" + lat + "," + lon);
            logActivityToServer("SOS triggered");
            logEventToServer("sos_triggered", "lat=" + lat + " lon=" + lon);
        } else {
            speak("Location not ready");
        }
    }

    private void sendSms(String phoneNumber, String message) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.SEND_SMS}, SMS_PERMISSION_CODE);
        } else {
            try {
                SmsManager.getDefault().sendTextMessage(phoneNumber, null, message, null, null);
                Toast.makeText(this, "SMS Sent!", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "SMS Failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    // =========================================================================
    // NAVIGATION
    // =========================================================================

    private void openNavigation() {
        if (myService != null) {
            Uri uri = Uri.parse("google.navigation:q=" +
                    myService.getLastLat() + "," + myService.getLastLon() + "&mode=w");
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.setPackage("com.google.android.apps.maps");
            try { startActivity(intent); }
            catch (Exception e) { speak("Google Maps not installed"); }
        } else {
            speak("Location not available for navigation");
        }
    }

    // =========================================================================
    // LOGGING
    // =========================================================================

    private void logActivityToServer(String activity) {
        String url = "http://" + ip + "/blindstick/log_activity.php";
        StringRequest request = new StringRequest(com.android.volley.Request.Method.POST, url,
                r -> Log.d(TAG, "Logged: " + activity),
                e -> Log.e(TAG, "Log failed", e)
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("uid", uid);
                p.put("activity", activity);
                return p;
            }
        };
        requestQueue.add(request);
    }

    public void logLocationToServer(double lat, double lng, String event, String note) {
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("user_id", USER_ID);
                body.put("lat",     lat);
                body.put("lng",     lng);
                body.put("event",   event);
                body.put("note",    note);

                RequestBody requestBody = RequestBody.create(
                        body.toString(),
                        MediaType.get("application/json; charset=utf-8"));

                Request req = new Request.Builder().url(BACKEND_URL).post(requestBody).build();
                try (Response response = httpClient.newCall(req).execute()) {
                    if (!response.isSuccessful())
                        Log.e(TAG, "logLocation failed: " + response.code());
                }
            } catch (Exception e) {
                Log.e(TAG, "logLocation error: " + e.getMessage());
            }
        }).start();
    }

    public void logEventToServer(String event, String note) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation().addOnSuccessListener(loc -> {
                double lat = (loc != null) ? loc.getLatitude()  : 0;
                double lng = (loc != null) ? loc.getLongitude() : 0;
                logLocationToServer(lat, lng, event, note);
            });
        }
    }

    // =========================================================================
    // PERMISSIONS
    // =========================================================================

    private boolean allPermissionsGranted() {
        for (String p : REQUIRED_PERMISSIONS)
            if (ContextCompat.checkSelfPermission(getBaseContext(), p)
                    != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    private boolean checkAndRequestPermissions() {
        boolean fine = ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (fine && coarse) return true;
        ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION},
                LOCATION_PERMISSION_REQUEST_CODE);
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSIONS && allPermissionsGranted()) startCamera();
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            boolean all = true;
            for (int r : grantResults)
                if (r != PackageManager.PERMISSION_GRANTED) { all = false; break; }
            if (all) startLocationService();
        }
    }

    // =========================================================================
    // LOCATION SERVICE
    // =========================================================================

    private void startLocationService() {
        try {
            Intent i = new Intent(this, BackgroundLocationsService.class);
            startService(i);
        } catch (Exception e) {
            Log.e(TAG, "Service start failed: " + e.getMessage());
        }
    }

    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            myService = ((BackgroundLocationsService.LocalBinder) service).getService();
            isBound = true;
        }
        @Override public void onServiceDisconnected(ComponentName name) { isBound = false; }
    };

    // =========================================================================
    // BROADCAST RECEIVERS
    // =========================================================================

    private BroadcastReceiver locationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            double lat = intent.getDoubleExtra("latitude", 0);
            double lon = intent.getDoubleExtra("longitude", 0);
            sendSms(emg_contact, "SOS! Location: " + lat + "," + lon);
        }
    };

    private BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) sendBatteryToServer((int) ((level * 100f) / scale));
        }
    };

    // =========================================================================
    // API
    // =========================================================================

    private void sendBatteryToServer(int battery) {
        String url = "http://" + ip + "/blindstick/send_battery_precentage.php";
        StringRequest req = new StringRequest(com.android.volley.Request.Method.POST, url,
                r -> Log.d(TAG, "Battery sent"),
                e -> Log.e(TAG, "Battery failed", e)
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("battery", String.valueOf(battery));
                p.put("uid", uid);
                return p;
            }
        };
        requestQueue.add(req);
    }

    private void checkStatusApi() {
        String url = "http://" + ip + "/blindstick/get_sos_status.php";
        StringRequest req = new StringRequest(com.android.volley.Request.Method.POST, url,
                response -> {
                    try {
                        if (new JSONObject(response).getString("sos_status").equals("1"))
                            showAlertOnce();
                    } catch (JSONException e) { Log.e(TAG, "JSON error", e); }
                },
                e -> Log.e(TAG, "Status API failed", e)
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("uid", uid);
                return p;
            }
        };
        requestQueue.add(req);
    }

    private void showAlertOnce() {
        if (alertShowing) return;
        alertShowing = true;
        send_Sos();
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Alert").setMessage("SOS TRIGGERED").setCancelable(false)
                .setPositiveButton("OK", (d, w) -> { alertShowing = false; d.dismiss(); })
                .show();
    }
}
