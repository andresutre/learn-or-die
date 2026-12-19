"""Set up the optional local recognizer for one Windows Minecraft instance."""
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys
import urllib.request
import venv

BASE = "https://huggingface.co/csukuangfj/sherpa-onnx-paraformer-zh-2024-03-09/resolve/906992d326ebf0c5171cde675aa0902be9e5bc6c"
FILES = {
    "model.int8.onnx": "90bc03034ae1bef9575f8cc798cd1519c8be8aa9e8b458a033e32017ff4d584c",
    "tokens.txt": "6c0e3b35cece259829e6cb5b8d90d13db88f61ea3a2953d11898e4b2bfd7a2e2",
}


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def install(game):
    if not (game / "mods").is_dir():
        sys.exit("Pass the Minecraft folder containing the mods directory.")
    root = game / "everyday-mandarin"
    model = root / "model"
    model.mkdir(exist_ok=True, parents=True)
    for name, expected in FILES.items():
        target = model / name
        if target.exists() and digest(target) == expected:
            continue
        temp = target.with_suffix(".part")
        with urllib.request.urlopen(f"{BASE}/{name}", timeout=90) as response, temp.open("wb") as out:
            shutil.copyfileobj(response, out)
        if digest(temp) != expected:
            sys.exit(f"Download failed checksum verification for {name}")
        temp.replace(target)
    python = root / "voice/Scripts/python.exe"
    if not python.is_file():
        venv.create(root / "voice", with_pip=True)
    subprocess.run([python, "-I", "-m", "pip", "install", "--only-binary=:all:",
                    "--no-cache-dir", "numpy==2.4.6", "sherpa-onnx==2.0.4"], check=True)
    subprocess.run([python, "-I", "-c", "import numpy, sherpa_onnx"], check=True)
    shutil.copyfile(Path(__file__).with_name("recognize.py"), root / "recognize.py")
    print(f"Installed local Mandarin recognition in {root}")


if __name__ == "__main__":
    if sys.platform != "win32" or len(sys.argv) != 2:
        sys.exit('Use Windows with Python 3.11 and run py -3.11 install_voice.py "path to minecraft"')
    install(Path(sys.argv[1]).resolve())
