# Keep Kotlin coroutines internals used via reflection
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Bluetooth profile connect() is invoked via reflection
-keep class android.bluetooth.BluetoothProfile { *; }
-keep class * implements android.bluetooth.BluetoothProfile$ServiceListener { *; }

# Android Auto intent targets resolved at runtime
-keep class com.google.android.projection.gearhead.** { *; }
-dontwarn com.google.android.projection.gearhead.**
