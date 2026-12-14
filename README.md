# 掌上Vefans (VefansPocket)

**掌上Vefans** 是面向 [模载联合支援站 (bbs.vefans.com)](https://bbs.vefans.com/) 开发的原生 Android 客户端，基于 Kotlin 与 Jetpack Compose 构建，专为 OMSI / OMSI 2、欧卡 2 等模拟驾驶社区玩家提供流畅的移动端浏览、交流与 Mod 探索体验。

## 主要特性

- **多域名自动容灾与测速切换**
  - 内置官方多镜像域名池（`bbs.vefans.com`、`bbs.kingto.info`、`www.kingto.uk`、`bbs.18wos.org`、`www.18wos.net`），自动测速择优并在连接失败时无缝切换。
  - 登录态 Cookie 在域名池之间自动同步，切换线路无需重复登录。
- **首页与板块探索**
  - 顶部集成电脑版 **版主即时推送** 四图轮播与 **OMSI最新发布mod / 欧卡2最新发布mod** 速览。
  - 支持板块置顶、拖拽排序、隐藏分区以及新人报到区自动隐藏。
  - 分区帖子列表区分置顶帖与普通帖，支持按回帖时间 / 发帖时间排序，并同时展示发布日期与最后回复时间。
- **富文本帖子阅读与互动**
  - 完整解析原帖排版、引用块、代码块、表格、隐藏/已解锁内容框、加分记录与最后编辑时间。
  - 展示电脑版同款用户积分信息、头衔与勋章，支持大图灯箱浏览与无损「查看原图」。
  - 支持 `@TA`、引用回复、直接回复、图片附件展开与 4 套论坛本地表情选择器。
- **独立在线聊天室与站内消息**
  - 独立 Tab 承载论坛实时聊天室与站内短消息，带本地持久化与流式头像缓存。
- **GitHub Releases 应用内自动更新**
  - 启动时静默检查 GitHub Releases 最新版本，支持在「我的 → 设置 → 检查更新」中手动检查、查看更新日志、应用内下载 APK 并调用系统安装器升级。

## 技术栈

- **语言与 UI**：Kotlin、Jetpack Compose、Material 3、Navigation Compose
- **网络与解析**：OkHttp、Jsoup、Coil（支持 GIF 与本地磁盘缓存）
- **本地存储**：Jetpack DataStore Preferences
- **最低支持版本**：Android 8.0 (API 26)，目标版本 Android 16 (API 36)

## 本地构建

1. 克隆仓库：
   ```bash
   git clone https://github.com/aolie454-png/VefansPocket.git
   cd VefansPocket
   ```
2. 使用 Android Studio（推荐搭配 JDK 17）打开项目，或使用命令行构建：
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleRelease
   ```

## 发布新版本与自动更新

应用内更新功能默认监听本仓库的 [GitHub Releases](https://github.com/aolie454-png/VefansPocket/releases)：

1. 提高 `app/build.gradle.kts` 中的 `versionCode` 与 `versionName`（例如 `1.5.0`）。
2. 在 GitHub 上创建对应 Tag（如 `v1.5.0`）的 Release，填写更新日志，并上传编译好的 `.apk` 作为 Release 附件。
3. 用户打开应用或在「设置 → 检查更新」中即可自动检测到新版本并直接下载安装。

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
