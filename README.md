# Habesha Chat (`MyRealtimeChatApp-Team`)

An Android real-time messaging, voice/video calling, and in-chat payment application built with **Kotlin**, **Jetpack Compose**, **Firebase**, and **Agora RTC**.

---

## Features

- **Authentication & Verification**
  - Email & password registration/sign-in with email verification enforcement and password reset (`AuthScreen`, `AuthViewModel`).
  - Phone number sign-in with 6-digit SMS OTP verification (`PhoneAuthProvider`) and country code selector (`GlobalCountries`).
- **Real-Time Messaging**
  - 1-on-1 private chats, group chats (`CreateGroupScreen`), and a shared public chat room (`global_public_room`).
  - **AES-256 Encryption**: Message text and reply previews are encrypted/decrypted per room via `CryptoHelper` (`AES/ECB/PKCS5Padding`).
  - Message replies, editing, emoji reactions (`❤️`, `😂`, `👍`, `😮`, `😢`, `🙏`), read receipts, typing indicators, online/last-seen status, and in-chat search.
  - **History & Privacy Controls**:
    - Delete individual sent messages (`MessageBubble` long-press -> Delete).
    - Clear chat history (optionally also soft-deleting your sent messages for everyone) and delete conversations from the chat menu (`ChatScreen`).
    - Delete sent text message history across chats or clear all cached chat history from User Profile (`ProfileScreen`).
- **Rich Media & Attachments**
  - Photo and animated GIF sharing (`MediaRepository` with Firebase Storage upload and Base64 fallback).
  - Voice note recording and playback with live timer and progress indicator (`AudioRecorder`, `AudioPlayer`).
  - Emoji, GIF, and Sticker picker panel (`ChatPickers`), plus device contact sharing (`ContactsHelper`).
  - In-chat Ethiopian payment transfer modal UI supporting Telebirr, Chapa, CBE Birr, and Bank Transfer (`PaymentModal`).
- **Real-Time Audio & Video Calling**
  - Audio and video calls powered by **Agora RTC SDK** (`AgoraProductionCallEngine`, `CallActivity`) and **CameraX** preview.
  - Firestore-backed call signaling (`CallRepositoryImpl`) with incoming call ringtone/notifications (`NotificationHelper`, `MyFirebaseMessagingService`) and token fetching from a Cloudflare Worker token endpoint.
- **Personalization, Localization & Offline Support**
  - **8 Languages**: Amharic (`አማርኛ`), English, Afaan Oromoo, Tigrinya (`ትግርኛ`), Somali, Gedeo, Arabic, and French (`LanguageManager`).
  - **Themes**: System default, Light, and Dark modes (`ThemeManager`, `MyRealtimeChatAppTheme`).
  - **Cloud Chat Backup & Restore** (`SettingsScreen`, `SettingsViewModel`) and local message/profile caching (`LocalStorageHelper`).
  - Live network connectivity banner (`NetworkMonitor`).
- **User Profiles & Contact Discovery**
  - Edit display name, unique @username, and bio; upload a profile photo and display the verified phone number from Firebase Authentication.
  - Search registered users by name, username, email, or phone; discover registered users matching device contacts locally after granting Contacts permission.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **UI** | Jetpack Compose, Material 3, Material Icons Extended, Coil (`coil-compose`, `coil-gif`) |
| **Architecture** | MVVM (`ViewModel`, `StateFlow`, Kotlin Coroutines & Flows) |
| **Backend & Auth** | Firebase Authentication, Cloud Firestore, Firebase Storage, Firebase Realtime Database, Firebase Cloud Messaging |
| **Voice & Video** | Agora RTC Full SDK (`io.agora.rtc:full-sdk:4.6.4`), CameraX (`1.4.1`) |
| **Security & Storage** | AES-256 (`CryptoHelper`), `SharedPreferences` + Gson (`LocalStorageHelper`) |
| **Rules Testing** | TypeScript, Vitest (`vitest`), `@firebase/rules-unit-testing` |

---

## Project Structure

```text
MyRealtimeChatApp-Team/
├── app/
│   ├── build.gradle.kts              # App dependencies, SDK versions (minSdk 24, targetSdk 35, compileSdk 37)
│   └── src/main/java/com/example/myrealtimechatapp/
│       ├── MainActivity.kt           # Navigation root, call permissions & incoming call dialog
│       ├── MyApplication.kt          # Firebase init & Coil GIF ImageLoader setup
│       ├── data/                     # Repositories (Chat, User, Group, Media, Call)
│       ├── model/                    # Data models (User, ChatMessage, ChatGroup, CallSession, Country)
│       ├── ui/
│       │   ├── auth/                 # Login, registration, email verification, phone OTP
│       │   ├── call/                 # Agora call engine, CallActivity, CallScreen, CameraPreview
│       │   ├── chat/                 # ChatScreen, ChatInputBar, MessageBubble, ChatPickers, PaymentModal
│       │   ├── components/           # Reusable UI components (HabeshaChatLogo)
│       │   ├── group/                # Group creation screen & ViewModel
│       │   ├── profile/              # User profile editing, avatar upload & chat history controls
│       │   ├── settings/             # Theme, language selection & cloud chat restore
│       │   ├── theme/                # Material 3 color & typography definitions
│       │   └── userlist/             # Active chats, search, navigation drawer & contact sync
│       └── util/                     # Crypto, audio, contacts, language, theme, storage, notifications
├── gradle/libs.versions.toml         # Version catalog (AGP 9.4.1, Kotlin 2.2.10, Compose BOM)
├── firestore.spec.ts                 # Vitest security rules test suite
├── package.json                      # Node test scripts for Firestore rules
├── CONTRIBUTING.md                   # Team branching, security & PR guidelines
└── build.gradle.kts                  # Root Gradle build configuration
```

---

## Prerequisites & Setup

### 1. Requirements
- **Android Studio** (supporting AGP `9.4.1` and Kotlin `2.2.10`)
- **JDK 17+** (Gradle daemon toolchain configured for Java 25 in `gradle/gradle-daemon-jvm.properties`)
- **Android SDK** (`compileSdk = 37`, `minSdk = 24`, `targetSdk = 35`)
- **Node.js & npm** (optional, for running Firestore security rules tests)

### 2. Firebase Configuration
Sensitive Firebase config files are excluded via `.gitignore`. Before building:
1. Create or open your Firebase project in the [Firebase Console](https://console.firebase.google.com/).
2. Enable **Authentication** (Email/Password and Phone), **Cloud Firestore**, **Firebase Storage**, and **Cloud Messaging**.
3. Download `google-services.json` for package `com.example.myrealtimechatapp` and place it at:
   ```text
   app/google-services.json
   ```
4. Never commit `app/google-services.json`, `local.properties`, or signing keystores to Git (see [CONTRIBUTING.md](CONTRIBUTING.md)).

### 3. Build & Run (Android)
Open the repository in Android Studio and run the `app` configuration, or build from the command line:

```bash
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

---

## Testing

### Android Unit Tests
```bash
# Windows
.\gradlew.bat testDebugUnitTest

# macOS / Linux
./gradlew testDebugUnitTest
```

### Firestore Security Rules Tests
`firestore.spec.ts` tests security rules for `users`, `chat_rooms` (`messages`, `typing`, `reactions`), `groups`, `calls`, and `global_public_room` against a local Firestore emulator (`127.0.0.1:8085` with `firestore.rules`):

```bash
npm install
npm test
```

---

## Contributing

Please read [CONTRIBUTING.md](CONTRIBUTING.md) before creating branches or opening pull requests.
- Branch off `main` using `feature/<your-feature-name>`.
- Do not commit secrets, `google-services.json`, or generated build artifacts.
- Ensure the project builds and relevant tests pass before requesting review.
