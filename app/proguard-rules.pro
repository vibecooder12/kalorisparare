# Rules for R8 in the release build, on top of Android's own (proguard-android-optimize.txt).
#
# There is one, at the end, and it is a precaution. Everything else the app reaches by name at run time is in a library that brings its own
# rules, and R8 reads those from the library:
#   Room         creates AppDatabase_Impl by its name
#   DataStore    reads the fields of its stored settings by name
#   zxing-cpp    its native code looks up the classes in zxingcpp.* by name
#   CameraX, coroutines, lifecycle and Compose likewise
# The app's own code parses JSON by hand (org.json) and has no reflection, so nothing of it has to keep its name.
# What is stored (meals, units, the goal's settings) is written as the names of enum constants, and those stay what
# they are in the code when R8 renames the classes.
#
# Add a rule here only for something a test of the release build shows to be broken, and say next to it what broke.
# tools/emulator.sh check starts the release build on a fresh emulator; the search, the scanner and an update from the
# previous version are tried there with tools/ui.py.

# The navigation keys and form drafts (the @Serializable classes under ui/) keep their names.
#
# When Android puts the app away, Navigation 3 saves each open screen's key together with the name of its class,
# and finds the class and its serializer again by that name when the user comes back. Tried without this rule on
# the shrunk build of 0.3.0: an open food form and the search came back after the app was killed in the background,
# because the saved name and the class are renamed alike within one build. Nothing was seen to break. The rule is
# here for what that test cannot show: R8 may give the classes other names in the next version, and a screen that
# was saved by one version and is restored by the next would then name a class that is not there.
-keep @kotlinx.serialization.Serializable class com.kalorisparare.app.ui.** { *; }
-keep class com.kalorisparare.app.ui.nav.DateSerializer { *; }
