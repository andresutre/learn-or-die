import io
import json
import runpy
import sys
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import call, patch


SCRIPT = Path(__file__).resolve().parents[1] / "tutor" / "say.py"
synthesize = runpy.run_path(str(SCRIPT))["synthesize"]
ZH = SimpleNamespace(sample_rate=24000, samples=[1.0])
EN = SimpleNamespace(sample_rate=24000, samples=[-1.0])
MANDARIN = b"\xff\x7f"
ENGLISH = b"\x01\x80"


def speak(request):
    stdin = SimpleNamespace(buffer=io.BytesIO(json.dumps(request).encode()))
    stdout = SimpleNamespace(buffer=io.BytesIO())
    with patch.object(sys, "stdin", stdin), patch.object(sys, "stdout", stdout):
        runpy.run_path(str(SCRIPT), run_name="__main__")
    return stdout.buffer.getvalue()


class MandarinVoiceTest(unittest.TestCase):
    @patch("sherpa_onnx.OfflineTts")
    def test_selects_speaker_and_preserves_its_voice_on_slow_replay(self, engine):
        generate = engine.return_value.generate
        generate.return_value = SimpleNamespace(sample_rate=24000, samples=[0.0, 1.0])
        for speaker in (3, 5, 7):
            self.assertEqual(synthesize("你好", False, speaker), b"\x00\x00\xff\x7f")
            generate.assert_called_with("你好", sid=speaker, speed=0.95)
            synthesize("你好", True, speaker)
            generate.assert_called_with("你好", sid=speaker, speed=0.70)

    @patch("sherpa_onnx.OfflineTts")
    def test_rejects_unknown_speakers_before_loading_the_model(self, engine):
        for speaker in (True, 3.0, "5", -1, 99):
            with self.subTest(speaker=speaker), self.assertRaises(ValueError):
                synthesize("你好", False, speaker)
        engine.assert_not_called()

    @patch("pathlib.Path.is_file", return_value=True)
    @patch("sherpa_onnx.OfflineTts")
    def test_orders_two_voices_with_a_short_pause_in_one_request(self, engine, _):
        line = "What's the price?"
        for first in (True, False):
            with self.subTest(english_first=first):
                engine.reset_mock()
                engine.return_value.generate.side_effect = lambda text, **kw: ZH if text == "多少钱？" else EN
                audio = speak({"zh": "多少钱？", "english": line, "englishFirst": first,
                               "slow": False, "speaker": 7})
                engine.assert_called_once()
                engine.return_value.generate.assert_has_calls([
                    call(line, sid=0, speed=0.95), call("多少钱？", sid=7, speed=0.95)], any_order=True)
                self.assertEqual(audio[:2], ENGLISH if first else MANDARIN)
                self.assertEqual(audio[-2:], MANDARIN if first else ENGLISH)
                self.assertTrue(4800 <= len(audio[2:-2]) <= 24000)
                self.assertFalse(any(audio[2:-2]))

    @patch("pathlib.Path.is_file", return_value=True)
    @patch("sherpa_onnx.OfflineTts")
    def test_accepts_escaped_english_and_drops_invalid_coaching(self, engine, _):
        engine.return_value.generate.side_effect = lambda text, **kw: ZH if text == "你好" else EN
        line = "Hello" + "’" * 275
        self.assertTrue(speak({"zh": "你好", "slow": False, "english": line}).endswith(ENGLISH))
        for bad in (line + "!", "bad\nline", True, None):
            with self.subTest(english=bad):
                self.assertEqual(synthesize("你好", False, english=bad), MANDARIN)
        with self.assertRaises(ValueError):
            speak({"zh": "你好", "slow": False, "english": "x" * 4096})

    @patch("pathlib.Path.is_file", return_value=False)
    @patch("sherpa_onnx.OfflineTts")
    def test_older_installations_still_speak_mandarin(self, engine, _):
        engine.return_value.generate.return_value = ZH
        self.assertEqual(speak({"zh": "你好", "slow": False}), MANDARIN)
        self.assertEqual(synthesize("你好", False, english="Hello"), MANDARIN)

    @patch("pathlib.Path.is_file", return_value=True)
    @patch("sherpa_onnx.OfflineTts")
    def test_english_failure_preserves_mandarin(self, engine, _):
        engine.return_value.generate.return_value = ZH
        engine.side_effect = [RuntimeError(), engine.return_value]
        self.assertEqual(synthesize("你好", False, english="Hello"), MANDARIN)
        engine.side_effect = None
        for failure in (RuntimeError(), None, SimpleNamespace(sample_rate=24000, samples=[])):
            engine.return_value.generate.side_effect = [ZH, failure]
            self.assertEqual(synthesize("你好", False, english="Hello"), MANDARIN)
