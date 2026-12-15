# 掌上Vefans

[模载联合支援站](https://bbs.vefans.com/) 的第三方开源 Android 客户端。用手机逛 OMSI 2、欧卡 2 等模拟驾驶板块，看车辆和地图截图、下载模组附件，也能直接引用楼层，和作者聊聊使用体验。

**[下载最新版 APK](https://github.com/aolie454-png/VefansPocket/releases/latest)** · [查看更新记录](https://github.com/aolie454-png/VefansPocket/releases) · [反馈问题](https://github.com/aolie454-png/VefansPocket/issues)

适用于 Android 8.0 及以上的 64 位 ARM 设备（`arm64-v8a`）。安装后可在应用内检查更新。

<p align="center">
  <img src="promo/v1.1.0/home.jpeg" width="32%" alt="首页的版主推荐和最新文章">
  <img src="promo/v1.1.0/forum.jpeg" width="32%" alt="OMSI 2 模组板块的车辆预览图">
  <img src="promo/v1.1.0/chat.jpeg" width="32%" alt="玩家聊天室里的图片分享和引用回复">
</p>

## 在手机上逛模载

- **找模组**　把常逛的板块置顶，按分类筛选帖子。列表里能预览截图，国产模组区还会标出免费或付费。
- **找原帖**　收到别人分享的帖子海报，可以用首页的「识图找帖」识别二维码或标题。复制论坛链接后打开应用，也能跳到对应楼层。
- **看教程**　用「只看楼主」连着读，放大图片查看细节，长按复制配置参数。帖子里的 B 站视频可以直接点开播放。
- **发帖和回帖**　支持草稿、图片附件、引用、@ 和评分。帖子可以生成带二维码的分享海报。
- **聊消息**　在聊天室发图、引用消息，或按联系人查看私信。使用应用时，新私信只在底栏显示红点，不发系统通知。

浏览时遇到线路故障，应用会尝试切换论坛镜像。账号权限、附件价格和回复可见条件以论坛为准。

## 反馈问题

请在 [Issues](https://github.com/aolie454-png/VefansPocket/issues) 写明应用版本、Android 版本、操作步骤和实际结果。帖子显示异常时，可以附上公开链接。截图请遮住私信、邮箱等个人信息。

## 本地构建

项目使用 Kotlin、Jetpack Compose 和 Material 3。网络请求由 OkHttp 处理，论坛页面由 Jsoup 解析。

准备 JDK 17 和 Android SDK 36，在项目根目录运行以下命令。Windows 下将 `sh gradlew` 换成 `.\gradlew.bat`。

```sh
sh gradlew :app:testDebugUnitTest :app:lintVitalRelease :app:assembleRelease --no-daemon
```

安装包生成在 `app/build/outputs/apk/release/app-release.apk`。当前 Release 构建使用本机调试签名，签名不同的安装包无法直接覆盖安装。

## 开源协议

客户端代码采用 [MIT 许可证](LICENSE)。本项目由社区独立开发，与论坛官方无隶属关系。
