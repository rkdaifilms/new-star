"""Sample a low-resolution clip from a trained New Star Video DDPM checkpoint."""
from __future__ import annotations
import argparse
import pickle
from pathlib import Path
import torch
from PIL import Image
from model import NewStarVideoUNet, VideoDiffusionSchedule
from data import encode_caption


def load_reference_image(path: str, size: int, device: str) -> torch.Tensor:
    with Image.open(path) as image:
        image = image.convert("RGB").resize((size, size), Image.Resampling.BICUBIC)
        pixels = torch.frombuffer(bytearray(image.tobytes()), dtype=torch.uint8)
        tensor = pixels.view(size, size, 3).permute(2, 0, 1).float().div(127.5).sub(1.0)
    return tensor.unsqueeze(0).to(device)


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--checkpoint",required=True)
    parser.add_argument("--output",default="newstar-video-clip")
    parser.add_argument("--seed",type=int,default=7)
    parser.add_argument("--prompt",default="",help="prompt learned from paired caption.txt training data")
    parser.add_argument("--reference-image",help="optional image conditioning input (PNG/JPEG/WebP)")
    parser.add_argument("--device",default="auto")
    args=parser.parse_args()
    if args.device not in ("auto", "cpu", "cuda"):
        parser.error("device must be auto, cpu, or cuda")
    if args.device == "cuda" and not torch.cuda.is_available():
        parser.error("CUDA was requested but is not available")
    device="cuda" if args.device=="auto" and torch.cuda.is_available() else ("cpu" if args.device=="auto" else args.device)
    try:
        checkpoint=torch.load(args.checkpoint,map_location=device,weights_only=True)
    except (OSError,RuntimeError,ValueError,pickle.UnpicklingError) as exc:
        raise SystemExit("Unable to safely load video checkpoint") from exc
    if not isinstance(checkpoint,dict) or checkpoint.get("format")!="new-star-video-ddpm-v1":
        raise SystemExit("Unsupported New Star video checkpoint")
    config=checkpoint.get("config",{})
    required=("channels","frames","size","diffusion_steps")
    if any(not isinstance(config.get(k),int) or isinstance(config[k], bool) for k in required):
        raise SystemExit("Invalid video checkpoint configuration")
    if config["channels"] < 8 or config["frames"] < 2 or config["size"] < 8 or config["size"] % 2 or config["diffusion_steps"] < 2:
        raise SystemExit("Unsupported video checkpoint dimensions")
    model=NewStarVideoUNet(config["channels"]).to(device)
    model.load_state_dict(checkpoint["state_dict"],strict=True)
    model.eval()
    schedule=VideoDiffusionSchedule(config["diffusion_steps"]).to(device)
    tokens=encode_caption(args.prompt).unsqueeze(0).to(device)
    reference = load_reference_image(args.reference_image, config["size"], device) if args.reference_image else None
    clip=schedule.sample(model,(1,3,config["frames"],config["size"],config["size"]),device,args.seed,tokens,reference)[0]
    out=Path(args.output); out.mkdir(parents=True,exist_ok=True)
    for i,frame in enumerate(clip.permute(1,2,3,0).cpu()):
        pixels=((frame.clamp(-1,1)+1)*127.5).byte().numpy()
        Image.fromarray(pixels,"RGB").save(out/f"frame-{i:04d}.png")
    suffix = "with reference-image conditioning" if reference is not None else "without reference-image conditioning"
    print(f"Saved {config['frames']} experimental frames to {out} ({suffix}); this is not an MP4.")


if __name__=="__main__":
    main()
