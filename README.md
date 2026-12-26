# Memory Puzzle Auto Solver (Android Kotlin)

An educational, **100% offline** Android automation project that uses **MediaProjection** screen capture, perceptual-hash computer vision (**dHash + aHash + RGB histogram**), and **AccessibilityService** gesture injection to solve visual memory matching puzzles.

> **Educational & Permitted Use Only:** Use this app exclusively with the built-in Practice Board or your own permitted offline practice games. Do not use it to cheat in competitive multiplayer games or violate third-party terms of service.

## Features
- Dark gaming-style Material UI with ViewBinding
- Explicit user permission flow for **Screen Capture (MediaProjection)**, **Accessibility Service**, **Floating Overlay**, and **Notifications**
- Offline computer vision card grid detector (`CardGridDetector.kt`) — zero paid APIs or cloud models
- Perceptual hashing (`ImageHasher.kt`): 64-bit dHash, 64-bit aHash, normalized RGB color signature, Hamming distance matching
- Full memory state machine (`MemorySolverEngine.kt`) storing revealed card hashes in RAM and finding matching pairs automatically
- Adjustable tap delay (150ms – 1500ms)
- Real-time timestamped automation log
- Built-in offline **Practice Memory Board** (`PracticeBoardActivity.kt`) to test the solver immediately after installing the APK

## Requirements
- **Android Studio** Ladybug (2024.2.1+) or newer
- **JDK 17** (bundled with Android Studio)
- **Android SDK 35** (Android 15)
- Physical device or emulator running **Android 8.0+ (API 26+)**

## Build Into an APK
### Option 1: Android Studio
1. Extract this ZIP archive to a local folder.
2. Open **Android Studio → Open** and select the extracted `MemoryPuzzleAutoSolver` directory.
3. Wait for Gradle Sync to finish.
4. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. The installable APK is generated at:
   `app/build/outputs/apk/debug/app-debug.apk`

### Option 2: Command Line (Gradle)
```bash
# macOS / Linux
./gradlew assembleDebug

# Windows
gradlew.bat assembleDebug
```

Install directly to a connected USB device:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Runtime Permission Setup (On Device)
1. **Accessibility Service**
   - Tap *Enable Accessibility* in the app.
   - Select **Memory Puzzle Auto Solver** and toggle it **On**.
   - *Android 13/14/15 tip:* If the toggle is greyed out ("Restricted setting"), go to **Settings → Apps → Memory Puzzle Auto Solver → ⋮ → Allow restricted settings**, then return and enable Accessibility.
2. **Display Over Other Apps (Overlay)**
   - Tap *Grant Overlay* and enable the toggle for the floating Start/Stop panel.
3. **Screen Capture (MediaProjection)**
   - Tap *Grant Screen Capture* and approve the Android system prompt (**Single app** or **Entire screen**).
4. **Test End-to-End**
   - Tap *Open Practice Board* to launch the built-in 4×4 memory matching game.
   - Tap **Start** on the floating overlay widget and watch the solver capture frames, fingerprint each revealed symbol, memorize locations, and tap matching pairs until 100% solved!

## Tuning Grid Detection for Custom Practice Games
In `MainActivity.kt`, select the grid preset (`4x4`, `5x4`, or `6x4`) and optionally adjust `boardRegionTopRatio` / `boardRegionBottomRatio` in `GridConfig` to frame your practice game's card area cleanly.
