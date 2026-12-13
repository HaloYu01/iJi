# i记（iJi）

为 MIUI / HyperOS 打造的本地优先个人记账 App。Kotlin + Jetpack Compose，界面按 Miuix（HyperOS）规范重做：胶囊底栏、AGSL 渐进模糊、可折叠顶栏、玻璃质感浮层，主色 `#2177E8`。

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Compose-BOM%202026.08-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-11%2B%20(minSdk%2030)-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-1.0.6-2177E8)

i记想把「记一笔」的成本压到最低：可以手记，可以从支付通知里自动抓，也可以对着小票截图批量识别。账单默认只留在本机，备份可选加密；AI 能力自带 Key、可随时关掉，关掉后全程本机规则 + 本地 OCR。

## 功能

**记账**

- 支出 / 收入 / 转账（双账户）、组合付款、优惠、报销与未对账
- 多账本、多币种（账本级，只换符号，不做汇率换算）
- 分类自由增删改排序、标签、附件、模板、四则运算键盘
- 记一笔面板退出即存草稿；账单行右滑编辑，多选导出 / 删除
- 首页月度卡片、按天分组、折叠顶栏 + 日头吸顶、四种空态

**资产与统计**

- 账户增删改（品牌图标、实时校验、未保存确认），净资产 / 总资产 / 负债
- 借入 / 借出 / 报销三卡，账户对账，按分类分组
- 周 / 月 / 年维度，分类构成（一级 / 细分）、趋势图、预算进度、分类下钻、AI 小结
- 日历视图固定 6 行、横滑切月、选中 / 今天 / 相邻月三态区分

**自动化**

- AI 记账：内置智谱 GLM、OpenAI、DeepSeek、通义千问、Kimi 等提供商预设，自填 API Key；支持文本解析、截图识别、分类推荐，失败自动回落本地
- 截图批量导入、CSV 批量导入，导入批次可撤销 / 重放
- 支付通知自动记账（通知使用权 + 无障碍服务解析账单节点）
- 提醒、预算巡检与周期记账由闹钟准点触发，关掉 App 也能按时提醒
- Shizuku / 无障碍识屏，支持悬浮窗取词
- 小米超级岛实况通知（HyperOS 生效，其余系统回落普通通知）

**数据与备份**

- CSV 导入导出（UTF-8 BOM、14 列含币种）
- JSON 全量 / 配置备份，可导入预览后再确认
- 加密备份 `.ijbak`：先 gzip 再 AES-GCM，密钥存 Android Keystore
- WebDAV 网盘备份、自动备份（WorkManager）

**个性化**

- Miuix 主题、动效与手感设置、应用锁（生物识别）

**内容与诊断**

- 应用内公告、云端赞赏名单与「排期与开发进度」页由远程配置下发，不发版即可更新
- 关于应用内置诊断日志：可手动录制问题过程，崩溃时自动记录，支持复制与分享

## 技术栈

| 层 | 选型 |
|---|---|
| 语言 / 构建 | Kotlin 2.4.20（由 AGP 内置）、AGP 9.3.0、Gradle 9.6.0、JDK 24 |
| UI | Compose BOM 2026.08.00、Material3、Miuix 0.9.4（ui / icons / blur / squircle） |
| 持久化 | Room 2.8.5（数据库 v30，7 张表，KSP）、DataStore 1.1.4 |
| 导航 | navigation-compose 2.8.5 |
| 图片 / OCR | Coil 3.3.0、ML Kit 中文 OCR 16.0.1（本地兜底，离线可用） |
| 系统能力 | WorkManager 2.10.0、AlarmManager 精确闹钟（无权限时回落窗口闹钟）、Shizuku 13.1.5、无障碍服务、hiddenapibypass 4.3 |
| SDK | minSdk 30（Android 11）/ targetSdk 36 / compileSdk 37 |

架构为单 `ComponentActivity` + Compose：`MainViewModel` 承载跨页的账单与汇总状态，各页面另有自己的 ViewModel，Repository 层封装 Room / DataStore / SharedPreferences，跨页临时状态走 `savedStateHandle`。

## 工程结构

```
app/src/main/java/com/iji/app/
├── IjiApplication.kt      # 初始化：字体缩放 → 分类库 → Room → WarmUp
├── MainActivity.kt        # Compose 宿主
├── MainViewModel.kt       # 账单 / 汇总 / 增删 / 分类迁移 / 周期账单调度
├── data/                  # model、db（Entity/Dao/Migrations）、repository
├── ai/                    # AI 记账、提示词、本地规则引擎、截图解析、本地 OCR
├── accessibility/         # 支付通知解析、无障碍截屏、识屏流程
├── backup/                # 加密备份、CSV/JSON、WebDAV、自动备份
├── alarm/ recurring/      # 准点闹钟、周期账单执行
├── budget/ reminder/ diag/ remote/   # 预算、提醒、诊断日志、远程配置
├── update/ lock/ shizuku/            # 检查更新、应用锁、Shizuku 截屏
└── ui/                    # AppRoot 路由、components、effects、各功能页
```

## 构建

需要 JDK 24（`JAVA_HOME` 需显式设置，系统 PATH 里可能没有 java）：

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"
.\gradlew :app:assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。debug 包的 applicationId 带 `.debug` 后缀，可与正式包共存。

发布包按 ABI 分包，`assembleRelease` 产出 `app-arm64-v8a-release.apk`（真机）与 `app-x86_64-release.apk`（模拟器）。签名材料（`release.jks`、`keystore.properties`）不进仓库，构建前需自备；没有签名配置时 release 仍能构建，但产物未签名、无法安装。

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.haloyu.iji.debug/com.iji.app.MainActivity
```

## 测试

纯 JVM 单测共 482 例、50 个测试类，不依赖 Android 运行时。其中 11 例为存量失败（`FormattersTest` 货币符号 10 例 + `AutoAssetMatcherTest` 1 例），属货币符号与资产匹配的既有问题，不影响构建。本机 Gradle test worker 起不来，改用脚本直跑 JUnitCore：

```powershell
.\gradlew :app:compileDebugUnitTestKotlin
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\run_unit_tests.ps1
```

脚本会扫描编译产物里的 `*Test.class` 自动拼 classpath，新增测试类无需改脚本。

## 权限与隐私

账单、账户、预算等数据全部存放在本机 Room 数据库，没有自建服务器，也没有账号体系。应用会从公开的 Gitee 仓库拉取一份远程配置（赞赏码 / 赞赏名单 / 公告 / 开发进度），只读下发、不上传任何用户数据。

| 权限 | 用途 |
|---|---|
| 通知使用权 | 读取支付通知并自动记账 |
| 无障碍服务 | 支付页面节点解析、识屏取词 |
| 悬浮窗 | 识屏悬浮窗 |
| 生物识别 | 应用锁 |
| 闹钟与提醒 | 提醒、预算巡检与周期账单准点触发（未授权时回落窗口闹钟） |
| Shizuku | 以 shell 身份截屏（可替代无障碍方案） |
| 网络 | AI 记账、WebDAV 备份、检查更新、远程配置拉取 |

两点需要特别注意：

1. 加密备份的密钥保存在 Android Keystore 且不可导出。卸载应用或更换设备后，旧 `.ijbak` 将无法解密，重要数据请同时保留一份 JSON 备份。
2. AI 记账开启后，待解析的账单文本 / 图片会发送到你所选的服务商；关闭总开关后，解析全部走本机规则与本地 OCR。

## 已知限制

- 自动记账依赖支付应用的通知结构与页面节点，对方改版后可能失效，可在应用内复制诊断日志排查
- 诊断日志只记录事件与崩溃堆栈，不记录金额、商户名与账户名
- 超级岛依赖 HyperOS 的实况通知能力，其他系统回落为普通通知
- 「闹钟与提醒」未授权时改用窗口闹钟，触发时间可能被系统推迟；部分机型还需关闭电池优化、允许自启动

## 开发者文档

面向维护者的构建口径、数据表结构、硬约束与踩坑结论集中在 [`HANDOFF.md`](HANDOFF.md)，日常使用与二次开发看本页即可。

仓库暂未声明开源许可证。
