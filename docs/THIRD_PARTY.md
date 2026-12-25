# 第三方组件与许可索引

[首页](../README.md) · [模型文件与版本](MODELS.md)

本页列出主要依赖与上游说明。本项目自有内容采用 [GPL-3.0-only](../LICENSE)。可查看 [APK 随附的第三方声明](../app/src/main/assets/THIRD-PARTY-NOTICES.txt)。各模型、运行库、补丁和数据按各自适用条款处理。

| 组件 | 用途 | 来源与说明 |
|---|---|---|
| 腾讯 Hy-MT2 1.8B 2Bit | 文字翻译 | [模型卡](https://huggingface.co/tencent/Hy-MT2-1.8B-2Bit-GGUF) · [随附许可](../LICENSE-2Bit.txt) |
| llama.cpp / GGML | CPU 推理 | [固定版本许可](https://github.com/ggml-org/llama.cpp/blob/bb4caa7540188872173c44d161602d9271386413/LICENSE) · [STQ 参考实现](https://github.com/ggml-org/llama.cpp/pull/19357) |
| sherpa-onnx / ONNX Runtime | 语音运行库 | [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) · [ONNX Runtime](https://github.com/microsoft/onnxruntime) |
| SenseVoice | 多语言语音识别 | [原模型说明](https://huggingface.co/FunAudioLLM/SenseVoiceSmall) · [INT8 转换包](https://k2-fsa.github.io/sherpa/onnx/sense-voice/pretrained.html) |
| Streaming Zipformer | 中英流式识别 | [固定版本与许可](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/tree/98590b7ed6443e77b714204da2757d75e1a642f4) |
| Silero VAD | 语音活动检测 | [上游](https://github.com/snakers4/silero-vad) · [MIT 许可](../app/src/main/assets/SILERO-LICENSE.txt) |
| langdetect 1.0.9 | 语言统计 | [来源](../app/src/main/assets/langdetect/ORIGIN.txt) · [许可](../app/src/main/assets/langdetect/LICENSE) · [声明](../app/src/main/assets/langdetect/NOTICE) |
| Apache Commons | 压缩包、文件和文本处理 | [项目主页](https://commons.apache.org/) · 许可文件见各 JAR 的 META-INF |
| AndroidX、Compose、Room、DataStore、Kotlin | 界面和本地存储 | [依赖版本](../app/build.gradle.kts) · [AndroidX](https://github.com/androidx/androidx) · [Kotlin](https://github.com/JetBrains/kotlin) |
