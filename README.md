# Kalorispårare

Android app for logging food and exercise against a daily calorie goal. The diary is stored only on the phone.

- **Diary**: food per meal, exercise, and calories left for the day
- **Food search**: 2,600 Swedish foods and dishes offline, and packaged products online
- **Barcode scanner**: finds packaged products; unknown ones are remembered after you fill them in once
- **History**: 7 or 30 days compared with the goal
- **Goal**: a suggestion (Mifflin-St Jeor) or your own number

The interface is in Swedish and English and follows the phone's language.

## Build

Needs JDK 21 and the Android SDK (path in `local.properties`). Example for fish:

```fish
set -x JAVA_HOME ~/.jdks/temurin-21
./gradlew assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # calculation and search tests
./gradlew connectedDebugAndroidTest  # database and barcode tests, needs a phone or emulator
~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Food data

- **Livsmedelsverkets livsmedelsdatabas** (CC BY 4.0) ships with the app in `app/src/main/assets/livsmedel.tsv`. Run `python3 tools/update_livsmedel.py` to refresh it.
- **Open Food Facts** (ODbL) is asked online, and gets the search words or barcode. It limits how often an app may ask, so searches are only sent when the user presses search, never while typing.

Both licenses require the sources to be named; the search screen does this.

## Code

Kotlin and Jetpack Compose, in `app/src/main/java/com/kalorisparare/app`:

- `domain/`: goal calculation and number parsing, without Android dependencies
- `data/`: Room database (diary, saved foods, goal changes), DataStore (goal settings) and the two food sources
- `ui/`: screens and view models

A goal applies from the day it is saved, so earlier days keep the goal they had. When the database changes, raise the version in `Database.kt` and add a migration; the exported schemas are in `app/schemas`.
