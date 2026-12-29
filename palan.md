# 嘿漫 Native：Flutter → 原生 Android 迁移计划与进度

> 本文件是原生 Android 迁移工作的统一进度记录。后续每次完成、回退或验收一个工作项，都应同步更新本文件，而不是另建进度文档。

- 盘点日期：2026-12-05
- Flutter 基线：同级仓库 `../heimanmanga-flutter-app` 的 `lib/` 实现，版本 `0.1.28+4`
- 原生工程：本仓库根目录，Kotlin + Jetpack Compose（2026-12-28 从 Flutter 仓库 `native-android/` 独立）
- 原生当前版本：`0.1.29`（`versionCode = 5`）
- 当前阶段：阶段 2 已完成（阅读器手势全面重写、视觉衔接动画曲线升级、封面 Hero 与详情首帧衔接）；即将进入阶段 3（真机专项验收与 Flutter 同签名覆盖升级实测）
- 当前下一项：`DATA-03` 同签名 Flutter → 原生覆盖升级实机验收、`READER-01/04/08` 真机边界压测、`APP-04` 平板宽度联调、`READER-09` 真人眨眼现场验收
- 当前验证状态：2026-12-29 眨眼翻页相关验证：`testDebugUnitTest` 157 项通过、0 失败；`lintDebug` 0 errors；PGP110（Android 15）`ReaderSettingsUiTest`、`ReaderSettingsStoreTest`、`BlinkFaceLandmarkerTest`、`ReaderBlinkActionUiTest` 共 13 项通过、0 失败；真机手动验证权限、首次引导、指示器与相机生命周期；全量 `connectedDebugAndroidTest`、Flutter 同签名覆盖升级与真人眨眼翻页实机验收待执行

## 1. 进度概览

| 状态 | 数量 | 含义 |
| --- | ---: | --- |
| 已迁移 | 36 | 主流程代码已具备并已接入应用，不代表所有真机场景已验收 |
| 原生增强 | 3 | Flutter 基线之外的原生能力，迁移时保留 |
| 部分迁移 | 3 | 已有部分实现，待真机专项/发布验收（`APP-04`、`READER-08`、`RELEASE-01`） |
| 未开始 | 0 | 原生端尚无对应实现 |
| 合计 | 42 | 不以缺少依据的百分比代替实际进度 |

### 状态与验证规则

- 状态只使用：`已迁移`、`部分迁移`、`未开始`、`原生增强`。
- “已迁移”仅表示代码主流程存在；验收结果必须单独记录。
- 验证状态使用：`未执行`、`单元测试通过`、`UI 测试通过`、`真机通过`。
- 测试源码已经存在不等于测试已经通过。记录通过状态时，应同时写明日期、命令及必要证据。
- 每完成一个工作项，立即更新状态、剩余工作、验证结果和工作日志。
- 出现回归时回退状态并记录问题；不得保留已失效的“已迁移”或通过结论。
- 工作项 ID 保持稳定，后续新增工作项从对应模块的下一个编号开始。

## 2. 功能清单

### 2.1 应用壳层、主题与通用体验

- `APP-01` **主导航**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：首页、搜索、标签、收藏、历史 5 个 Tab，并保留各 Tab 状态。
  - 原生现状（已确认产品决策）：主导航固定保持**首页、搜索、标签、收藏 4 个 Tab**，并接入 `MainNavigation`（手机端底部栏 / 平板端侧栏 `NavigationRail`）；**阅读历史入口移至设置页“数据管理”中**，点击进入二级历史页并返回设置页。

- `APP-02` **设置与关于入口**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：顶部栏进入设置，设置页可继续进入关于页。
  - 原生现状：设置入口、显示/主题、通用（关于 + 检查更新）、阅读统计、数据管理（阅读历史入口 + 清除历史 + 清除图片缓存）及设置 → 关于 / 历史 → 返回路由均已接入 `HeimanApp`。

- `APP-03` **主题**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：跟随系统、浅色、深色、纯黑、动态色开关、自定义主题色，均持久化。
  - 原生现状：全部能力已实现；动态色支持所有明暗模式，预设/自定义色、纯黑及顶部快捷切换均持久化。

- `APP-04` **响应式与平板**｜状态：`部分迁移`｜验证：`UI 测试通过`
  - Flutter 基线：手机底部导航、平板侧栏、内容限宽、自适应网格和双栏详情。
  - 原生现状与差距：`ResponsiveLayout`、`MainNavigationRail`、自适应网格与 `DetailScreen` 双栏布局已实现并接入；待在平板宽度设备/模拟器下做完整真机布局联调。

- `APP-05` **通用组件、动效与无障碍**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：统一封面、卡片、骨架、空/错态、页面转场、封面 Hero、减少动画和语义支持。
  - 原生现状：已将 `AppTransitions`、`ReaderPageAnimation` 与阅读器控制栏全面升级为 `EmphasizedDecelerateEasing` / `EmphasizedAccelerateEasing`（带视差滑入与轻微纵深缩放），并通过 `SharedTransitionLayout` 接通全站列表 → 详情的 `LocalCoverHeroModifier` 封面 Hero（减少动画时自动降级）。

### 2.2 首页与搜索

- `HOME-01` **推荐轮播**｜状态：`已迁移`｜验证：`未执行`
  - Flutter 基线：自动/手动轮播、指示器、漫画或外部链接、刷新和错误处理。
  - 原生现状：已有上述主流程，并包含交互暂停、生命周期控制和减少动画处理；后续主要做行为验收与视觉复核。

- `HOME-02` **漫画列表**｜状态：`已迁移`｜验证：`未执行`
  - Flutter 基线：分页、触底加载、去重、下拉刷新、总数、骨架、空/错态和加载更多重试。
  - 原生现状：主流程已具备；需验证短列表自动补页、弱网、刷新与在途加载等边界情况。

- `SEARCH-01` **漫画搜索**｜状态：`已迁移`｜验证：`未执行`
  - Flutter 基线：标题/作者/标签搜索、首页/结果态返回、清空、刷新、分页、去重和空/错态。
  - 原生现状：主流程已具备；结果页类型入口使用下拉菜单，Flutter 使用底部弹层，视觉对齐留待后续复核。

### 2.3 标签

- `TAG-01` **分类与标签浏览**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：分类切换、分类说明折叠、按热度排序、超过 60 项展开/收起。
  - 原生现状：命名空间与全量标签并行加载，过滤零计数、按热度排序、分类说明折叠、60 项展开/收起、骨架、空/错态、重试及下拉刷新均已实现；真实 API 分类与标签计数验收通过。

- `TAG-02` **标签搜索**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：300ms 防抖、全站标签搜索、加载/空/错态和清除搜索。
  - 原生现状：支持 300ms 防抖、IME 立即搜索、清空取消、慢请求失效保护及全站结果；真实 `touhou` 搜索返回 1 个标签（73 本）并进入结果页通过。

- `TAG-03` **标签漫画结果**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：标签结果网格、总数、无限滚动、刷新、返回浏览态及滚动位置恢复。
  - 原生现状：每页 21 本，复用网格/骨架/空错态/footer，支持总数、无限滚动、去重、刷新、加载失败重试、返回浏览态及状态恢复；真实 73 本结果与详情往返通过。

### 2.4 收藏

- `FAV-01` **收藏数据与详情操作**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：本地持久化收藏，详情页收藏/取消收藏并处理写入失败。
  - 原生现状：使用 Room 持久化；详情页可收藏/取消收藏，写入失败保留原状态并提示。

- `FAV-02` **收藏页**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：网格、计数、刷新、分页、空/错态、进入详情及返回后刷新。
  - 原生现状：上述主流程已具备；分页去重、请求过期处理和加载更多重试已覆盖。

- `FAV-03` **收藏管理**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：长按菜单、4 秒撤销、删除失败回滚及删除后的分页偏移修正。
  - 原生现状：上述交互与一致性处理已具备，并通过单元测试及实机撤销/删除验收。

### 2.5 阅读历史与阅读统计

- `HIST-01` **历史列表**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：时间分组、漫画与章节信息、进度百分比、继续阅读、详情入口和分页。
  - 原生现状：已实现 `HistoryScreen` / `HistoryViewModel` / `HistoryGrouping` 并通过设置页“阅读历史”入口接入 `HeimanApp`，支持时间分组、继续阅读、详情跳转与分页加载。

- `HIST-02` **历史管理**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：单条删除/撤销、全部清除、失败回滚及返回页面后的自动刷新。
  - 原生现状：支持左滑/菜单单条删除、撤销、全部清除、失败回滚、跨页 `ReadingProgressWriteCoordinator` 并发保护及返回自动刷新。

- `STAT-01` **阅读统计**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：阅读漫画数、已读页数、平均进度，以及加载/空/错态。
  - 原生现状：已接入 `SettingsViewModel` 与 `SettingsDataSections`，并在设置页 `ON_RESUME` 时静默刷新统计。

### 2.6 漫画详情

- `DETAIL-01` **基础详情**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：封面、标题、作者、标签、简介、章节列表、排序和错误重试。
  - 原生现状：上述主要内容已具备，标签可展开，网页式标签点击见 `DETAIL-05`。

- `DETAIL-02` **阅读状态**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：继续阅读、当前章高亮、逐章进度条、已读状态和回到当前章节。
  - 原生现状：支持继续阅读、当前章高亮、逐章 `LinearProgressIndicator`、已读标记与“回到当前章节”快捷定位。

- `DETAIL-03` **章节操作**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：长按章节后可从头阅读、取消阅读记录。
  - 原生现状：支持长按章节菜单“从头阅读”与“取消阅读记录”，并接入全局 `ReadingProgressWriteCoordinator`。

- `DETAIL-04` **详情增强**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：收藏操作、列表数据首帧衔接、封面 Hero、平板双栏。
  - 原生现状：收藏操作、平板双栏、基于 `MangaPreviewCache` 的列表 → 详情首帧数据衔接与 `SharedTransitionLayout` 封面 Hero 均已实现并接入。

- `DETAIL-05` **网页式标签详情**｜状态：`原生增强`｜验证：`真机通过`
  - 网页基线：详情标签点击后在当前页展开标签名称、说明和相关漫画，每页 6 本，可翻页、关闭及打开其他漫画。
  - 原生现状：标签 Chip 可点击，页内区域支持说明、加载/空/错态、6 本网格、前后页、关闭、请求失效保护和相关漫画详情跳转；真实 `东方Project` 标签显示 13 页，第二页打开相关漫画后返回仍恢复 2/13。

### 2.7 阅读器

- `READER-01` **基础阅读**｜状态：`已迁移`｜验证：`未执行`
  - Flutter 基线：横向左右方向、垂直滚动/网漫、单页/双页/自动布局、页面移位和图片状态处理。
  - 原生现状：主流程已具备，并支持单页图片失败重试；需真机验证大图、长图和不同宽高比。

- `READER-02` **页内控制**｜状态：`已迁移`｜验证：`未执行`
  - Flutter 基线：点击/滑动翻页、页码、滑杆、控制栏自动隐藏、沉浸式和音量键翻页。
  - 原生现状：主流程已具备；需验证音量键开关、设置弹层和滑杆拖动期间不会误翻页。

- `READER-03` **阅读设置**｜状态：`已迁移`｜验证：`未执行`
  - Flutter 基线：方向、布局、双页移位、亮度、自动隐藏和音量键设置持久化。
  - 原生现状：基线设置已具备，另增加滑动/覆盖翻页动画、预加载开关、保持屏幕常亮；这些增强默认保留。

- `READER-04` **图片优化**｜状态：`原生增强`｜验证：`未执行`
  - 原生现状：Coil 内存/磁盘缓存、按显示尺寸请求、前后页预加载、下一章图片列表与首屏预加载已具备。
  - 剩余工作：验证内存压力、缓存失效、快速翻页、换章和弱网场景。

- `READER-05` **章节导航**｜状态：`已迁移`｜验证：`单元测试通过`
  - Flutter 基线：上一章/下一章、章节结尾页，以及不退出阅读器的章节目录。
  - 原生现状：前后章、结尾页及 `ReaderChapterListSheet` 章节目录均已实现，待真机交互验收。

- `READER-06` **手势与无障碍**｜状态：`已迁移`｜验证：`单元测试通过`
  - Flutter 基线：点击/滑动、双指缩放、缩放后拖动/重置、触觉反馈、TalkBack 和减少动画。
  - 原生现状：已全面重写阅读器手势（`ReaderGestures.kt`）：双指焦点缩放（1x–4x）、双击 1x↔2.5x 弹簧缩放、放大态边界约束平移、贴边自然交还 `HorizontalPager`/`LazyColumn` 翻页、切页/换章/换布局自动重置、RTL/LTR 点击区方向自适应、触觉反馈与无障碍语义；待阶段 3 真机手感与 TalkBack 复核。

- `READER-07` **阅读进度**｜状态：`已迁移`｜验证：`单元测试通过`
  - Flutter 基线：逐章进度、恢复进度确认框、已读标记、阅读时长，以及历史/统计数据。
  - 原生现状：已实现逐章进度保存、恢复进度弹窗、末页已读标记与 `ReadingDurationTracker` 时长采集，并接入全局 `ReadingProgressWriteCoordinator`。

- `READER-08` **阅读器 UI 对齐**｜状态：`部分迁移`｜验证：`单元测试通过`
  - Flutter 基线：常驻细进度条，以及方向/布局切换后的真实页码与位置保持。
  - 原生现状与差距：已实现控制栏隐藏时的 2dp 常驻细进度条；竖屏页码、旋转和单双页切换仍需真机专项验收。

- `READER-09` **眨眼翻页**｜状态：`原生增强`｜验证：`UI 测试通过`
  - 需求：检测用户眨眼并翻页；设计访谈确认 v1 为任意眨眼、只翻下一页、仅横向单页/双页生效（竖向/网漫模式后续明确暂缓）。
  - 原生现状：阅读器前台且为横向模式时运行前置 CameraX `ImageAnalysis` + MediaPipe Face Landmarker（`face_landmarker.task`），本机读取 `eyeBlinkLeft/Right`；完整「睁→闭→睁」触发，双眼阈值（闭 ≥ 0.5、睁 ≤ 0.4），每次 1.5 秒冷却，多脸取最大主脸，丢脸重置；触发源与动作解耦（`ui/reader/blink/` 下的 `BlinkDetection.kt`、`BlinkCamera.kt`、`ReaderBlinkAction.kt`、`BlinkIndicators.kt`）；设置「阅读设置 → 操作 → 眨眼翻页」默认关闭并持久化，首次可用时展示约 3 秒引导，权限说明/拒绝提示/不可用重试；控件显示时在返回按钮右侧显示眼睛图标，沉浸阅读时在前摄开孔周围显示灵动岛式胶囊，相机不可用时显示斜线眼睛；不保存、不上传画面。
  - 验证：JVM 单测覆盖状态机、主脸选择与动作门禁；androidTest 用 MediaPipe 官方测试图（睁眼分数 0.269/0.257）与合成闭眼图（0.687/0.621）验证分数与状态机联动，并以注入触发源验证横向翻页、设置弹窗拦截与竖向模式忽略；PGP110 真机手动验证权限/引导/开关持久化/指示器/相机启动与无脸帧处理/退后台与离开阅读器释放相机。
  - 剩余：真人在镜头前实际眨眼翻页需现场验收；v1 没有灵敏度/手势自定义 UI；竖向/网漫暂不支持；眼镜、暗光、单眼遮挡与长时间阅读功耗待更多真机场景验证。

### 2.8 设置、关于与数据管理

- `SETTINGS-01` **显示与主题设置**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：明暗三选、纯黑、动态色开关、自定义色盘及设备不支持时的说明。
  - 原生现状：全部已实现并持久化；包含 12 个预设色、HSL 自定义颜色弹层、实时预览及恢复默认。

- `SETTINGS-02` **数据管理**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：清除阅读历史、统计和清除图片缓存、二次确认及结果反馈。
  - 原生现状：已接入 `SettingsScreen`，包含阅读历史入口、清除阅读历史、图片缓存大小查询/清理、二次确认弹窗与 Snackbar 反馈。

- `SETTINGS-03` **检查更新**｜状态：`已迁移`｜验证：`单元测试通过`
  - Flutter 基线：GitHub Releases 检查、版本比较、失败重试和下载页跳转。
  - 原生现状：已实现 `GitHubUpdateRepository`（过滤 `native-vX.Y.Z` 正式 Release）并接入设置页，待首个原生 Release 发布后完成真机在线验收。

- `ABOUT-01` **关于页**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：版本信息、应用简介、GitHub/开发者/更新日志链接和开源许可证页面。
  - 原生现状：原生版本/build、应用简介、项目/开发者/更新日志链接、应用 MIT 许可证及基于 `aboutlibraries` 的第三方开源许可证聚合页面 `OpenSourceLicensesScreen` 均已实现。

### 2.9 数据、网络与工程发布

- `DATA-01` **网络层**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：漫画、搜索、详情、轮播、章节文件和标签相关 API，统一 UA 与容错解析。
  - 原生现状：核心 API 与标签命名空间、全量标签、标签搜索、标签漫画查询均已接入，统一 UA 和容错解析；独立 `TagRepository` 的请求路径/query 由 MockWebServer 覆盖，真实标签 API 验收通过。

- `DATA-02` **本地数据**｜状态：`已迁移`｜验证：`真机通过`
  - Flutter 基线：漫画元信息、逐章进度、收藏及对应时间/百分比/已读/时长字段。
  - 原生现状：Room v2 统一收藏、漫画元信息和逐章进度，导出 schema 并提供显式 v1 → v2 migration；章节保存保留已读标记与时长。原 `native_reading_progress` 位置以事务幂等迁移且保留源值，阅读器使用应用级作用域串行保存快照；真实阅读冷启动恢复及设备迁移测试通过。阅读时长采集、历史和统计界面属于各自后续工作项。

- `DATA-03` **Flutter 老用户数据升级**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：Drift 数据库 `reading_progress.db` 与 SharedPreferences 偏好。
  - 原生现状与差距：已完成 `FlutterLegacyImporter`（WAL 快照、schema 1–3 兼容、事务 `insertIfAbsent` 合并、枚举映射、完成标记）并接入 `HeimanApplication.onCreate()` 与 `HeimanApp` 主题刷新；设备数据库/偏好导入测试已通过，仍需同签名 Flutter → 原生 release 覆盖安装实机验收。

- `DATA-04` **图片缓存**｜状态：`已迁移`｜验证：`UI 测试通过`
  - Flutter 基线：图片内存/磁盘缓存，以及用户可见的缓存统计和清理。
  - 原生现状：20% 内存缓存、256 MiB 磁盘缓存与 `CoilImageCacheRepository` 统计/清理均已接入设置页。

- `QA-01` **自动化测试**｜状态：`已迁移`｜验证：`UI 测试通过`
  - 原生现状：131 项单元测试通过；2026-12-05 在 PGP110（Android 15）运行 51 项设备 UI / 数据库测试，0 失败，覆盖导航壳层、设置历史入口、收藏、历史、主题、Room 迁移、Flutter 老数据导入、阅读进度、标签及详情标签展开。

- `QA-02` **原生 CI**｜状态：`已移除`｜验证：`不适用`
  - Flutter 基线：GitHub Actions 执行 Flutter analyze/test 和 UI Token 门禁。
  - 原生现状：按用户要求移除 GitHub Actions 工作流；当前通过本地 Gradle 测试、Lint、发行构建脚本与真机测试验证。

- `RELEASE-01` **构建发布**｜状态：`部分迁移`｜验证：`未执行`
  - Flutter 基线：release 签名、分 ABI 产物、校验和及覆盖升级验证。
  - 原生现状与差距：已完成 `tool/build_release.sh`（签名校验、分 ABI 构建、`SHA256SUMS` 校验），并通过 `bash -n` 语法检查；待执行真实 release 签名构建与覆盖升级验收。

## 3. 建议实施顺序

### P0：数据底座与应用壳层

- 已按本轮四 Tab 范围完成：首页、搜索、标签、收藏；**不增加阅读历史 Tab**，标签占位已在 P1 替换为完整功能。
- 已建立设置 → 关于路由，关于页基础内容与应用自身许可证可用；第三方依赖许可证聚合留待 `ABOUT-01` 补齐。
- 已建立 Room v2 漫画元信息、逐章进度与收藏统一数据层，完成现有原生 SharedPreferences 阅读位置无损迁移；Flutter 老数据导入策略已确定，实际导入与覆盖升级验证留待 `DATA-03`。

### P1：核心功能对齐

- 标签浏览/搜索/结果页及网页式详情标签已完成并验收。
- 继续完成历史、章节级进度、详情章节状态和阅读统计。
- 打通首页/搜索 → 详情 → 阅读 → 历史/收藏闭环。

### P2：阅读器与设置补齐

- 完成章节目录、双指缩放、恢复进度确认、已读标记和细进度条。
- 显示与主题设置已完成；继续完成通用/关于、缓存管理和检查更新。
- 保留原生已有翻页动画、预加载和常亮等增强，不因对齐 Flutter 而删除。

### P3：质量与发布

- 完成平板、统一动效、减少动画和 TalkBack 适配。
- 完成弱网、大图、长图、旋转、内存压力及覆盖升级的真机验证。
- 补齐签名、构建产物、校验和与发布验收。

## 4. 不纳入本轮迁移基线的候选项

以下是 Flutter `UPDATE_PLAN.md` 中尚未实现的后续候选，不计入当前 40 个迁移工作项：

- 搜索历史、热门标签扩展和标签结果独立路由。
- 收藏批量管理/多选、历史时间分组吸顶。
- 系统级亮度、阅读器顶部“更多”菜单、竖屏双页增强。
- 正式图标/启动页和空态插画。
- 本地化、iOS 和桌面平台。

## 5. 验收标准与命令

### 单个工作项完成标准

1. 对应用户主流程可以实际操作，不只是添加模型、路由或空页面。
2. 加载、空、错误、重试及必要的持久化行为已处理。
3. 相关单元测试/UI 测试通过；涉及设备能力时完成真机验收。
4. 更新本文件的状态、验证记录、工作日志和剩余风险。

### 原生工程标准命令

在本仓库根目录执行：

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest
```

- `connectedDebugAndroidTest` 需要可用的模拟器或真机。
- release 构建、签名和覆盖升级命令在 `RELEASE-01` 实施方案确定后补充。
- 未实际执行的命令不得记录为通过。

### 当前验证记录

| 验证项 | 结果 | 日期/证据 |
| --- | --- | --- |
| 原生单元测试 | 单元测试通过 | 2026-12-05；`./gradlew --offline testDebugUnitTest`，131 项通过、0 失败 |
| Lint 与 Debug 构建 | 通过 | 2026-12-05；`./gradlew --offline lintDebug assembleDebug assembleDebugAndroidTest` 与 `bash -n tool/build_release.sh` 通过（Lint 0 errors） |
| 设备 UI 与数据库测试 | UI 测试通过 | 2026-12-05；PGP110 / Android 15；`./gradlew --offline connectedDebugAndroidTest`，51 项通过、0 失败 |
| 眨眼翻页 JVM 单测 | 单元测试通过 | 2026-12-29；`testDebugUnitTest` 157 项通过、0 失败（含 `BlinkDetectionTest` 15 项、`ReaderBlinkActionTest` 5 项） |
| 眨眼翻页 Lint 与 Debug 构建 | 通过 | 2026-12-29；`lintDebug` 0 errors；`assembleDebug`、`assembleDebugAndroidTest` 通过 |
| 眨眼翻页设备测试 | UI 测试通过 | 2026-12-29；PGP110 / Android 15；`ReaderSettingsUiTest`、`ReaderSettingsStoreTest`、`BlinkFaceLandmarkerTest`、`ReaderBlinkActionUiTest` 共 13 项通过、0 失败 |
| 眨眼翻页真机手动验收 | 部分通过 | 2026-12-29；PGP110 / Android 15：权限说明与系统授权、首次 3 秒引导（可用时触发）、开关持久化、顶栏眼睛图标、沉浸式灵动岛胶囊、相机启动与无脸帧处理（约 5fps）、退后台约 2–5 秒释放相机、离开阅读器释放相机；切到「垂直滚动」后相机释放且不显示眼睛指示，切回「从右到左」后相机重新启动；真人实际眨眼翻页待现场验收 |
| 发行版构建与签名校验 | 通过 | 2026-12-29；`bash tool/build_release.sh` 构建 native-v0.1.28 三 ABI release APK；包名/版本、apksigner 签名与证书一致性、SHA256SUMS 校验全部通过；发行版未在真机覆盖安装 |
| 发行版 R8/MediaPipe 冒烟 | 修复后通过 | 2026-12-29；PLZ110 / Android 17；修复前 release 包进入阅读器时 `FaceLandmarker.createFromOptions` 抛 `ExceptionInInitializerError`（`no caller found on the stack for: C4.d`，C4.d 为被混淆的 `com.google.common.flogger.FluentLogger`），相机未启动；补充 Flogger keep 规则重编后，安装同一 release 包进入阅读器无异常、相机 ACTIVE、顶栏眼睛指示器显示；debug 包无 R8，故此前设备测试未覆盖此问题 |
| 收藏/设置壳层实机验收 | 真机通过 | 2026-11-15；收藏切换、设置进入、占位内容滚动及返回收藏均通过 |
| 收藏完整闭环实机验收 | 真机通过 | 2026-11-15；详情收藏/取消、收藏页展示、冷启动恢复、4 秒撤销、超时删除及详情返回刷新通过 |
| 显示与主题实机验收 | 真机通过 | 2026-11-15；明暗三选、纯黑、动态色、预设/自定义色、冷启动恢复及快捷切换持久化通过 |
| 四 Tab、关于与阅读恢复实机验收 | 真机通过 | 2026-11-15；生产 Debug APK 实际加载漫画，标签 → 设置 → 关于及返回通过；阅读 37 页章节后退出，冷启动显示“继续阅读”并恢复到第 2 页 |
| 标签系统与详情标签实机验收 | 真机通过 | 2026-11-16；真实 `touhou` 搜索得到 1 个标签及 73 本漫画；详情标签显示说明与 13 页分页，打开相关漫画后返回恢复 2/13 |
| 真机核心流程 | 未执行 | 收藏、导航、阅读位置恢复及标签流程已验收；历史、完整章节状态等仍未验收 |
| Flutter → 原生覆盖升级 | 未执行 | 升级策略已确定；自动导入未实现，同签名覆盖安装未执行 |

## 6. 待决策与风险

- **数据库扩展**：Room v2 已统一漫画元信息、逐章进度与收藏并导出 schema；后续结构变化必须继续提供显式 migration，不得 destructive 清空用户数据。
- **Flutter 老数据导入策略**：本轮确定以下方案，实际导入器与验收仍属于 `DATA-03`：
  - 仅支持 release 使用相同 `applicationId = io.xiuusi.heimanmanga` 且签名兼容的覆盖安装；debug 的 `.native` 后缀属于另一应用沙箱，不能读取 Flutter 老数据。
  - Drift `reading_progress.db` 位于 Flutter 应用文档目录（Android `app_flutter`），不是 Room 默认 databases 目录；偏好来自 `FlutterSharedPreferences`，键带 `flutter.` 前缀。
  - 后续导入器采用一次性、幂等、可重试流程：对 SQLite 主文件及 WAL 做一致快照，原库只读并保留；数据库导入在单事务内完成，全部导入成功后才写完成标记，失败不部分提交、不删除原数据。
  - 按 Drift schema 1～3 检查实际表/列，兼容缺少 `favorites` 或 `readingDuration` 的旧库；按漫画/章节 ID 合并，已有原生记录优先，只导入缺失记录，不覆盖原生端新数据。
  - 偏好逐键导入原生端缺失值并显式映射枚举。Flutter 主题为 `light=0, dark=1, auto=2`，原生为 `AUTO=0, LIGHT=1, DARK=2`，不得直接复用 ordinal；阅读方向和单/双/自动布局按名称映射。翻页动画、预加载、常亮等原生增强无 Flutter 来源时保留原生现值/默认值。
  - 最终须用带真实 Drift 数据和偏好的 Flutter APK 做同签名覆盖安装，逐项核对收藏、逐章进度与主题/阅读偏好后，才能更新验证状态。
- **现有原生数据**：`native_reading_progress` 已在首次读写 Room 前事务迁移，源值保留、已有 Room 记录优先、成功后才写完成标记；阅读设置键名未改，未静默清空。
- **覆盖安装**：release `applicationId` 与 Flutter 相同，debug 使用 `.native` 后缀；升级路径、签名和数据访问必须实际验证。
- **检查更新来源**：原生版本使用哪个 GitHub Releases 流尚未确定。
- **眨眼翻页（READER-09）**：v1 固定阈值（闭 ≥ 0.5、睁 ≤ 0.4）且无灵敏度/手势配置 UI；用户已确认 v1 为任意眨眼（自然眨眼也会触发）；多脸只取最大主脸，MediaPipe 无法可靠识别单眼遮挡；竖向/网漫模式暂不支持，也不会启动相机；`tasks-vision` 锁定 1.2.3（1.3.0 起 minSdk 28），升级依赖需同步评估 minSdk；模型资源约 3.76 MB；真人运动、眼镜、暗光、侧躺遮挡与长时间阅读功耗尚待真机数据校准。
- **设备覆盖**：平板、弱网、大图/长图、内存压力、TalkBack 和大字体需要真实验收环境。
- **状态口径**：现有测试文件和静态实现不能替代运行结果，未验收项不得写成“已稳定”。

## 7. 代码索引

| 领域 | Flutter 对照 | 原生实现 |
| --- | --- | --- |
| 壳层 | `../heimanmanga-flutter-app/lib/widgets/main_navigation_page.dart`、`../heimanmanga-flutter-app/lib/widgets/tablet_main_page.dart` | `app/src/main/java/io/xiuusi/heimanmanga/ui/HeimanApp.kt` |
| 首页 | `../heimanmanga-flutter-app/lib/widgets/manga_list_page.dart`、`../heimanmanga-flutter-app/lib/widgets/carousel_widget.dart` | `app/src/main/java/io/xiuusi/heimanmanga/ui/home/` |
| 搜索 | `../heimanmanga-flutter-app/lib/widgets/search_page.dart` | `app/src/main/java/io/xiuusi/heimanmanga/ui/search/` |
| 标签 | `../heimanmanga-flutter-app/lib/widgets/tags_page.dart` | `app/src/main/java/io/xiuusi/heimanmanga/ui/tags/`、`ui/components/TagChip.kt`（分类、搜索、结果已完成） |
| 收藏/历史 | `../heimanmanga-flutter-app/lib/widgets/favorites_page.dart`、`../heimanmanga-flutter-app/lib/widgets/history_page.dart` | `app/src/main/java/io/xiuusi/heimanmanga/ui/favorites/`；历史待创建，本轮不增加历史 Tab |
| 详情 | `../heimanmanga-flutter-app/lib/widgets/manga_detail_page.dart`、`../heimanmanga-flutter-app/lib/widgets/detail/`、网页 `manga-detail.html` | `app/src/main/java/io/xiuusi/heimanmanga/ui/detail/`（含 `DetailTagSection.kt`、`TagDetailViewModel.kt`） |
| 阅读器 | `../heimanmanga-flutter-app/lib/widgets/enhanced_reader_page.dart`、`../heimanmanga-flutter-app/lib/widgets/reader/` | `app/src/main/java/io/xiuusi/heimanmanga/ui/reader/` |
| 眨眼翻页 | — | `app/src/main/java/io/xiuusi/heimanmanga/ui/reader/blink/`、`app/src/main/assets/face_landmarker.task` |
| 设置/关于 | `../heimanmanga-flutter-app/lib/widgets/settings_page.dart`、`../heimanmanga-flutter-app/lib/widgets/about_page.dart` | `app/src/main/java/io/xiuusi/heimanmanga/ui/settings/`（含 `AboutScreen.kt`；第三方许可证聚合待完成） |
| 网络与模型 | `../heimanmanga-flutter-app/lib/services/api_service.dart`、`../heimanmanga-flutter-app/lib/models/manga.dart` | `app/src/main/java/io/xiuusi/heimanmanga/data/remote/`、`data/model/`、`data/repository/TagRepository.kt` |
| 本地数据 | `../heimanmanga-flutter-app/lib/models/drift_models.dart`、`../heimanmanga-flutter-app/lib/services/` | `app/src/main/java/io/xiuusi/heimanmanga/data/local/`、`data/repository/ReadingProgressRepository.kt`、`app/schemas/`（Room v2） |
| 原生测试 | `../heimanmanga-flutter-app/test/` | `app/src/test/`、`app/src/androidTest/` |
| 发布配置 | `../heimanmanga-flutter-app/tool/build_release.sh`、`../heimanmanga-flutter-app/.github/workflows/ci.yml` | `app/build.gradle.kts`、`app/proguard-rules.pro`、`tool/build_release.sh` |

## 8. 工作日志

| 日期 | 工作项 ID | 改动 | 验证 | 遗留问题 |
| --- | --- | --- | --- | --- |
| 2026-11-13 | ALL | 完成 Flutter 与原生代码静态盘点，建立 40 项功能清单、实施顺序和验收框架 | 未运行构建、测试或真机验收 | 本地数据模型及 Flutter 老数据升级策略待确认 |
| 2026-11-14 | APP-01、APP-02 | 新增收藏占位 Tab、主页面设置入口、分组设置占位页及壳层 UI 测试源码 | `./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest` 通过；无设备，未执行 `connectedDebugAndroidTest` | 收藏数据与实际设置功能未迁移；关于入口、标签和历史 Tab 待后续完成 |
| 2026-11-15 | APP-01、APP-02、QA-01 | 在 PGP110（Android 15）进行设备 UI 测试与收藏/设置壳层实机验收 | 首次测试 APK 安装超时、执行 0 项；手动安装后重跑 `./gradlew connectedDebugAndroidTest`，11 项通过、0 失败；手动交互通过 | 完整核心流程、覆盖升级及更多设备形态待验收 |
| 2026-11-15 | FAV-01、FAV-02、FAV-03、DETAIL-04、DATA-02、QA-01 | 使用 Room 完成收藏持久化、详情收藏操作、收藏页分页与状态管理、长按菜单、4 秒撤销、失败回滚和 offset 修正；导出数据库 schema 并补充测试 | 单元测试与构建通过；设备 UI 测试 13 项通过、0 失败；详情收藏/取消、冷启动恢复、撤销、超时删除和返回刷新实机通过 | Flutter 老收藏导入、完整阅读数据模型及 DETAIL-04 的 Hero/首帧/平板能力待后续完成 |
| 2026-11-15 | APP-03、SETTINGS-01、QA-01 | 完整实现明暗三选、纯黑、动态取色、12 色预设、HSL 自定义色与全局持久化；顶部快捷切换接入同一主题设置 | 单元测试与构建通过；设备 UI 测试 20 项通过、0 失败；主题联动、纯黑、自定义色、冷启动及快捷切换持久化实机通过 | Android 12 以下设备提示与更多屏幕形态待覆盖；通用/关于、统计和数据管理仍为占位 |
| 2026-11-15 | APP-05 | 根据 HTML 对比稿收紧首页；标题使用无边框气泡，主题与设置共用一个药丸形容器；首页顶栏悬浮且滚动内容可穿透到气泡后方 | 单元测试、构建及 20 项设备 UI 测试通过；PGP110 初始与滚动截图复核通过 | 其他页面的统一转场、Hero 与完整无障碍适配仍待后续完成 |
| 2026-11-15 | APP-01、APP-02、ABOUT-01、DATA-02、DATA-03、QA-01 | 按需求扩展为首页/搜索/标签/收藏四 Tab（不加历史 Tab），打通关于路由；新增 Room v2 漫画/章节进度、原生 SharedPreferences 幂等迁移、应用作用域串行保存；确定 Flutter 老数据导入策略 | `testDebugUnitTest`、`assembleDebug`、`assembleDebugAndroidTest` 通过；PGP110 `connectedDebugAndroidTest` 26 项通过、0 失败；真实网络漫画阅读与冷启动第 2 页恢复通过 | 实际标签功能、第三方依赖许可证聚合和 Flutter 自动导入待后续；历史 Tab 按本轮要求未加入 |
| 2026-11-16 | TAG-01、TAG-02、TAG-03、DETAIL-05、DATA-01、READER-04、QA-01 | 完成标签分类/搜索/无限滚动结果、独立标签仓库及网页式详情标签（说明、6 本分页、关闭、相关漫画跳转）；同步任务表并增加代际保护，修复预加载暂停并发崩溃 | 单元测试与构建通过；首次设备安装超时执行 0 项，手动安装后重跑并修复问题，最终 PGP110 29 项设备测试通过、0 失败；真实 `touhou` 73 本结果、详情 2/13 状态恢复通过 | 历史、逐章状态、完整阅读进度和 Flutter 自动导入待后续；历史 Tab 仍未加入 |
| 2026-12-05 | APP-01、APP-02、APP-04、APP-05、HIST-01、HIST-02、STAT-01、SETTINGS-02、SETTINGS-03、DATA-03、DATA-04、QA-01 | 完成阶段 1 总装接线与门禁恢复：主导航保持 4 Tab（接入 `MainNavigation` 适配平板侧栏），阅读历史入口放入设置页“数据管理”并支持返回刷新统计；接入 `SettingsViewModel`、`AppTransitions`、`FlutterLegacyImporter` 启动导入与全局单例 `ReadingProgressWriteCoordinator`；修复 2 个失败单测、2 个设备测试、1 处弃用图标警告与 57 处 `RestrictedApi` Lint 报错 | `./gradlew --offline testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest` 全绿（131 单测通过、Lint 0 errors）；`bash -n tool/build_release.sh` 通过；PGP110（Android 15）`./gradlew --offline connectedDebugAndroidTest` 51 项通过、0 失败 | 阶段 2 待开展阅读器手势全面重写、视觉衔接动画曲线升级与封面 Hero；`DATA-03` 仍需同签名 Flutter → 原生覆盖安装实机验收 |
| 2026-12-05 | READER-06、APP-05、DETAIL-04 | 完成阶段 2：全面重写阅读器手势（`ReaderGestures.kt` 支持双指焦点缩放 1x–4x、双击 1x↔2.5x 弹簧缩放、放大平移边界约束、贴边自然交还翻页、RTL 点击区修正、切页自动重置）；升级全局页面转场与翻页/控制栏动效曲线为 `EmphasizedDecelerateEasing` + 视差位移与纵深缩放；接入 `SharedTransitionLayout` 全站列表→详情封面 Hero 与 `MangaPreviewCache` 详情首帧衔接；新增 `ReaderGesturesTest` 5 项单测 | `./gradlew --offline testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest` 全绿（136 单测通过、Lint 0 errors）；PGP110（Android 15）51 项设备测试通过（首次首测偶发未亮屏，`AppShellUiTest` 复跑 3/3 通过） | 阶段 3 待开展 Flutter 同签名覆盖升级实测、大图/长图/旋转/弱网压测与平板宽度联调 |
| 2026-12-29 | READER-09 | 新增眨眼翻页（v1 仅横向单页/双页）：CameraX + MediaPipe Face Landmarker 本机检测、纯 Kotlin 状态机、开关/权限/首次引导/不可用重试、顶栏眼睛图标与沉浸式灵动岛胶囊；竖向/网漫按用户要求暂不支持；更新 README 与 palan 记录 | `testDebugUnitTest` 157 项通过、0 失败；`lintDebug` 0 errors；`assembleDebug`、`assembleDebugAndroidTest` 通过；PGP110（Android 15）设备测试 13 项通过、0 失败；真机手动验证权限、引导、指示器、持久化、相机启动与释放、竖向切换停用/切回恢复 | 真人运动下实际眨眼翻页待现场验收；竖向/网漫暂不支持；v1 无灵敏度/手势配置 UI；阈值、眼镜/暗光/侧躺与长时间功耗待真机校准 |
| 2026-12-29 | RELEASE-01（发行构建） | 编译 native-v0.1.28 三 ABI 发行版；修复 `tool/build_release.sh` 对新版 apksigner（V2 Signer 证书摘要格式）的解析并兼容旧版 `Signer #1` 格式 | `bash tool/build_release.sh` 通过：三 ABI 包名/版本、签名证书一致性、SHA256SUMS 全部校验通过；产物 `build/release/heimanmanga-0.1.28-*.apk`（arm64 23M、armv7 19M、x86_64 27M）；含 `face_landmarker.task` 与 MediaPipe 原生库 | 版本号未提升（仍 0.1.28 / versionCode 4）；发行版未在真机覆盖安装做冒烟验收 |
| 2026-12-29 | RELEASE-01（发行版热修） | 修复 release 包 R8 混淆导致 MediaPipe FaceLandmarker 初始化失败：`com.google.common.flogger.**` 被改名为 `C4.d`，`Graph.<clinit>` 调用 Flogger 栈查找抛 `no caller found on the stack`；原规则误保留 `com.google.flogger.**`，补充保留 `com.google.common.flogger.**` 后重编发行版 | 在 PLZ110（Android 17）安装修复后的 release 0.1.28：进入阅读器 FaceLandmarker 初始化无异常、相机 ACTIVE、顶栏眼睛指示器显示；三 ABI 编译、签名校验与 SHA256SUMS 均通过 | debug 构建且不做 R8 时正常，发行版冒烟此前缺失；建议后续发版把 release 真机模型初始化纳入验收清单，并继续收集真人眨眼/不同厂商设备结果 |
| 2026-12-29 | APP-03（纯黑修复）、RELEASE-01（版本迭代） | 纯黑主题补充覆盖 `colorScheme.background`，修复 `Scaffold` 页面底色仍跟随动态主题色的问题；版本号提升为 `0.1.29`（`versionCode = 5`）并同步更新主题测试与文档 | `./gradlew :app:compileDebugKotlin` 通过；PLZ110（Android 17）开启纯黑后截屏采样页面背景像素为 `#000000`；`bash tool/build_release.sh` 通过，产物 `build/release/heimanmanga-0.1.29-*.apk` 三 ABI 的包名/版本、签名证书与 SHA256SUMS 校验通过；设备 UI 测试因 Android 17 上 Espresso `InputManager.getInstance` 兼容问题在 `onIdle` 阶段失败 | 需在兼容设备上补跑 `SettingsThemeUiTest`；发行版未做真机覆盖安装；建议标签 `native-v0.1.29` |
| 2026-12-29 | QA-02（CI） | 按用户要求删除 `.github/workflows/ci.yml`，移除 GitHub Actions 的 push/PR 自动检查；同步清理 README 与 palan 中的 CI 说明 | 本地构建与发行构建不依赖 CI；工作流文件删除后 GitHub 不再触发该检查 | 历史 Actions 运行记录保留在 GitHub，可在 Actions 页面手动清理 |

后续日志格式：`日期 | 工作项 ID | 实际改动 | 命令/真机验证结果 | 遗留问题`。
