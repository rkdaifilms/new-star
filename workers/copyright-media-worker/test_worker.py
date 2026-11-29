import base64
import hashlib
import hmac
import unittest
from unittest.mock import patch

from worker import signed_headers, valid_download_url


class WorkerSecurityTests(unittest.TestCase):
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


if __name__ == "__main__":
    unittest.main()
