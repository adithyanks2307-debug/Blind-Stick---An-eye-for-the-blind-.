package com.aumento.blindstick;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.IOException;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class VoiceMessageHelper {

    private static final String TAG = "VoiceMessage";
    private MediaRecorder mediaRecorder;
    private String outputFilePath;
    private boolean isRecording = false;
    private long recordingStartedAt = 0L;
    private final Context context;
    private final String serverUrl;
    private final String uid;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final long MIN_RECORDING_DURATION_MS = 800L;

    public interface VoiceMessageCallback {
        void onRecordingStarted();
        void onRecordingStopped();
        void onUploadSuccess();
        void onUploadFailed(String error);
    }

    public VoiceMessageHelper(Context context, String serverIp, String uid) {
        this.context   = context;
        this.serverUrl = "http://" + serverIp + "/blindstick/upload_voice.php";
        this.uid       = uid;
    }

    public void startRecording(VoiceMessageCallback callback) {
        if (isRecording) return;
        try {
            // ✅ MP4/AAC — plays in Chrome, Firefox, Safari, Edge
            File outputFile = new File(context.getCacheDir(),
                    "voice_msg_" + System.currentTimeMillis() + ".mp4");
            outputFilePath = outputFile.getAbsolutePath();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                mediaRecorder = new MediaRecorder(context);
            else
                mediaRecorder = new MediaRecorder();

            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); // ✅
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);    // ✅
            mediaRecorder.setAudioEncodingBitRate(128000);
            mediaRecorder.setAudioSamplingRate(44100);
            mediaRecorder.setOutputFile(outputFilePath);
            mediaRecorder.setMaxDuration(30000);
            mediaRecorder.prepare();
            mediaRecorder.start();
            isRecording = true;
            recordingStartedAt = System.currentTimeMillis();
            Log.d(TAG, "Recording started");
            if (callback != null) callback.onRecordingStarted();
        } catch (IOException e) {
            Log.e(TAG, "Recording failed", e);
            if (callback != null) callback.onUploadFailed("Could not start recording");
        }
    }

    public void stopRecordingAndUpload(VoiceMessageCallback callback) {
        if (!isRecording || mediaRecorder == null) return;
        long elapsed = System.currentTimeMillis() - recordingStartedAt;
        if (elapsed < MIN_RECORDING_DURATION_MS) {
            long delay = MIN_RECORDING_DURATION_MS - elapsed;
            mainHandler.postDelayed(() -> stopRecordingAndUpload(callback), delay);
            return;
        }
        try {
            mediaRecorder.stop();
            mediaRecorder.release();
            mediaRecorder = null;
            isRecording = false;
            recordingStartedAt = 0L;
            Log.d(TAG, "Recording stopped, uploading...");
            if (callback != null) callback.onRecordingStopped();
            uploadToServer(outputFilePath, callback);
        } catch (Exception e) {
            Log.e(TAG, "Stop error", e);
            isRecording = false;
            recordingStartedAt = 0L;
            if (callback != null) callback.onUploadFailed(e.getMessage());
        }
    }

    private void uploadToServer(String filePath, VoiceMessageCallback callback) {
        new Thread(() -> {
            try {
                File audioFile = new File(filePath);
                if (!audioFile.exists()) {
                    if (callback != null) callback.onUploadFailed("File not found");
                    return;
                }
                OkHttpClient client = new OkHttpClient();
                RequestBody requestBody = new MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("uid", uid)
                        .addFormDataPart("voice_message", audioFile.getName(),
                                RequestBody.create(audioFile, MediaType.parse("audio/mp4")))
                        .build();
                Request request = new Request.Builder()
                        .url(serverUrl).post(requestBody).build();
                Response response = client.newCall(request).execute();
                if (response.isSuccessful()) {
                    Log.d(TAG, "Upload success");
                    audioFile.delete();
                    if (callback != null) callback.onUploadSuccess();
                } else {
                    if (callback != null) callback.onUploadFailed("Server error: " + response.code());
                }
            } catch (Exception e) {
                Log.e(TAG, "Upload error", e);
                if (callback != null) callback.onUploadFailed(e.getMessage());
            }
        }).start();
    }

    public boolean isRecording() { return isRecording; }

    public void release() {
        if (mediaRecorder != null) {
            try { if (isRecording) mediaRecorder.stop(); mediaRecorder.release(); }
            catch (Exception ignored) {}
            mediaRecorder = null;
        }
        isRecording = false;
        recordingStartedAt = 0L;
    }
}
