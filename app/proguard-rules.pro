# Slice 1: no custom keep rules yet (minify is off for now).

# SQLCipher native + JNI
-keep class net.sqlcipher.** { *; }
-keep class net.sqlcipher.database.** { *; }
# Room generated code
-keep class com.jason.trace.data.** { *; }
-dontwarn net.sqlcipher.**
