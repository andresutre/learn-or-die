"""Sample the packaged voice clips at 20 Hz for the teacher's mouth poses."""
import json
from pathlib import Path

import numpy as np
import soundfile as sf

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/everyday_mandarin"


def mouth_poses(path):
    samples, rate = sf.read(path)
    if samples.ndim != 1 or rate % 20:
        raise ValueError(f"Expected mono speech at a multiple of 20 Hz in {path}")
    width = rate // 20
    frames = np.pad(samples, (0, -len(samples) % width)).reshape(-1, width)
    level = np.sqrt(np.mean(frames ** 2, axis=1))
    level /= max(np.percentile(level, 95), 1e-5)

    frequencies = np.fft.rfftfreq(width, 1 / rate)
    band = frequencies < 4000
    spectrum = np.abs(np.fft.rfft(frames * np.hanning(width)))[:, band]
    centroid = (spectrum @ frequencies[band]) / np.maximum(spectrum.sum(axis=1), 1e-9)
    vowel = np.where(centroid < 500, 2, 3)
    poses = np.select([level < .05, level < .36], [0, 1], default=vowel)
    for i in range(1, len(poses) - 1):
        if poses[i - 1] == poses[i + 1]:
            poses[i] = poses[i - 1]
    return "".join(map(str, poses))


def generate_mouth():
    events = json.loads((ASSETS / "sounds.json").read_text("utf-8"))
    cues = {key: mouth_poses(ASSETS / "sounds" / f"{key}.ogg") for key in events}
    (ASSETS / "mouth.json").write_text(json.dumps(cues, indent=2) + "\n", "utf-8")


if __name__ == "__main__":
    generate_mouth()
