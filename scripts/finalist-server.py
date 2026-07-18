#!/usr/bin/env python3
"""Local-only server for the finalist seed dashboard.

Serves archive/preview-shots/worldgen-phase-1 and accepts one tiny write endpoint so the
browser can persist center locks beside finalists/index.html.
"""

import argparse
import json
import os
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler


def make_handler(root):
    finalists = os.path.join(root, "finalists")
    locks_path = os.path.join(finalists, "seed-center-locks.json")
    markers_path = os.path.join(finalists, "climate-424", "markers-424.json")

    class Handler(SimpleHTTPRequestHandler):
        def __init__(self, *args, **kwargs):
            super().__init__(*args, directory=root, **kwargs)

        def log_message(self, *args):
            pass

        def _json(self, code, obj):
            body = json.dumps(obj, indent=2).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def _read_json(self):
            length = int(self.headers.get("Content-Length", 0))
            return json.loads(self.rfile.read(length) or b"{}")

        def do_GET(self):
            if self.path.rstrip("/") == "/api/locks":
                if os.path.exists(locks_path):
                    with open(locks_path) as f:
                        return self._json(200, json.load(f))
                return self._json(200, {})
            if self.path.rstrip("/") == "/api/markers":
                if os.path.exists(markers_path):
                    with open(markers_path) as f:
                        return self._json(200, json.load(f))
                return self._json(200, {"markers": []})
            return super().do_GET()

        def _write_json_file(self, path, data):
            os.makedirs(os.path.dirname(path), exist_ok=True)
            tmp = path + ".tmp"
            with open(tmp, "w") as f:
                json.dump(data, f, indent=2)
                f.write("\n")
            os.replace(tmp, path)

        def do_POST(self):
            route = self.path.rstrip("/")
            if route == "/api/locks":
                data = self._read_json()
                if not isinstance(data, dict) or "locks" not in data:
                    return self._json(400, {"error": "expected locks payload"})
                self._write_json_file(locks_path, data)
                return self._json(200, {"ok": True, "path": locks_path})
            if route == "/api/markers":
                data = self._read_json()
                if not isinstance(data, dict) or "markers" not in data:
                    return self._json(400, {"error": "expected markers payload"})
                self._write_json_file(markers_path, data)
                return self._json(200, {"ok": True, "path": markers_path})
            return self._json(404, {"error": "not found"})

    return Handler


def main():
    repo = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    default_root = os.path.join(repo, "preview-shots", "worldgen-phase-1")
    parser = argparse.ArgumentParser()
    parser.add_argument("--dir", default=default_root)
    parser.add_argument("--port", type=int, default=8109)
    args = parser.parse_args()

    root = os.path.abspath(args.dir)
    server = ThreadingHTTPServer(("127.0.0.1", args.port), make_handler(root))
    print(f"finalists: http://127.0.0.1:{args.port}/finalists/index.html  (dir={root})")
    print(f"locks: {os.path.join(root, 'finalists', 'seed-center-locks.json')}")
    server.serve_forever()


if __name__ == "__main__":
    main()
