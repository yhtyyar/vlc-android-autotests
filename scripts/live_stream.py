#!/usr/bin/env python3
"""A live audio stream for the network tests: an MP3 file sent in a loop at the speed it is played.

A file served the usual way would be in the player's buffer within a second, and pulling the network would change
nothing. A live stream has no future to buffer, like a radio station or an IPTV channel, so losing the network is heard
within seconds.

Usage: scripts/live_stream.py <file.mp3> [--kbps 64] [--port 8089]
The emulator reaches the host as 10.0.2.2: http://10.0.2.2:8089/live.mp3
"""
import argparse
import http.server
import pathlib
import time

BURST_SECONDS = 10  # sent at once, so that the player can recognise the format and start
CHUNK_SECONDS = 0.25


class LiveStreamHandler(http.server.BaseHTTPRequestHandler):
    data = b""
    bytes_per_second = 0

    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Type", "audio/mpeg")
        self.end_headers()  # no Content-Length: the stream has no end
        started = time.monotonic()
        sent = 0
        try:
            while True:
                due = int((time.monotonic() - started + BURST_SECONDS) * self.bytes_per_second)
                while sent < due:
                    offset = sent % len(self.data)
                    sent += self.wfile.write(self.data[offset:offset + min(due - sent, 65536)])
                time.sleep(CHUNK_SECONDS)
        except (ConnectionError, TimeoutError):
            pass  # the listener is gone, which is what the test does to it

    def log_message(self, format, *args):
        print(f"{self.log_date_time_string()} {self.client_address[0]} {format % args}", flush=True)


def make_server(data: bytes, kbps: int, port: int) -> http.server.ThreadingHTTPServer:
    if not data:
        raise ValueError("nothing to stream: the file is empty")
    handler = type("Handler", (LiveStreamHandler,), {"data": data, "bytes_per_second": kbps * 1000 // 8})
    server = http.server.ThreadingHTTPServer(("127.0.0.1", port), handler)
    server.daemon_threads = True
    return server


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("file", type=pathlib.Path)
    parser.add_argument("--kbps", type=int, default=64, help="bitrate of the file (scripts/gen_media.sh makes 64)")
    parser.add_argument("--port", type=int, default=8089)
    args = parser.parse_args()
    server = make_server(args.file.read_bytes(), args.kbps, args.port)
    print(f"streaming {args.file} at {args.kbps} kbit/s on port {server.server_port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
