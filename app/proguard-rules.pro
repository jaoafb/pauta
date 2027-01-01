# Regras ProGuard/R8 do pauta 2.0 (offline-first).

# kotlinx.serialization (backup local JSON e restore journal)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.pauta.data.backup.**$$serializer { *; }
-keep,includedescriptorclasses class app.pauta.domain.backup.**$$serializer { *; }
-keepclassmembers class app.pauta.** {
    *** Companion;
}
-keepclasseswithmembers class app.pauta.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# PDFBox Android (extração local offline de texto em PDF pesquisável)
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-keep class com.tom_roush.pdfbox.pdmodel.font.** { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.** { *; }
