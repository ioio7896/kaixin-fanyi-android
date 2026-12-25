# 从源码构建 ARM64 APK

[首页](../README.md) · [资源来源和哈希](MODELS.md) · [安装](INSTALL.md)

## 本地构建

建议使用 Windows、PowerShell 7、Git、Python 3.10+、JDK 21。安装 Android SDK 36、Build Tools 36.0.0、NDK 27.2.12479018、CMake 3.22.1。设置 `JAVA_HOME` 和 `ANDROID_HOME`，确保 `java`、`git` 和 `python` 在命令搜索路径中。首次构建和下载资源都需要网络。

在空的工作目录执行以下命令。已解压源码的用户从项目根目录执行第三行开始的命令。

~~~powershell
git clone https://github.com/ioio7896/kaixin-fanyi-android.git
Set-Location kaixin-fanyi-android
.\scripts\bootstrap-llama.ps1
python scripts/prepare-resources.py build
.\gradlew.bat :app:assembleDebug
~~~

引擎脚本获取 [llama.cpp 固定提交](https://github.com/ggml-org/llama.cpp/tree/bb4caa7540188872173c44d161602d9271386413) 并应用 [2Bit 补丁](../scripts/hymt-stq.patch)。资源脚本按 SHA-256 校验下载内容，保留已有的匹配文件。首次调试构建会创建本地 Android 调试签名。

## 打包与安装

~~~powershell
.\scripts\package-cpu.ps1
~~~

按提示输入本机签名口令。脚本校验 GGUF，构建 Release，执行对齐、签名和验证，最后在根目录输出以下文件。

| 文件 | 用途 |
|---|---|
| `HY2翻译-时间戳.apk` | 已签名的 ARM64 应用，内含翻译模型 |
| `HY2翻译-源码-时间戳.zip` | 源码与说明，不含模型和签名私钥 |

时间戳为北京时间 `yyyyMMddHHmmss`，versionCode 使用自 2020 年起的秒数。脚本默认指向本机 `.android/debug.keystore` 和 `androiddebugkey`，适用于本地测试。正式分发请自行维护长期签名和别名。覆盖安装前确认新旧证书一致。

安装示例（仅连接目标测试机时使用）：

~~~powershell
$apk = Get-ChildItem -Filter 'HY2翻译-*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r $apk.FullName
~~~

## 自动构建检查

在 Actions → **Android build check** → **Run workflow** 手动触发。工作流使用临时 Linux 主机，下载并校验资源，然后检查 ARM64 Release 编译。它不接收签名私钥，不上传 APK、模型或构建缓存，不创建公开版本。手动触发可避免普通文档提交下载大文件。

## 引擎和内存

内核支持 NEON、dotprod 和 i8mm。应用优先从 APK 映射 64 字节对齐的 GGUF。映射失败时会尝试复制到私有目录，需额外预留约 637 MiB。模型准备完成后，取消、续译和缓存复用均在本地处理。具体档位与测量条件见[性能记录](BENCHMARK.md)。
