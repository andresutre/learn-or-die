import runpy
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch


SCRIPT = Path(__file__).resolve().parents[1] / "tutor" / "say.py"
synthesize = runpy.run_path(str(SCRIPT))["synthesize"]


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
