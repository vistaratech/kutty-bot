# R8 rules for the release build.
# Activities, services and receivers are kept automatically through the manifest.
# ML Kit, CameraX and AndroidX ship their own consumer rules.

# Keep line numbers so crash reports (Settings > Share crash report) stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
