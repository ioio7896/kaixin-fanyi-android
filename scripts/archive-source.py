"""Package the Android sources without models or machine state."""
from datetime import datetime, timedelta, timezone
from pathlib import Path
import argparse
import os
from zipfile import ZipFile, ZIP_STORED, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
SKIP = {".git", ".idea", ".gradle", ".cxx", "build", "__pycache__", "node_modules"}
BINARY = {".gguf", ".bz2", ".aar", ".jar", ".png", ".jpg", ".gif", ".zip"}


def add_tree(archive, directory):
    for path in sorted(directory.rglob("*")):
        if not path.is_file() or path.is_symlink() or SKIP.intersection(path.relative_to(ROOT).parts):
            continue
        if path.suffix.lower() in {".key", ".jks", ".keystore", ".pfx", ".p12", ".pem", ".apk", ".pyc"}:
            continue
        if path.suffix.lower() in {".gguf", ".onnx", ".bin", ".pt", ".ort", ".tflite", ".zip", ".bz2", ".wav", ".pcm", ".safetensors"}:
            continue
        if "langdetect" in path.parts and path.name not in {"ORIGIN.txt", "LICENSE", "NOTICE"}:
            continue
        mode = ZIP_STORED if path.suffix.lower() in BINARY else ZIP_DEFLATED
        archive.write(path, path.relative_to(ROOT), compress_type=mode)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("epoch", type=int, help="Same UNIX timestamp as package-cpu.ps1 -Epoch")
    stamp = datetime.fromtimestamp(parser.parse_args().epoch, timezone(timedelta(hours=8)))
    output = ROOT / f"HY2翻译-源码-{stamp:%Y%m%d%H%M%S}.zip"
    with ZipFile(output, "x", ZIP_DEFLATED, allowZip64=True, compresslevel=4) as archive:
        for name in ("LICENSE", "README.md", "README_EN.md", "SECURITY.md", "CONTRIBUTING.md", "CHANGELOG.md", ".gitignore", ".gitattributes", "gradlew", "gradlew.bat",
                     "gradle.properties", "build.gradle.kts", "settings.gradle.kts", "app/build.gradle.kts"):
            archive.write(ROOT / name, name)
        for directory in ("app/src", "app/libs", "gradle", "scripts", "docs", ".github"):
            add_tree(archive, ROOT / directory)
        archive.write(ROOT / "LICENSE-2Bit.txt", "LICENSE-2Bit.txt")
    print(output.name, output.stat().st_size)
