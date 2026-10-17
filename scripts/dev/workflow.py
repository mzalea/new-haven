#!/usr/bin/env python3
"""Checkout-relative development commands; never operate on shared beta or prod."""
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import tomllib

ROOT = Path(__file__).resolve().parents[2]
APPS = ("apps/pipeline-dashboard", "server/discord-bot")
MODS = tomllib.loads((ROOT / "mods/manifest.toml").read_text())["mods"]
PORTS = (25567, 25577, 8102)


def run(*args, cwd=ROOT, capture=False, env=None):
    return subprocess.run(args, cwd=cwd, env=env, check=True, text=True,
                          stdout=subprocess.PIPE if capture else None).stdout


def require(*commands):
    missing = [c for c in commands if not shutil.which(c)]
    if missing:
        raise RuntimeError("Missing tools: " + ", ".join(missing) +
                           ". Run mise install; install native tools with your package manager.")


def ports_free():
    for port in PORTS:
        with socket.socket() as sock:
            try:
                sock.bind(("0.0.0.0", port))
            except OSError as exc:
                raise RuntimeError(f"Port {port} unavailable: {exc}. Stop its owner before server:up.") from exc


def docker():
    require("docker")
    run("docker", "compose", "version")
    try:
        run("docker", "info", "--format", "{{.ServerVersion}}", capture=True)
    except subprocess.CalledProcessError as exc:
        raise RuntimeError("Docker unavailable: start Docker and grant this user socket access (re-login after group changes).") from exc


def compose(*args, capture=False):
    # Shell credentials must not override the private development password.
    environment = dict(os.environ)
    environment.pop("RCON_PASSWORD", None)
    return run("docker", "compose", "--project-name", "new-haven-dev",
               "--env-file", str(ROOT / ".dev/server/local.env"),
               "-f", str(ROOT / "server/beta/compose.yml"),
               "-f", str(ROOT / "server/dev/compose.yml"), *args, capture=capture, env=environment)


def build(mod, test=False):
    if mod not in MODS:
        raise RuntimeError("Unknown mod; choose: " + ", ".join(MODS))
    entry = MODS[mod]
    if entry["prebuilt"]:
        if not (ROOT / "mods" / mod / "build/libs" / entry["jar"]).is_file():
            raise RuntimeError(f"Missing tracked prebuilt jar for {mod}; restore it from git.")
        run(sys.executable, "verify.py", cwd=ROOT / "mods" / mod)
        return
    require("java")
    if mod == "newhaven-core" and os.environ.get("NH_GOODDOG_READY") != "1":
        build("gooddog")
    run("bash", "./gradlew", "build", cwd=ROOT / "mods" / mod)
    if test and entry["gametest"]:
        run("bash", "./gradlew", "runGameTestServer", cwd=ROOT / "mods" / mod)
        if mod == "newhaven-core":
            run("bash", "./gradlew", "runGeneratorTestServer", "-PgeneratorTests", cwd=ROOT / "mods" / mod)


def mounts(config):
    service = config["services"]["minecraft"]
    for volume in service["volumes"]:
        if volume["type"] != "bind":
            continue
        path = Path(volume["source"])
        if not path.exists():
            raise RuntimeError(f"Missing mount: {path}. Build required jars or restore tracked pack assets.")
        if path.suffix == ".jar" and not path.is_file():
            raise RuntimeError(f"Jar mount is not a file: {path}")
    data = next(v["source"] for v in service["volumes"] if v["target"] == "/data")
    if Path(data).resolve() != ROOT / ".dev/server/data":
        raise RuntimeError("Development data mount escaped isolated world directory")


def main():
    os.chdir(ROOT)
    command, *args = sys.argv[1:]
    if command == "setup":
        require("npm", "python3", "make", "g++")
        run(sys.executable, "-m", "venv", str(ROOT / ".dev/venv"))
        run(str(ROOT / ".dev/venv/bin/python"), "-m", "pip", "install", "-r", "scripts/dev/requirements.txt")
        for app in APPS:
            run("npm", "ci", cwd=ROOT / app)
    elif command == "doctor":
        failures = []
        checks = [("tools/native compilation", lambda: require("java", "node", "npm", "python3", "make", "g++", "git", "bash")),
                  ("Docker", docker), ("LAN ports", ports_free),
                  ("checkout paths", lambda: [p.stat() for p in (ROOT / "mods/manifest.toml", ROOT / "server/beta/compose.yml")])]
        for label, check in checks:
            try:
                check()
                print(f"OK: {label}")
            except (RuntimeError, OSError, subprocess.CalledProcessError) as exc:
                failures.append(f"{label}: {exc}")
        print(f"Checkout: {ROOT}; isolated world: {ROOT / '.dev/server/data'}")
        if failures:
            raise RuntimeError("\n".join(failures))
    elif command in ("check", "check-repository"):
        vpython = ROOT / ".dev/venv/bin/python"
        if not vpython.exists():
            raise RuntimeError("Python test environment missing; run mise run setup.")
        for script, arguments in (("scripts/ci/mod-manifest.py", ["verify"]),
                                  ("scripts/ci/validate-datapacks.py", []),
                                  ("mods/newhaven-trees/verify.py", []),
                                  ("scripts/ci/check-compose-mirror.py", []),
                                  ("scripts/dev/verify-compose.py", []),
                                  ("scripts/gen-modlists.py", ["--check"])):
            run(sys.executable, script, *arguments)
        run(str(vpython), "-m", "unittest", "discover", "-s", "scripts/tests", "-p", "test_*.py")
        for app in (APPS if command == "check" else ()):
            for task in ("typecheck", "test", "build"):
                run("npm", "run", task, cwd=ROOT / app)
    elif command == "mod-check":
        if len(args) != 1:
            raise RuntimeError("Usage: mise run mod:check <manifest-mod-name>")
        build(args[0], test=True)
    elif command == "dev-reload":
        docker()
        envfile = ROOT / ".dev/server/local.env"
        if not envfile.is_file() or envfile.is_symlink():
            raise RuntimeError("Start the isolated LAN server with mise run server:up first.")
        mounts(json.loads(compose("config", "--format", "json", capture=True)))
        environment = dict(os.environ, NH_COMPOSE_FILE=str(ROOT / "server/beta/compose.yml"),
                           NH_CONTAINER="new-haven-dev", NH_SERVICE="minecraft", NH_CONSOLE="pipe",
                           NH_EXEC_USER=str(os.getuid()), NH_DATAPACKS_SRC=str(ROOT / "pack/datapacks"),
                           NH_WORLD_DATAPACKS=str(ROOT / ".dev/server/data/world/datapacks"),
                           NH_DATAPACK_MIRROR="", NH_RELOAD_STRICT="1",
                           NH_RELOAD_ERROR_CHECKER=str(ROOT / "scripts/release/reload-errors.py"),
                           NH_RELOAD_LOCK=str(ROOT / ".dev/server/reload.lock"))
        run("bash", "-euo", "pipefail", "-c", 'source scripts/deploy/lib-safe-restart.sh; nh_silent_reload', env=environment)
    elif command == "server":
        if len(args) != 1 or args[0] not in ("up", "down", "logs", "status"):
            raise RuntimeError("Expected server up|down|logs|status")
        action = args[0]
        docker()
        env = ROOT / ".dev/server/local.env"
        if action == "up":
            # Refuse duplicates before expensive builds or world creation.
            ports_free()
            for mod, entry in MODS.items():
                if entry["deploy_beta"]:
                    build(mod)
            env.parent.mkdir(parents=True, exist_ok=True)
            if env.is_symlink():
                raise RuntimeError("Refusing symlinked development RCON environment")
            if not env.exists():
                fd = os.open(env, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
                with os.fdopen(fd, "w") as stream:
                    stream.write("RCON_PASSWORD=" + secrets.token_hex(32) + "\n")
            env.chmod(0o600)
            if (env.parent / "data").resolve() != ROOT / ".dev/server/data":
                raise RuntimeError("Refusing development world path redirected outside its isolated directory")
            (env.parent / "data").mkdir(exist_ok=True)
            config = json.loads(compose("config", "--format", "json", capture=True))
            mounts(config)
            run(sys.executable, "scripts/ci/cljoin-compose.py", "--prepare-data",
                str(ROOT / "server/beta/compose.yml"), str(ROOT / ".dev/server/data"),
                str(ROOT / "server/beta"))
            compose("up", "-d")
        else:
            if not env.exists():
                raise RuntimeError("Development server not initialized; run mise run server:up first.")
            compose(*{"down": ["down", "--timeout", "120"], "logs": ["logs", "-f", "--tail", "100"], "status": ["ps"]}[action])
    else:
        raise RuntimeError(f"Unknown command: {command}")


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError, subprocess.CalledProcessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        sys.exit(1)
