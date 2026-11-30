import sys
import tempfile
import unittest
from pathlib import Path
from PIL import Image
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from export_mp4 import encode_mp4, ordered_frames

class VideoExportTests(unittest.TestCase):
    def test_exports_png_sequence_to_mp4(self):
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp)/"frames"
            root.mkdir()
            for index in range(4):
                Image.new("RGB",(16,16),(index*40,30,80)).save(root/f"frame-{index:04d}.png")
            output=encode_mp4(root,Path(temp)/"clip.mp4",fps=4)
            self.assertTrue(output.is_file())
            self.assertGreater(output.stat().st_size,0)

    def test_rejects_missing_frame_sequence(self):
        with tempfile.TemporaryDirectory() as temp:
            with self.assertRaises(ValueError):
                ordered_frames(Path(temp))

if __name__=="__main__":
    unittest.main()
