#!/usr/bin/env python3
"""Mock BeamDeck hub used by tools/ui_smoke.py.

It serves the real web/tv.html over HTTP (with Range support for the demo
video) and speaks the BeamDeck WebSocket protocol with a scripted scenario:
pairing -> playback -> screen mirroring -> pointer movement.
"""

from __future__ import annotations

import argparse
import asyncio
import io
import json
import subprocess
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from PIL import Image, ImageDraw
from websockets.asyncio.server import serve

ROOT = Path(__file__).resolve().parent.parent
WEB_DIR = ROOT / "web"
CACHE = Path(__file__).resolve().parent / ".cache"
CACHE.mkdir(exist_ok=True)
DEMO = CACHE / "demo.webm"


def ensure_demo_video() -> None:
    if DEMO.exists():
        return
    subprocess.run(
        [
            "ffmpeg", "-y", "-loglevel", "error",
            "-f", "lavfi", "-i", "testsrc2=duration=40:size=1280x720:rate=25",
            "-c:v", "libvpx", "-b:v", "900k", "-pix_fmt", "yuv420p",
            str(DEMO),
        ],
        check=True,
    )


def mirror_frame(index: int) -> bytes:
    width, height = 960, 540
    image = Image.new("RGB", (width, height), (11, 18, 32))
    draw = ImageDraw.Draw(image)
    for y in range(height):
        shade = int(18 + 26 * (y / height))
        draw.line([(0, y), (width, y)], fill=(shade, shade + 6, shade + 18))
    draw.rounded_rectangle([40, 40, width - 40, height - 40], radius=28, outline=(56, 189, 248), width=4)
    draw.text((80, 90), "BeamDeck screen mirror", fill=(226, 232, 240))
    draw.text((80, 130), f"frame {index:03d}", fill=(148, 163, 184))
    x = 120 + (index * 18) % (width - 240)
    draw.ellipse([x, 300, x + 90, 390], fill=(56, 189, 248))
    buffer = io.BytesIO()
    image.save(buffer, format="JPEG", quality=70)
    return b"\xb1" + buffer.getvalue()


class Handler(BaseHTTPRequestHandler):
    server_version = "MockBeamDeck/1.0"

    def log_message(self, *args) -> None:  # silence request logging
        pass

    def do_GET(self) -> None:  # noqa: N802
        path = self.path.split("?")[0]
        if path == "/api/info":
            self._json({"name": "Mock Phone", "hubId": "mock", "protocol": 1, "port": self.server.server_port})
            return
        if path in ("/tv", "/tv.html", "/"):
            self._file(WEB_DIR / "tv.html", "text/html; charset=utf-8")
            return
        if path == "/demo.webm":
            self._file(DEMO, "video/webm", ranges=True)
            return
        self.send_response(404)
        self.end_headers()

    def _json(self, payload: dict) -> None:
        body = json.dumps(payload).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _file(self, path: Path, mime: str, ranges: bool = False) -> None:
        if not path.exists():
            self.send_response(404)
            self.end_headers()
            return
        data = path.read_bytes()
        start, end = 0, len(data) - 1
        status = 200
        header = self.headers.get("Range")
        if ranges and header and header.startswith("bytes="):
            spec = header[6:].split(",")[0]
            first, _, last = spec.partition("-")
            if first:
                start = int(first)
                end = int(last) if last else end
            elif last:
                start = max(0, len(data) - int(last))
            status = 206
        chunk = data[start : end + 1]
        self.send_response(status)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(chunk)))
        self.send_header("Accept-Ranges", "bytes")
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{len(data)}")
        self.end_headers()
        self.wfile.write(chunk)


class Hub:
    def __init__(self, pin: str) -> None:
        self.pin = pin
        self.token = "mock-token"

    async def handler(self, websocket) -> None:
        raw = await websocket.recv()
        hello = json.loads(raw)
        if hello.get("pin") != self.pin and hello.get("token") != self.token:
            await websocket.send(json.dumps({"type": "rejected", "message": "رمز الاقتران غير صحيح"}))
            await websocket.close()
            return

        await websocket.send(
            json.dumps(
                {
                    "type": "welcome",
                    "protocol": 1,
                    "token": self.token,
                    "deviceId": hello.get("deviceId", "web"),
                    "hubName": "Mock Phone",
                    "hubId": "mock",
                    "port": 8765,
                    "files": [],
                }
            )
        )
        print("paired with", hello.get("name"), flush=True)

        reader = asyncio.create_task(self._read_states(websocket))
        try:
            await asyncio.sleep(2)
            await websocket.send(
                json.dumps(
                    {
                        "type": "play",
                        "url": f"http://127.0.0.1:{HTTP_PORT}/demo.webm",
                        "title": "عرض تجريبي — بث مباشر",
                        "mime": "video/webm",
                        "kind": "video",
                    }
                )
            )
            print("sent play", flush=True)

            await asyncio.sleep(7)
            await websocket.send(json.dumps({"type": "mirror_start", "width": 960, "height": 540, "fps": 12}))
            for index in range(60):
                await websocket.send(mirror_frame(index))
                await asyncio.sleep(0.1)
            await websocket.send(json.dumps({"type": "mirror_stop"}))
            print("mirror frames sent", flush=True)

            await asyncio.sleep(1)
            await websocket.send(json.dumps({"type": "mouse", "action": "show"}))
            for _ in range(24):
                await websocket.send(json.dumps({"type": "mouse", "action": "move", "dx": 14, "dy": 10}))
                await asyncio.sleep(0.05)
            await websocket.send(json.dumps({"type": "toast", "text": "تحكّم من الهاتف يعمل"}))
            await asyncio.sleep(30)
        finally:
            reader.cancel()

    async def _read_states(self, websocket) -> None:
        async for message in websocket:
            try:
                payload = json.loads(message)
            except json.JSONDecodeError:
                continue
            if payload.get("type") == "state":
                print("state:", payload.get("title"), payload.get("positionMs"), flush=True)


HTTP_PORT = 8765
WS_PORT = 8766


def main() -> None:
    global HTTP_PORT, WS_PORT
    parser = argparse.ArgumentParser()
    parser.add_argument("--pin", default="418302")
    parser.add_argument("--http-port", type=int, default=HTTP_PORT)
    parser.add_argument("--ws-port", type=int, default=WS_PORT)
    args = parser.parse_args()

    HTTP_PORT, WS_PORT = args.http_port, args.ws_port

    ensure_demo_video()

    server = ThreadingHTTPServer(("127.0.0.1", HTTP_PORT), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    print(f"http on http://127.0.0.1:{HTTP_PORT}/tv?hub=ws://127.0.0.1:{WS_PORT}", flush=True)

    hub = Hub(args.pin)

    async def run() -> None:
        async with serve(hub.handler, "127.0.0.1", WS_PORT):
            print(f"ws on ws://127.0.0.1:{WS_PORT}", flush=True)
            await asyncio.Future()

    try:
        asyncio.run(run())
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
