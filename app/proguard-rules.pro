# 保留数据类
-keep class com.iji.app.data.** { *; }
-keep class com.iji.app.MainViewModel { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Miuix
-keep class top.yukonga.miuix.** { *; }
-dontwarn top.yukonga.miuix.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# AndroidX Security（EncryptedSharedPreferences / MasterKey）
-keep class androidx.security.crypto.** { *; }
-dontwarn androidx.security.crypto.**

# Compose：不再整包 keep。
# 原规则 `-keep class androidx.compose.** { *; }` 会让 R8 无法裁剪 material-icons-extended
# （34 MB AAR、约 1.1 万个图标类），实测 release 多留 18.7 MiB dex 并派生等量 AOT。
# Compose 运行时/UI 的 keep 由 androidx 各自 AAR 的 consumer-rules 提供，这里只需放行警告。
# 图标是编译期静态常量，未引用的会被正常裁掉；改动后必须跑真机全页回归。
-dontwarn androidx.compose.**

# WorkManager：Worker 由框架反射实例化（Context + WorkerParameters 构造），
# 不保留会被 R8 移除构造函数，导致定时任务在 release 包里静默失效。
-keep class com.iji.app.budget.BudgetCheckWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.iji.app.reminder.ReminderWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.iji.app.backup.AutoBackupWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# 无障碍服务与通知动作接收器：由系统按清单/广播显式实例化，
# 保留构造与入口方法，避免被 R8 改名后系统找不到组件。
-keep class com.google.android.accessibility.selecttospeak.SelectToSpeakService { *; }
-keep class com.iji.app.accessibility.PaymentActionReceiver { *; }

# Google Tink（AppLockManager 加密）引用的 errorprone 编译期注解，运行时不需要
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
# ── Apache POI / XMLBeans（一木 xls / 微信 xlsx 导入）──
# POI 引用了一批 Android 不存在的可选类（AWT、StAX、Saxon、OSGi），
# 导入流程不会走到这些分支；只放行缺失告警，否则 R8 直接构建失败。
-dontwarn java.awt.**
-dontwarn javax.xml.stream.**
-dontwarn net.sf.saxon.**
-dontwarn org.osgi.framework.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.apache.poi.**
-dontwarn org.apache.xmlbeans.**
# poi-ooxml-lite 只带 xlsx 相关 schema，POI 仍引用 docx/pptx 的类；导入流程不会走到这些分支
-dontwarn org.openxmlformats.schemas.**
-dontwarn com.microsoft.schemas.**
-dontwarn schemaorg_apache_xmlbeans.**

# xlsx 的 schema 由 xmlbeans 在运行时反射加载，裁掉后整表会读不出来。
# TypeSystemHolder 在 org.apache.poi.schemas.ooxml.system.ooxml 下（poi-ooxml-lite
# 的产物包），SchemaTypeSystemImpl 用它的类名拼 .xsb 资源路径 —— 混淆名会让
# 路径推导直接 StringIndexOutOfBounds，必须原样保留。
-keep class org.apache.xmlbeans.** { *; }
-keep class org.openxmlformats.schemas.** { *; }
-keep class org.apache.poi.schemas.** { *; }
-keep class schemaorg_apache_xmlbeans.** { *; }

# Android 上只有 log4j-api（POI 的传递依赖）而没有 log4j-core provider：
# LogManager 落到 StatusLogger 兜底，AbstractLogger 构造时会反射 new
# DefaultFlowMessageFactory，R8 会裁掉其无参构造 → POI 所有类的静态
# 初始化必炸（ExceptionInInitializerError）。整包保留，log4j-api 很小。
-keep class org.apache.logging.log4j.** { *; }

# commons-compress 的 ExtraFieldUtils 维护 ZipExtraField 实现类的静态注册表，
# 运行时反射 newInstance（AsiExtraField 等）；R8 的类合并会把它们变成
# 非具体类，xlsx 一打开就 RuntimeException("not a concrete class")。
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { *; }
