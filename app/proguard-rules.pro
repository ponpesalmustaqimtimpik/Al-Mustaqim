# =========================================================================
# NISWA (SIMP Al-Mustaqim) - R8 / ProGuard Optimization & Security Rules
# =========================================================================

# -------------------------------------------------------------------------
# 1. Preserving Attributes, Annotations & @Keep
# -------------------------------------------------------------------------
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
    @androidx.annotation.Keep <init>(...);
}

# -------------------------------------------------------------------------
# 2. Room Database, Local Entities, DAOs & TypeConverters
# -------------------------------------------------------------------------
-keep class androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# Keep all Room Entity classes, their fields, and constructors
-keep class com.example.data.local.entity.** { *; }
-keepclassmembers class com.example.data.local.entity.** {
    <fields>;
    <init>(...);
    public <methods>;
}

# Keep DAOs, TypeConverters, and Database implementation (including KSP generated _Impl)
-keep class com.example.data.local.** { *; }
-keep class com.example.data.local.dao.** { *; }
-keepclassmembers class com.example.data.local.dao.** {
    <methods>;
}
-keep class com.example.data.local.dao.**_Impl { *; }
-keep class com.example.data.local.AppDatabase { *; }
-keep class com.example.data.local.AppDatabase_Impl { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# -------------------------------------------------------------------------
# 3. Domain Models, Data Classes, and DTOs (Firestore / Moshi / Gson / Kotlinx)
# -------------------------------------------------------------------------
# Keep all data models so reflection, serialization, and Firestore deserialization never fail
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** {
    <fields>;
    <init>(...);
    public <methods>;
}
-keep class com.example.data.repository.** { *; }

# Preserve all Enums (names and values)
-keepclassmembers enum com.example.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# -------------------------------------------------------------------------
# 4. Firebase Firestore, Storage, Auth, AI Logic & App Check
# -------------------------------------------------------------------------
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}

-keep class com.google.firebase.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.storage.** { *; }
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.recaptcha.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.recaptcha.**

# -------------------------------------------------------------------------
# 5. Kotlinx Serialization, Gson, Moshi, Retrofit, OkHttp & ZXing
# -------------------------------------------------------------------------
-keep class kotlin.Metadata { *; }

# Kotlinx Serialization (including type-safe Navigation routes & JSON DTOs)
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**

# Gson (if transitively used by libraries/plugins)
-keep class com.google.gson.** { *; }
-keep class * extends com.google.gson.TypeAdapter { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-dontwarn com.google.gson.**

# Moshi JSON Serialization, Retrofit, OkHttp & Backup Utilities
-keep class com.example.util.** { *; }
-keepclassmembers class com.example.util.** {
    <fields>;
    <init>(...);
    public <methods>;
}
-keep class com.example.util.DatabaseBackup { *; }
-keep class com.example.util.BackupManager** { *; }
-keep class com.example.service.** { *; }
-keepclassmembers class com.example.service.** {
    <fields>;
    <init>(...);
    public <methods>;
}

# Explicit R8 protection for Attendance Notifications, Takziran/Discipline, Leave Deadlines, Dapur & Multi-Device Sync
-keep class com.example.service.StudentAttendanceNotificationService { *; }
-keep class com.example.service.StudentAttendanceNotificationService$* { *; }
-keep class com.example.service.StudentAttendanceNotification { *; }
-keep class com.example.service.AttendanceNotificationPayload { *; }
-keep class com.example.service.AttendanceNotificationFilterMode { *; }
-keep class com.example.service.PocketMoneyNotificationService { *; }
-keep class com.example.service.PocketMoneyNotificationService$* { *; }
-keep class com.example.service.PocketMoneyNotification { *; }
-keep class com.example.service.PocketMoneyNotificationType { *; }
-keep class com.example.service.LeaveRequestNotificationService { *; }
-keep class com.example.service.LeaveRequestNotificationService$* { *; }
-keep class com.example.data.model.DisciplineRecord { *; }
-keep class com.example.data.model.DisciplineViolationItem { *; }
-keep class com.example.data.model.TakziranSanctionStatus { *; }
-keep class com.example.data.model.DisciplineActivityCategories { *; }
-keep class com.example.data.model.LeaveRequest { *; }
-keep class com.example.data.model.LeaveReturnStatus { *; }
-keep class com.example.data.model.LeaveDeadlineEvaluation { *; }
-keep class com.example.data.repository.DapurSantriStore { *; }
-keep class com.example.data.repository.DapurSantriStore$* { *; }
-keep class com.example.data.repository.DapurSantriCalculator { *; }
-keep class com.example.data.repository.MultiDeviceSyncEngineKt { *; }
-keep class com.example.data.repository.DeterministicSyncIdGenerator { *; }
-keep class com.example.data.repository.LiveSyncStatusMode { *; }
-keep class com.example.data.repository.LiveSyncIndicatorState { *; }
-keep class com.example.data.repository.UnifiedCloudConfig { *; }

-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class * extends retrofit2.CallAdapter$Factory
-keep,allowobfuscation,allowshrinking class * extends retrofit2.Converter$Factory
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keepclasseswithmembers class * {
    @com.squareup.moshi.JsonClass <init>(...);
}
-keepclasseswithmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep class com.squareup.moshi.** { *; }
-keep interface com.squareup.moshi.** { *; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }
-keep class **JsonAdapter { *; }
-keep class com.google.zxing.** { *; }
-dontwarn com.squareup.moshi.**
-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn retrofit2.**

# -------------------------------------------------------------------------
# 6. AndroidX Architecture, ViewModels, and StateHolders
# -------------------------------------------------------------------------
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class com.example.ui.scaffold.SimpAppState { *; }
-keep class com.example.ui.SimpUiState { *; }
-keep class com.example.ui.MainNavigationTab { *; }
-keep class com.example.ui.SnackbarActionType { *; }
-keep class com.example.ui.RoleNotificationItem { *; }
-keep class com.example.ui.RoleResponsibilityProfile { *; }
-keep class com.example.ui.components.SuperAdminWidgetConfig { *; }
-keep class com.example.ui.components.SuperAdminWidgetType { *; }
-keep class com.example.ui.components.CustomWaTemplate { *; }
-keep class com.example.ui.components.WaTemplatePlaceholder { *; }
-keep class com.example.ui.components.WaNotificationCategory { *; }
-keep class com.example.ui.components.WaMessageTemplateStore { *; }
-keep class com.example.ui.navigation.** { *; }

# -------------------------------------------------------------------------
# 7. AndroidX WorkManager Workers & BroadcastReceivers
# -------------------------------------------------------------------------
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.Worker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.service.**Worker { *; }
-keep class * extends android.content.BroadcastReceiver {
    <init>();
}
-keep class com.example.service.BootCompletedReceiver { *; }
-keep class com.example.service.PrayerTimeAlarmReceiver { *; }

# -------------------------------------------------------------------------
# 8. AndroidX Security Crypto (Tink), Biometrics, Credential Manager & NFC
# -------------------------------------------------------------------------
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

-keep class androidx.biometric.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**

# NFC / RFID Canteen Terminal reflection & Parcelable protection
-keep class android.nfc.** { *; }
-keep class com.example.service.RfidCanteenTerminalService** { *; }
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# FileProvider & PDF Sharing protection in R8 release builds
-keep class androidx.core.content.FileProvider { *; }
-keep class androidx.core.content.FileProvider$* { *; }

# Jetpack Media3 ExoPlayer & MediaSessionService
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.example.service.AudioPlayerService { *; }
-keep class com.example.service.AudioPlayerService$* { *; }
-keep class com.example.service.IstimaHaidhAudioState { *; }

# -------------------------------------------------------------------------
# 9. Strip Debug & Verbose Logging in Release R8 Builds
# -------------------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
