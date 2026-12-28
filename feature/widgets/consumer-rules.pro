# Glance creates the callback by name. Its own rule keeps the class, but R8 in full mode still drops the constructor.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
