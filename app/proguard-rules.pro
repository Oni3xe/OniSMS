# Release is minified with R8. Debug and release compile the same source set, so the
# permission decision and the optimistic-send path stay in the release binary.
-keep class com.oni3xe.cybrsms.sms.SmsAccess { *; }
-keep class com.oni3xe.cybrsms.data.OutgoingReconcile { *; }
-keep class com.oni3xe.cybrsms.data.ThreadWindow { *; }
-keep class com.oni3xe.cybrsms.data.PendingSend { *; }
-keep class com.oni3xe.cybrsms.data.ReconcileResult { *; }
-keep class com.oni3xe.cybrsms.ui.SmsViewModel { *; }

-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# RoleManager is API 29. minSdk is 26 and the call is guarded.
-dontwarn android.app.role.RoleManager
