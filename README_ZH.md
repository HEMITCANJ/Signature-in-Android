[English](README.md) | 简体中文

# signature in Android

一款离线、轻量的 Android APK 签名工具。界面采用 Material 3；私钥以 PKCS#12 格式保存在应用私有目录，文件使用 Android Keystore AES-GCM 密钥加密。

## 功能

- 创建 RSA 2048 签名密钥：别名、证书名称、密钥密码和有效期可自定义。
- 选择 PKCS#12 密钥库并输入密码，为 `.apk` 签名。
- 单独选择 APK Signature Scheme v1、v2、v3、v4 或组合方案；v4 输出配套 `.idsig`。
- 签名在设备本地完成；不请求网络权限。
- Android 7.0+（不设 maxSdk 上限，面向 Android 17 及后续版本）；targetSdk 34；versionCode 4，versionName 0.0.2b2-dock。

## 打开与构建

使用 Android Studio 打开此目录（需要 Android SDK 35 与 JDK 17）。选择 `app` 运行配置即可安装到设备。仓库未附 Gradle Wrapper JAR；如需命令行构建，请先在本机 Android Studio 生成/安装 Gradle Wrapper，或使用 Android Studio 同步工程。

```sh
gradle assembleDebug
```

工程采用 GPL-3.0，见 [LICENSE](LICENSE)。

## 安全提示

应用不会上传 APK、密码或私钥。密钥库数据库受本机 Android Keystore 保护，但这不替代备份：遗失应用数据或设备密钥后，密钥无法恢复。APK v1 对旧版 Android 兼容性较好；新应用建议至少启用 v2。安装前请核对输入 APK 与输出签名，重签名不能保留原开发者身份。

## GitHub Actions

`.github/workflows/android.yml` 会在 push、PR 和手动触发时使用 GitHub Ubuntu runner 预装的 Android SDK，并显式安装 `platform-tools`、Android 35 平台和 `build-tools;35.0.0`，然后构建 debug APK 并上传 artifact；推送 `v*` 标签时也会上传未签名 release APK。该 CI 不含发布签名密钥，产物需要用户自行用应用或安全的发布流程签名。

## 个性化设置

设置页支持选择本地背景图、调整卡片不透明度、在 Android 12+ 使用系统莫奈动态色或选预设主题色，以及设置 APK 输出位置。外部目录与 Download 目录通过 Android 系统文件夹选择器授权；`Download/apks` 模式会在授权的 Download 根目录下创建 `apks` 子目录。签名密钥始终留在应用私有目录，不随 APK 输出设置改变。
