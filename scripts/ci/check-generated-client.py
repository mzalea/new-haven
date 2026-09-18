#!/usr/bin/env python3
"""Join-test a generated pack via a temporary loopback-only artifact server.

No publication, account access, permanent beta restart or production connection.
The existing smoke harness owns its disposable Minecraft/Prism cleanup.
"""
import argparse
from functools import partial
import hashlib
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
import subprocess
import threading


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pack", type=Path, required=True)
    args = parser.parse_args()
    pack = args.pack.resolve()
    digest = hashlib.sha256((pack / "pack.toml").read_bytes()).hexdigest()
    server = ThreadingHTTPServer(("127.0.0.1", 0), partial(SimpleHTTPRequestHandler, directory=str(pack)))
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        env = {**os.environ, "NH_SMOKE_PACK_URL": f"http://127.0.0.1:{server.server_port}/pack.toml",
               "NH_EXPECTED_PACK_SHA256": digest}
        subprocess.run(["bash", str(Path(__file__).with_name("client-join-smoke.sh"))], env=env, check=True, timeout=1500)
        print(f"Generated client join verified: pack.toml sha256={digest}")
    finally:
        server.shutdown()
        server.server_close()
        thread.join()


if __name__ == "__main__":
    main()
