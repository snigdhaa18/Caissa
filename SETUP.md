# ChessVision AI — Setup & API Configuration Guide

## 1. Prerequisites
- **Android Studio** Ladybug / Meerkat or newer (AGP `8.7.3`, Gradle `8.11.1`, Kotlin `2.0.21`)
- **JDK 17** or **JDK 21** (configured as Gradle JVM)
- **Android SDK 35** (`compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`)
- **Android Device or Emulator** (physical device recommended for CameraX board scanning)

## 2. Opening & Building the Android Project
1. Open the `ChessVisionAI/` directory in Android Studio (or build from CLI):
   ```powershell
   cd ChessVisionAI
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
2. The compiled debug APK is written to:
   `ChessVisionAI/app/build/outputs/apk/debug/app-debug.apk`
3. Install on a connected Android device via ADB:
   ```powershell
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## 3. Adding a Trained YOLOv8 Chess Piece Detection Model (Optional)
ChessVision AI ships with the complete TFLite YOLOv8 inference & NMS pipeline (`TFLiteYoloPieceDetector.kt` and `YoloPostProcessor.kt`), without bundling proprietary model weights.

To enable full 12-class automatic piece recognition:
1. Export your YOLOv8 chess piece detector (`white_pawn`..`black_king` matching `app/src/main/assets/models/labels.txt`) to TensorFlow Lite float32 (`[1, 640, 640, 3]` input, `[1, 16, 8400]` output).
2. Place the file at:
   `ChessVisionAI/app/src/main/assets/models/chess_yolov8n.tflite`
3. Rebuild the APK. Without this file, the app transparently reports `ModelStatus.MISSING` and uses OpenCV square occupancy/color estimation with manual correction on the Recognition screen.

## 4. Stockfish Native Binaries
Real **Stockfish 17** UCI binaries (`libstockfish.so`) are packaged in:
- `app/src/main/jniLibs/arm64-v8a/libstockfish.so`
- `app/src/main/jniLibs/armeabi-v7a/libstockfish.so`
- `app/src/main/jniLibs/x86_64/libstockfish.so`

`useLegacyPackaging = true` is enabled in `app/build.gradle.kts` so Android extracts `libstockfish.so` into `nativeLibraryDir`, allowing execution on Android 10–15 devices.

## 5. Configuring the AI Explanation & Tutor API
You can connect any OpenAI-compatible API directly from **Settings → AI Explanation & Tutor API**:
1. **Direct Provider Configuration** (e.g., OpenAI, OpenRouter, Groq):
   - **API Base URL**: `https://api.openai.com/v1` (or your provider's `/v1` base URL)
   - **Model Name**: `gpt-4o-mini` (or your chosen model)
   - **API Key**: Your provider API key (stored locally in DataStore; never transmitted unless Local-Only Privacy Mode is off)
   - Tap **Save Config** and **Test Connection**.
2. **Optional FastAPI Backend Proxy** (`ChessVisionAI/backend/`):
   If you prefer keeping API keys off mobile devices:
   ```bash
   cd ChessVisionAI/backend
   pip install -r requirements.txt
   export OPENAI_API_KEY="sk-..."
   uvicorn main:app --host 0.0.0.0 --port 8000
   ```
   Then set **API Base URL** in the Android app Settings to `http://10.0.2.2:8000/v1` (emulator) or `http://<your-lan-ip>:8000/v1` (physical device), and put any non-empty placeholder token in the API Key field if your proxy validates auth.

Without an external API key, ChessVision AI automatically uses the on-device **ChessReasoningEngine** + **LocalExplanationComposer** + **Local Chess Tutor** backed by real Stockfish analysis.
