# Kaixin Translate · HY2 Translate

[简体中文](README.md) · **English** · [Release history](CHANGELOG.md)

Translate text, take turns in a bilingual conversation, or follow live Chinese–English captions on an **ARM64 phone with Android 9 or later**. The app appears as **HY2 翻译**. It requests no Internet permission and uses the device's offline speech voices.

| Text translation | Live captions | Speech controls |
|:---:|:---:|:---:|
| ![Text input](docs/images/home.png) | ![Caption controls](docs/images/live.png) | ![Speech controls](docs/images/speech.png) |

## Getting started

The [source archive](https://github.com/ioio7896/kaixin-fanyi-android/archive/refs/heads/main.zip) excludes weights and APKs. Check [Releases](https://github.com/ioio7896/kaixin-fanyi-android/releases) for version notes. GitHub's automatic source archives cannot be installed on Android.

1. For a local build, use Windows, PowerShell 7, Git, Python 3.10+, JDK 21, Android SDK 36, Build Tools 36.0.0, NDK 27.2.12479018 and CMake 3.22.1. Set `JAVA_HOME` and `ANDROID_HOME`.
2. Follow the [resource checklist](docs/MODELS.md) for the GGUF, Silero VAD and language profiles. Run `.\scripts\bootstrap-llama.ps1` and then `.\scripts\package-cpu.ps1` with your local Android debug keystore. See [build instructions](docs/BUILD.md).
3. Install your signed APK. Select the input and output languages, enter text and tap the bottom translation button. The first request verifies the bundled model. There are 33 text language choices.
4. For voice input or two-way conversation, import the original [SenseVoice archive](docs/MODELS.md#sensevoice) under settings. It supports Mandarin, Cantonese, English, Japanese and Korean.
5. For Chinese–English captions, open **同传** and import [Zipformer](docs/MODELS.md#zipformer). Japanese, Korean and Cantonese into Chinese use SenseVoice and Silero VAD. Prefer a fixed direction when possible.
6. In **设置 → 音色、语速与试听**, choose an offline voice, speed, pitch and volume for each language. Listening to translations does not require either recognition pack.

## Limits and privacy

Recording can continue in the background during live interpretation. Pause or end the session to stop capture. Export captions before closing the process. Only the most recent 2,000 segments are kept in memory. Turning off translation history does not erase existing entries.

[Device results](docs/BENCHMARK.md) cover specific ARM64 builds and audio replay. An x86_64 emulator displayed the interface but failed during native inference. Use an ARM64 phone to evaluate translation.

[Privacy](docs/PRIVACY.md) · [FAQ](docs/FAQ.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Third-party notices](docs/THIRD_PARTY.md)

## License

The project's original code, documentation and original assets are distributed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). You may use the software commercially, modify it and redistribute it. When distributing covered binaries, retain applicable notices, include the license and provide Corresponding Source as required by GPLv3. This program comes without warranty.

Models and third-party material remain subject to their own terms. See the [third-party notices](docs/THIRD_PARTY.md) and [Tencent model license](LICENSE-2Bit.txt).
