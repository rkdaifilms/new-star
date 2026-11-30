"""Encode generated PNG frames into an MP4 using the bundled FFmpeg binary."""
from __future__ import annotations
import argparse
from pathlib import Path
import re
import imageio_ffmpeg
import numpy as np
from PIL import Image

FRAME_PATTERN = re.compile(r"^frame-(\d+)\.png$", re.IGNORECASE)

def ordered_frames(folder: Path) -> list[Path]:
    if not folder.is_dir():
        raise ValueError("frame directory does not exist")
    frames=[]
    for path in folder.iterdir():
        match=FRAME_PATTERN.match(path.name)
        if match:
            frames.append((int(match.group(1)),path))
    frames.sort(key=lambda item:item[0])
    if not frames:
        raise ValueError("no frame-NNNN.png files found")
    numbers=[n for n,_ in frames]
    if numbers != list(range(numbers[0],numbers[0]+len(numbers))):
        raise ValueError("frame sequence contains gaps")
    return [path for _,path in frames]

def encode_mp4(frame_dir: str | Path, output: str | Path, fps: int=8) -> Path:
    if not isinstance(fps,int) or isinstance(fps,bool) or not 1 <= fps <= 60:
        raise ValueError("fps must be an integer from 1 to 60")
    paths=ordered_frames(Path(frame_dir))
    output=Path(output)
    if output.suffix.lower() != ".mp4":
        raise ValueError("output path must end in .mp4")
    output.parent.mkdir(parents=True,exist_ok=True)
    with Image.open(paths[0]) as first:
        width,height=first.size
    if width < 2 or height < 2 or width % 2 or height % 2:
        raise ValueError("frame dimensions must be even and at least 2x2 for yuv420p")
    temporary=output.with_name(output.stem + ".tmp" + output.suffix)
    writer=None
    try:
        writer=imageio_ffmpeg.write_frames(
            str(temporary), (width,height), fps, codec="libx264",
            pix_fmt_in="rgb24", pix_fmt_out="yuv420p",
            macro_block_size=1, quality=8
        )
        writer.send(None)
        for path in paths:
            with Image.open(path) as image:
                frame=image.convert("RGB")
                if frame.size != (width,height):
                    raise ValueError("all frames must have identical dimensions")
                writer.send(np.asarray(frame,dtype=np.uint8).tobytes())
        writer.close()
        writer=None
        if not temporary.is_file() or temporary.stat().st_size == 0:
            raise RuntimeError("FFmpeg did not produce an MP4 file")
        temporary.replace(output)
    except Exception:
        if writer is not None:
            writer.close()
        temporary.unlink(missing_ok=True)
        raise
    return output

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--frames",required=True,help="folder containing frame-NNNN.png files")
    parser.add_argument("--output",default="newstar-video.mp4")
    parser.add_argument("--fps",type=int,default=8)
    args=parser.parse_args()
    result=encode_mp4(args.frames,args.output,args.fps)
    print(f"MP4 saved: {result} ({result.stat().st_size} bytes)")

if __name__=="__main__":
    main()
