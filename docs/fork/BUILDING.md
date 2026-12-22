# Building & Testing LibrePods (Android)

## Prerequisites
- **JDK 21** (macOS Homebrew: `/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home`).
- **Android SDK** (`ANDROID_HOME=~/Library/Android/sdk`).
- **Android NDK** (`30.0.14904198` or matching `android/app/build.gradle.kts`).

## Build Commands
Run from `android/`. Larger Gradle and Kotlin daemon heaps are required to avoid GC thrashing:

```bash
cd android
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
ANDROID_HOME=~/Library/Android/sdk \
./gradlew assembleFossDebug \
  -Dorg.gradle.jvmargs="-Xmx4g -XX:MaxMetaspaceSize=1g" \
  -Pkotlin.daemon.jvmargs="-Xmx3g"
```

Output APK: `android/app/build/outputs/apk/foss/debug/app-foss-debug.apk`.

Install over USB:
```bash
adb install -r app/build/outputs/apk/foss/debug/app-foss-debug.apk
```

## Demo App
`:demo` shows the new UI (`:ui`) with fake AirPods, without Bluetooth or root. Use the release build on a phone, the debug build lags. Same flags as above:
```bash
./gradlew :demo:assembleRelease
adb install -r demo/build/outputs/apk/release/demo-release.apk
```

## Unit Tests
```bash
cd android
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
ANDROID_HOME=~/Library/Android/sdk \
./gradlew :core:testDebugUnitTest :ui:testDebugUnitTest :demo:testDebugUnitTest :app:testFossDebugUnitTest
```

`:ui` also has a test that opens every page and checks that search can lead to each setting on it. It needs an emulator or a device (about 20 seconds):
```bash
ANDROID_SERIAL=emulator-5580 ./gradlew :ui:connectedDebugAndroidTest
```

To see texts that are still hardcoded, switch the demo's debug build to the pseudo-language. Everything from the string resources then looks [Ļîķé ţĥîš one]; names marked `translatable="false"` stay as they are. Run it again without a language to go back:
```bash
adb shell cmd locale set-app-locales dev.oenderg.librepods.ui --locales en-XA
adb shell cmd locale set-app-locales dev.oenderg.librepods.ui --locales
```

## ADB & LSPosed Debugging Tips
- **Raise logcat buffer** (resets to 64 KiB on reboot):
  ```bash
  adb logcat -G 16M
  ```
- **Filter LibrePods & Bluetooth hook logs:**
  ```bash
  adb logcat -s LibrePodsService:V AACPManager:V BLEManager:V MediaController:V LSPosed-Bridge:V
  ```
- **Check LSPosed hook loading:** After updating hooks in `KotlinModule.kt`, install the APK and toggle Bluetooth off/on (or restart `com.android.bluetooth`) so LSPosed reloads the updated module DEX.
