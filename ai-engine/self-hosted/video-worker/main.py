import base64
import binascii
import json
import os
import queue
import subprocess
import threading
import time
import uuid
from pathlib import Path
from typing import Optional

import imageio.v2 as imageio
import torch
import numpy as np
from PIL import Image
from diffusers import CogVideoXPipeline
from fastapi import FastAPI, Header, HTTPException
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

app = FastAPI(title="New Star Private Video Worker", docs_url=None, redoc_url=None)
API_KEY = os.getenv("NEW_STAR_VIDEO_API_KEY", "")
MODEL_ID = os.getenv("NEW_STAR_VIDEO_MODEL", "THUDM/CogVideoX-2b")
MODEL_CACHE = Path(os.getenv("NEW_STAR_VIDEO_CACHE", "/models/huggingface"))
JOB_DIR = Path(os.getenv("NEW_STAR_VIDEO_JOBS", "/data/jobs"))
MAX_PROMPT = 1800
FRAME_COUNT = 49
# CogVideoX emits 49 frames; this frame rate encodes an exact six-second clip.
FPS = FRAME_COUNT / 6.0
_jobs: dict[str, dict] = {}
_jobs_lock = threading.Lock()
_queue: queue.Queue[str] = queue.Queue(maxsize=2)
_pipeline = None
_pipeline_lock = threading.Lock()


def require_auth(authorization: Optional[str]) -> None:
    if len(API_KEY) < 32:
        raise HTTPException(status_code=503, detail="Private video worker API key is not configured")
    if authorization != "Bearer " + API_KEY:
        raise HTTPException(status_code=401, detail="Unauthorized")


def valid_mp4_output(path: Path) -> bool:
    try:
        if not path.is_file():
            return False
        size = path.stat().st_size
        if size < 12 or size > 50 * 1024 * 1024:
            return False
        with path.open("rb") as stream:
            header = stream.read(12)
        return len(header) == 12 and header[4:8] == b"ftyp"
    except OSError:
        return False


def persist(job_id: str) -> None:
    JOB_DIR.mkdir(parents=True, exist_ok=True)
    temporary = JOB_DIR / (job_id + ".json.tmp")
    final = JOB_DIR / (job_id + ".json")
    temporary.write_text(json.dumps(_jobs[job_id]), encoding="utf-8")
    temporary.replace(final)


def load_pipeline():
    global _pipeline
    with _pipeline_lock:
        if _pipeline is None:
            if not torch.cuda.is_available():
                raise RuntimeError("A CUDA GPU is required by the private video worker")
            MODEL_CACHE.mkdir(parents=True, exist_ok=True)
            pipe = CogVideoXPipeline.from_pretrained(
                MODEL_ID,
                torch_dtype=torch.float16,
                cache_dir=str(MODEL_CACHE),
                use_safetensors=True,
            )
            pipe.enable_model_cpu_offload()
            pipe.vae.enable_slicing()
            pipe.vae.enable_tiling()
            _pipeline = pipe
    return _pipeline


def render(job_id: str) -> None:
    with _jobs_lock:
        job = _jobs[job_id]
        job["status"] = "in_progress"
        job["progress"] = 0
        job["updated_at"] = int(time.time())
        persist(job_id)
    try:
        pipe = load_pipeline()
        job = _jobs[job_id]
        prompt = job["prompt"]
        ratio = job["aspect_ratio"]
        duration_seconds = {"6s": 6, "10s": 10, "15s": 15}.get(job.get("duration"), 6)
        target_frames = {6: FRAME_COUNT, 10: 82, 15: 123}[duration_seconds]
        segment_count = (target_frames + FRAME_COUNT - 1) // FRAME_COUNT
        
        output_fps = FPS if duration_seconds == 6 else target_frames / duration_seconds
        output = JOB_DIR / (job_id + ".mp4")
        JOB_DIR.mkdir(parents=True, exist_ok=True)
        written_frames = 0
        with imageio.get_writer(str(output), fps=output_fps, codec="libx264", quality=8, macro_block_size=16) as writer:
            for segment_index in range(segment_count):
                if segment_index == 0:
                    segment_prompt = prompt
                else:
                    segment_prompt = (
                        "Continue the same short film from the immediately preceding segment. "
                        "Preserve the same main subject, identity, clothing, visual style, location, "
                        "lighting, color palette and camera language. Show the next continuous action; "
                        "do not introduce a new protagonist or unrelated setting. Original creative brief: "
                        + prompt
                    )
                with _pipeline_lock:
                    result = pipe(
                        prompt=segment_prompt,
                        num_frames=FRAME_COUNT,
                        num_inference_steps=30,
                        guidance_scale=6.0,
                        generator=torch.Generator(device="cuda").manual_seed(
                            (int(job_id.replace("-", "")[:8], 16) + segment_index * 104729) % (2**31 - 1)
                        ),
                    )
                frames = result.frames[0]
                if len(frames) != FRAME_COUNT:
                    raise RuntimeError("Video model returned an unexpected frame count")
                for frame in frames:
                    if written_frames >= target_frames:
                        break
                    if not isinstance(frame, Image.Image):
                        frame = Image.fromarray(np.asarray(frame).astype("uint8"))
                    if ratio == "9:16":
                        width, height = frame.size
                        target_ratio = 9 / 16
                        current_ratio = width / height
                        if current_ratio > target_ratio:
                            crop_width = int(height * target_ratio)
                            left = (width - crop_width) // 2
                            frame = frame.crop((left, 0, left + crop_width, height))
                        else:
                            crop_height = int(width / target_ratio)
                            top = (height - crop_height) // 2
                            frame = frame.crop((0, top, width, top + crop_height))
                        frame = frame.resize((480, 848))
                    else:
                        frame = frame.resize((848, 480))
                    writer.append_data(np.asarray(frame.convert("RGB")))
                    written_frames += 1
                with _jobs_lock:
                    _jobs[job_id].update({
                        "segments_completed": segment_index + 1,
                        "segments_total": segment_count,
                        "progress": min(95, int((segment_index + 1) / segment_count * 90)),
                        "updated_at": int(time.time()),
                    })
                    persist(job_id)
                if written_frames >= target_frames:
                    break
        if written_frames != target_frames:
            raise RuntimeError("Video model did not produce the required output frame count")
        voiceover_status = "not_requested"
        voiceover_name = job.get("voiceover_file")
        if voiceover_name:
            voiceover_status = "failed"
            audio_path = JOB_DIR / voiceover_name
            muxed_output = JOB_DIR / (job_id + ".voice.mp4")
            try:
                completed = subprocess.run(
                    [
                        "ffmpeg", "-hide_banner", "-loglevel", "error", "-y",
                        "-i", str(output), "-i", str(audio_path),
                        "-map", "0:v:0", "-map", "1:a:0",
                        "-c:v", "copy", "-c:a", "aac", "-b:a", "128k",
                        "-af", "apad", "-t", str(duration_seconds), "-shortest",
                        "-movflags", "+faststart", str(muxed_output),
                    ],
                    capture_output=True,
                    timeout=180,
                    check=False,
                )
                if completed.returncode == 0 and valid_mp4_output(muxed_output):
                    os.replace(muxed_output, output)
                    voiceover_status = "attached"
            except (OSError, subprocess.TimeoutExpired):
                voiceover_status = "failed"
            finally:
                try:
                    audio_path.unlink(missing_ok=True)
                except OSError:
                    pass
                try:
                    muxed_output.unlink(missing_ok=True)
                except OSError:
                    pass
        size = output.stat().st_size
        if not valid_mp4_output(output):
            raise RuntimeError("Generated video is not a valid MP4 or exceeds the 50 MiB output limit")
        with _jobs_lock:
            _jobs[job_id].update({
                "status": "completed",
                "output": output.name,
                "bytes": size,
                "duration_seconds": duration_seconds,
                "frame_count": target_frames,
                "fps": output_fps,
                "voiceover_status": voiceover_status,
                "progress": 100,
                "updated_at": int(time.time()),
            })
            persist(job_id)
    except Exception as exc:
        voiceover_name = _jobs.get(job_id, {}).get("voiceover_file")
        if voiceover_name:
            try:
                (JOB_DIR / voiceover_name).unlink(missing_ok=True)
            except OSError:
                pass
        with _jobs_lock:
            _jobs[job_id].update({"status": "failed", "failure_code": "PRIVATE_VIDEO_GENERATION_FAILED", "error": str(exc)[:240], "voiceover_status": "failed" if voiceover_name else "not_requested", "updated_at": int(time.time())})
            persist(job_id)

def queue_worker() -> None:
    while True:
        job_id = _queue.get()
        try:
            render(job_id)
        finally:
            _queue.task_done()


def restore_jobs() -> None:
    JOB_DIR.mkdir(parents=True, exist_ok=True)
    for saved in JOB_DIR.glob("*.json"):
        try:
            job = json.loads(saved.read_text(encoding="utf-8"))
            job_id = str(uuid.UUID(str(job.get("id", ""))))
            if saved.name != job_id + ".json":
                continue
            if job.get("status") in {"queued", "in_progress"}:
                voiceover_name = job.get("voiceover_file")
                if voiceover_name:
                    try:
                        (JOB_DIR / voiceover_name).unlink(missing_ok=True)
                    except OSError:
                        pass
                job.update({"status": "failed", "failure_code": "VIDEO_WORKER_RESTARTED", "voiceover_status": "failed" if voiceover_name else "not_requested", "updated_at": int(time.time())})
                temporary = JOB_DIR / (job_id + ".json.tmp")
                temporary.write_text(json.dumps(job), encoding="utf-8")
                temporary.replace(saved)
            elif job.get("status") == "completed" and not valid_mp4_output(JOB_DIR / (job_id + ".mp4")):
                # Never report a completed job when its durable MP4 is missing or corrupt.
                job.update({"status": "failed", "failure_code": "VIDEO_OUTPUT_MISSING_OR_INVALID", "updated_at": int(time.time())})
                temporary = JOB_DIR / (job_id + ".json.tmp")
                temporary.write_text(json.dumps(job), encoding="utf-8")
                temporary.replace(saved)
            _jobs[job_id] = job
        except Exception:
            continue


restore_jobs()
threading.Thread(target=queue_worker, daemon=True, name="new-star-video-queue").start()


class VideoRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=MAX_PROMPT)
    aspect_ratio: str = Field(default="16:9", pattern="^(16:9|9:16)$")
    resolution: str = Field(default="480p", pattern="^480p$")
    duration: str = Field(default="15s", pattern="^(6s|10s|15s)$")
    voiceover_audio: Optional[str] = Field(default=None, max_length=28_000_000)
    voiceover_mime_type: Optional[str] = Field(default=None, max_length=40)


@app.on_event("startup")
def preload_video_model():
    # Load the large video weights before marking the worker ready. This avoids a model-download/load
    # cold start on the first creator request; generation itself still requires GPU inference time.
    load_pipeline()


@app.get("/health")
def health():
    loaded = _pipeline is not None
    cuda_ready = torch.cuda.is_available()
    return {"ok": loaded and cuda_ready, "ready": loaded and cuda_ready, "service": "new-star-private-video", "model_loaded": loaded, "cuda": cuda_ready, "queued": _queue.qsize(), "supported_durations": ["6s", "10s", "15s"], "resolution": "480p"}


@app.post("/v1/videos/generations", status_code=202)
def create_video(request: VideoRequest, authorization: Optional[str] = Header(default=None)):
    require_auth(authorization)
    if not torch.cuda.is_available():
        raise HTTPException(status_code=503, detail="A CUDA GPU is required by the private video worker")
    job_id = str(uuid.uuid4())
    JOB_DIR.mkdir(parents=True, exist_ok=True)
    voiceover_file = None
    if request.voiceover_audio:
        if request.voiceover_mime_type != "audio/wav" or len(request.voiceover_audio) < 100 or len(request.voiceover_audio) > 28_000_000:
            raise HTTPException(status_code=400, detail="Voice-over must be a valid WAV file within the size limit")
        try:
            audio_bytes = base64.b64decode(request.voiceover_audio, validate=True)
        except (binascii.Error, ValueError) as exc:
            raise HTTPException(status_code=400, detail="Voice-over audio is not valid base64") from exc
        if len(audio_bytes) < 44 or len(audio_bytes) > 20 * 1024 * 1024 or audio_bytes[:4] != b"RIFF" or audio_bytes[8:12] != b"WAVE":
            raise HTTPException(status_code=400, detail="Voice-over audio is not a valid WAV file")
        voiceover_file = job_id + ".voice.wav"
        (JOB_DIR / voiceover_file).write_bytes(audio_bytes)
    with _jobs_lock:
        _jobs[job_id] = {
            "id": job_id,
            "status": "queued",
            "prompt": request.prompt.strip(),
            "aspect_ratio": request.aspect_ratio,
            "resolution": request.resolution,
            "duration": request.duration,
            "segments_total": ({"6s": FRAME_COUNT, "10s": 82, "15s": 123}[request.duration] + FRAME_COUNT - 1) // FRAME_COUNT,
            "segments_completed": 0,
            "progress": 0,
            "voiceover_file": voiceover_file,
            "voiceover_status": "queued" if voiceover_file else "not_requested",
            "model": MODEL_ID,
            "created_at": int(time.time()),
            "updated_at": int(time.time()),
        }
        persist(job_id)
    try:
        _queue.put_nowait(job_id)
    except queue.Full:
        if voiceover_file:
            (JOB_DIR / voiceover_file).unlink(missing_ok=True)
        with _jobs_lock:
            _jobs[job_id].update({"status": "failed", "failure_code": "VIDEO_QUEUE_FULL", "updated_at": int(time.time())})
            persist(job_id)
        raise HTTPException(status_code=429, detail="Private video generation queue is full; try again later")
    return {"ok": True, "job_id": job_id, "status": "queued", "model": MODEL_ID, "voiceover_status": "queued" if voiceover_file else "not_requested"}


@app.get("/v1/videos/jobs/{job_id}")
def get_video_job(job_id: str, authorization: Optional[str] = Header(default=None)):
    require_auth(authorization)
    try:
        uuid.UUID(job_id)
    except ValueError:
        raise HTTPException(status_code=400, detail="Invalid video job ID")
    with _jobs_lock:
        job = _jobs.get(job_id)
        if job is None:
            saved = JOB_DIR / (job_id + ".json")
            if saved.exists():
                job = json.loads(saved.read_text(encoding="utf-8"))
                _jobs[job_id] = job
        if job is None:
            raise HTTPException(status_code=404, detail="Video job not found")
        return {key: value for key, value in job.items() if key not in {"prompt", "error", "voiceover_file"}}


@app.get("/v1/videos/jobs/{job_id}/output")
def get_video_output(job_id: str, authorization: Optional[str] = Header(default=None)):
    require_auth(authorization)
    try:
        uuid.UUID(job_id)
    except ValueError:
        raise HTTPException(status_code=400, detail="Invalid video job ID")
    with _jobs_lock:
        job = _jobs.get(job_id)
        if job is None:
            raise HTTPException(status_code=404, detail="Video job not found")
        if job.get("status") != "completed":
            raise HTTPException(status_code=409, detail="Video job is not completed")
        output = JOB_DIR / (job_id + ".mp4")
        if not output.is_file():
            raise HTTPException(status_code=404, detail="Video output file is missing")
    return FileResponse(output, media_type="video/mp4", filename="new-star-ai-video.mp4")
