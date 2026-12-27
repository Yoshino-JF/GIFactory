<img src="res/drawable-nodpi/gifactory_art.png" width="96" alt="GIFactory 图标">

# GIFactory

在 Android 手机上把视频片段转成循环 GIF。转换在本地完成，无需联网。

**[下载 GIFactory v1.2 安装包](https://github.com/Yoshino-JF/GIFactory/releases/download/v1.2/GIFactory-v1.2.apk)** · [查看版本说明](https://github.com/Yoshino-JF/GIFactory/releases/tag/v1.2)

适用于 Android 10 及以上，包含 arm64-v8a、armeabi-v7a（NEON）和 x86_64。

## 使用方法

1. 点「从相册选择视频」，或用右上角的「从文件选择」打开下载目录中的视频。
2. 拖动时间轴两端，或输入起止秒数。默认选中前 15 秒，较短的视频默认全选。点「整段」可以选中更长的视频。
3. 智能模式会按片段时长和画面比例调整尺寸与帧率，尽量控制在 5 MB 以内。复杂画面或长片段可能超出目标。手动模式可选择原始尺寸，最高支持 50 fps。
4. 点「导出 GIF」，转换期间保持应用在前台。完成后可直接查看、分享，或在相册的 GIFactory 文件夹中找到成品。

GIF 无音轨。输入格式取决于内置解码器，部分加密或损坏的视频无法转换。

## 从源码构建

在 Windows 上准备 PowerShell 7.3 或更高版本、JDK 25、Android SDK Platform 37.0 和 Build Tools 37.0.0。确保 `java`、`javac`、`jar`、`keytool`、`curl.exe` 和 `tar` 可在终端中运行。设置 `ANDROID_HOME` 指向 Android SDK 后，在仓库根目录运行

```powershell
./build.ps1
```

也可以通过 `./build.ps1 -Sdk 'D:\Android\Sdk'` 指定 SDK 路径。脚本首次运行时从 Maven Central 下载并校验依赖，在本地生成测试签名文件 `test.jks`，输出 `GIFactory.apk`。自建包使用独立签名，无法直接覆盖安装 GitHub 发布包。请勿提交或分享签名文件。

## 第三方组件

本应用使用 [FFmpeg n9.1](https://github.com/FFmpeg/FFmpeg/tree/n9.1) 和 [FFmpegKit Android Min](https://github.com/sk3llo/ffmpeg-kit/tree/android-apple-9.1.1)（LGPL-3.0-or-later）。构建脚本与修改记录见上游项目，相关许可和声明收录在 APK 内的 `assets/LICENSES/` 目录。
