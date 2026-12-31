# Rules for R8 in the release build, on top of Android's own (proguard-android-optimize.txt).
#
# There are none, on purpose. Everything the app reaches by name at run time is in a library that brings its own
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
