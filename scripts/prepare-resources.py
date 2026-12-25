"""Download verified local resources only. Run with Python 3.10+."""
import argparse
import hashlib
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.request import urlopen
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
GGUF = "Hy-MT2-1.8B-2Bit.gguf"
WHEEL = "https://files.pythonhosted.org/packages/d0/04/31f2f175c475c0274a7fb20552e18c4f5b1ef04b211dd4d7301ca6bf4534/langdetect-1.0.9-py2-none-any.whl"
PROFILES = "ar cs de en es fa fr hi id it mr nl pl pt ru tl tr uk ur vi".split()
BASE = ("https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20"
        "/resolve/98590b7ed6443e77b714204da2757d75e1a642f4/")
FILES = {
    "encoder.onnx": "8fa764187a261844f859d7143ebaa563af5d10adfece4c18a8f414c88cba2a9b",
    "decoder.onnx": "1a70c593d71e53f023f5f55b0b4cfff5055abb786ee3992e5f63dc2e273cc4fa",
    "joiner.onnx": "1ed689c5ed19dbaa725d9d191bb4822b5f4855a39e1ffd28cbc1f340d25b2ee0",
    "tokens.txt": "a8e0e4ec53810e433789b54a5c0134a7eaa2ffca595a6334d54c00da858841d3",
}


def digest(stream):
    h = hashlib.sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b""):
        h.update(block)
    return h.hexdigest()


def fetch(url, dest, expected):
    if dest.exists():
        with dest.open("rb") as stream:
            if digest(stream) != expected:
                raise ValueError(f"Existing file differs, move it aside first: {dest.name}")
        return
    print("Downloading", dest.name, flush=True)
    with TemporaryDirectory(dir=dest.parent) as tmp:
        part = Path(tmp) / "download"
        with urlopen(url, timeout=120) as source, part.open("wb") as target:
            for block in iter(lambda: source.read(1024 * 1024), b""):
                target.write(block)
        with part.open("rb") as stream:
            if digest(stream) != expected:
                raise ValueError(f"SHA-256 mismatch: {dest.name}")
        part.rename(dest)


def build():
    fetch("https://huggingface.co/tencent/Hy-MT2-1.8B-2Bit-GGUF/resolve/main/" + GGUF, ROOT / GGUF,
          "dcc33bbae9b28d923c8c76a64f6157840841d26f8774f3dfd770d5fabeeb1cd7")
    fetch("https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx",
          ASSETS / "silero_vad.onnx", "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6")
    with TemporaryDirectory() as tmp:
        wheel = Path(tmp) / "langdetect.whl"
        fetch(WHEEL, wheel, "7cbc0746252f19e76f77c0b1690aadf01963be835ef0cd4b56dddf2a8f1dfc2a")
        with ZipFile(wheel) as archive:
            for name in PROFILES:
                target = ASSETS / "langdetect" / name
                data = archive.read("langdetect/profiles/" + name)
                if target.exists():
                    if target.read_bytes() != data:
                        raise ValueError(f"Existing profile differs: {name}")
                else:
                    target.write_bytes(data)


def zipformer():
    output = ROOT / "zipformer-zh-en-int8.zip"
    if output.exists():
        with ZipFile(output) as archive:
            if set(archive.namelist()[:4]) != set(FILES):
                raise ValueError("Check ZIP layout")
            for name, expected in FILES.items():
                with archive.open(name) as stream:
                    if digest(stream) != expected:
                        raise ValueError(f"Existing ZIP differs: {name}")
        return
    with TemporaryDirectory(dir=ROOT) as tmp:
        package = Path(tmp) / "pack.zip"
        with ZipFile(package, "x") as archive:
            for name, expected in FILES.items():
                path = Path(tmp) / name
                fetch(BASE + name.replace(".onnx", "-epoch-99-avg-1.int8.onnx"), path, expected)
                archive.write(path, name)
        package.rename(output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("group", choices=["build", "zipformer"])
    args = parser.parse_args()
    (build if args.group == "build" else zipformer)()
    print("Verified", args.group)
