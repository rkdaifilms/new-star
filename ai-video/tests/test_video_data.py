import json
import sys
import tempfile
import unittest
from pathlib import Path
from PIL import Image
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from data import FrameFolderDataset, audit_dataset


class VideoDatasetTests(unittest.TestCase):
    def test_loads_frames_caption_reference_and_audit_hashes(self):
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp)/"clips"
            clip=root/"clip-1"
            clip.mkdir(parents=True)
            for index in range(3):
                Image.new("RGB",(12,10),(index*30,20,40)).save(clip/f"frame-{index:03d}.png")
            (clip/"caption.txt").write_text("a small boat on a lake",encoding="utf-8")
            manifest=Path(temp)/"manifest.json"
            manifest.write_text(json.dumps({
                "dataset_name":"test-clips",
                "source":"locally created synthetic test images",
                "license":"original test data",
                "permission_basis":"created for automated unit tests"
            }),encoding="utf-8")
            dataset=FrameFolderDataset(root,frames=2,size=8,manifest=manifest)
            frames,tokens,reference=dataset[0]
            self.assertEqual(tuple(frames.shape),(3,2,8,8))
            self.assertEqual(tokens.shape[0],128)
            self.assertEqual(tuple(reference.shape),(3,8,8))
            self.assertTrue(torch_equal(reference,frames[:,0]))
            audit=audit_dataset(dataset)
            self.assertEqual(audit["clip_count"],1)
            self.assertEqual(len(audit["captions"]),1)
            self.assertEqual(len(audit["frames"]),3)

    def test_rejects_missing_dataset(self):
        with self.assertRaises(ValueError):
            FrameFolderDataset("/path/that/does/not/exist")


def torch_equal(left, right):
    import torch
    return torch.equal(left, right)


if __name__=="__main__":
    unittest.main()
