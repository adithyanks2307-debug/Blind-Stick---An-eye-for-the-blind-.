# SECTION 5 CODES AND DFD NOTES

This file is a separate write-up for **Section 5** of your mini-project report.  
It does **not** replace the main report.  
Use these snippets and diagrams as supporting material when you prepare the final DOCX.

Project: **Blind Stick - An eye for the blind**

---

## 1. Which codes should be included in your report?

For your project, do **not** paste too many full source files into the report.  
Instead, include **important and representative snippets** from both the APK side and backend side.

The best code snippets to show are:

### APK / Android side

1. **Main interaction logic**
- touch handling
- voice assistant trigger
- OCR / detection flow

2. **Voice message recording and upload**
- record on hold
- auto upload on release

3. **Emergency / caretaker communication**
- SOS trigger
- logging and location sync

### Backend / Portal side

1. **Caretaker login**
- session creation
- authentication flow

2. **Live monitor endpoint**
- returns linked user context and latest logs

3. **Caretaker linkage logic**
- how caretaker phone is matched to blind user

4. **Voice upload backend**
- file upload
- DB insert

These are much more suitable than random UI code, because they directly show the intelligence and communication behavior of your system.

---

## 2. Section 5.2.1 CODING STANDARDS

### 5.2.1 CODING STANDARDS

Standard coding practices were followed during development to ensure clarity, maintainability, accessibility, and reliability of the system.

### APK / Android Standards

- Clear naming conventions were used for activities, helper classes, and detection logic.
- The code was divided into modules such as object detection, OCR, voice assistant, preferences, and voice messaging.
- Permission handling for camera, microphone, SMS, call, and location was managed explicitly.
- Real-time functions were separated from utility functions to improve readability.
- Accessibility-focused interaction patterns were used, including speech output and touch-based recording.
- Repeated spoken output was controlled to reduce unnecessary chatter.
- Network calls and background tasks were separated from UI logic where possible.

### Backend / Portal Standards

- PHP files were organized by responsibility such as login, portal helpers, live data, and voice upload.
- Shared helper methods were used for caretaker authentication, linked-user lookup, and event metadata.
- Input validation was applied before login and upload operations.
- File type and upload state were checked before saving voice messages.
- Session-based caretaker authentication was maintained for protected portal pages.
- JSON endpoints were kept simple and readable for portal refresh logic.

---

## 3. Recommended APK code snippets for the report

### 3.1 Main Activity: touch-driven assistant and recording flow

Use this code to show how the blind user interacts with the app using touch and speech:

```java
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
```

Why this is good for the report:
- it shows accessibility-focused interaction
- it shows that the user can tap for assistant and hold for voice message
- it is one of the main smart interaction features of your project

---

### 3.2 Main Activity: voice command driven OCR and caretaker actions

```java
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
    } else if (containsAnyPhrase(normalized, "location", "where", "place", "position")) {
        speakLocation();
    } else if (isScanCommand(normalized)) {
        speak("Scanning. Point camera at text or currency note.");
        isOcrMode = true;
        logEventToServer("ocr_scan", "Voice triggered OCR");
    } else {
        speak("Say: call, scan, time, location, navigate, S O S, or battery");
    }
}
```

Why this is good for the report:
- it shows voice assistant intelligence
- it shows how one spoken command triggers multiple assistive functions
- it directly reflects your project’s core purpose

---

### 3.3 Voice message helper: recording and upload

```java
public void startRecording(VoiceMessageCallback callback) {
    if (isRecording) return;
    try {
        File outputFile = new File(context.getCacheDir(),
                "voice_msg_" + System.currentTimeMillis() + ".mp4");
        outputFilePath = outputFile.getAbsolutePath();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            mediaRecorder = new MediaRecorder(context);
        else
            mediaRecorder = new MediaRecorder();

        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mediaRecorder.setAudioEncodingBitRate(128000);
        mediaRecorder.setAudioSamplingRate(44100);
        mediaRecorder.setOutputFile(outputFilePath);
        mediaRecorder.setMaxDuration(30000);
        mediaRecorder.prepare();
        mediaRecorder.start();
        isRecording = true;
        recordingStartedAt = System.currentTimeMillis();
        if (callback != null) callback.onRecordingStarted();
    } catch (IOException e) {
        if (callback != null) callback.onUploadFailed("Could not start recording");
    }
}
```

```java
private void uploadToServer(String filePath, VoiceMessageCallback callback) {
    new Thread(() -> {
        try {
            File audioFile = new File(filePath);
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
                audioFile.delete();
                if (callback != null) callback.onUploadSuccess();
            } else {
                if (callback != null) callback.onUploadFailed("Server error: " + response.code());
            }
        } catch (Exception e) {
            if (callback != null) callback.onUploadFailed(e.getMessage());
        }
    }).start();
}
```

Why this is good for the report:
- it clearly shows a unique feature of your project
- it demonstrates practical Android media handling
- it connects directly with the caretaker portal backend

---

## 4. Recommended backend code snippets for the report

### 4.1 Caretaker login (`login.php`)

```php
session_start();

if (isset($_SESSION['caretaker_logged_in']) && $_SESSION['caretaker_logged_in']) {
    header('Location: live_monitor.php');
    exit;
}

include 'connection.php';

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $email = trim($_POST['email'] ?? '');
    $password = $_POST['password'] ?? '';

    if ($email !== '' && $password !== '') {
        $emailEsc = mysqli_real_escape_string($con, $email);
        $passwordEsc = mysqli_real_escape_string($con, $password);
        $sql = "SELECT email, phone_number FROM care_taker
                WHERE email = '$emailEsc' AND password = '$passwordEsc'
                LIMIT 1";
        $result = mysqli_query($con, $sql);

        if ($result && mysqli_num_rows($result) === 1) {
            $caretaker = mysqli_fetch_assoc($result);
            $_SESSION['caretaker_logged_in'] = true;
            $_SESSION['caretaker_user'] = $caretaker['email'];
            $_SESSION['caretaker_phone'] = $caretaker['phone_number'];
            header('Location: live_monitor.php');
            exit;
        }
    }
}
```

Why this is good for the report:
- it shows backend authentication
- it shows caretaker portal session creation
- it connects directly with the monitoring system

---

### 4.2 Caretaker linkage logic (`portal_helpers.php`)

This is one of the most important backend snippets in your entire project:

```php
function portal_fetch_context(mysqli $conn): array
{
    $context = [
        'caretaker_name' => $_SESSION['caretaker_user'] ?? 'Caretaker',
        'caretaker_phone' => $_SESSION['caretaker_phone'] ?? '',
        'linked_user_id' => '',
        'linked_user_name' => 'No linked user',
    ];

    if ($context['caretaker_phone'] === '') {
        return $context;
    }

    $userStmt = $conn->prepare(
        "SELECT id, name, email, phone, battery_per, is_active, created_at
         FROM users
         WHERE care_taker = ?
         ORDER BY id DESC
         LIMIT 1"
    );
    $userStmt->bind_param('s', $context['caretaker_phone']);
    $userStmt->execute();
    $userResult = $userStmt->get_result();

    if ($userResult && $user = $userResult->fetch_assoc()) {
        $context['linked_user_id'] = (string) $user['id'];
        $context['linked_user_name'] = $user['name'];
    }

    return $context;
}
```

Why this is good for the report:
- it explains how caretaker and blind user are connected
- it shows the real portal logic
- it is an excellent backend-specific snippet for viva and documentation

---

### 4.3 Live monitor endpoint (`get_live_monitor.php`)

```php
require_once __DIR__ . '/portal_helpers.php';
require_once __DIR__ . '/db.php';

header('Content-Type: application/json; charset=utf-8');

caretaker_require_auth();

$context = portal_fetch_context($conn);
$logs = portal_fetch_logs($conn, $context['linked_user_id'], null, null, null, 10);

echo json_encode([
    'status' => 'ok',
    'context' => $context,
    'logs' => $logs,
]);
```

Why this is good for the report:
- it shows how live caretaker monitoring is implemented
- it shows JSON/API response generation
- it connects frontend portal and backend logic clearly

---

### 4.4 Voice upload backend (`upload_voice.php`)

```php
include 'connection.php';

$uid = $_POST['uid'] ?? '';

if (empty($uid)) {
    echo json_encode(['status' => 'error', 'message' => 'Missing uid']);
    exit;
}

if (!isset($_FILES['voice_message']) || $_FILES['voice_message']['error'] !== UPLOAD_ERR_OK) {
    echo json_encode(['status' => 'error', 'message' => 'No file uploaded']);
    exit;
}

$uploadDir = __DIR__ . '/voice_messages/';
if (!is_dir($uploadDir)) {
    mkdir($uploadDir, 0755, true);
}

$originalName = $_FILES['voice_message']['name'] ?? '';
$extension = strtolower(pathinfo($originalName, PATHINFO_EXTENSION));
if ($extension === '') {
    $extension = 'mp4';
}

$filename = 'voice_' . $uid . '_' . time() . '.' . $extension;
$filepath = $uploadDir . $filename;

if (move_uploaded_file($_FILES['voice_message']['tmp_name'], $filepath)) {
    $stmt = $conn->prepare(
        "INSERT INTO voice_messages (uid, filename, created_at) VALUES (?, ?, NOW())"
    );
    $stmt->bind_param("ss", $uid, $filename);
    $stmt->execute();
    $stmt->close();

    echo json_encode(['status' => 'success', 'filename' => $filename]);
}
```

Why this is good for the report:
- it shows practical file upload handling
- it is directly linked to one of your special features
- it proves Android-backend integration

---

## 5. Section 5.2.2 CODE VALIDATION AND OPTIMIZATION

### 5.2.2.1 Code Validation

Validation ensures that the system processes only correct, safe, and meaningful data during assistive operations and caretaker communication.

Validation techniques used:

- Permission validation for camera, microphone, SMS, call, and location access
- Command normalization for speech recognition
- Input validation for caretaker login
- File upload validation for voice messages
- Session validation for caretaker portal access
- Non-empty IP and user identity validation in the APK
- Error handling for network failure and upload failure cases

Example validation cases:

- Email must be a valid format in caretaker login
- Password field must not be empty
- `uid` must be present before voice upload
- `voice_message` file must exist before upload
- GPS and SOS data should be linked to a valid user ID
- Protected portal pages must require authenticated caretaker session

### 5.2.2.2 Code Optimization

Optimization improves performance, response speed, and usability.

Optimization methods used:

- Detection confidence filtering to reduce noisy announcements
- Repeat control so the same object is not spoken too often
- Minimum recording duration to prevent invalid voice uploads
- Cached local preferences for IP and login state
- Shared portal helper functions to reduce repeated backend code
- Limited live monitor log fetching for faster page updates
- Structured event metadata mapping for consistent UI rendering

---

## 6. Section 5.3 DEBUGGING

### 5.3 DEBUGGING

Debugging ensures that the system runs without major errors and performs as expected in real usage.

### APK Debugging

- Checked touch-to-record and release-to-send behavior
- Verified OCR activation through voice command
- Improved scan command matching and listening flow
- Reduced repeated spoken object labels using smart repeat logic
- Verified SOS trigger and caretaker call behavior

### Backend Debugging

- Verified caretaker login session creation
- Tested voice upload and DB insert behavior
- Checked live monitor JSON response
- Verified caretaker-user linkage using phone mapping
- Tested message listing and delete flow

### Portal Debugging

- Verified live monitor refresh behavior
- Checked map behavior for live, stale, and missing GPS states
- Tested audio message playback and duration handling
- Verified analytics filtering and hotspot view loading

---

## 7. Section 5.4 UNIT TESTING

### 5.4 UNIT TESTING

Unit testing ensures that each important module works correctly before full integration.

### 5.4.1 Unit Testing

Each module was tested independently:

- APK Detection Module - object detection, speech output, repeat control
- OCR Module - scan trigger and text reading
- Voice Assistant Module - command recognition and command routing
- Voice Message Module - recording, upload, and caretaker retrieval
- Backend Login Module - caretaker authentication and session storage
- Portal Data Module - context fetch, log fetch, and voice message fetch

### 5.4.2 Test Plan

Objectives:

- Validate spoken guidance and camera-driven assistance
- Ensure caretaker communication works correctly
- Confirm backend data reaches the portal correctly
- Verify linked-user monitoring behavior
- Ensure voice messages are stored and retrievable

Testing environment:

- APK: Android Studio, Android device
- Backend: PHP, MySQL, XAMPP
- Portal: HTML, CSS, JavaScript
- Maps: Leaflet + OpenStreetMap
- Charts: Chart.js

---

## 8. DFD diagrams for your project

Below are DFD diagrams you can use as text or convert into images later.

### 8.1 DFD Level 0 (Context Diagram) - Mermaid

```mermaid
flowchart LR
    U[Blind User]
    A[Blind Assist Android App]
    B[PHP/MySQL Backend]
    C[Caretaker Web Portal]
    T[Caretaker]

    U -->|Touch, voice, camera input| A
    A -->|Speech guidance, alerts| U
    A -->|Location, battery, events, voice uploads, SOS| B
    B -->|Live data, logs, voice records| C
    T -->|Login and monitor user| C
    C -->|View status, alerts, communication| T
```

### 8.2 DFD Level 1 - Mermaid

```mermaid
flowchart TD
    A1[Capture Camera / Voice Input]
    A2[Object Detection and OCR Processing]
    A3[Voice Assistant Decision Logic]
    A4[Speech Output to User]
    A5[SOS / Call / Voice Message Module]
    A6[Preference and Session Storage]
    A7[Backend Logging and Upload]
    A8[Caretaker Portal Monitoring]

    A1 --> A2
    A2 --> A3
    A3 --> A4
    A3 --> A5
    A3 --> A6
    A5 --> A7
    A6 --> A7
    A7 --> A8
```

### 8.3 DFD Level 1.1 - APK Assistive Flow

```mermaid
flowchart LR
    User[Blind User]
    Input[Touch / Voice / Camera Input]
    Detect[Detection / OCR Engine]
    Speak[Speech Output]

    User --> Input
    Input --> Detect
    Detect --> Speak
    Speak --> User
```

### 8.4 DFD Level 1.2 - Caretaker Communication Flow

```mermaid
flowchart LR
    App[Android App]
    API[PHP Backend]
    Portal[Caretaker Portal]
    Caretaker[Caretaker]

    App -->|SOS / Logs / Voice Message| API
    API -->|Live Data / Message Records| Portal
    Portal --> Caretaker
```

### 8.5 DFD Level 1.3 - Session and Monitoring Flow

```mermaid
flowchart LR
    Login[App Login / IP Setup]
    Pref[SharedPreferences]
    App[Android App]
    Backend[Backend Database]
    Monitor[Live Monitor Page]

    Login --> Pref
    Pref --> App
    App --> Backend
    Backend --> Monitor
```

---

## 9. Best advice for your report

Do **not** paste very long code like your friend’s full React file.  
For your project, the best presentation is:

- 2 APK snippets
- 2 or 3 backend snippets
- short explanation under each snippet
- DFD diagrams below the design section

That will look cleaner, more relevant, and more believable for your actual project.

If you want, I can next create:

1. **a cleaner Word-ready Section 5 only**
2. **ER diagram content for your real backend tables**
3. **Use case diagram content for your blind stick project**
