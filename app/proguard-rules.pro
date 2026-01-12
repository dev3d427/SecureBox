# SQLCipher
-keep class net.sqlcipher.** { *; }
-keep class net.sqlcipher.database.** { *; }

# ZXing
-keep class com.google.zxing.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Tink (EncryptedSharedPreferences)
-keep class com.google.crypto.tink.** { *; }
-dontwarn javax.annotation.**
-dontwarn javax.annotation.concurrent.**
-dontwarn com.google.api.client.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.joda.time.**

# Ktor + Netty
-keep class io.ktor.** { *; }
-keep class io.netty.** { *; }
-dontwarn io.netty.**
-dontwarn io.ktor.**
-dontwarn org.slf4j.**

# Tor / Briar onionwrapper
-keep class org.briarproject.** { *; }
-dontwarn org.briarproject.**

# SecureBox custom packages
-keep class com.securebox.crypto.** { *; }
-keep class com.securebox.security.** { *; }
-keep class com.securebox.settings.** { *; }
-keep class com.securebox.vault.** { *; }
