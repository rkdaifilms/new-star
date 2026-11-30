"""Load short training clips stored as folders of ordered RGB frames."""
from __future__ import annotations
import hashlib
import json
from pathlib import Path
from PIL import Image
import torch
from torch.utils.data import Dataset


def encode_caption(text: str, max_tokens: int = 128) -> torch.Tensor:
    """Encode UTF-8 bytes as token IDs 1..256; zero is padding/null prompt."""
    values = list(text.encode("utf-8")[:max_tokens])
    result = torch.zeros(max_tokens, dtype=torch.long)
    if values:
        result[:len(values)] = torch.tensor(values, dtype=torch.long) + 1
    return result


class FrameFolderDataset(Dataset):
    def __init__(self, root: str | Path, frames: int = 8, size: int = 32,
                 manifest: str | Path | None = None):
        self.root = Path(root)
        if not self.root.is_dir():
            raise ValueError("dataset root must be an existing directory")
        if not isinstance(frames, int) or frames < 2:
            raise ValueError("frames must be >= 2")
        if not isinstance(size, int) or size < 8 or size % 2:
            raise ValueError("size must be an even integer >= 8")
        self.frames, self.size = frames, size
        self.clips = []
        for folder in sorted(p for p in self.root.iterdir() if p.is_dir()):
            paths = sorted(p for p in folder.iterdir()
                           if p.suffix.lower() in {".png", ".jpg", ".jpeg", ".webp"})
            caption_file = folder / "caption.txt"
            if len(paths) >= frames:
                if not caption_file.is_file() or not caption_file.read_text(encoding="utf-8").strip():
                    raise ValueError(f"clip folder {folder.name} must include a non-empty caption.txt")
                self.clips.append(paths)
        if not self.clips:
            raise ValueError("no clip folders with enough image frames were found")
        self.manifest = None
        if manifest:
            self.manifest = json.loads(Path(manifest).read_text(encoding="utf-8"))
            if not isinstance(self.manifest, dict) or not all(
                isinstance(self.manifest.get(k), str) and self.manifest[k].strip()
                for k in ("dataset_name", "source", "license", "permission_basis")
            ):
                raise ValueError("manifest must document dataset_name, source, license and permission_basis")

    def __len__(self):
        return len(self.clips)

    def __getitem__(self, index):
        paths = self.clips[index]
        if len(paths) == self.frames:
            selected = paths
        else:
            ids = torch.linspace(0, len(paths) - 1, self.frames).round().long().tolist()
            selected = [paths[i] for i in ids]
        images = []
        for path in selected:
            with Image.open(path) as image:
                image = image.convert("RGB").resize((self.size, self.size), Image.Resampling.BICUBIC)
                tensor = torch.frombuffer(bytearray(image.tobytes()), dtype=torch.uint8)
                tensor = tensor.view(self.size, self.size, 3).permute(2, 0, 1)
                images.append(tensor.float().div(127.5).sub(1.0))
        caption_file = paths[0].parent / "caption.txt"
        caption = caption_file.read_text(encoding="utf-8").strip() if caption_file.is_file() else ""
        clip = torch.stack(images, dim=1)
        # First sampled frame is the visual reference; the full clip remains the denoising target.
        reference_image = clip[:, 0].clone()
        return clip, encode_caption(caption), reference_image


def audit_dataset(dataset: FrameFolderDataset) -> dict:
    entries = []
    for clip in dataset.clips:
        for path in clip:
            digest = hashlib.sha256(path.read_bytes()).hexdigest()
            entries.append({"file": str(path.relative_to(dataset.root)), "sha256": digest})
    captions = []
    for clip in dataset.clips:
        caption_path = clip[0].parent / "caption.txt"
        if caption_path.is_file():
            captions.append({"file": str(caption_path.relative_to(dataset.root)),
                             "sha256": hashlib.sha256(caption_path.read_bytes()).hexdigest()})
    return {"clip_count": len(dataset), "frame_count": len(entries),
            "frames": entries, "captions": captions, "manifest": dataset.manifest}
