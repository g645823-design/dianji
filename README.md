# 自动点击器 Android 源码包（含桌面图标资源）

已整理好基础目录结构、核心源码与“绿色圆圈 + 红色小点”桌面图标资源，可直接对照放入 Android Studio 项目（包名 `com.example.autoclicker`）：

- `app/src/main/AndroidManifest.xml`（已关联 `@mipmap/ic_launcher` 与 `@mipmap/ic_launcher_round`）
- `app/src/main/res/drawable/ic_launcher_background.xml` & `ic_launcher_foreground.xml`
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`
- `app/src/main/res/mipmap-mdpi ~ xxxhdpi/ic_launcher.png` & `ic_launcher_round.png`
- `app/src/main/res/xml/accessibility_service_config.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/java/com/example/autoclicker/ActionStep.kt`
- `app/src/main/java/com/example/autoclicker/ScriptStorageManager.kt`
- `app/src/main/java/com/example/autoclicker/AutoClickService.kt`
- `app/src/main/java/com/example/autoclicker/MainActivity.kt`

> 注：本压缩包包含的是源码文件与图标资源，不含 Gradle Wrapper 或编译后的 `.apk`，需在 Android Studio 中同步模块依赖后构建运行。
