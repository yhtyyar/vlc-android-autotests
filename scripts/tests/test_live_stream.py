"""Unit tests of scripts/live_stream.py. Run: python3 -m unittest discover -s scripts/tests"""
import pathlib
import sys
import threading
import time
import unittest
import urllib.request
from unittest import mock

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
import live_stream  # noqa: E402

DATA = bytes(range(256)) * 4  # 1024 bytes
KBPS = 16  # 2000 bytes per second


class LiveStreamTest(unittest.TestCase):
    def setUp(self):
        patches = [
            mock.patch.object(live_stream, "BURST_SECONDS", 1),
            mock.patch.object(live_stream.LiveStreamHandler, "log_message", lambda *_: None),
        ]
        for patch in patches:
            patch.start()
            self.addCleanup(patch.stop)
        self.server = live_stream.make_server(DATA, KBPS, port=0)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        self.stream = urllib.request.urlopen(f"http://127.0.0.1:{self.server.server_port}/live.mp3", timeout=5)
        self.addCleanup(self.stream.close)

    def test_the_file_is_repeated_without_a_gap(self):
        self.assertEqual(self.stream.read(2000), (DATA * 2)[:2000])

    def test_after_the_burst_the_stream_is_no_faster_than_playback(self):
        self.stream.read(2000)
        started = time.monotonic()
        self.stream.read(1000)
        self.assertGreater(time.monotonic() - started, 0.3)

    def test_the_stream_has_no_length(self):
        self.assertIsNone(self.stream.headers["Content-Length"])


class EmptyFileTest(unittest.TestCase):
    def test_an_empty_file_is_refused(self):
        with self.assertRaises(ValueError):
            live_stream.make_server(b"", KBPS, port=0)


if __name__ == "__main__":
    unittest.main()
