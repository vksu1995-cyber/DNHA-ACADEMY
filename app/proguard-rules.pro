# Preserve source file and line numbers for Google Play Console crash symbolication
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve @Keep annotations and annotated classes/members
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# Firebase Firestore POJOs and annotations
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}
-keep class com.example.data.cloud.** { *; }

# Room entities and DAOs
-keep class com.example.data.model.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Moshi reflection DTOs & codegen adapters
-keepclassmembers class com.example.data.util.VehicleBackupRecordDto { *; }
-keepclasseswithmembers class * {
    @com.squareup.moshi.JsonClass <fields>;
    @com.squareup.moshi.Json <fields>;
}

# Suppress harmless warnings for optional Android/Firebase reflection targets
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
