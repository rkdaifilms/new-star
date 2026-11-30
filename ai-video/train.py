"""Train the experimental New Star 3D video diffusion model on permitted frame clips."""
from __future__ import annotations
import argparse
import json
from pathlib import Path
import torch
import torch.nn.functional as F
from torch.utils.data import DataLoader
from data import FrameFolderDataset, audit_dataset
from model import NewStarVideoUNet, VideoDiffusionSchedule


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True, help="folder containing one subfolder per clip, each with ordered frame images")
    parser.add_argument("--manifest", required=True, help="dataset permission/provenance JSON")
    parser.add_argument("--output", default="artifacts/newstar-video-v0.pt")
    parser.add_argument("--steps", type=int, default=1000)
    parser.add_argument("--batch-size", type=int, default=1)
    parser.add_argument("--frames", type=int, default=8)
    parser.add_argument("--size", type=int, default=32)
    parser.add_argument("--channels", type=int, default=16)
    parser.add_argument("--diffusion-steps", type=int, default=100)
    parser.add_argument("--lr", type=float, default=2e-4)
    parser.add_argument("--device", default="auto")
    parser.add_argument("--seed", type=int, default=1337)
    args = parser.parse_args()
    if min(args.steps, args.batch_size) < 1 or args.frames < 2 or args.channels < 8 or args.size < 8 or args.size % 2:
        parser.error("steps/batch-size >= 1, frames >= 2, channels >= 8, and even size >= 8 are required")
    if args.diffusion_steps < 2:
        parser.error("diffusion-steps must be >= 2")
    if args.device not in ("auto", "cpu", "cuda"):
        parser.error("device must be auto, cpu, or cuda")
    if args.device == "cuda" and not torch.cuda.is_available():
        parser.error("CUDA was requested but is not available")
    if not 0 < args.lr < 1:
        parser.error("lr must be between 0 and 1")
    device = "cuda" if args.device == "auto" and torch.cuda.is_available() else ("cpu" if args.device == "auto" else args.device)
    torch.manual_seed(args.seed)
    dataset = FrameFolderDataset(args.data, args.frames, args.size, args.manifest)
    audit = audit_dataset(dataset)
    loader = DataLoader(dataset, batch_size=args.batch_size, shuffle=True, drop_last=False)
    model = NewStarVideoUNet(args.channels).to(device).train()
    schedule = VideoDiffusionSchedule(args.diffusion_steps).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr)
    step, losses = 0, []
    while step < args.steps:
        for clean, text_tokens, reference_image in loader:
            clean = clean.to(device)
            text_tokens = text_tokens.to(device)
            reference_image = reference_image.to(device)
            noise = torch.randn_like(clean)
            t = torch.randint(0, schedule.steps, (clean.shape[0],), device=device)
            noisy = schedule.add_noise(clean, noise, t)
            prediction = model(noisy, t, text_tokens, reference_image)
            loss = F.mse_loss(prediction, noise)
            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()
            step += 1
            losses.append(float(loss.detach().cpu()))
            if step % 25 == 0:
                print(json.dumps({"step": step, "loss": losses[-1]}), flush=True)
            if step >= args.steps:
                break
    payload = {"format": "new-star-video-ddpm-v1", "config": {
        "channels": args.channels, "frames": args.frames, "size": args.size,
        "diffusion_steps": schedule.steps}, "state_dict": model.cpu().state_dict(),
        "losses": losses, "dataset_audit": audit, "seed": args.seed}
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = output.with_suffix(output.suffix + ".tmp")
    torch.save(payload, temporary)
    temporary.replace(output)
    print(json.dumps({"status":"trained_experimental_checkpoint","steps":step,
                      "checkpoint":str(output),"dataset_clips":len(dataset),
                      "final_loss":losses[-1]}))


if __name__ == "__main__":
    main()
