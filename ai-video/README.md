# New Star Video Model v0

A from-scratch research baseline: a 3D convolutional U-Net trained with a DDPM noise-prediction objective. It does not download pretrained weights or call a hosted video API.

## Current scope (honest status)

- The architecture and training/sampling code are experimental.
- The first training data format is a folder per clip containing ordered PNG/JPEG/WebP frames.
- The first milestone learns short low-resolution video appearance/motion from supplied permitted clips.
- Current sampler is unconditional: it does **not** understand a text prompt, produce a requested subject, or guarantee coherent motion.
- The sampler exports PNG frames, not MP4. Text conditioning, image conditioning, temporal attention, robust high-resolution training, audio, and native app integration are future milestones.
- A tiny test run validates code only; it does not create a useful video model.

## Data layout

```
dataset/
  clip-0001/frame-0001.jpg
  clip-0001/frame-0002.jpg
  clip-0001/caption.txt
  clip-0002/frame-0001.jpg
  clip-0002/frame-0002.jpg
```

Put a truthful text prompt/caption in each clip folder's `caption.txt` file. The model learns only weak UTF-8 byte-token associations from paired examples; it is not a pretrained language model. Provide a JSON manifest with truthful dataset_name, source, license and permission_basis. Use only material you have rights to use. The audit hashes every frame but cannot independently verify license claims.

## Train

```sh
python -m venv .venv
. .venv/bin/activate
pip install -r ai-video/requirements.txt
python ai-video/train.py --data ./dataset --manifest ./dataset-manifest.json --steps 100 --frames 8 --size 32 --batch-size 1 --device cpu
```

CPU is suitable only for tiny experiments and may be very slow. For meaningful training, use an available accelerator (not necessarily NVIDIA) or rented compute. Measure memory and throughput before scaling.

## Sample

```sh
python ai-video/generate.py --checkpoint artifacts/newstar-video-v0.pt --prompt 'a red bicycle moving along a quiet road' --output ./sample-frames --device cpu
```

The output is a folder of PNG frames. Prompt control is experimental and only learns patterns represented by paired training captions. It is not a production text-to-video generator.
