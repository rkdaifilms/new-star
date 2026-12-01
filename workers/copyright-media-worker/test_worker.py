import base64
import hashlib
import hmac
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from worker import CopyrightWorker, WorkerError, signed_headers, valid_download_url, valid_mux_download_url


class WorkerSecurityTests(unittest.TestCase):
    def test_edge_bridge_checks_attempt_for_heartbeat_identify_and_complete(self):
        source = (
            Path(__file__).resolve().parents[2]
            / "supabase" / "functions" / "copyright-media-worker" / "index.ts"
        ).read_text(encoding="utf-8")
        self.assertIn('p_attempt: attempt', source)
        self.assertIn('job.attempts !== attempt', source)
        self.assertIn('p_attempt: attempt,', source)
        self.assertIn('heartbeat_copyright_media_scan_job", { p_job_id: jobId, p_attempt: attempt }', source)

    def test_worker_sends_attempt_for_identify_heartbeat_and_failure(self):
        source = Path(__file__).with_name("worker.py").read_text(encoding="utf-8")
        self.assertIn('"attempt": job["attempt"]', source)
        self.assertIn('"action": "heartbeat", "job_id": job["job_id"], "attempt": job["attempt"]', source)
        self.assertIn('"action": "identify"', source)

    def test_exhausted_stale_scan_jobs_are_finalized_not_retried_forever(self):
        migration = (
            Path(__file__).resolve().parents[2]
            / "supabase" / "migrations"
            / "20261130017000_finalize_exhausted_copyright_scan_jobs.sql"
        ).read_text(encoding="utf-8").lower()
        self.assertIn("j.attempts >= 5", migration)
        self.assertIn("j.status in ('pending', 'inconclusive')", migration)
        self.assertIn("j.status = 'failed' and j.result->'terminal' is distinct from 'true'::jsonb", migration)
        self.assertIn("j.status = 'scanning' and j.updated_at < now() - interval '20 minutes'", migration)
        self.assertIn("set status = 'failed'", migration)
        self.assertIn("'automatic scan retry limit exhausted'", migration)
        self.assertIn("j.attempts < 5", migration)
        self.assertIn("to service_role", migration)

    def test_claim_attempt_migration_fences_stale_workers(self):
        migration = (
            Path(__file__).resolve().parents[2]
            / "supabase" / "migrations"
            / "20261130016000_bind_copyright_worker_to_claim_attempt.sql"
        ).read_text(encoding="utf-8").lower()
        self.assertIn("p_attempt integer", migration)
        self.assertIn("and attempts = p_attempt", migration)
        self.assertIn("v_job.attempts <> p_attempt", migration)
        self.assertIn("drop function if exists private.complete_copyright_media_scan_job", migration)

    def test_worker_requires_claim_attempt_before_processing(self):
        worker = object.__new__(CopyrightWorker)
        job = {"job_id": "job", "video_id": "video", "stream_video_id": "streamid"}
        with self.assertRaisesRegex(WorkerError, "valid claim attempt"):
            worker.process_job(job)

    def test_worker_rejects_boolean_as_claim_attempt(self):
        worker = object.__new__(CopyrightWorker)
        job = {"job_id": "job", "video_id": "video", "stream_video_id": "streamid", "attempt": True}
        with self.assertRaisesRegex(WorkerError, "valid claim attempt"):
            worker.process_job(job)

    def test_heartbeat_rpc_migration_exists_and_is_service_role_only(self):
        migration = (
            Path(__file__).resolve().parents[2]
            / "supabase" / "migrations"
            / "20261130015000_add_copyright_scan_heartbeat_rpc.sql"
        ).read_text(encoding="utf-8").lower()
        self.assertIn("function private.heartbeat_copyright_media_scan_job", migration)
        self.assertIn("and status = 'scanning'", migration)
        self.assertIn("revoke all", migration)
        self.assertIn("to service_role", migration)

    def test_signature_matches_bridge_contract(self):
        raw = b'{"action":"claim","limit":3}'
        headers = signed_headers(raw, "test-secret", now=1790000000)
        expected = hmac.new(b"test-secret", b"1790000000." + raw, hashlib.sha256).hexdigest()
        self.assertEqual(headers["x-newstar-timestamp"], "1790000000")
        self.assertEqual(headers["x-newstar-signature"], expected)

    def test_signature_is_over_exact_raw_body(self):
        first = signed_headers(b'{"a":1}', "secret", now=1790000000)
        second = signed_headers(b'{ "a": 1 }', "secret", now=1790000000)
        self.assertNotEqual(first["x-newstar-signature"], second["x-newstar-signature"])

    def test_cloudflare_download_url_allowlist(self):
        self.assertTrue(valid_download_url("https://customer-a.cloudflarestream.com/id/downloads/audio.m4a"))
        self.assertTrue(valid_download_url("https://videodelivery.net/id/downloads/audio.m4a"))
        self.assertFalse(valid_download_url("http://customer-a.cloudflarestream.com/file"))
        self.assertFalse(valid_download_url("https://evil.example/file"))
        self.assertFalse(valid_download_url("https://cloudflarestream.com.evil.example/file"))
        self.assertFalse(valid_download_url("https://user:pass@customer-a.cloudflarestream.com/file"))

    def test_mux_signed_audio_download_url_allowlist(self):
        self.assertTrue(valid_mux_download_url("https://stream.mux.com/playback/audio.m4a?token=abc"))
        self.assertTrue(valid_mux_download_url("https://cdn.mux.com/audio.m4a"))
        self.assertFalse(valid_mux_download_url("http://stream.mux.com/audio.m4a"))
        self.assertFalse(valid_mux_download_url("https://evil.example/audio.m4a"))
        self.assertFalse(valid_mux_download_url("https://stream.mux.com.evil.example/audio.m4a"))
        self.assertFalse(valid_mux_download_url("https://user:pass@stream.mux.com/audio.m4a"))

    def test_mux_audio_url_waits_for_rendition_and_uses_claim_identity(self):
        worker = object.__new__(CopyrightWorker)
        worker.download_wait_seconds = 5
        worker.poll_seconds = 1
        calls = []
        responses = iter([
            {"ok": True, "status": "preparing"},
            {"ok": True, "status": "ready", "audio_url": "https://stream.mux.com/playback/audio.m4a?token=abc"},
        ])
        def bridge(payload):
            calls.append(payload)
            return next(responses)
        worker.bridge = bridge
        job = {
            "job_id": "00000000-0000-0000-0000-000000000001",
            "video_id": "00000000-0000-0000-0000-000000000002",
            "stream_video_id": "muxAsset123",
            "attempt": 2,
        }
        with patch("worker.time.sleep", return_value=None):
            result = worker.mux_audio_download_url(job)
        self.assertTrue(result.startswith("https://stream.mux.com/"))
        self.assertEqual(len(calls), 2)
        self.assertEqual(calls[0]["action"], "prepare-mux-audio")
        self.assertEqual(calls[0]["stream_video_id"], "muxAsset123")
        self.assertEqual(calls[0]["attempt"], 2)

    def test_mux_audio_url_rejects_untrusted_bridge_url(self):
        worker = object.__new__(CopyrightWorker)
        worker.download_wait_seconds = 5
        worker.poll_seconds = 1
        worker.bridge = lambda payload: {
            "ok": True, "status": "ready", "audio_url": "https://evil.example/audio.m4a"
        }
        job = {
            "job_id": "00000000-0000-0000-0000-000000000001",
            "video_id": "00000000-0000-0000-0000-000000000002",
            "stream_video_id": "muxAsset123",
            "attempt": 2,
        }
        with self.assertRaisesRegex(WorkerError, "invalid signed audio rendition URL"):
            worker.mux_audio_download_url(job)

    def test_cloudflare_audio_download_uses_audio_endpoint_for_create_and_poll(self):
        class Response:
            def raise_for_status(self):
                pass

            def json(self):
                return {"success": True, "result": {"audio": {"status": "inprogress"}}}

        class Session:
            def __init__(self):
                self.calls = []

            def request(self, method, url, **kwargs):
                self.calls.append((method, url))
                return Response()

        worker = object.__new__(__import__("worker").CopyrightWorker)
        worker.account_id = "account"
        worker.stream_token = "token"
        worker.session = Session()
        worker.cloudflare("POST", "abcdefgh1234", audio_only=True)
        worker.cloudflare("GET", "abcdefgh1234", audio_only=True)
        self.assertTrue(worker.session.calls[0][1].endswith("/downloads/audio"))
        self.assertTrue(worker.session.calls[1][1].endswith("/downloads/audio"))

    def test_audio_download_rejects_redirect_chain_over_limit(self):
        class Response:
            status_code = 302
            headers = {"Location": "https://customer-a.cloudflarestream.com/next"}
            def close(self):
                pass

        class Session:
            def __init__(self):
                self.calls = 0
            def get(self, url, **kwargs):
                self.calls += 1
                return Response()

        worker = object.__new__(CopyrightWorker)
        worker.session = Session()
        with tempfile.TemporaryDirectory() as temp:
            target = Path(temp) / "audio.m4a"
            with self.assertRaisesRegex(WorkerError, "redirect limit"):
                worker.download_audio(
                    "https://customer-a.cloudflarestream.com/start", target
                )
        self.assertEqual(worker.session.calls, 4)
        self.assertFalse(target.exists())

    def test_short_video_uses_two_non_overlapping_three_second_samples(self):
        seconds, first, second = CopyrightWorker.sample_plan(10.0)
        self.assertEqual(seconds, 3)
        self.assertGreaterEqual(second, first + seconds + 0.5)

    def test_medium_video_uses_two_non_overlapping_six_second_samples(self):
        seconds, first, second = CopyrightWorker.sample_plan(20.0)
        self.assertEqual(seconds, 6)
        self.assertGreaterEqual(second, first + seconds + 0.5)

    def test_long_video_uses_two_non_overlapping_twelve_second_samples(self):
        seconds, first, second = CopyrightWorker.sample_plan(120.0)
        self.assertEqual(seconds, 12)
        self.assertGreaterEqual(second, first + seconds + 0.5)

    def test_audio_too_short_for_two_independent_samples_is_rejected(self):
        with self.assertRaisesRegex(WorkerError, "separate audio segments"):
            CopyrightWorker.sample_plan(6.0)

    def test_scan_stops_when_heartbeat_lease_is_lost(self):
        import threading
        failed = threading.Event()
        failed.set()
        with self.assertRaisesRegex(WorkerError, "lease heartbeat failed"):
            CopyrightWorker.ensure_claim_alive(failed)

    def test_scan_continues_when_heartbeat_is_healthy(self):
        import threading
        CopyrightWorker.ensure_claim_alive(threading.Event())

    def test_non_finite_audio_durations_are_rejected(self):
        for duration in (float("nan"), float("inf"), float("-inf")):
            with self.subTest(duration=duration):
                with self.assertRaisesRegex(WorkerError, "separate audio segments"):
                    CopyrightWorker.sample_plan(duration)

    def test_default_download_uses_default_endpoint(self):
        class Response:
            def raise_for_status(self):
                pass

            def json(self):
                return {"success": True, "result": {"default": {"status": "ready"}}}

        class Session:
            def __init__(self):
                self.calls = []

            def request(self, method, url, **kwargs):
                self.calls.append((method, url))
                return Response()

        worker = object.__new__(__import__("worker").CopyrightWorker)
        worker.account_id = "account"
        worker.stream_token = "token"
        worker.session = Session()
        worker.cloudflare("POST", "abcdefgh1234", audio_only=False)
        self.assertTrue(worker.session.calls[0][1].endswith("/downloads"))


if __name__ == "__main__":
    unittest.main()
