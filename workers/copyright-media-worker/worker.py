#!/usr/bin/env python3
"""New Star copyright media worker.

Runs only on trusted server infrastructure. Requires FFmpeg/ffprobe and server-side
Cloudflare + Supabase bridge credentials. Never exposes media URLs or credentials.
"""
from __future__ import annotations

import base64
import hashlib
import hmac
import json
import logging
import math
import os
import re
import subprocess
import tempfile
import time
import threading
from pathlib import Path
from typing import Any
from urllib.parse import urljoin, urlparse

import requests

LOG = logging.getLogger("newstar-copyright-worker")
API_ROOT = "https://api.cloudflare.com/client/v4"
MAX_AUDIO_DOWNLOAD = 1_000_000_000
SAMPLE_SECONDS = 12
HTTP_TIMEOUT = (10, 45)


class WorkerError(RuntimeError):
    pass


def required_env(name: str) -> str:
    value = os.getenv(name, "").strip()
    if not value:
        raise WorkerError(f"Missing required environment variable: {name}")
    return value


def signed_headers(raw: bytes, secret: str, now: int | None = None) -> dict[str, str]:
    timestamp = str(int(time.time()) if now is None else now)
    signature = hmac.new(secret.encode(), timestamp.encode() + b"." + raw, hashlib.sha256).hexdigest()
    return {"Content-Type": "application/json", "x-newstar-timestamp": timestamp,
            "x-newstar-signature": signature}


def valid_download_url(value: str) -> bool:
    try:
        parsed = urlparse(value)
        host = (parsed.hostname or "").lower()
        return parsed.scheme == "https" and (
            host.endswith(".cloudflarestream.com") or host == "videodelivery.net" or host.endswith(".videodelivery.net")
        ) and not parsed.username and not parsed.password
    except ValueError:
        return False


def valid_mux_download_url(value: str) -> bool:
    try:
        parsed = urlparse(value)
        host = (parsed.hostname or "").lower()
        return parsed.scheme == "https" and (
            host == "stream.mux.com" or host.endswith(".mux.com")
        ) and not parsed.username and not parsed.password
    except ValueError:
        return False


class CopyrightWorker:
    def __init__(self) -> None:
        self.supabase_url = required_env("SUPABASE_URL").rstrip("/")
        self.worker_secret = required_env("COPYRIGHT_MEDIA_WORKER_SECRET")
        # Mux jobs use signed Mux renditions via the Supabase bridge and do not
        # need Cloudflare credentials. Require these only if a Cloudflare job is claimed.
        self.account_id = os.getenv("CLOUDFLARE_ACCOUNT_ID", "").strip()
        self.stream_token = os.getenv("CLOUDFLARE_STREAM_TOKEN", "").strip()
        self.bridge_url = self.supabase_url + "/functions/v1/copyright-media-worker"
        self.session = requests.Session()
        self.session.headers.update({"User-Agent": "NewStar-Copyright-Worker/1.0"})
        self.poll_seconds = max(3, min(30, int(os.getenv("DOWNLOAD_POLL_SECONDS", "10"))))
        self.download_wait_seconds = max(60, min(1800, int(os.getenv("DOWNLOAD_WAIT_SECONDS", "900"))))
        self.max_video_jobs = max(1, min(3, int(os.getenv("WORKER_BATCH_SIZE", "1"))))

    def bridge(self, payload: dict[str, Any]) -> dict[str, Any]:
        raw = json.dumps(payload, separators=(",", ":"), ensure_ascii=True).encode()
        response = self.session.post(self.bridge_url, data=raw,
                                     headers=signed_headers(raw, self.worker_secret),
                                     timeout=HTTP_TIMEOUT)
        response.raise_for_status()
        data = response.json()
        if not isinstance(data, dict) or data.get("ok") is not True:
            raise WorkerError("Supabase copyright bridge rejected the worker request")
        return data

    def cloudflare(self, method: str, stream_id: str, audio_only: bool = False) -> dict[str, Any]:
        if not self.account_id or not self.stream_token:
            raise WorkerError("Cloudflare copyright scanning credentials are not configured")
        if not re.fullmatch(r"[A-Za-z0-9_-]{8,128}", stream_id):
            raise WorkerError("Invalid Cloudflare Stream media identifier")
        suffix = "/downloads/audio" if audio_only else "/downloads"
        url = f"{API_ROOT}/accounts/{self.account_id}/stream/{stream_id}{suffix}"
        response = self.session.request(method, url,
            headers={"Authorization": f"Bearer {self.stream_token}"},
            timeout=HTTP_TIMEOUT)
        response.raise_for_status()
        data = response.json()
        if data.get("success") is not True:
            raise WorkerError("Cloudflare Stream download API returned an error")
        return data.get("result") or {}

    def audio_download_url(self, stream_id: str) -> str:
        result = self.cloudflare("POST", stream_id, audio_only=True)
        audio = result.get("audio") or {}
        deadline = time.monotonic() + self.download_wait_seconds
        while audio.get("status") == "inprogress" and time.monotonic() < deadline:
            time.sleep(self.poll_seconds)
            result = self.cloudflare("GET", stream_id, audio_only=True)
            audio = result.get("audio") or {}
        if audio.get("status") != "ready":
            raise WorkerError("Cloudflare audio download is not ready")
        url = audio.get("url")
        if not isinstance(url, str) or not valid_download_url(url):
            raise WorkerError("Cloudflare returned an invalid audio download URL")
        return url

    def download_audio(self, url: str, target: Path, validator=valid_download_url) -> None:
        current = url
        response = None
        for _ in range(4):
            if not validator(current):
                raise WorkerError("Audio download URL or redirect target is not allowed")
            response = self.session.get(current, stream=True, timeout=(15, 90), allow_redirects=False)
            if response.status_code in (301, 302, 303, 307, 308):
                location = response.headers.get("Location")
                response.close()
                if not location:
                    raise WorkerError("Cloudflare audio redirect omitted its target")
                current = urljoin(current, location)
                continue
            break
        if response is None:
            raise WorkerError("Cloudflare audio download did not return a response")
        if response.status_code in (301, 302, 303, 307, 308):
            raise WorkerError("Cloudflare audio download exceeded the redirect limit")
        with response:
            response.raise_for_status()
            length = int(response.headers.get("Content-Length", "0") or 0)
            if length > MAX_AUDIO_DOWNLOAD:
                raise WorkerError("Cloudflare audio download exceeds the configured size limit")
            total = 0
            with target.open("wb") as output:
                for chunk in response.iter_content(chunk_size=1024 * 1024):
                    if not chunk:
                        continue
                    total += len(chunk)
                    if total > MAX_AUDIO_DOWNLOAD:
                        raise WorkerError("Cloudflare audio download exceeded the configured size limit")
                    output.write(chunk)
        if total < 16_000:
            raise WorkerError("Cloudflare audio download is empty or too small")

    @staticmethod
    def duration(path: Path) -> float:
        result = subprocess.run(
            ["ffprobe", "-v", "error", "-show_entries", "format=duration",
             "-of", "default=noprint_wrappers=1:nokey=1", str(path)],
            check=True, capture_output=True, text=True, timeout=30,
        )
        try:
            duration = float(result.stdout.strip())
        except ValueError as exc:
            raise WorkerError("FFprobe could not read audio duration") from exc
        if not math.isfinite(duration) or duration <= 6.5:
            raise WorkerError("Audio duration is invalid or too short for two independent samples")
        if duration > 10_800:
            raise WorkerError("Audio duration exceeds the three-hour upload limit")
        return duration

    @staticmethod
    def sample_plan(duration: float) -> tuple[int, float, float]:
        if not math.isfinite(duration) or duration <= 6.5:
            raise WorkerError("Could not select two separate audio segments")
        # ACRCloud accepts clips up to 12 seconds; use shorter independent
        # clips for Shorts so the two samples never overlap.
        sample_seconds = 12 if duration > 24.5 else 6 if duration > 12.5 else 3
        first_start = 0.0
        second_start = max(sample_seconds + 0.5, duration * 0.55)
        if second_start + sample_seconds > duration:
            second_start = duration - sample_seconds
        if second_start < first_start + sample_seconds + 0.5:
            raise WorkerError("Could not select two separate audio segments")
        return sample_seconds, first_start, second_start

    @staticmethod
    def extract_sample(source: Path, target: Path, start: float, seconds: int) -> bytes:
        subprocess.run(
            ["ffmpeg", "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
             "-ss", f"{start:.3f}", "-i", str(source), "-t", str(seconds),
             "-vn", "-ac", "1", "-ar", "16000", "-c:a", "libmp3lame", "-b:a", "96k",
             str(target)],
            check=True, capture_output=True, timeout=90,
        )
        data = target.read_bytes()
        if not 16_000 <= len(data) <= 1_000_000:
            raise WorkerError("Extracted audio sample is outside ACRCloud size limits")
        return data

    def mux_audio_download_url(self, job: dict[str, Any]) -> str:
        deadline = time.monotonic() + self.download_wait_seconds
        while time.monotonic() < deadline:
            result = self.bridge({
                "action": "prepare-mux-audio",
                "job_id": job["job_id"],
                "video_id": job["video_id"],
                "stream_video_id": job["stream_video_id"],
                "attempt": job["attempt"],
            })
            status = result.get("status")
            if status == "ready":
                url = result.get("audio_url")
                if not isinstance(url, str) or not valid_mux_download_url(url):
                    raise WorkerError("Mux returned an invalid signed audio rendition URL")
                return url
            if status in ("failed", "errored"):
                raise WorkerError("Mux audio rendition could not be prepared")
            time.sleep(self.poll_seconds)
        raise WorkerError("Mux audio-only rendition did not become ready before the scan deadline")

    def identify(self, job: dict[str, Any], samples: list[bytes]) -> dict[str, Any]:
        if len(samples) != 2:
            raise WorkerError("Exactly two audio samples are required")
        return self.bridge({
            "action": "identify",
            "job_id": job["job_id"],
            "video_id": job["video_id"],
            "stream_video_id": job["stream_video_id"],
            "attempt": job["attempt"],
            "samples": [base64.b64encode(sample).decode("ascii") for sample in samples],
        })

    def fail_job(self, job: dict[str, Any], reason: str) -> None:
        try:
            self.bridge({
                "action": "complete",
                "job_id": job["job_id"],
                "video_id": job["video_id"],
                "stream_video_id": job["stream_video_id"],
                "attempt": job["attempt"],
                "provider_event_id": "worker-failed-" + hashlib.sha256(
                    (str(job["job_id"]) + str(time.time_ns())).encode()
                ).hexdigest()[:32],
                "status": "failed",
                "result": {"provider": "media-worker", "error": reason[:240]},
            })
        except Exception:
            LOG.exception("Could not persist worker failure for job %s", job.get("job_id"))

    @staticmethod
    def ensure_claim_alive(heartbeat_failed: threading.Event) -> None:
        if heartbeat_failed.is_set():
            raise WorkerError("Copyright job lease heartbeat failed; stopping this scan")

    def process_job(self, job: dict[str, Any]) -> bool:
        required = ("job_id", "video_id", "stream_video_id")
        if any(not isinstance(job.get(key), str) or not job[key] for key in required):
            raise WorkerError("Claimed job is missing media identity fields")
        if not isinstance(job.get("attempt"), int) or isinstance(job.get("attempt"), bool) or job["attempt"] < 1:
            raise WorkerError("Claimed job is missing a valid claim attempt")

        heartbeat_stop = threading.Event()
        heartbeat_failed = threading.Event()
        def keep_claim_alive() -> None:
            while not heartbeat_stop.wait(240):
                try:
                    self.bridge({"action": "heartbeat", "job_id": job["job_id"], "attempt": job["attempt"]})
                except Exception:
                    heartbeat_failed.set()
                    LOG.exception("Copyright job heartbeat failed for %s", job["job_id"])
                    return

        heartbeat_thread = threading.Thread(target=keep_claim_alive, daemon=True)
        heartbeat_thread.start()
        try:
            with tempfile.TemporaryDirectory(prefix="newstar-copyright-") as temp:
                root = Path(temp)
                source = root / "source.m4a"
                sample_a = root / "sample-a.mp3"
                sample_b = root / "sample-b.mp3"
                media_provider = job.get("media_provider", "cloudflare")
                if media_provider == "cloudflare":
                    download_url = self.audio_download_url(job["stream_video_id"])
                    validator = valid_download_url
                elif media_provider == "mux":
                    download_url = self.mux_audio_download_url(job)
                    validator = valid_mux_download_url
                else:
                    raise WorkerError("Claimed copyright job has an unsupported media provider")
                self.ensure_claim_alive(heartbeat_failed)
                self.download_audio(download_url, source, validator=validator)
                self.ensure_claim_alive(heartbeat_failed)
                duration = self.duration(source)
                sample_seconds, first_start, second_start = self.sample_plan(duration)
                samples = [
                    self.extract_sample(source, sample_a, first_start, sample_seconds),
                    self.extract_sample(source, sample_b, second_start, sample_seconds),
                ]
                self.ensure_claim_alive(heartbeat_failed)
                result = self.identify(job, samples)
                status = result.get("status")
                if status not in ("passed", "match_found", "inconclusive"):
                    raise WorkerError("ACRCloud returned no final scan status")
                LOG.info("Job %s completed with status %s", job["job_id"], status)
                return True
        finally:
            heartbeat_stop.set()
            heartbeat_thread.join(timeout=2)

    def run_once(self) -> int:
        claimed = self.bridge({"action": "claim", "limit": self.max_video_jobs})
        jobs = claimed.get("jobs") or []
        if not isinstance(jobs, list):
            raise WorkerError("Supabase returned an invalid claim batch")
        processed = 0
        for job in jobs:
            if not isinstance(job, dict):
                continue
            try:
                self.process_job(job)
            except Exception as exc:
                LOG.exception("Copyright scan failed for job %s", job.get("job_id"))
                self.fail_job(job, str(exc))
            processed += 1
        return processed


def main() -> None:
    logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"),
                        format="%(asctime)s %(levelname)s %(name)s %(message)s")
    worker = CopyrightWorker()
    interval = max(10, min(300, int(os.getenv("WORKER_POLL_SECONDS", "30"))))
    idle_exit = max(30, min(900, int(os.getenv("WORKER_IDLE_EXIT_SECONDS", "180"))))
    last_activity = time.monotonic()
    LOG.info("New Star copyright worker started; batch size=%s", worker.max_video_jobs)
    while True:
        try:
            count = worker.run_once()
            if count:
                last_activity = time.monotonic()
                LOG.info("Claimed and processed %s copyright jobs", count)
            elif time.monotonic() - last_activity >= idle_exit:
                LOG.info("Copyright queue idle for %s seconds; worker exiting cleanly", idle_exit)
                return
        except Exception:
            LOG.exception("Copyright worker poll failed")
        time.sleep(interval)


if __name__ == "__main__":
    main()
