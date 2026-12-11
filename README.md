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

## Releases and in-app updates

The app updates itself from the GitHub Releases of `KenseiTheOne/podhod` (the repository must be public: the app
reads `https://api.github.com/repos/KenseiTheOne/podhod/releases/latest` without a token).

**Contract.** A release is tagged `vX.Y.Z` and carries the APK as an asset named
`podhod-<versionName>-<versionCode>.apk` (for example `podhod-0.2.0-57.apk`). The app reads the version code from
that name and offers the update when it is higher than its own. Drafts and prereleases are ignored. The first lines
of the release notes are shown in the app.

**In the app.** A release build checks in the background at launch, at most once every six hours (errors stay
silent), and on demand from Settings → "Обновления". A newer version shows a notice on the "Today" screen, which
can be hidden until the next version. "Обновить" downloads the APK into the app cache, checks its size, its package
and version code, and that it is signed with the same certificate as the installed app, then installs it through
`PackageInstaller` (Android asks for confirmation; the first time it also asks to allow installs from this app).
Debug builds never update: their signature differs from the release key.

**Cutting a release** (from a clean `main`, with the release keystore configured, see `app/build.gradle.kts`):

```bash
scripts/release.sh 0.2.0            # tag v0.2.0, assembleRelease, verify signature and version,
                                    # copy to build/release/podhod-0.2.0-<code>.apk, write notes, print the
                                    # `git push` and `gh release create` commands
scripts/release.sh 0.2.0 --publish  # the same, then push main with the tag and create the GitHub release
```

The script refuses a dirty tree, a branch other than `main`, or an existing tag, and removes the tag again if the
build or a check fails. Every release must be signed with the same key, or installed apps refuse the update.
