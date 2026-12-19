"""Read a single 16 kHz, mono, signed little-endian PCM16 phrase from stdin."""
from pathlib import Path
import sys

import numpy as np
import sherpa_onnx


def recognize(pcm):
    samples = np.frombuffer(pcm, dtype="<i2").astype(np.float32) / 32768
    if samples.size < 3200 or np.max(np.abs(samples)) < .005:
        return ""
    model = Path(__file__).resolve().parent / "model"
    recognizer = sherpa_onnx.OfflineRecognizer.from_paraformer(
        paraformer=str(model / "model.int8.onnx"),
        tokens=str(model / "tokens.txt"),
        num_threads=2,
    )
    stream = recognizer.create_stream()
    stream.accept_waveform(16000, np.pad(samples, (1600, 3200)))
    recognizer.decode_stream(stream)
    return "".join(stream.result.text.split())


if __name__ == "__main__":
    limit = 8 * 16000 * 2
    data = sys.stdin.buffer.read(limit + 1)
    if len(data) > limit or len(data) % 2:
        sys.exit(1)
    sys.stdout.buffer.write(recognize(data).encode("utf-8"))
