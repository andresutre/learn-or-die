"""Build both speeds of Mandarin audio from the Kokoro Mandarin model."""
import hashlib
import json
from pathlib import Path
import sys
import tempfile

import numpy as np
import sherpa_onnx
import soundfile as sf

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/everyday_mandarin"


def lines(lessons):
    for lesson in lessons:
        for turn in lesson["turns"]:
            yield turn["speaker"]["zh"]
            for choice in turn["choices"]:
                yield choice["zh"]
        yield lesson["example"]["zh"]


def voice(folder, lexicon):
    entries = dict(row.split(" ", 1) for row in (folder / "lexicon-zh.txt").read_text("utf-8").splitlines() if row)
    entries.update({
        "种": "ㄓ 中 4", "得": "ㄉ ㄟ 3", "切": "ㄑ ㄝ 1", "地": "ㄉ ㄧ 4",
        "长": "ㄔ ㄤ 2", "谁": "ㄕ ㄟ 2", "空": "ㄎ 中 4",
        "不亮": "ㄅ ㄨ 2 ㄌ 阳 4", "不上": "ㄅ ㄨ 5 ㄕ ㄤ 4",
        "放不放": "ㄈ ㄤ 4 ㄅ ㄨ 5 ㄈ ㄤ 4",
        "想想": "ㄒ 阳 3 ㄒ 阳 5", "谢谢": "ㄒ ㄝ 4 ㄒ ㄝ 5",
        "还是": "ㄏ ㄞ 2 ㄕ 十 5", "早上": "ㄗ ㄠ 3 ㄕ ㄤ 5",
        "晚上": "万 3 ㄕ ㄤ 5", "一碗": "ㄧ 4 万 3", "一个": "ㄧ 2 ㄍ ㄜ 5",
        "一共": "ㄧ 2 ㄍ 中 4", "这儿": "ㄓ ㄜ R 4", "哪儿": "ㄋ ㄚ R 3",
        "点儿": "ㄉ 言 R 3",
    })
    lexicon.write_text("".join(f"{word} {phones}\n" for word, phones in entries.items()), "utf-8")
    kokoro = sherpa_onnx.OfflineTtsKokoroModelConfig(
        model=str(folder / "model.int8.onnx"), voices=str(folder / "voices.bin"),
        tokens=str(folder / "tokens.txt"), lexicon=str(lexicon),
        data_dir=str(folder / "espeak-ng-data"))
    return sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(kokoro=kokoro, num_threads=4)))


def generate(model, force):
    lessons = json.loads((ASSETS / "lessons.json").read_text("utf-8"))
    folder = ASSETS / "sounds/voice"
    folder.mkdir(parents=True, exist_ok=True)
    sounds = {}
    for text in dict.fromkeys(lines(lessons)):
        key = hashlib.sha256(text.encode()).hexdigest()[:16]
        for suffix, speed in [("", 0.95), ("_slow", 0.70)]:
            event = "voice/" + key + suffix
            sounds[event] = {"sounds": ["everyday_mandarin:" + event]}
            path = ASSETS / "sounds" / (event + ".ogg")
            if path.exists() and not force:
                continue
            clip = model.generate(text, sid=3, speed=speed)
            samples = np.asarray(clip.samples)
            if not np.isfinite(samples).all() or len(samples) < clip.sample_rate / 4 or np.max(np.abs(samples)) < .01:
                raise ValueError(f"Invalid speech for {text}")
            temp = path.with_suffix(".tmp")
            sf.write(temp, samples, clip.sample_rate, format="OGG", subtype="VORBIS")
            temp.replace(path)
    (ASSETS / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n", "utf-8")
    print(f"Checked {len(sounds)} voice clips")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as work:
        generate(voice(Path(sys.argv[1]), Path(work) / "lexicon.txt"), "--force" in sys.argv)
