"""Synthesize a Mandarin line with optional English coaching as 24 kHz mono PCM16."""
import json
from pathlib import Path
import re
import sys

import numpy as np
import sherpa_onnx

ROOT = Path(__file__).resolve().parents[1] / "kokoro-int8-multi-lang-v1_1"
MAX_REQUEST_BYTES = 4096
SAMPLE_RATE = 24000
MAX_SAMPLES = 45 * SAMPLE_RATE
PAUSE = bytes(SAMPLE_RATE // 4 * 2)


def load_engine(lexicon):
    voice = sherpa_onnx.OfflineTtsKokoroModelConfig(
        model=str(ROOT / "model.int8.onnx"), voices=str(ROOT / "voices.bin"),
        tokens=str(ROOT / "tokens.txt"), lexicon=lexicon,
        data_dir=str(ROOT / "espeak-ng-data"))
    return sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(kokoro=voice, num_threads=4),
        rule_fsts=str(ROOT / "number-zh.fst")))


def pcm(audio):
    samples = np.asarray(audio.samples)
    if audio.sample_rate != SAMPLE_RATE or not 0 < samples.size <= MAX_SAMPLES or not np.isfinite(samples).all():
        raise ValueError("Invalid audio")
    return (np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes()


def synthesize(text, slow, speaker=3, english="", english_first=False):
    if not isinstance(text, str) or not 1 <= len(text) <= 50 or type(slow) is not bool:
        raise ValueError("Invalid line")
    if not re.search(r"[\u3400-\u9fff]", text) or not text.isprintable():
        raise ValueError("Expected Mandarin")
    if type(speaker) is not int or speaker not in (3, 5, 7):
        raise ValueError("Invalid speaker")
    zh = str(ROOT / "lexicon-zh.txt")
    en = ROOT / "lexicon-us-en.txt"
    bilingual = (isinstance(english, str) and 0 < len(english) <= 280 and english.isprintable()
                 and re.search("[A-Za-z]", english) and type(english_first) is bool and en.is_file())
    speed = 0.70 if slow else 0.95
    try:
        engine = load_engine(f"{zh},{en}" if bilingual else zh)
        mandarin = pcm(engine.generate(text, sid=speaker, speed=speed))
    except Exception:
        if not bilingual:
            raise
        return pcm(load_engine(zh).generate(text, sid=speaker, speed=speed))
    if not bilingual:
        return mandarin
    try:
        coaching = pcm(engine.generate(english, sid=0, speed=speed))
    except Exception:
        return mandarin
    if len(mandarin) + len(PAUSE) + len(coaching) > MAX_SAMPLES * 2:
        return mandarin
    return coaching + PAUSE + mandarin if english_first else mandarin + PAUSE + coaching


if __name__ == "__main__":
    raw = sys.stdin.buffer.read(MAX_REQUEST_BYTES + 1)
    if len(raw) > MAX_REQUEST_BYTES:
        raise ValueError("Request too large")
    request = json.loads(raw)
    sys.stdout.buffer.write(synthesize(request["zh"], request["slow"], request.get("speaker", 3),
                                       request.get("english", ""), request.get("englishFirst", False)))
