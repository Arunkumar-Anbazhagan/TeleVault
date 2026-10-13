# Library consumer rules for core:crypto
-keep class com.televault.core.crypto.** { *; }
-dontwarn com.televault.core.crypto.**
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
