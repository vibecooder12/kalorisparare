# Kalorispårare

Android app for logging food and exercise against a daily calorie goal. The diary is stored only on the phone.

- **Diary**: food per meal, exercise, and calories left for the day, with a warning when the day goes over its goal
- **Macros**: protein, carbs and fat per food, filled in from the food databases or typed; a pie chart shows the day's calories per meal or per macro
- **Macro goal**: a balanced split by default (20 % protein, 50 % carbs, 30 % fat), or a preset: high protein, high carb, low carb, LCHF or keto. The diary shows each macro's grams against the goal
- **Goal weight**: set on the weight tab, with the time left to it. The pace comes from the weigh-ins of the last four weeks when the user weighs in regularly, otherwise from the weekly change of the calorie goal (10 kg at 1 kg a week is 10 weeks)
- **Portions**: a product logged in portions gets its calories and macros per portion counted from its figures per 100 g or ml and the portion's size, which the database tells or the user fills in
- **Recipes**: a dish put together from ingredients (searched, scanned or typed), with its number of portions and, optionally, its finished weight. It is logged by the portion or in grams
- **Fever mode**: every second Saturday, counted from 2 January 2027, is a fever day if the calorie goal was kept the 13 days before it: 700 kcal extra that day, and neon colours around the edges of the app. Settings has a developer switch that makes today a fever day: always in debug builds, and in release builds after seven taps on the version
- **Food search**: 2,600 Swedish foods and dishes offline, and packaged products online
- **Barcode scanner**: finds packaged products; unknown ones are remembered after you fill them in once
- **Training activities**: 60 activities with calories per minute worked out from your weight; give the minutes and get the calories, or type your own number
- **Weight**: a log with a chart; the suggested goal follows the latest weight, and is only changed when you accept it
- **History**: 7 or 30 days compared with the goal
- **Goal**: a suggestion (Mifflin-St Jeor) for keeping the weight or changing it by up to 1 kg per week, or your own number
- **Dark mode**: follows the phone, or light or dark by choice in the settings

The interface is in Swedish and English and follows the phone's language.

## Build

Needs JDK 21 and the Android SDK. The scripts in `tools/` look for them in `~/.jdks/temurin-21` and `~/Android/Sdk`; set `JAVA_HOME` and `ANDROID_HOME` if yours are elsewhere.

```sh
tools/gradle.sh assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
tools/gradle.sh testDebugUnitTest    # calculations, search, storage and view models
tools/gradle.sh lintDebug
tools/gradle.sh assembleDebug assembleDebugAndroidTest assembleRelease
tools/emulator.sh check              # the release build must start, and the database, barcode and screen tests must pass
```

`tools/emulator.sh` starts an emulator of its own, the virtual device `kalori_ci`, as a clean phone on every run, and talks to nothing else. `tools/emulator.sh run CMD...` runs a script of yours against it, and `tools/ui.py` has helpers for such scripts: tapping, typing, screenshots.

**Do not run `connectedDebugAndroidTest`, or any other Gradle task for "connected" devices** (`connected*`, `install*`, `uninstall*`). They act on every phone and emulator that is attached, and a test run uninstalls the app when it is done, which deletes the diary on that phone.

To put a build on a phone, name the phone:

```sh
adb devices                          # lists the serial numbers
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

`-r` updates the app and keeps its diary. Never uninstall the app to get a new version in: that deletes the diary.

## Release build

`tools/gradle.sh assembleRelease` makes the build that is meant for use. R8 removes unused code and resources and optimizes the rest (`app/proguard-rules.pro` holds the app's one rule and says why the rest needs none), and the application ID is the same as in the debug build.

Without a key the result is unsigned, `app/build/outputs/apk/release/app-release-unsigned.apk`, and no phone installs it as it is. `tools/emulator.sh check` signs it with the debug key for its test.

For a signed release, `app/build/outputs/apk/release/app-release.apk`, tell the build where the key is, in one of two ways:

1. A file `keystore.properties` in the project's folder:

   ```properties
   storeFile=/full/path/to/release.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```

2. The environment variables `KALORI_KEYSTORE`, `KALORI_KEYSTORE_PASSWORD`, `KALORI_KEY_ALIAS` and `KALORI_KEY_PASSWORD`.

Neither the key nor its passwords belong in git; `.gitignore` leaves out `keystore.properties` and key store files. A new key is made once with `keytool`, which is in the JDK's `bin` folder:

```sh
keytool -genkeypair -v -keystore release.jks -alias kalorisparare -keyalg RSA -keysize 4096 -validity 10000
```

Keep the key store and its passwords somewhere safe outside the project. Without them, no later version can update the app.

**A phone only takes an update that is signed with the same key as the app it has.** Up to 0.2.0 there were only debug builds, signed with the debug key of the computer that built them (`~/.android/debug.keystore`). A phone with such a build refuses a release signed with another key, and uninstalling the old app first deletes the diary, which the app cannot export yet. So that phone keeps getting builds signed with the debug key: the debug build, or a release with these lines in `keystore.properties` (the debug key's passwords are the same on every computer and no secret):

```properties
storeFile=/home/YOU/.android/debug.keystore
storePassword=android
keyAlias=androiddebugkey
keyPassword=android
```

## The diary stays on the phone

No accounts, no analytics, no ads. The only things the app sends are product searches and scanned barcodes, to Open Food Facts.

The diary is kept out of Android's cloud backup. When the user moves to a new phone with Android's own transfer, straight from the old phone to the new one, the diary may go along (from Android 9; whether an app from outside the app stores is taken along is up to the phones). The rules are in `app/src/main/res/xml`: `data_extraction_rules.xml` for Android 12 and later, `backup_rules.xml` for earlier versions.

## Food data

- **Livsmedelsverkets livsmedelsdatabas** (CC BY 4.0) ships with the app in `app/src/main/assets/livsmedel.tsv`, with calories, protein, fat and carbs per 100 g. Run `python3 tools/update_livsmedel.py` to refresh it.
- **Open Food Facts** (ODbL) is asked online, and gets the search words or barcode. It limits how often an app may ask, so searches are only sent when the user presses search, never while typing.

Both licenses require the sources to be named; the search screen does this.

## Code

Kotlin and Jetpack Compose, in `app/src/main/java/com/kalorisparare/app`:

- `domain/`: goal calculation, the activity list and number parsing, without Android dependencies
- `data/`: Room database (diary, saved foods, goal changes, weights), DataStore (goal settings in `goal_settings`, theme in `app_settings`) and the two food sources
- `ui/App.kt`: the frame around everything: four tabs (a side rail in landscape and on wide screens), the messages at the bottom, the theme
- `ui/nav/`: the navigator, and forms as bottom sheets. Each screen has a key in its feature's folder. What is open is saved, so the app comes back where it was after Android has put it away
- `ui/common/`: headers, messages and other pieces that several screens share
- `ui/day`, `food`, `search`, `scan`, `exercise`, `weight`, `history`, `goal`, `settings`: one folder per feature, each with a function that adds its screens to the frame

The texts are in `app/src/main/res/values` (English) and `values-sv` (Swedish), one file per feature beside the shared `strings.xml`.

A goal applies from the day it is saved, so earlier days keep the goal they had. When the database changes, raise the version in `Database.kt` and add a migration with a test in `MigrationTest`; the exported schemas are in `app/schemas`. Version 3 moved the weight from the goal settings into the weight log, inside the migration (`WeightsMigration`). Version 5 added the tables `recipe` and `recipe_ingredient`. Version 4 added protein, carbs and fat to diary entries and saved foods; entries from before have none, and the macro chart says how many are left out.

The activities' intensities come from the 2024 Adult Compendium of Physical Activities; Om appen names this and the open-source libraries.
