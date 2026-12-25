# HY2 翻译 · Android 2Bit CPU 版

适用于 Android 9 及以上 ARM64 手机。应用使用 Kotlin、Jetpack Compose、Room、DataStore 和 llama.cpp JNI，无联网权限。翻译、语言识别、语音识别均在设备上执行。录音需要麦克风权限，朗读使用系统离线音色。

## 安装与使用

本仓库只提供源码及构建依赖，不含模型、语言统计文件、语音包或安装包。按下方构建步骤准备资源后，安装项目根目录生成的 HY2翻译-时间戳.apk 即可使用文字翻译。首次翻译在后台校验 572.71 MiB 的模型。相同方向、原文、术语及质量设置可以命中缓存。点击「重新翻译」可跳过缓存。关闭「保存与复用历史」会停止查询和新增持久历史，不会删除旧记录。内存缓存最多 100 条短文本，可在设置中释放。

语音输入和双人对话为可选功能。将另行准备的 sensevoice-int8.tar.bz2 原样复制到手机，进入设置，在离线语音一栏选择「导入语音包」。建议预留 812 MiB 空间。安装前验证文件大小及 SHA-256。原版已解包的有效模型可沿用。在设置里可以移除或重新导入。普通话、粤语、英语、日语、韩语单次录音上限 60 秒。无需语音包即可使用系统离线朗读。

自动识别在短句和混合语言上可能误判，可以手动选择语言。译文按句子和 token 预算分段，保留换行。取消后可在当前任务继续翻译，编辑原文或切换语言会使续译失效。双语对照支持按段重译。设置中的术语每行写作 原词=译词，最多 100 条，每段最多取 4 条匹配，作为提示词提供给模型。数字、编号、邮箱、网址、术语、译文长度等检查仅供核对，未必能发现所有错误。清空历史也会删除收藏。

## 性能与模型

| 模式 | 线程上限 | 输入预算 | 输出上限 | 上下文上限 | Batch / UBatch | 后台释放 |
|---|---:|---:|---:|---:|---:|---:|
| 自动 | 4 | 按内存与长度选择 | 随档位 | 随档位 | 随档位 | 60 秒 |
| 节能 | 2 | 180 | 512 | 1024 | 64 / 32 | 30 秒 |
| 均衡 | 3 | 320 | 1024 | 2048 | 128 / 64 | 60 秒 |
| 高性能 | 4 | 480 | 1536 | 4096 | 256 / 128 | 180 秒 |

每段根据系统温控、省电模式和内存压力限制线程。按需分配上下文，仅在同一个会话中保留完全一致的前缀，解码异常后清除。释放模型也会释放上下文。APK 内的 GGUF 按 64 字节对齐，优先直接 mmap，失败时回退到私有目录并预留模型大小加 64 MiB。模型成功加载后清理原 Q3、Q4 副本。

固定 [腾讯 Hy-MT2-1.8B-2Bit](https://huggingface.co/tencent/Hy-MT2-1.8B-2Bit-GGUF) 原始文件。SHA-256 为 dcc33bbae9b28d923c8c76a64f6157840841d26f8774f3dfd770d5fabeeb1cd7。许可见 LICENSE-2Bit.txt。Q2_0C 的布局参考 [AngelSlim STQ 实现](https://github.com/ggml-org/llama.cpp/pull/19357)。每块包含 FP16 比例和 512 个两位权重。通过架构与模型名识别旧编号，内部使用独立类型，原始文件不变。提供 NEON、dotprod、i8mm 路径。语音包 SHA-256 为 7d1efa2138a65b0b488df37f8b89e3d91a60676e416f515b952358d83dfd347e。语言统计数据来自 langdetect 1.0.9，详见 app/src/main/assets/langdetect 的 ORIGIN.txt、NOTICE 和 LICENSE。

## 构建

Windows、PowerShell 7、Python 3、JDK 21、Android SDK 36、Build Tools 36.0.0、NDK 27.2.12479018、CMake 3.22.1。设置 JAVA_HOME 和 ANDROID_HOME。首次构建需获取 Gradle 与 Maven 依赖。先运行 scripts/bootstrap-llama.ps1 获取固定版本的 llama.cpp 并应用补丁。仅支持 Android ARM64 构建。

构建前请分别准备以下本地资源，并遵守对应许可。

1. 将上方链接的原始 Hy-MT2-1.8B-2Bit.gguf 放入项目根目录。构建脚本会校验哈希。
2. 将 Silero VAD 放入 app/src/main/assets/silero_vad.onnx，SHA-256 为 9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6。
3. 从 langdetect 1.0.9 的 langdetect/profiles 目录复制 ar、cs、de、en、es、fa、fr、hi、id、it、mr、nl、pl、pt、ru、tl、tr、uk、ur、vi 到 app/src/main/assets/langdetect/，保留无扩展名的原始文件名。
4. 语音识别包按需另行准备，应用运行时导入。打包前请先准备本地 Android 调试签名，按 apksigner 提示输入口令。

~~~powershell
.\scripts\bootstrap-llama.ps1
.\scripts\package-cpu.ps1
~~~

脚本校验模型，编译单个 Release APK，对齐资源并签名，然后在项目根目录生成同时间戳的无模型源码 ZIP。北京时间 yyyyMMddHHmmss，versionCode 使用自 2020 年起的秒数。默认使用本机 .android/debug.keystore 的 androiddebugkey，源码包不包含任何签名私钥。正式发行前应配置自己的长期签名。只有同一证书能够覆盖升级。

## 真机测试

scripts/device-test/build.ps1 构建并安装独立测试工具，需要和应用相同的签名。仅在测试机上运行。设备默认方向应为英语到中文。测试暂时关闭历史写入，结束恢复设置。speech 参数会在未安装语音资源时验证导入并移除测试资源，不录音。cycles 测试 ViewModel 后台释放与重新翻译。long 测试 10200 个字符。

~~~powershell
adb shell am instrument -w -e cycles 1 -e speech 1 -e long 1 com.localtranslate.hymt2.devicetest/.Verify
~~~

若系统限制测试进程在后台启动界面，可从另一终端执行 adb shell am start -n com.localtranslate.hymt2/.MainActivity。测试工具可用 adb uninstall com.localtranslate.hymt2.devicetest 移除。

原生性能测试使用 scripts/prepare-benchmark.ps1 将测试类、CPU 库和 scripts/cases.tsv 推送至 /data/local/tmp/hy2verify。另行将原始 GGUF 上传到此目录并命名为 model.gguf。示例命令依次指定库、文件、句数、线程数、重载次数和档位（0、1、2）。

~~~powershell
adb shell 'cd /data/local/tmp/hy2verify && LD_LIBRARY_PATH=$PWD CLASSPATH=$PWD/classes.dex app_process64 / com.localtranslate.hymt2.NativeLlamaEngine libhymt2_dot.so model.gguf 200 4 0 1'
~~~

仅在支持 dotprod 的设备上运行上述命令，其他 ARM64 设备请使用 libhymt2_android.so。样本采用 20 组模板各 10 个变量，存在前缀复用。计时不包括界面、语言检测、文件校验和语音。结果不能当作自然语料的翻译准确率。

## 中英流式同传

首页点「同传」。将另行准备的 zipformer-zh-en-int8.zip 原样复制到手机，进入同传页导入。解压前预留 210 MB 空间。导入器对 3 个 ONNX 和词表逐一检查字节数、SHA-256，校验通过才替换旧包。可以从设置中移除。主安装包不携带这套权重。

英语到中文、中文到英语、中英双向采用 [Streaming Zipformer 双语 INT8](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20)，模型仓库版本 98590b7ed6443e77b714204da2757d75e1a642f4，许可 Apache 2.0。双向模式依据每段汉字占比选择方向，混合语句建议固定语言。日语、韩语、粤语到中文需导入原有 sensevoice-int8.tar.bz2，使用 [Silero VAD](https://github.com/snakers4/silero-vad) 切分后整段转写。切换语言请先暂停。Zipformer 资源包 SHA-256 为 0d7e3e1cf86a5dd22a11848c5941c91c46fb3f1f0c34828940e79e14000599b2。

开始后以 16 kHz 单声道连续收音，原文草稿可能变化，确认断句后交给 HY-MT2 2Bit 翻译。Zipformer 按约 1 秒静音或 7 秒语段切分，SenseVoice 停顿阈值约 0.45 秒，未按语义完整断句时请留意上下文。系统支持时开启回声消除与降噪。播报默认关闭，开启时需要系统离线音色，推荐耳机。后台通过前台服务收音，可从通知结束。暂停或结束时处理末尾语句，立即停止会中止剩余翻译。字幕只保留在当前进程，最多 2000 段。导出文本前建议结束并等待译文完成。原始音频不会保存。

真机样例测试使用上述模型仓库 test_wavs 的 0.wav 至 3.wav，写入 .cxx/zipformer 后重新运行 scripts/device-test/build.ps1。用 adb shell am instrument -w -e live 1 com.localtranslate.hymt2.devicetest/.Verify 检查资源包导入、流式识别和翻译。测试会在尚无 Zipformer 的设备上安装该资源包，保留给应用使用。

### 离线朗读设置

打开「设置 → 音色、语速与试听」，按语言选择已安装的离线音色，输入自定义试听文字。音色、语速（0.50～2.00 倍）、音调（0.80～1.20 倍）、相对音量及同传加速开关会按语言自动保存。恢复默认值只影响当前语言。音量受设备媒体音量限制。音色不可用时依次按语言地区、质量、延迟排序尝试同语言离线音色。没有可用音色时可通过「管理系统离线语音」前往系统设置。

中英朗读会处理常见年月日、电话号码和金额格式，混排时优先切换相应语言的音色，沿用主语言的语速、音调和音量。长文本优先按标点切分。文本处理只影响朗读。实际发音与参数支持取决于系统引擎。

同传在每条译文开始前估算其后等待播报的时长。达到 2、4、6、10 秒时，分别按基础语速的 1.1、1.2、1.3、1.4 倍播放，上限 2.00 倍。积压消退后恢复基础语速。队列仍最多等待三条，超出时跳过最旧待播句并保留字幕。
