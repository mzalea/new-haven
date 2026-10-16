#!/usr/bin/env python3
"""Validate development isolation without Docker daemon or private environment."""
import json
import os
from pathlib import Path
import subprocess
import tomllib

root = Path(__file__).resolve().parents[2]
env = dict(os.environ, RCON_PASSWORD="validation-placeholder")
config = json.loads(subprocess.check_output([
    "docker", "compose", "--project-name", "new-haven-dev", "--env-file", "/dev/null",
    "-f", str(root / "server/beta/compose.yml"),
    "-f", str(root / "server/dev/compose.yml"), "config", "--format", "json"], env=env, text=True))
service = config["services"]["minecraft"]
assert config["name"] == service["container_name"] == "new-haven-dev"
assert service["environment"]["MEMORY"] == "8G"
assert service["environment"]["ONLINE_MODE"] == "true"
ports = {int(p["published"]): p for p in service["ports"]}
assert set(ports) == {25567, 25577, 8102}
assert ports[25577]["host_ip"] == "127.0.0.1"
assert {p: ports[p]["target"] for p in ports} == {25567: 25565, 25577: 25575, 8102: 8100}
volumes = {v["target"]: v for v in service["volumes"]}
assert Path(volumes["/data"]["source"]) == root / ".dev/server/data"
for mod, entry in tomllib.loads((root / "mods/manifest.toml").read_text())["mods"].items():
    if entry["deploy_beta"]:
        mount = volumes[f"/data/mods/{mod}.jar"]
        assert Path(mount["source"]) == root / "mods" / mod / "build/libs" / entry["jar"]
        assert mount["read_only"]
print("Development Compose verified: isolated world, manifest jars, LAN ports, loopback RCON")
