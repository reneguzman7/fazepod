# Classic L2CAP opens android.bluetooth.BluetoothSocket through reflection. That class belongs to Android, so R8
# neither renames nor removes it, and ClassicSocket.kt builds each signature from framework types only. Keep our
# side as written too, so that a release stack trace or an inlined call never hides which signature failed.
-keep class dev.fazepod.bluetooth.ClassicSocketKt { *; }
-keep class dev.fazepod.bluetooth.SocketLink { *; }
-dontwarn android.bluetooth.BluetoothSocket

# Diagnostics writes the class name of an error. Enums need no rule for that, nor to be saved: name() returns a text
# that the compiler wrote in each constant, and R8 renames fields and classes but never that text.
-keepnames class dev.fazepod.** extends java.lang.Throwable
-keepattributes SourceFile,LineNumberTable

# Glance stores the class name of each widget and finds it again after an update. A renamed or merged class would
# orphan the widgets already on the home screen. Their receivers are in the manifest, which AAPT already keeps.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { <init>(...); }

# feature:widgets brings the rule for its own callback, and HiddenApiBypass ships its consumer rules.
