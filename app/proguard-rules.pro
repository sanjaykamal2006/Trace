# SQLCipher native + JNI
-keep class net.sqlcipher.** { *; }
-keep class net.sqlcipher.database.** { *; }

# PdfBox-Android + BouncyCastle PDF decryption
-keep class com.tom_roush.pdfbox.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# Room entities, DAOs, WorkManager workers, and core offline models
-keep class com.jason.trace.data.** { *; }
-keep class com.jason.trace.core.** { *; }
-keep class com.jason.trace.email.** { *; }
-keep class com.jason.trace.backup.** { *; }
-keep class com.jason.trace.widget.** { *; }
-keep class com.jason.trace.ocr.** { *; }
-keep class com.jason.trace.quick.** { *; }

# Suppress optional JNI / sun.misc warnings in SQLCipher AAR
-dontwarn net.sqlcipher.**
-dontwarn sun.misc.Unsafe
