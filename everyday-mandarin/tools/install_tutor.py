"""Install the Windows Mandarin tutor and its local speech models for one instance."""
import argparse
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import tempfile
import urllib.request

import install_voice

MODEL = "kokoro-int8-multi-lang-v1_1"
DOWNLOAD = f"https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/{MODEL}.tar.bz2"
CHECKSUM = "259c9c8bc906d6078e4e0570421885dabb68b539c2f970fcbb890a58eeaf3e9c"
ENGLISH = "lexicon-us-en.txt"
ENGLISH_CHECKSUM = "7daaab53a181be9885b853a8582bf1838186317e5dadacbcef9c426d6fa0da14"
SPEAKER_FILES = {"model.int8.onnx", "voices.bin", "tokens.txt", "lexicon-zh.txt",
                 "number-zh.fst", "LICENSE", "README.md", ENGLISH}


def install_speaker(root, archive=None):
    dest = root / MODEL
    upgrade = dest.exists()
    required = {ENGLISH} if upgrade else SPEAKER_FILES
    if upgrade:
        if not (dest / "espeak-ng-data").is_dir() or not all(
                (dest / name).is_file() for name in SPEAKER_FILES - {ENGLISH}):
            sys.exit(f"Incomplete local voice. Move {dest} aside and run setup again.")
        if (dest / ENGLISH).is_file() and install_voice.digest(dest / ENGLISH) == ENGLISH_CHECKSUM:
            return
    with tempfile.TemporaryDirectory(dir=root) as work:
        if archive is None:
            archive = Path(work) / "voice.tar.bz2"
            with urllib.request.urlopen(DOWNLOAD, timeout=120) as response, archive.open("wb") as file:
                shutil.copyfileobj(response, file)
        if install_voice.digest(archive) != CHECKSUM:
            sys.exit("Mandarin voice model failed checksum verification.")
        stage = Path(work) / MODEL
        with tarfile.open(archive, "r|bz2") as source:
            for entry in source:
                if not entry.isfile() or not entry.name.startswith(MODEL + "/"):
                    continue
                relative = entry.name[len(MODEL) + 1:]
                if relative not in required and (upgrade or not relative.startswith("espeak-ng-data/")):
                    continue
                target = (stage / relative).resolve()
                if not target.is_relative_to(stage.resolve()):
                    raise ValueError("Invalid voice model path")
                target.parent.mkdir(parents=True, exist_ok=True)
                with source.extractfile(entry) as data, target.open("xb") as file:
                    shutil.copyfileobj(data, file)
                if upgrade:
                    break
        if not all((stage / name).is_file() for name in required) or (
                not upgrade and not (stage / "espeak-ng-data").is_dir()):
            raise ValueError("Incomplete voice model")
        if install_voice.digest(stage / ENGLISH) != ENGLISH_CHECKSUM:
            sys.exit("English dictionary failed checksum verification.")
        if upgrade:
            (stage / ENGLISH).replace(dest / ENGLISH)
        else:
            stage.rename(dest)


def install(game, archive):
    install_voice.install(game)
    root = game / "everyday-mandarin"
    python = root / "voice/Scripts/python.exe"
    subprocess.run([python, "-I", "-m", "pip", "install", "--only-binary=:all:", "--no-cache-dir",
                    "PyJWT[crypto]==2.15.1", "cryptography==51.0.1"], check=True)
    subprocess.run([python, "-I", "-c", "import jwt, cryptography, sherpa_onnx"], check=True)
    install_speaker(root, archive)
    helper = root / "tutor"
    helper.mkdir(exist_ok=True)
    for source in Path(__file__).with_name("tutor").glob("*.py"):
        temp = (helper / source.name).with_suffix(".part")
        shutil.copyfile(source, temp)
        temp.replace(helper / source.name)
    print(f"Installed the tutor in {helper}. Connect from Minecraft when ready.")


if __name__ == "__main__":
    if sys.platform != "win32" or sys.version_info[:2] != (3, 11):
        sys.exit("Run this installer with Python 3.11 on Windows.")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("game", type=Path, help="Minecraft folder containing mods")
    parser.add_argument("--archive", type=Path, help="Already downloaded Kokoro model archive")
    args = parser.parse_args()
    install(args.game.resolve(), args.archive)
