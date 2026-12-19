import hashlib
import io
from pathlib import Path
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch

with patch.object(sys, "path", [str(Path(__file__).resolve().parents[1]), *sys.path]):
    import install_tutor as installer


class VoiceInstallationTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.model = self.root / installer.MODEL
        self.archive = self.root / "voice.tar.bz2"
        self.english = self.model / "lexicon-us-en.txt"
        self.mandarin = self.model / "lexicon-zh.txt"
        names = {"model.int8.onnx", "voices.bin", "tokens.txt", "lexicon-zh.txt", "lexicon-us-en.txt",
                 "number-zh.fst", "LICENSE", "README.md", "espeak-ng-data/test"}
        with tarfile.open(self.archive, "w:bz2") as bundle:
            for name in names:
                entry = tarfile.TarInfo(f"{installer.MODEL}/{name}")
                entry.size = len(name)
                bundle.addfile(entry, io.BytesIO(name.encode()))
        checksum = hashlib.sha256(self.archive.read_bytes()).hexdigest()
        english_checksum = hashlib.sha256(self.english.name.encode()).hexdigest()
        self.enterContext(patch.object(installer, "CHECKSUM", checksum))
        self.enterContext(patch.object(installer, "ENGLISH_CHECKSUM", english_checksum))

    def test_installs_both_languages_and_upgrades_only_the_missing_dictionary(self):
        installer.install_speaker(self.root, self.archive)
        self.assertEqual(self.english.read_text(), self.english.name)
        self.english.unlink()
        self.mandarin.write_text("existing pronunciation")
        installer.install_speaker(self.root, self.archive)
        self.assertEqual(self.mandarin.read_text(), "existing pronunciation")
        self.assertEqual(self.english.read_text(), self.english.name)
        installer.install_speaker(self.root, self.root / "no-archive")

    def test_bad_checksums_leave_the_existing_voice_alone(self):
        installer.install_speaker(self.root, self.archive)
        self.english.unlink()
        for field in ("CHECKSUM", "ENGLISH_CHECKSUM"):
            with self.subTest(field=field), patch.object(installer, field, "invalid"):
                with self.assertRaises(SystemExit):
                    installer.install_speaker(self.root, self.archive)
                self.assertFalse(self.english.exists())
                self.assertEqual(self.mandarin.read_text(), self.mandarin.name)
