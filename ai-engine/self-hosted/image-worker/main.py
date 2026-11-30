import base64
import binascii
import io
import os
import threading

import torch
from diffusers import AutoPipelineForImage2Image, AutoPipelineForText2Image
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from typing import Optional
from PIL import Image, ImageOps

app = FastAPI(title="New Star Private Image Worker", docs_url=None, redoc_url=None)
API_KEY = os.getenv("NEW_STAR_IMAGE_API_KEY", "")
MODEL_ID = os.getenv("NEW_STAR_IMAGE_MODEL", "stabilityai/sdxl-turbo")
MODEL_CACHE = os.getenv("NEW_STAR_IMAGE_CACHE", "/models/huggingface")
_pipeline = None
_pipeline_mode = None
_pipeline_lock = threading.Lock()
Image.MAX_IMAGE_PIXELS = 20_000_000
_generation_lock = threading.Lock()
RATIOS = {"1:1": (1, 1), "3:4": (3, 4), "4:3": (4, 3), "9:16": (9, 16), "16:9": (16, 9)}


def require_auth(authorization: Optional[str]) -> None:
    if len(API_KEY) < 32:
        raise HTTPException(status_code=503, detail="Private image worker API key is not configured")
    if authorization != "Bearer " + API_KEY:
        raise HTTPException(status_code=401, detail="Unauthorized")


def pipeline(for_edit: bool = False):
    global _pipeline, _pipeline_mode
    mode = "image_to_image" if for_edit else "text_to_image"
    with _pipeline_lock:
        if _pipeline is None or _pipeline_mode != mode:
            if not torch.cuda.is_available():
                raise HTTPException(status_code=503, detail="A CUDA GPU is required by the private image worker")
            if _pipeline is not None:
                del _pipeline
                _pipeline = None
                if torch.cuda.is_available():
                    torch.cuda.empty_cache()
            os.makedirs(MODEL_CACHE, exist_ok=True)
            try:
                pipeline_type = AutoPipelineForImage2Image if for_edit else AutoPipelineForText2Image
                _pipeline = pipeline_type.from_pretrained(
                    MODEL_ID,
                    torch_dtype=torch.float16,
                    variant="fp16",
                    use_safetensors=True,
                    cache_dir=MODEL_CACHE,
                ).to("cuda")
                _pipeline.enable_attention_slicing()
                _pipeline_mode = mode
            except Exception as exc:
                _pipeline = None
                _pipeline_mode = None
                raise HTTPException(status_code=503, detail="Private image model weights could not be loaded") from exc
    return _pipeline


class ImageRequest(BaseModel):
    prompt: str = Field(default="", max_length=1800)
    aspect_ratio: str = Field(default="1:1", min_length=3, max_length=5)
    image_size: str = Field(default="1K", pattern="^(1K|2K|4K)$")
    image: Optional[str] = Field(default=None, max_length=8_500_000)
    mime_type: Optional[str] = Field(default=None, max_length=40)


@app.on_event("startup")
def preload_image_model():
    # Load weights before readiness so the first creator request does not pay the cold-start download/load cost.
    # The pipeline remains serialized because this worker shares one GPU model slot between generation and editing.
    pipeline(for_edit=False)


@app.get("/health")
def health():
    loaded = _pipeline is not None
    cuda_ready = torch.cuda.is_available()
    return {"ok": loaded and cuda_ready, "ready": loaded and cuda_ready, "service": "new-star-private-image", "model_loaded": loaded, "cuda": cuda_ready}


@app.post("/v1/images/generations")
def generate(request: ImageRequest, authorization: Optional[str] = Header(default=None)):
    require_auth(authorization)
    if request.aspect_ratio not in RATIOS:
        raise HTTPException(status_code=400, detail="Unsupported aspect ratio")
    if request.image_size != "1K":
        raise HTTPException(status_code=422, detail="This GPU worker currently supports 1K image output only")
    if not request.prompt.strip() and not request.image:
        raise HTTPException(status_code=400, detail="A text prompt or source image is required")
    source_image = None
    if request.image:
        if request.mime_type not in {"image/png", "image/jpeg", "image/webp"}:
            raise HTTPException(status_code=400, detail="Unsupported source image MIME type")
        if len(request.image) < 100 or len(request.image) > 8_500_000:
            raise HTTPException(status_code=413, detail="Source image exceeds the request size limit")
        try:
            decoded = base64.b64decode(request.image, validate=True)
            if len(decoded) > 6 * 1024 * 1024:
                raise ValueError("source image too large")
            source_image = Image.open(io.BytesIO(decoded))
            source_image.load()
            actual_mime = {"PNG": "image/png", "JPEG": "image/jpeg", "WEBP": "image/webp"}.get(source_image.format or "")
            if actual_mime != request.mime_type:
                raise ValueError("source image content does not match its MIME type")
            if source_image.width < 1 or source_image.height < 1 or source_image.width * source_image.height > 20_000_000:
                raise ValueError("source image dimensions exceed the limit")
            source_image = source_image.convert("RGB")
        except (binascii.Error, OSError, ValueError, Image.DecompressionBombError) as exc:
            raise HTTPException(status_code=400, detail="Source image is invalid or exceeds the supported dimensions") from exc
    ratio_w, ratio_h = RATIOS[request.aspect_ratio]
    # Keep the long edge at 1024 and round dimensions to multiples of 8.
    if ratio_w >= ratio_h:
        width, height = 1024, max(512, int(1024 * ratio_h / ratio_w) // 8 * 8)
    else:
        height, width = 1024, max(512, int(1024 * ratio_w / ratio_h) // 8 * 8)
    if source_image is not None:
        source_image = ImageOps.fit(source_image, (width, height), method=Image.Resampling.LANCZOS)
    try:
        with _generation_lock:
            model = pipeline(for_edit=source_image is not None)
            if source_image is not None:
                result = model(
                    prompt=request.prompt.strip() or "Create a polished, high-quality cartoon-style illustration. Preserve the main subject and composition.",
                    image=source_image,
                    strength=0.65,
                    num_inference_steps=4,
                    guidance_scale=0.0,
                )
            else:
                result = model(
                    prompt=request.prompt.strip(),
                    width=width,
                    height=height,
                    num_inference_steps=4,
                    guidance_scale=0.0,
                )
        image = result.images[0]
        output = io.BytesIO()
        image.save(output, format="PNG", optimize=True)
        encoded = base64.b64encode(output.getvalue()).decode("ascii")
        if len(encoded) > 12_000_000:
            raise HTTPException(status_code=502, detail="Generated image exceeds the response size limit")
        return {"image": encoded, "mimeType": "image/png", "width": image.width, "height": image.height, "model": MODEL_ID, "generationMode": "image_to_image" if source_image is not None else "text_to_image"}
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Private image generation failed") from exc
