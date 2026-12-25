<div align="center">

<img src="app/src/main/res/drawable/ic_launcher.png" width="88" alt="HY2 翻译图标">

# 开心翻译 · HY2 Translate

**在 Android 手机上离线翻译文字、轮流对话、听中英同传。**

![Android 9+](https://img.shields.io/badge/Android-9%2B-26734D) ![ARM64](https://img.shields.io/badge/CPU-ARM64-34465D) ![Kotlin](https://img.shields.io/badge/Kotlin-Compose-6556B3) ![Hy-MT2](https://img.shields.io/badge/Hy--MT2-1.8B%202Bit-006D77)

[![GPL-3.0-only](https://img.shields.io/badge/license-GPL--3.0--only-245480)](LICENSE)

简体中文 · [English](README_EN.md)

[安装与使用](docs/INSTALL.md) · [模型下载](docs/MODELS.md) · [从源码构建](docs/BUILD.md) · [常见问题](docs/FAQ.md) · [更新日志](CHANGELOG.md)

</div>

应用内名称为 **HY2 翻译**。无需注册，应用未申请联网权限。翻译、语言检测和语音识别均在设备上完成。朗读使用手机已安装的系统离线音色。

> **首次使用**　[下载源码 ZIP](https://github.com/ioio7896/kaixin-fanyi-android/archive/refs/heads/main.zip) 后需另备模型并构建。仓库不含模型或 APK。[版本发布页](https://github.com/ioio7896/kaixin-fanyi-android/releases)中的 Source code 是源码。已有 APK 可直接看[上手指南](docs/INSTALL.md)。

## 选择你需要的功能

| 场景 | 操作 | 需要的资源 |
|---|---|---|
| 读外语资料 | 从 33 个语言选项中选择，按段核对、重译或收藏 | 构建时打入的 Hy-MT2 2Bit 与语言统计文件 |
| 面对面交流 | 在「对话」中轮流点击各自的语言录音 | [SenseVoice](docs/MODELS.md#sensevoice)，支持普通话、粤语、英语、日语、韩语 |
| 看实时字幕 | 在「同传」中选中译英、英译中或中英双向 | [Zipformer](docs/MODELS.md#zipformer) |
| 听日语、韩语或粤语并看中文 | 在「同传」中选固定方向 | SenseVoice 与构建时打入的 Silero VAD |
| 听原文或译文 | 设置 → 音色、语速与试听 | 系统离线语音，无需识别包 |

## 界面预览

| 文字翻译 | 双人对话 | 离线同传 |
|:---:|:---:|:---:|
| ![输入英文问路示例](docs/images/home.png) | ![按英语或中文轮流录音](docs/images/conversation.png) | ![同传方向和语音包入口](docs/images/live.png) |
| **分语言朗读** | **历史与收藏** | **性能设置** |
| ![英语音色和语速](docs/images/speech.png) | ![搜索与收藏筛选](docs/images/history.png) | ![四种性能模式](docs/images/settings.png) |

截图来自 Android 模拟器运行的 `20261225095808` 版，使用示例文字。推理性能见 [ARM64 真机记录](docs/BENCHMARK.md)。

## 数据如何流转

~~~mermaid
flowchart LR
    A[键盘或粘贴] --> C[语言与方向]
    B[麦克风] --> D[SenseVoice 或 Zipformer]
    D --> C
    C --> E[Hy-MT2 1.8B 2Bit]
    E --> F[译文与双语字幕]
    F --> G[系统离线朗读]
    F --> H[可选翻译历史]
    F --> I[手动导出同传字幕]
~~~

普通翻译支持术语词典、长文续译和完整性检查。同传字幕只保留在当前进程，最多 2,000 段。重要内容请在结束后及时导出。[查看隐私说明](docs/PRIVACY.md)

## 开发与反馈

- [编译与签名](docs/BUILD.md) · [实测与复测](docs/BENCHMARK.md) · [贡献指南](CONTRIBUTING.md)
- [提交问题](https://github.com/ioio7896/kaixin-fanyi-android/issues) · [安全问题](SECURITY.md) · [第三方组件与许可](docs/THIRD_PARTY.md)

## 许可证

本项目的自有代码、文档和自制资源采用 [GNU GPL 第 3 版](LICENSE)（`GPL-3.0-only`），仅适用第 3 版。允许商用、修改和再分发。分发受许可约束的程序时，请保留适用声明、附上许可证，并按 GPL 第 3 版的要求提供对应源码。本程序不提供担保。

模型及第三方内容适用各自的许可，详见[第三方说明](docs/THIRD_PARTY.md)和[腾讯模型许可](LICENSE-2Bit.txt)。
