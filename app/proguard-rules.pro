# PdfBox-Android uses reflection for fonts/filters.
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
# Tesseract JNI
-keep class com.googlecode.tesseract.android.** { *; }
