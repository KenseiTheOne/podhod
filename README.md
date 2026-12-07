# Podhod

Podhod ("Подход", Russian for "a set") is a personal Android strength-training tracker. A program's workouts rotate
A → B → C: the app suggests the next one in the queue (you can pick another or log a past date), pre-fills every set
with the weight and reps from the last time you did that exercise, shows the history on a calendar, and syncs between
your Android devices through your Google account via Cloud Firestore, working fully offline. Built with Kotlin,
Jetpack Compose and Firebase; single `:app` module.

## Building

Requires JDK 17 and an Android SDK with platform 36 and build-tools 36.0.0. Point the build at them, for example:

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export PATH="$JAVA_HOME/bin:$PATH"
```

Put `sdk.dir=<ANDROID_HOME>` into `local.properties` (not committed). Then:

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # domain unit tests
```
