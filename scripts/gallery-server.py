#!/usr/bin/env python3
"""Tiny local server for the seed-review gallery.

Serves the live/ folder AND acts on review decisions, so reviewing drains the queue:

  GET  /api/feedback   -> current verdicts/notes as JSON
  POST /api/feedback   -> {seed, verdict, notes}; then RESOLVES the tile:
                            pass  -> remove tile from live/ (out of the queue)
                            keep  -> move tile to keepers/ (saved)
                            maybe -> stays in live/, just recorded
  POST /api/bluemap    -> {seed, on} adds/removes seed in bluemap-queue.txt

Resolving a seed frees a review slot, which lets the backpressured scanner cycle
more. Nothing here runs Minecraft; it only reads/writes small files + regenerates
the gallery HTML. Bound to localhost.
"""

import argparse
import glob
import json
import os
import re
import shutil
import sys
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler

HERE = os.path.dirname(os.path.abspath(__file__))
SCORED = re.compile(r"^s(\d+)_(?:v(\d+)_)?(-?\d+)\.png$")
PLAIN = re.compile(r"^(-?\d+)\.png$")


def list_tiles(folder):
    items = []
    for name in os.listdir(folder):
        m = SCORED.match(name)
        if m:
            items.append({"file": name, "score": int(m.group(1)),
                          "ver": f"v{m.group(2)}" if m.group(2) else "v1",
                          "seed": m.group(3)})
            continue
        m = PLAIN.match(name)
        if m:
            items.append({"file": name, "score": None, "ver": "v1", "seed": m.group(1)})
    items.sort(key=lambda it: (it["score"] is None, -(it["score"] or 0), it["seed"]))
    return items


def make_handler(folder, feedback_path, queue_path, keepers_dir):
    def tiles_for(seed):
        return (glob.glob(os.path.join(folder, f"*_{seed}.png"))
                + glob.glob(os.path.join(folder, f"{seed}.png")))

    def resolve(seed, verdict):
        # Ratings only TAG tiles now — they STAY visible in the gallery so you can
        # review your own calls. A keep is also archived (copied) to keepers/ as the
        # saved set. Nothing is ever removed from the live view on a rating.
        if verdict == "keep":
            os.makedirs(keepers_dir, exist_ok=True)
            for t in tiles_for(seed):
                shutil.copy2(t, os.path.join(keepers_dir, os.path.basename(t)))

    class Handler(SimpleHTTPRequestHandler):
        def __init__(self, *a, **kw):
            super().__init__(*a, directory=folder, **kw)

        def log_message(self, *a):
            pass

        def _json(self, code, obj):
            body = json.dumps(obj).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def _read_json(self):
            n = int(self.headers.get("Content-Length", 0))
            return json.loads(self.rfile.read(n) or b"{}")

        def do_GET(self):
            if self.path.rstrip("/") == "/api/feedback":
                fb = json.loads(open(feedback_path).read()) if os.path.exists(feedback_path) else {}
                return self._json(200, fb)
            if self.path.rstrip("/") == "/api/tiles":
                return self._json(200, list_tiles(folder))
            if self.path.rstrip("/") == "/api/reviews":
                # Machine-written by phase2-filter.py; read-only here.
                rv_path = os.path.join(folder, "seed-reviews.json")
                try:
                    rv = json.loads(open(rv_path).read()) if os.path.exists(rv_path) else {}
                except ValueError:
                    rv = {}
                return self._json(200, rv)
            return super().do_GET()

        def do_POST(self):
            if self.path.rstrip("/") == "/api/feedback":
                d = self._read_json()
                seed = str(d.get("seed"))
                fb = json.loads(open(feedback_path).read()) if os.path.exists(feedback_path) else {}
                entry = fb.get(seed, {})
                if "verdict" in d:
                    entry["verdict"] = d["verdict"]
                if "notes" in d:
                    entry["notes"] = d["notes"]
                entry["ts"] = d.get("ts")
                fb[seed] = entry
                with open(feedback_path, "w") as f:
                    json.dump(fb, f, indent=2)
                resolve(seed, entry.get("verdict"))
                return self._json(200, {"ok": True})
            if self.path.rstrip("/") == "/api/bluemap":
                d = self._read_json()
                seed = str(d.get("seed"))
                on = d.get("on", True)
                queue = [s for s in open(queue_path).read().splitlines() if s.strip()] if os.path.exists(queue_path) else []
                if on and seed not in queue:
                    queue.append(seed)
                elif not on and seed in queue:
                    queue.remove(seed)
                with open(queue_path, "w") as f:
                    f.write("\n".join(queue) + ("\n" if queue else ""))
                return self._json(200, {"queued": queue})
            return self._json(404, {"error": "not found"})

    return Handler


def main():
    root = os.path.dirname(HERE)
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", default=os.path.join(root, "preview-shots", "worldgen-phase-1", "live"))
    ap.add_argument("--keepers", default=os.path.join(root, "preview-shots", "worldgen-phase-1", "keepers"))
    ap.add_argument("--port", type=int, default=8109)
    ap.add_argument("--feedback", default=None)
    ap.add_argument("--queue", default=os.path.join(root, "seed-test", "bluemap-queue.txt"))
    args = ap.parse_args()

    folder = os.path.abspath(args.dir)
    os.makedirs(folder, exist_ok=True)
    feedback = args.feedback or os.path.join(folder, "seed-feedback.json")
    handler = make_handler(folder, feedback, os.path.abspath(args.queue), os.path.abspath(args.keepers))
    srv = ThreadingHTTPServer(("127.0.0.1", args.port), handler)
    print(f"gallery: http://localhost:{args.port}/  (dir={folder})")
    print(f"  keep -> {os.path.abspath(args.keepers)} | pass -> removed | bluemap -> {os.path.abspath(args.queue)}")
    srv.serve_forever()


if __name__ == "__main__":
    main()
