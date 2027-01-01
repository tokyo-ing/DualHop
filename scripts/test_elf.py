"""Exercise the native build gate without downloading a toolchain."""
import runpy
import struct
import tempfile
import unittest
from pathlib import Path

verify = runpy.run_path(str(Path(__file__).with_name("build-singbox.py")))["verify"]


class ElfTest(unittest.TestCase):
    def check_image(self, machine=183, kind=1, align=16384, offset=0):
        header = bytearray(64)
        header[:6] = b"\x7fELF\x02\x01"
        struct.pack_into("<H", header, 18, machine)
        struct.pack_into("<Q", header, 32, 64)
        struct.pack_into("<HH", header, 54, 56, 1)
        segment = struct.pack("<II6Q", kind, 0, offset, 0, 0, 0, 0, align)
        with tempfile.TemporaryDirectory() as tmp:
            image = Path(tmp) / "fixture"
            image.write_bytes(header + segment)
            verify(image)

    def test_arm64_16k(self):
        self.check_image()

    def test_wrong_machine(self):
        with self.assertRaisesRegex(ValueError, "arm64"):
            self.check_image(machine=62)

    def test_no_load(self):
        with self.assertRaisesRegex(ValueError, "Missing"):
            self.check_image(kind=4)

    def test_small_alignment(self):
        with self.assertRaisesRegex(ValueError, "alignment"):
            self.check_image(align=4096)

    def test_incongruent_offset(self):
        with self.assertRaisesRegex(ValueError, "alignment"):
            self.check_image(offset=4096)
