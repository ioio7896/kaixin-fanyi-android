# 性能与验证范围

[首页](../README.md) · [复现构建](BUILD.md)

以下为 2026 年 12 月 24 日在一台 ARM64 安卓手机上的历史测量。已省略设备标识和原始日志。不同机型、温度和缓存状态会影响结果。

## 文字翻译

应用版 `20261224192359` 通过测试工具调用正式 APK 的 ViewModel。测试期间关闭持久历史写入。

| 指标 | 记录 | 测量边界 |
|---|---:|---|
| 首次短句 | 1,585 ms | 包含本次模型准备，不含启动界面 |
| 相同输入再次翻译 | 18 ms | 命中内存缓存 |
| 取消到停止 | 37 ms | 含轮询间隔 |
| 长文 | 153.56 s | 10,200 个英文字符，200 行重复模板，编号变化 |
| 应用峰值 RSS | 1,118.8 MiB | 采样值，含文件映射和界面 |

长文生成完成 200 段，有 1 段触发完整性检查。完成数量不能推导翻译准确率。

### 原生引擎对照

添加 i8mm 路径前，用 4 线程依次测试 2Bit 与 Q4_K_M。每组 20 个模板、每模板 10 个变量，允许复用提示词前缀，不使用译文缓存。此表不含 UI 和语音时间。

| 指标 | 2Bit | Q4_K_M |
|---|---:|---:|
| 平均总耗时 | 610 ms | 583 ms |
| 中位数 | 575 ms | 536.5 ms |
| P95 | 945 ms | 956 ms |
| 平均首次回调 | 216 ms | 190 ms |
| 峰值 RSS | 842.7 MiB | 1,351.1 MiB |

2Bit 在这次测试中占用更少内存，平均总耗时稍高。两组都出现过编号格式变化。未做人工质量打分。后来启用 i8mm 自动分派，另取 20 个模板首句，平均总耗时 971 ms。样本不同，不宜据此判断加速效果。

## 同传回放

`20261224194649` 使用[四段公开测试音频](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/tree/main/test_wavs)，共约 28.7 秒，按 16 kHz、每帧 512 个采样点实时输入。中英双向模式输出 5 段译文，采样到最多 1 段待译，结束时为 0。测试进程峰值 RSS 约 1,158 MiB，含测试框架。停顿位置与识别错误会影响断句和译文。

没有测量现场端到端延迟、长时间发热、蓝牙耳机或实际播报听感。`20261225095808` 的朗读设置页面已在模拟器中检查，上述数字来自更早的版本。

## 性能档位

| 档位 | 线程上限 | 输入预算 | 输出上限 | 上下文上限 | Batch / UBatch | 后台释放 |
|---|---:|---|---|---|---|---:|
| 自动 | 4 | 按内存与长度选择 | 随档位 | 随档位 | 随档位 | 60 秒 |
| 节能 | 2 | 180 | 512 | 1024 | 64 / 32 | 30 秒 |
| 均衡 | 3 | 320 | 1024 | 2048 | 128 / 64 | 60 秒 |
| 高性能 | 4 | 480 | 1536 | 4096 | 256 / 128 | 180 秒 |

## 复测

使用专用测试机，应用与测试工具须使用相同签名。安装 Zipformer，下载上方 0.wav 到 3.wav 至 `.cxx/zipformer/`。在项目根目录执行：

~~~powershell
.\scripts\device-test\build.ps1 -ReplayOnly
adb shell am instrument -w -e replay 1 com.localtranslate.hymt2.devicetest/.Verify
~~~

测试结束后可执行 `adb uninstall com.localtranslate.hymt2.devicetest` 移除测试工具。原生测量可参考 [prepare-benchmark.ps1](../scripts/prepare-benchmark.ps1) 和 [200 条模板](../scripts/cases.tsv)。工具将库和样本放入测试机的 `/data/local/tmp/hy2verify`，需自行将 GGUF 放到该目录并命名为 `model.gguf`。仅在支持 dotprod 的设备上使用下列库名，其他设备使用 `libhymt2_android.so`。

~~~powershell
adb shell 'cd /data/local/tmp/hy2verify && LD_LIBRARY_PATH=$PWD CLASSPATH=$PWD/classes.dex app_process64 / com.localtranslate.hymt2.NativeLlamaEngine libhymt2_dot.so model.gguf 200 4 0 1'
~~~
