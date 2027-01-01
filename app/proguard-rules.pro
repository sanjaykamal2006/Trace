# SQLCipher native + JNI
-keep class net.sqlcipher.** { *; }
-keep class net.sqlcipher.database.** { *; }

# Room entities, DAOs, and core offline models
-keep class com.jason.trace.data.** { *; }
-keep class com.jason.trace.core.** { *; }

# Suppress optional JNI / sun.misc warnings in SQLCipher AAR
-dontwarn net.sqlcipher.**
-dontwarn sun.misc.Unsafe
