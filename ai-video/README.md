# New Star Video Model v2

A from-scratch research baseline: a 3D convolutional U-Net trained with a DDPM noise-prediction objective, temporal self-attention at its bottleneck, and optional reference-image conditioning. It does not download pretrained model weights or call a hosted video-generation API.

## Current scope — read before using

- The architecture, training and sampling code are experimental.
- Training data is stored as one folder per clip, containing ordered PNG/JPEG/WebP frames and a non-empty `caption.txt`.
- The first sampled frame of each training clip is used as its reference image; the entire clip is the denoising target.
- The denoiser has a trainable UTF-8 byte embeddings, learned positional embeddings, a two-layer Transformer encoder, and pooled contextual caption conditioning. It can only learn weak associations represented in the supplied paired examples; this is not a pretrained language model or a strong semantic text encoder.
- Temporal attention lets bottleneck features exchange information across frames at each spatial location. This is an architectural capability, not evidence of learned smooth motion.
- Reference-image conditioning injects learned image features into the video skip features. It only becomes useful after training on suitable paired clips; the code path alone does not guarantee identity preservation.
- The model generates a fixed number of low-resolution frames from random noise. It does not yet reliably follow arbitrary prompts, preserve subject identity, or produce coherent long motion.
- MP4 export encodes those frames; it does not improve their visual quality or create missing motion.
- No model has been trained on a production dataset as part of this repository change. CI tests use tiny synthetic images only.
- Robust high-resolution training, audio, safety review, production inference service, and New Star Android app integration remain future work.
- Checkpoints from v0/v1 are not compatible with v2 because the contextual text encoder adds parameters.

## Data layout

```
dataset/
  clip-0001/
    frame-0001.jpg
    frame-0002.jpg
    caption.txt
  clip-0002/
    frame-0001.jpg
    frame-0002.jpg
    caption.txt
dataset-manifest.json
```

Each `caption.txt` should accurately describe its clip. The JSON manifest must contain truthful non-empty strings for `dataset_name`, `source`, `license`, and `permission_basis`. Use only data you have rights and permission to train on. The audit records SHA-256 hashes for all frames and captions; it cannot independently verify the license claims.

## Install and train

```sh
python -m venv .venv
. .venv/bin/activate
pip install -r ai-video/requirements.txt
python ai-video/train.py --data ./dataset --manifest ./dataset-manifest.json --steps 100 --frames 8 --size 32 --batch-size 1 --device cpu
```

CPU is suitable only for tiny experiments and may be very slow. Meaningful training needs a large, diverse, properly licensed dataset and substantial compute. NVIDIA is not mandatory, but some suitable accelerator or enough CPU capacity is required.

## Generate frames and encode MP4

Text-conditioned sampling:

```sh
python ai-video/generate.py --checkpoint artifacts/newstar-video-v2.pt --prompt "a small boat moving across a lake" --output ./sample-frames --device cpu
```

Optional image-conditioned sampling:

```sh
python ai-video/generate.py --checkpoint artifacts/newstar-video-v2.pt --reference-image ./reference.jpg --prompt "the subject walking through a park" --output ./sample-frames --device cpu
```

Encode generated frames:

```sh
python ai-video/export_mp4.py --frames ./sample-frames --output ./newstar-video.mp4 --fps 8
```

The current model checkpoint determines the frame count and dimensions. At eight frames and eight FPS, the exported clip is about one second long — it is not a 15-second generator yet. MP4 export requires FFmpeg supplied by the `imageio-ffmpeg` package.
