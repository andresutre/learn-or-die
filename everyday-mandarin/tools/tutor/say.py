"""Synthesize a single short Mandarin line as 24 kHz mono PCM16 on stdout."""
import json
from pathlib import Path
import re
import sys

import numpy as np
import sherpa_onnx


def synthesize(text, slow, speaker=3):
    if not isinstance(text, str) or not 1 <= len(text) <= 50 or type(slow) is not bool:
        raise ValueError("Invalid line")
    if not re.search(r"[\u3400-\u9fff]", text) or not text.isprintable():
        raise ValueError("Expected Mandarin")
    if type(speaker) is not int or speaker not in (3, 5, 7):
        raise ValueError("Invalid speaker")
    root = Path(__file__).resolve().parents[1] / "kokoro-int8-multi-lang-v1_1"
    voice = sherpa_onnx.OfflineTtsKokoroModelConfig(
        model=str(root / "model.int8.onnx"), voices=str(root / "voices.bin"),
        tokens=str(root / "tokens.txt"), lexicon=str(root / "lexicon-zh.txt"),
        data_dir=str(root / "espeak-ng-data"))
    engine = sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(kokoro=voice, num_threads=4),
        rule_fsts=str(root / "number-zh.fst")))
    audio = engine.generate(text, sid=speaker, speed=0.70 if slow else 0.95)
    samples = np.asarray(audio.samples)
    if audio.sample_rate != 24000 or not 0 < samples.size <= 45 * 24000 or not np.isfinite(samples).all():
        raise ValueError("Invalid audio")
    return (np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes()


if __name__ == "__main__":
    request = json.loads(sys.stdin.buffer.read(1024))
    sys.stdout.buffer.write(synthesize(request["zh"], request["slow"], request.get("speaker", 3)))
