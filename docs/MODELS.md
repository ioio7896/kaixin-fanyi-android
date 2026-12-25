# 模型与资源下载

[首页](../README.md) · [构建](BUILD.md) · [手机端导入](INSTALL.md) · [第三方许可](THIRD_PARTY.md)

**编译前**准备前三项。**安装后**只按需要导入识别包。系统朗读单独管理。下表提供上游来源，核验文件时以字节数和 SHA-256 为准。

| 资源 | 来源与大小 | 放在哪里 |
|---|---|---|
| Hy-MT2 2Bit | [腾讯原始 GGUF](https://huggingface.co/tencent/Hy-MT2-1.8B-2Bit-GGUF/resolve/main/Hy-MT2-1.8B-2Bit.gguf) · 600,534,880 字节 | 项目根目录 `Hy-MT2-1.8B-2Bit.gguf`，构建强制校验 |
| Silero VAD | [sherpa-onnx 提供的 ONNX](https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx) · 643,854 字节 | `app/src/main/assets/silero_vad.onnx`，供 SenseVoice 同传断句 |
| 语言统计 | [langdetect 1.0.9](https://pypi.org/project/langdetect/1.0.9/) · 20 份 | `app/src/main/assets/langdetect/` |
| SenseVoice | [下载 INT8 压缩包](https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2) · 163,002,883 字节 | 手机 → 设置 → 导入语音包 |
| Zipformer | [固定版本文件列表](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/tree/98590b7ed6443e77b714204da2757d75e1a642f4) · 4 个文件 | 按下文制成 ZIP，手机 → 同传 → 导入语音包 |
| 系统离线语音 | 设备提供，大小因语言而异 | 设置 → 管理系统离线语音 |

## 构建资源

在项目根目录运行 `python scripts/prepare-resources.py build` 可下载并校验前三项。下载需要网络，应用运行不需要。手动准备时，解压 [Python wheel](https://files.pythonhosted.org/packages/d0/04/31f2f175c475c0274a7fb20552e18c4f5b1ef04b211dd4d7301ca6bf4534/langdetect-1.0.9-py2-none-any.whl)，从 `langdetect/profiles/` 复制下列无扩展名文件。保留目录内已有许可文件。

~~~text
ar cs de en es fa fr hi id it mr nl pl pt ru tl tr uk ur vi
~~~

## SenseVoice

按[上游说明](https://k2-fsa.github.io/sherpa/onnx/sense-voice/pretrained.html)选择 **2024-07-17 INT8**。可将文件重命名为 `sensevoice-int8.tar.bz2`，不要解压或重新压缩。手机预留至少 812 MiB。导入器校验整个压缩包，名称相似的其他版本不能替代。

![离线语音包导入位置](images/packs.png)

## Zipformer

推荐运行 `python scripts/prepare-resources.py zipformer`。脚本从固定提交取文件并逐个校验，生成 `zipformer-zh-en-int8.zip`。手机预留至少 210 MB。

手动打包也可以。将下表四个文件按顺序放在 ZIP 根目录，不要带外层文件夹或其他条目。请保留上游许可。原始测试包为 198,283,047 字节，重建后 ZIP 大小和整包哈希可能不同，应用检查解压后的四个文件。

| 上游文件 | ZIP 内名称 | 字节数 |
|---|---|---:|
| encoder-epoch-99-avg-1.int8.onnx | encoder.onnx | 181,895,032 |
| decoder-epoch-99-avg-1.int8.onnx | decoder.onnx | 13,091,040 |
| joiner-epoch-99-avg-1.int8.onnx | joiner.onnx | 3,228,404 |
| tokens.txt | tokens.txt | 56,317 |

## SHA-256

PowerShell 示例：`Get-FileHash .\Hy-MT2-1.8B-2Bit.gguf -Algorithm SHA256`。不匹配时停止使用并重新核对来源。

~~~text
dcc33bbae9b28d923c8c76a64f6157840841d26f8774f3dfd770d5fabeeb1cd7  Hy-MT2-1.8B-2Bit.gguf
9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6  silero_vad.onnx
7cbc0746252f19e76f77c0b1690aadf01963be835ef0cd4b56dddf2a8f1dfc2a  langdetect-1.0.9-py2-none-any.whl
7d1efa2138a65b0b488df37f8b89e3d91a60676e416f515b952358d83dfd347e  sensevoice-int8.tar.bz2
8fa764187a261844f859d7143ebaa563af5d10adfece4c18a8f414c88cba2a9b  encoder.onnx
1a70c593d71e53f023f5f55b0b4cfff5055abb786ee3992e5f63dc2e273cc4fa  decoder.onnx
1ed689c5ed19dbaa725d9d191bb4822b5f4855a39e1ffd28cbc1f340d25b2ee0  joiner.onnx
a8e0e4ec53810e433789b54a5c0134a7eaa2ffca595a6334d54c00da858841d3  tokens.txt
~~~
