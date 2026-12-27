# Keep APK signing and certificate reflection entry points used by Android providers.
-keep class org.bouncycastle.** { *; }
-keep class com.android.apksig.** { *; }
