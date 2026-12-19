"""Build both speeds of Mandarin audio from the Kokoro Mandarin model."""
import hashlib
import json
from pathlib import Path
import sys
import tempfile

import numpy as np
import sherpa_onnx
import soundfile as sf

from generate_mouth import generate_mouth

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/everyday_mandarin"


def lines(lessons, actions, questions):
    for lesson in lessons:
        for turn in lesson["turns"]:
            yield turn["speaker"]["zh"]
            for choice in turn["choices"]:
                yield choice["zh"]
        yield lesson["example"]["zh"]
    for card in json.loads((ASSETS / "ear.json").read_text("utf-8")):
        yield card["line"]["zh"]
        yield card["reply"]["zh"]
    for cue in json.loads((ASSETS / "everyday.json").read_text("utf-8")).values():
        yield cue["zh"]
    for pair in json.loads((ASSETS / "thoughts.json").read_text("utf-8")).values():
        for line in pair:
            yield line["zh"]
    for action in actions:
        yield action["line"]["zh"]
        yield action["example"]["zh"]
    for card in questions:
        for part in ("prompt", "answer", "simpler"):
            yield card[part]["zh"]
    for dialogue in json.loads((ASSETS / "offline.json").read_text("utf-8")).values():
        yield dialogue["question"]["zh"]
        yield dialogue["answer"]["zh"]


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
        "点儿": "ㄉ 言 R 3", "一刻": "ㄧ 2 ㄎ ㄜ 4", "一遍": "ㄧ 2 ㄅ 言 4",
        "一下": "ㄧ 2 ㄒ 压 4",
        "差一刻": "ㄔ ㄚ 4 ㄧ 2 ㄎ ㄜ 4", "过得": "ㄍ 我 4 ㄉ ㄜ 5",
    })
    lexicon.write_text("".join(f"{word} {phones}\n" for word, phones in entries.items()), "utf-8")
    kokoro = sherpa_onnx.OfflineTtsKokoroModelConfig(
        model=str(folder / "model.int8.onnx"), voices=str(folder / "voices.bin"),
        tokens=str(folder / "tokens.txt"), lexicon=str(lexicon),
        data_dir=str(folder / "espeak-ng-data"))
    return sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(kokoro=kokoro, num_threads=4)))


def shape_tone(samples, rate, tone, slow):
    import parselmouth as pm
    from parselmouth.praat import call

    # These boundaries are specific to 我说的是… in the bundled Kokoro voice.
    start = 1.47 if slow else 1.035
    sound = pm.Sound(samples, sampling_frequency=rate)
    pitch = sound.to_pitch(.01, 110, 440)
    end = pitch.xs()[pitch.selected_array["frequency"] > 0][-1]
    if not .16 < end - start < .58:
        raise ValueError("Check the last syllable of the tone prompt")
    contours = {1: (267, 267, 263, 260), 2: (195, 188, 226, 290),
                3: (201, 151, 142, 205), 4: (291, 249, 201, 157)}
    manipulation = call(sound, "To Manipulation", .01, 110, 440)
    tier = call(manipulation, "Extract pitch tier")
    call(tier, "Remove points between", start, sound.duration)
    for t, hz in zip(np.linspace(start, end, 4), contours[tone]):
        call(tier, "Add point", float(t), hz)
    call([tier, manipulation], "Replace pitch tier")
    result = call(manipulation, "Get resynthesis (overlap-add)").values[0]
    return result / max(1., np.max(np.abs(result)) * 1.02)


def generate(model, force, refresh_tones=False):
    lessons = json.loads((ASSETS / "lessons.json").read_text("utf-8"))
    actions = json.loads((ASSETS / "actions.json").read_text("utf-8"))
    questions = json.loads((ASSETS / "world.json").read_text("utf-8"))
    questions.extend(action["question"] for action in actions)
    cards = json.loads((ASSETS / "ear.json").read_text("utf-8"))
    tones = {card["line"]["zh"]: int(card["id"][-1]) for card in cards if card["group"] == "tones"}
    speakers = {card["line"]["zh"]: (0, 3, 7)[i % 3] for i, card in enumerate(cards)
                if card["group"] != "tones" and card["id"] not in ("numbers.eggs2", "numbers.room23", "objects.bread")}
    for action in actions:
        speakers[action["example"]["zh"]] = 5
    for card in questions:
        for part in ("prompt", "simpler"):
            speakers[card[part]["zh"]] = 7 if card["event"] in ("VILLAGER", "TRADE") else 5
    for dialogue in json.loads((ASSETS / "offline.json").read_text("utf-8")).values():
        speakers.setdefault(dialogue["question"]["zh"], 5)
    folder = ASSETS / "sounds/voice"
    folder.mkdir(parents=True, exist_ok=True)
    sounds = {}
    for text in dict.fromkeys(lines(lessons, actions, questions)):
        key = hashlib.sha256(text.encode()).hexdigest()[:16]
        for suffix, speed in [("", 0.95), ("_slow", 0.70)]:
            event = "voice/" + key + suffix
            sounds[event] = {"sounds": ["everyday_mandarin:" + event]}
            path = ASSETS / "sounds" / (event + ".ogg")
            if path.exists() and not force and not (refresh_tones and text in tones):
                continue
            clip = model.generate(text, sid=speakers.get(text, 3), speed=speed)
            samples = np.asarray(clip.samples)
            if text in tones:
                samples = shape_tone(samples, clip.sample_rate, tones[text], suffix == "_slow")
            if not np.isfinite(samples).all() or len(samples) < clip.sample_rate / 4 or np.max(np.abs(samples)) < .01:
                raise ValueError(f"Invalid speech for {text}")
            temp = path.with_suffix(".tmp")
            sf.write(temp, samples, clip.sample_rate, format="OGG", subtype="VORBIS")
            temp.replace(path)
    (ASSETS / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n", "utf-8")
    generate_mouth()
    print(f"Checked {len(sounds)} voice clips")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as work:
        generate(voice(Path(sys.argv[1]), Path(work) / "lexicon.txt"), "--force" in sys.argv,
                 "--refresh-tones" in sys.argv)
