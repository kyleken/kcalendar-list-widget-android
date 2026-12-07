# Building

The project is a standard Gradle Android app:

| | Version |
| --- | --- |
| Gradle (wrapper) | 8.11.1 |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.1.0 |
| compileSdk / targetSdk | 35 |
| minSdk | 26 (Android 8.0) |
| JDK to run Gradle | 17 or 21 |

> **JDK note:** Gradle 8.11 can't run on Java 25. Recent Android Studio versions bundle Java 25 as
> their JBR, so building from the command line with that JBR fails with an error that only says
> `25.0.2`. Use a JDK 17 or 21 (Android Studio's Gradle settings, `~/.jdks`, or any Temurin
> install). Inside Android Studio, set **Settings > Build Tools > Gradle > Gradle JDK** to 17 or 21.

## Android Studio

1. **File > Open** and pick this folder. Let it sync.
2. If sync complains about the JDK, set the Gradle JDK to 17 or 21 (see the note above).
3. Plug in your phone with USB debugging on (or start an emulator) and press **Run ▶**.

## Command line

Needs a JDK 17/21 and the Android SDK. Point Gradle at the SDK with `ANDROID_HOME`, or a
`local.properties` file (not committed) such as:

```properties
sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk
```

Then:

```bash
./gradlew assembleRelease      # macOS / Linux
gradlew.bat assembleRelease    # Windows
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

## Windows: build.bat

`build.bat` builds with no setup beyond Android Studio being installed and having opened any
project once (so the SDK exists):

1. It picks a JDK 17 or 21 from `%USERPROFILE%\.jdks`, falling back to Android Studio's JBR.
2. It runs `gradlew.bat assembleRelease`.
3. It writes everything to `build-log.txt`, ending with `EXIT=0` on success.

Double-click it in File Explorer. It needs `local.properties` with `sdk.dir` (Android Studio
creates this when it opens the project; or write it as shown above).

## GitHub Actions

`.github/workflows/build-apk.yml` builds the release APK on every push to `main`, on pull
requests, and on demand (**Actions > Build APK > Run workflow**). The APK is attached to the run
as the artifact **kcalendar-lists-apk** (a zip containing the APK).

## Signing

The release build is signed with the **debug key** so it installs without extra setup. That's
fine for your own family's phones, with two catches:

- An APK built on another computer (or by GitHub Actions) has a different debug key, so Android
  refuses to install it over one built elsewhere. Uninstall first (this removes the widgets and
  sign-in), or always build from the same place.
- Don't publish a debug-signed build anywhere public.

To sign with your own key, create a keystore and add a signing config in `app/build.gradle.kts`:

```kotlin
android {
    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("KC_KEYSTORE") ?: "release.jks")
            storePassword = System.getenv("KC_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KC_KEY_ALIAS")
            keyPassword = System.getenv("KC_KEY_PASSWORD")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName("release") }
    }
}
```

Keep the keystore and passwords out of the repository (use environment variables locally and
encrypted secrets in GitHub Actions).

## Releasing a new version

1. Bump `versionCode` (must increase) and `versionName` in `app/build.gradle.kts`.
2. Add an entry to `CHANGELOG.md`.
3. Push; download the APK from the workflow run, or build locally.
