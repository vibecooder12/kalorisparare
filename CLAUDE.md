# Kalorispårare

Android app in Kotlin and Jetpack Compose for logging food and exercise against a daily calorie goal. One module, `:app`, package `com.kalorisparare.app`. The interface is in Swedish and English, and the app is made for Swedish users first (Swedish foods and products). `README.md` describes the features, the food data and the code layout.

## Build and test

Neither Java nor the Android SDK is on the PATH. The scripts in `tools/` set them:

- `tools/gradle.sh assembleDebug testDebugUnitTest lintDebug`: Gradle for scripted runs, without background daemons.
- `tools/emulator.sh check`: on a fresh headless emulator, the release build must start and the instrumented tests must pass. Build first.
- `tools/emulator.sh run CMD...`: runs a script of your own against such an emulator.

By hand: `JAVA_HOME=~/.jdks/temurin-21 ANDROID_HOME=~/Android/Sdk ./gradlew ...`.

The toolchain is from late 2026 (`gradle/libs.versions.toml`), newer than you may remember. Before adding or upgrading a dependency, read its current versions from `maven-metadata.xml` on Google's Maven repository or Maven Central, and check its `.pom` or `aar-metadata.properties` for what it requires.

## Trying the app as a user

`tools/ui.py` drives the app on the emulator from a Python script: `start(locale="sv-SE", night=True)`, `tap("Spara")`, `fill("Mat", "Havregryn")`, `texts()`, `shot("name")`. Take screenshots and look at them: a screen can have all the right texts and still be broken. Only ASCII can be typed.

- **Update from the previous version:** `seed()` in `tools/seed_0_2_0.py` installs version 0.2.0 and gives it a small diary through its own screens. `install(apk)` then updates it the way a phone does, and `dump()` in `tools/dump_diary.py` shows what is stored, before and after.
- **Sudden shutdown:** `root()` before the save, `power_cut()` directly after the tap that saves, then `start()` and look. Tried on 0.2.0: with Room's default journal mode every entry saved that way is lost, with `TRUNCATE` none.
- **Scanner:** `EMULATOR_ARGS="-camera-back imagefile:$PWD/tools/barcode_7311071330525.jpg"` holds a barcode in front of the camera (Pågen LingonGrova, 266 kcal per 100 g). Grant the camera first: `pm grant com.kalorisparare.app android.permission.CAMERA`. Each scan asks Open Food Facts once, so do not loop it.
- Install with `install()`, not with `adb install` while the app is open: Android 17 restarts an app that is updated on screen, which collides with a script that starts it too.

A new screen goes in its feature's folder under `ui/`, with a function `xxxEntries(shell)` that `ui/App.kt` calls. Try every screen in dark mode, and at 200 % font size on a 360 dp wide phone (`wm size 720x1280`, `wm density 320`, `settings put system font_scale 2.0`).

Keep scripts and screenshots outside the project, in a folder that survives a restart: the session's scratchpad under `/tmp` is emptied when the computer restarts.

## Devices

- The emulator for automated tests is the AVD `kalori_ci` on port 5580 (`emulator-5580`). `tools/emulator.sh` starts it read-only, so it is a clean phone on every run.
- **Never touch any other device**, unless the user asks you to install or open the app there. The AVD `kalori_test` (usually `emulator-5554`) and any connected phone hold the user's own diary. So: no `adb` command without `-s emulator-5580` or `ANDROID_SERIAL`, and no Gradle task that acts on "connected" devices (`connected*AndroidTest`, `install*`, `uninstall*`). Those reach every device, and uninstalling wipes the diary.
- Do not run `adb kill-server`. Other work on this computer uses the same server.

## Rules that come from earlier mistakes

- **Stored data must survive updates and sudden shutdowns.** Every database change needs a Room migration, an exported schema in `app/schemas` and a test in `MigrationTest`. The database runs in `TRUNCATE` journal mode (`CalorieApp.kt`), because the default mode lost a goal that had just been saved when the phone was cut off. Keep the application ID, the database file `diary.db` and the settings files `goal_settings` and `app_settings`. The weight lives in the table `weight_entry`, not in the settings; the goal form and the activities read the latest logged weight.
- **A goal applies from the day it is saved** (table `goal_change`). Earlier days keep the goal they had.
- **Open Food Facts is only asked when the user presses search or scans**, never while typing. The service limits anonymous use, and its older search API refuses apps altogether. The `User-Agent` has no contact address on purpose: which address to give is the user's decision.
- **The barcode reader needs `tryDownscale`** (`productBarcodeReader()`). Without it, real camera frames are not read. `BarcodeReaderTest` guards this.
- **Every text exists in both** `res/values/` (English) and `res/values-sv/`, in `strings.xml` or the feature's own file (`strings_goal.xml`, `strings_weight.xml` and so on). Numbers and dates are formatted with `appLocale()`.
- **Privacy:** the diary stays on the phone. No accounts, analytics or ads. Only product searches and barcodes are sent, to Open Food Facts.
- **A suggested goal is offered, never applied by itself.** When the weight changes, the goal form shows the new suggestion and the goal stays until the user accepts.
- **What is open must survive Android putting the app away.** Screens are keys, each in its feature's folder, and a form keeps its draft in the saved state. The `@Serializable` classes under `ui/` keep their names in the release build (`app/proguard-rules.pro`).
- **Macros are optional and never invented.** An entry without them stays without (`FoodEntry.macros` is null), is left out of the macro chart and is counted in its note. Macro shares are counted in calories (4, 4 and 9 kcal per gram).
- **Fever mode is counted, not stored** (`domain/Fever.kt`): `Repository.summaries` adds the bonus to a day's `DaySummary`, so the diary, the history and the edges agree. A day keeps its goal only if food was logged. The developer's switch (`fever_test` in `app_settings`) is shown in debuggable builds, and in release builds once seven taps on the version have set `developer` in `app_settings`.
- **The macro goal** is a preset stored by its enum name in `app_settings` (`MacroPreset`): keep the names.
- **The goal weight** is `goal_weight_kg` in `app_settings`; the time to it is counted, not stored (`domain/GoalWeight.kt`).
- **A product's portion is counted, never guessed** (`FoodFormViewModel.perPortion`): calories per portion come from the figures per 100 and a portion size from the database or the user. Without a size the field stays empty.
- **A recipe's ingredient is entered in the food form** (`FoodForm.recipeId`), so search, scan and saved foods work there too; `Search` and `Scan` carry the recipe along. The editor stores every usable change at once. A dish has macros only if every ingredient has them.
- **Everything is added from one round button on the diary**, which opens the page `Add` (`ui/add/`): meal, recipe or exercise. Each choice replaces that page, so back leads to the diary. The food form opens without a meal (`FoodForm.meal` is null) and cannot be saved until the user has chosen one. `Repository.newRecipe` uses an empty recipe again instead of making another. The button lies over the middle of the rows, so tests press a row at its start. Holding a food row down offers the other meals to move it to.
- **The colour themes are the green one turned to another hue** (`appColors` in `ui/Theme.kt`, `tinted` in `ui/Tint.kt`), so each is as light or dark as the green one; `ColorThemeTest` checks the contrasts. The choice is stored by its enum name in `app_settings` (`AppColor`): keep the names. The chart's slices and the fever glow have colours of their own and do not follow the theme.
- **The app's language is the phone's unless the user chose one** (`LanguageChoice` in `app_settings`, stored by name). `MainActivity.attachBaseContext` lays it over the configuration, and a new choice makes the activity anew. Texts taken from the application context do not follow it, so take them from the screen.
- **A product search goes on to every country when Sweden gives fewer than five hits** (`OpenFoodFacts.search`): Open Food Facts lists most of Lidl's own brands under Germany only. Products sold in Sweden still come first.
- **The packaged products go above the bundled foods when they answer the search better** (`SearchState.productsFirst`): more of their first five names have a word beginning with each word of the query. They are still only fetched when the user presses search.
- **Points are counted, not stored, and calories stay the truth** (`domain/Points.kt`). The way of counting is `Counting` in `app_settings`, stored by name. In points, `Repository.summaries` gives every figure in points (`DaySummary.counting` tells which), and the budget follows the day's calorie goal, so goals, fever days and history need nothing of their own. What is counted from calories, such as the macro goal, uses `calorieBudget` and stays in calories; the pie chart shows points per meal, and the macros as percentages only. Weekly points are counted too (`weeklyPoints`): a week is Monday to Sunday, and what its days go over by is taken from them. A food's saturated fat, added sugar and fibre live in `UnitMacros` beside the macros; only protein, carbs and fat make an entry "have macros". A dish from a recipe carries its ingredients' points as `pointsPerKcal`, so free ingredients stay free.
- **Zero-point foods are marked, never guessed in the app**: the bundled list has a column for it, written by `tools/zero_point.py`, and the user can mark any food in the form. Packaged products are never marked by themselves. After changing the rules, run that file and read what it picks.
- **Calorie suggestions** never go below 1,200 kcal for women or 1,500 kcal for men, and cover ages 18 to 100 only.

## With the crew

Builds, test runs and emulator runs go through `crew heavy`, one at a time on the whole computer:

    crew heavy -- tools/gradle.sh assembleDebug testDebugUnitTest
    crew heavy --minutes 20 -- tools/emulator.sh run python3 my_walkthrough.py

Use `tools/gradle.sh` there, never `./gradlew` directly: a Gradle daemon that a heavy job leaves behind is killed when that job's time is up, even if another agent's build is using it by then.
