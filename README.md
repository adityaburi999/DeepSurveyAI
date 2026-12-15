# DeepSurvey AI

Autonomous Personal Survey Assistant for Android.

## Features
- **DeepSeek AI Engine**: Structured JSON analysis (`SurveyAnalysisResult`), profile matching, contradiction detection, rate limiting, and exponential backoff retries.
- **Hybrid Screen Understanding**: AccessibilityService node-tree inspection + ML Kit on-device OCR fallback via Shizuku `screencap`.
- **Personal Profile Database**: Room-backed local storage (`General`, `Shopping`, `Entertainment`, `Technology`, `Factual Info`).
- **24/7 Foreground Automation**: Battery-conscious polling, auto-click Next/Continue, and automatic pause/notification when CAPTCHA or missing personal info is detected.
- **Security**: DeepSeek API key and settings stored in Android Keystore-backed `EncryptedSharedPreferences`.

## Setup & Permissions
1. **Build Debug APK**:
   Open `DeepSurveyAI` in Android Studio (JDK 17, Android SDK 35) and run:
   ```bash
   ./gradlew assembleDebug
   ```
   The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
2. **DeepSeek API**:
   Open **Settings**, enter your DeepSeek API key, endpoint (`https://api.deepseek.com/v1/`), and model (`deepseek-chat`).
3. **Accessibility Service**:
   Enable **DeepSurvey AI Screen Assistant** in Android Settings → Accessibility.
4. **Shizuku**:
   Start Shizuku on your device, then tap **Request Shizuku** in Settings to grant privileged `screencap` and `input` access.
