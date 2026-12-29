# 嘿漫 Native · 原生 Android 版

## 项目简介

完全使用 AI 辅助开发的 Kotlin + Jetpack Compose 原生 Android 漫画阅读应用，作为 [嘿！——漫](https://www.heiman.cc) 的移动端客户端。

- **开发方式**：dsh + deepseek v4.1 flash 
- **技术栈**：Kotlin 2.2.20+ / Jetpack Compose（Material 3）+ Room

本仓库由 [heimanmanga-flutter-app](../heimanmanga-flutter-app) 的 `native-android/` 目录独立拆分而来，
与 Flutter 基线的对照和迁移进度统一记录在 [palan.md](palan.md)。

## 技术栈

- Kotlin 2.2.20 + Jetpack Compose（BOM 2025.08.01）+ Material 3
- Room 2.7.2（KSP 导出 schema）、Retrofit 3 / OkHttp 4 / Gson
- Coil 3、AboutLibraries 13.1.0
- CameraX 1.7.0 + MediaPipe Tasks Vision 1.2.3（眨眼翻页，`tasks-vision` 选 1.2.3 以保持 minSdk 24）
- AGP 8.11.1、Gradle 8.14（wrapper）、compileSdk / targetSdk 36、minSdk 24

## 目录结构

```text
app/                       # 应用模块（Compose UI、Room、网络、Flutter 老数据导入与测试）
app/src/main/assets/       # MediaPipe face_landmarker.task（眨眼翻页模型）
app/schemas/               # Room 数据库 schema 导出
app/src/test/              # JVM 单元测试
app/src/androidTest/       # 设备 UI / 数据库测试
gradle/  gradlew  gradlew.bat
build.gradle.kts           # 根构建脚本
settings.gradle.kts        # Gradle 工程设置
tool/build_release.sh      # 签名校验、分 ABI release 构建与 SHA256SUMS 校验
prototypes/                # 首页视觉原型
palan.md                   # 迁移计划、进度、验收记录与代码索引
.github/workflows/ci.yml   # 原生 CI（JVM 测试/lint/APK 与 API 35 模拟器测试）
```

## 眨眼翻页

阅读器支持用前置摄像头检测眨眼翻页，默认关闭，入口为「阅读设置 → 操作 → 眨眼翻页」：

- 仅在阅读器页面、开关开启且已授予相机权限时分析前置摄像头画面；离开阅读器、退后台、锁屏或关闭开关即释放相机。
- 画面只在本机交给 MediaPipe Face Landmarker 判断睁眼/闭眼，不保存、不上传；首次开启先说明用途并请求 `CAMERA` 权限，再展示一次约 3 秒的眨眼引导。
- v1 规则：仅横向单页/双页生效，任意一次完整「睁 → 闭 → 睁」都翻到下一页（每次触发后 1.5 秒冷却）；竖向/网漫模式暂不支持，不启动相机也不显示指示器；设置、目录、恢复阅读、引导等弹窗与加载中不翻页；缩放或手动拖动/惯性滚动时忽略触发。
- 控件显示时在返回按钮右侧显示眼睛图标；沉浸阅读时在摄像头开孔周围显示灵动岛式胶囊；相机不可用时图标变为带斜线眼睛，原因与重试在阅读设置中。
- 阈值默认为双眼闭合 ≥ 0.5、睁开 ≤ 0.4；无脸时约 5fps、有脸时约 15fps；模型资源为 `app/src/main/assets/face_landmarker.task`（MediaPipe，Apache-2.0）。
- 设备测试素材：`app/src/androidTest/assets/portrait_open.jpg` 来自 MediaPipe 官方测试素材（美国政府官方肖像，公有领域）；`portrait_closed.jpg` 是人工覆盖眼睑区域的合成闭眼图，仅用于验证 `eyeBlink` 分数方向与阈值联动。

## 快速开始

环境要求：JDK 17、Android SDK（platform 36 与 build-tools 36.0.0）。

```bash
# JVM 单元测试
./gradlew testDebugUnitTest

# Lint 与 Debug APK
./gradlew lintDebug assembleDebug

# 设备 UI / 数据库测试（需要模拟器或真机）
./gradlew connectedDebugAndroidTest

# 构建发布脚本的语法检查
bash -n tool/build_release.sh
```

发布构建需要签名配置（仓库根目录的 `key.properties`，或环境变量
`HEIMAN_KEYSTORE_PATH`、`HEIMAN_STORE_PASSWORD`、`HEIMAN_KEY_ALIAS`、`HEIMAN_KEY_PASSWORD`）：

```bash
bash tool/build_release.sh
```

产物输出到 `build/release/`，包含三个 ABI 的 APK 与 `SHA256SUMS`。

## 版本与包名

- `applicationId`：`io.xiuusi.heimanmanga`，与 Flutter 版共用，release 可同签名覆盖升级。
- Debug / benchmark 变体追加 `.native` 后缀，使用独立应用沙箱。
- 当前版本：`0.1.29`（`versionCode = 5`），基于 Flutter 基线 `0.1.28+4` 独立迭代。
- Flutter 老数据（Drift 阅读进度、SharedPreferences 偏好）由应用内导入器在首次启动时迁移，
  详细策略见 [palan.md](palan.md) 第 6 节。

## CI

`.github/workflows/ci.yml` 包含两个作业：`native-test-and-build`（JVM 测试、Lint、Debug APK、
测试 APK、发布脚本检查）与 `native-api35-ui`（API 35 模拟器设备测试）。

## 许可证

本项目采用 MIT 许可证，详见 [LICENSE](LICENSE) 文件。
