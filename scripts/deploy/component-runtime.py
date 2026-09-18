#!/usr/bin/env python3
"""Target-host component transaction. One process owns the lock across publication.

The coordinator speaks newline-delimited JSON on stdin/stdout; commands and Docker
output go to stderr. EOF after prepare leaves the durable stopped-handoff marker.
This script never starts a stopped production server without exact-SHA approval.
"""
import argparse
from contextlib import closing
import fcntl
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import shutil
import signal
import sqlite3
import subprocess
import sys
import time

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("components", HERE / "component-plan.py")
components = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(components)


def require_restart_approval(plan, approved_sha):
    if plan["channel"] == "prod" and plan["actions"]["server"] and approved_sha != plan["source_sha"]:
        raise ValueError("HOLD: production Minecraft restart requires approval for this exact source SHA")


def run(*args, capture=False, env=None, timeout=900, pass_fds=()):
    result = subprocess.run([str(arg) for arg in args], check=True, text=True,
                            stdout=subprocess.PIPE if capture else sys.stderr,
                            stderr=sys.stderr, env=env, timeout=timeout, pass_fds=pass_fds)
    return result.stdout.strip() if capture else None


class Runtime:
    def __init__(self, root, stage, approved_sha):
        self.root, self.stage = root.resolve(), stage.resolve()
        if not self.stage.is_relative_to(self.root / ".newhaven-staging"):
            raise ValueError("release must be staged outside active mounts under .newhaven-staging")
        self.plan = components.read_json(self.stage / "plan.json")
        require_restart_approval(self.plan, approved_sha)
        self.stage.chmod(0o700)
        self.channel = self.plan["channel"]
        if self.channel not in ("beta", "prod"):
            raise ValueError("invalid channel")
        self.server = self.root / ("server/beta" if self.channel == "beta" else "server")
        self.data = self.server / "data"
        if not self.data.is_dir() or self.data.is_symlink():
            raise ValueError("permanent runtime data missing or symlinked")
        self.state = self.data / ".newhaven-components.json"
        self.failure = self.data / ".newhaven-handoff-failure.json"
        self.container = "new-haven-beta" if self.channel == "beta" else "new-haven"
        self.prepared = False
        self.activated = False
        self.client = None
        self.done = set()
        self.env = {**os.environ, "NH_COMPOSE_FILE": str(self.server / "compose.yml"),
                    "NH_SERVICE": "minecraft", "NH_CONTAINER": self.container,
                    "NH_CONSOLE": "pipe" if self.channel == "beta" else "rcon",
                    "NH_STATUS_WRITER": str(HERE / "write-status-marker.py"),
                    "NH_SOURCE_SHA": self.plan["source_sha"], "NH_SOURCE_KIND": "github",
                    "NH_SOURCE_DIRTY": "false", "NH_VERSION": self.plan["inputs"]["version"],
                    "NH_REQUIRE_EMPTY": "1",
                    "NH_CLIENT_UPDATE": "1" if self.plan["actions"]["client"] else "0"}
        if self.channel == "beta":
            self.env.update(NH_EXEC_USER="1000", NH_COUNTDOWN="3", NH_HEALTH_STABILITY_SECONDS="8")

    def shell(self, script, *args):
        run("bash", "-euo", "pipefail", "-c", 'source "$1"; shift; ' + script,
            "runtime", HERE / "lib-safe-restart.sh", *args, env=self.env)

    def check(self):
        observed = components.snapshot(self.data, self.channel)
        if components.digest(observed) != self.plan["base_observation_hash"]:
            raise ValueError("runtime changed since planning; regenerate the plan")
        health = run("docker", "inspect", "-f", "{{.State.Running}} {{if .State.Health}}{{.State.Health.Status}}{{end}}",
                     self.container, capture=True)
        if self.plan.get("recovery"):
            components.validate_quarantine(observed.get("failure"), self.channel)
            if health.split(" ", 1)[0] != "false" or run("docker", "inspect", "-f", "{{.State.Restarting}}", self.container, capture=True) != "false":
                raise ValueError("forward recovery requires the quarantined server already stopped")
        elif observed["quarantined"] or health != "true healthy":
            raise ValueError("existing server must be healthy before selective deployment")
        mounts = json.loads(run("docker", "inspect", "-f", "{{json .Mounts}}", self.container, capture=True))
        if sum(mount.get("Type") == "bind" and mount.get("Destination") == "/data"
               and Path(mount["Source"]).resolve() == self.data.resolve() for mount in mounts) != 1:
            raise ValueError("selected data root does not belong to the target container")
        candidate = self.stage / self.server.relative_to(self.root) / "compose.yml"
        minecraft = components.service(candidate.read_text(), "minecraft")
        if (not re.search(rf"(?m)^    container_name: {re.escape(self.container)}$", minecraft)
                or len(re.findall(r'(?m)^      - "\./data:/data"$', minecraft)) != 1):
            raise ValueError("candidate changes the fixed container/data mount; explicit runtime migration required")
        level = re.search(r"(?m)^      LEVEL:[ \t]*([^\n]+)", minecraft)
        if level and level[1].split("#", 1)[0].strip().strip('\"\'') != "world":
            raise ValueError("candidate changes the persistent world name; explicit runtime migration required")
        manifest = components.read_json(self.stage / "stage-manifest.json")
        for relative, expected in manifest.items():
            path = self.stage / relative
            if not path.resolve().is_relative_to(self.stage) or path.is_symlink() or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
                raise ValueError(f"staged source mismatch: {relative}")
        if self.plan["actions"]["server"] or self.plan["actions"]["client"]:
            artifacts = components.read_json(self.stage / "artifacts.json")
            for mod, jar in self.plan["inputs"]["jars"].items():
                path = self.stage / "mods" / mod / "build/libs" / jar
                if hashlib.sha256(path.read_bytes()).hexdigest() != artifacts.get(mod):
                    raise ValueError(f"staged artifact mismatch: {mod}")

    def backup(self, relative):
        source = self.root / relative
        target = self.stage / "rollback" / relative
        if source.is_symlink() or not source.resolve().is_relative_to(self.root):
            raise ValueError(f"refusing symlinked runtime input: {relative}")
        if source.exists() and not target.exists():
            target.parent.mkdir(parents=True, exist_ok=True)
            if source.is_dir():
                shutil.copytree(source, target, symlinks=True)
            else:
                shutil.copy2(source, target)

    def mirror(self, relative):
        source, target = self.stage / relative, self.root / relative
        if not source.is_dir() or source.is_symlink() or target.is_symlink():
            raise ValueError(f"missing/unsafe staged directory: {relative}")
        self.backup(relative)
        target.mkdir(parents=True, exist_ok=True)
        run("rsync", "-ac", "--delete", str(source) + "/", str(target) + "/")

    def copy(self, relative):
        self.backup(relative)
        shutil.copy2(self.stage / relative, self.root / relative)

    def verify_client(self, identity, staged=False):
        expected = self.plan["source_sha"] if self.plan["actions"]["client"] else self.plan["base_components"]["client"]["source_sha"]
        if identity.get("sha") != expected or not components.valid_hash(identity.get("hash"), components.HASH):
            raise ValueError("client publication identity does not match plan")
        if identity != self.plan["client_identity"]:
            raise ValueError("client differs from the join-tested identity")
        if not self.plan["actions"]["client"] and identity["hash"] != self.plan["base_components"]["client"]["pack_sha256"]:
            raise ValueError("unchanged public client has drifted from its applied receipt")
        output = self.stage / "verified-client-hash"
        base = "https://pack.mzalea.com" + ("/beta" if self.channel == "beta" else "")
        if staged:
            base = f"https://pack.mzalea.com/handoff/{self.channel}/{expected}"
        run("python3", HERE.parent / "verify-client-pack.py", "--base-url",
            base,
            "--channel", self.channel, "--source-sha", expected, "--version", self.plan["inputs"]["version"],
            "--require-clean", "--expected-pack-sha", identity["hash"], "--timeout", "300", "--emit-pack-sha", output)
        if output.read_text().strip() != identity["hash"]:
            raise ValueError("public client hash changed during activation")
        self.client = identity

    def record(self, *names):
        identity = self.client or {}
        components.record(self.state, self.plan, names, identity.get("sha"), identity.get("hash"), self.root)
        self.done.update(names)

    def prepare(self):
        if not self.plan["actions"]["server"] or self.prepared:
            raise ValueError("unexpected prepare")
        if self.plan["world_snapshot"] == "stopped" and not (HERE / "backup-prod.py").is_file():
            raise ValueError("stopped snapshot needs the backup-coverage implementation; refusing before stop")
        self.verify_client(self.plan["client_identity"], staged=self.plan["actions"]["client"])
        self.env["NH_CLIENT_STAGED_VERIFIED"] = "1"
        if self.plan.get("recovery"):
            if run("docker", "inspect", "-f", "{{.State.Running}} {{.State.Restarting}}", self.container, capture=True) != "false false":
                raise ValueError("quarantined server is no longer stopped")
            self.shell('nh_mark_stopped "$1" "$2"', self.failure, self.channel)
        else:
            self.shell('nh_arm_live_preservation; nh_pre_stop_save; nh_arm_quarantine "$1" "$2"; '
                       'nh_graceful_stop; nh_mark_stopped "$1" "$2"', self.failure, self.channel)
        self.prepared = True
        if self.plan["world_snapshot"] == "stopped":
            run("bash", HERE / "backup-prod.sh", "backup", env={**self.env,
                "NH_PROD_ROOT": str(self.root), "NH_WORLD_PATH": str(self.data / "world"),
                "NH_MODS_PATH": str(self.data / "mods"), "NH_CONFIG_PATH": str(self.data / "config"),
                "NH_BACKUP_MODE": "local", "NH_RUNTIME_LOCK_FD": str(self.lock_fd)}, pass_fds=(self.lock_fd,))

    def activate(self, identity):
        if not self.prepared or self.activated:
            raise ValueError("activation requires this transaction's stopped server")
        self.verify_client(identity)
        for relative in ("server/config-overrides", "pack/datapacks", "pack/worldgen", "mods-vendored"):
            self.mirror(relative)
        for mod in self.plan["inputs"]["jars"]:
            self.mirror(f"mods/{mod}/build/libs")
        self.copy("server/server-icon.png")
        self.copy("server/beta/compose.yml" if self.channel == "beta" else "server/compose.yml")
        # Mirror configured packs, including deletions inside existing packs. Park
        # removed repository packs for recovery; never delete operator-owned packs.
        new_names = set(self.plan["inputs"]["configured_datapacks"])
        old_names = set(self.plan["previous_datapacks"])
        for name in old_names | new_names:
            relative = str(self.data.relative_to(self.root) / "world/datapacks" / name)
            self.backup(relative)
            destination = self.root / relative
            source = self.stage / "pack/datapacks" / name
            if name not in new_names and destination.exists():
                if destination.is_dir():
                    shutil.rmtree(destination)
                else:
                    destination.unlink()
            elif source.is_dir():
                destination.mkdir(parents=True, exist_ok=True)
                run("rsync", "-ac", "--delete", str(source) + "/", str(destination) + "/")
        run("python3", HERE / "park-reference-content.py", self.data)
        self.env["NH_CLIENT_PUBLICATION_VERIFIED"] = "1"
        self.shell('nh_arm_quarantine "$1" "$2"; nh_handoff_phase target-startup; '
                   'nh_start; nh_wait_healthy; nh_console "save-on"; NH_HANDOFF_ARMED=0; trap - EXIT INT TERM', self.failure, self.channel)
        artifacts = components.read_json(self.stage / "artifacts.json")
        for mod in self.plan["inputs"]["jars"]:
            mounted = run("docker", "exec", self.container, "sha256sum", f"/data/mods/{mod}.jar", capture=True)
            if mounted.split()[0] != artifacts[mod]:
                raise ValueError(f"running container artifact differs from tested stage: {mod}")
        run("python3", HERE / "write-status-marker.py", "--kind", "server_deploy", "--channel", self.channel,
            "--output", self.data / ".newhaven-deploy.json", "--source-sha", self.plan["source_sha"],
            "--source-kind", "github", "--source-dirty", "false", "--version", self.plan["inputs"]["version"])
        self.record("server", "data", *(["client"] if self.plan["actions"]["client"] else []))
        self.failure.unlink()
        self.activated = True

    def reload(self):
        if not self.plan["actions"]["reload"] or "data" in self.done:
            raise ValueError("unexpected reload")
        self.env.update(NH_DATAPACKS_SRC=str(self.stage / "pack/datapacks"),
                        NH_WORLD_DATAPACKS=str(self.data / "world/datapacks"))
        components.mark_uncertain(self.state, self.plan, "data")
        self.shell("nh_silent_reload")
        self.mirror("pack/datapacks")
        self.record("data")

    def bot(self):
        if not self.plan["actions"]["bot"] or "bot" in self.done or self.failure.exists():
            raise ValueError("unexpected bot update")
        bot = self.root / "server/discord-bot"
        if not (bot / ".env").is_file() or not (bot / "state/bot.sqlite").is_file():
            raise ValueError("preserved bot configuration/state missing")
        project = run("docker", "inspect", "-f", '{{index .Config.Labels "com.docker.compose.project"}}', self.container, capture=True)
        if not re.fullmatch(r"[a-z0-9][a-z0-9_-]*", project):
            raise ValueError("cannot determine Compose project")
        image = f"{project}-discord-bot"
        old_image = run("docker", "inspect", "-f", "{{.Image}}", "new-haven-discord-bot", capture=True)
        (self.stage / "rollback").mkdir(mode=0o700, exist_ok=True)
        (self.stage / "rollback/bot-image.txt").write_text(old_image + "\n")
        run("docker", "build", "-t", image, self.stage / "server/discord-bot")
        source = sqlite3.connect((bot / "state/bot.sqlite").as_uri() + "?mode=ro", uri=True)
        try:
            with closing(sqlite3.connect(self.stage / "rollback/bot.sqlite")) as target:
                source.backup(target)
                target.execute("PRAGMA journal_mode=DELETE")
        finally:
            source.close()
        # Preserve .env/state in place. Only source files and the bot service are updated.
        components.mark_uncertain(self.state, self.plan, "bot")
        run("rsync", "-ac", "--delete", "--exclude=.env", "--exclude=state/", "--exclude=node_modules/",
            str(self.stage / "server/discord-bot") + "/", str(bot) + "/")
        self.copy("server/compose.yml")
        run("docker", "compose", "-p", project, "-f", self.server / "compose.yml", "up", "-d", "--no-build", "--no-deps", "discord-bot")
        deadline = time.monotonic() + 90
        while time.monotonic() < deadline:
            started = run("docker", "inspect", "-f", "{{.State.StartedAt}}", "new-haven-discord-bot", capture=True)
            logs = subprocess.run(["docker", "logs", "--since", started, "new-haven-discord-bot"],
                                  capture_output=True, text=True, check=True, timeout=10)
            if "Bot ready." in logs.stdout + logs.stderr:
                time.sleep(3)
                if run("docker", "inspect", "-f", "{{.State.Running}} {{.State.StartedAt}}", "new-haven-discord-bot", capture=True) == "true " + started:
                    self.record("bot")
                    return
            time.sleep(2)
        raise ValueError("bot readiness failed; prior image and SQLite recovery copy retained")

    def command(self, message):
        action = message["action"]
        if action == "prepare":
            self.prepare()
        elif action == "activate":
            self.activate(message["client"])
        elif action == "reload":
            self.reload()
        elif action == "bot":
            self.bot()
        elif action == "client":
            if self.plan["actions"]["server"] or not self.plan["actions"]["client"] or "client" in self.done:
                raise ValueError("unexpected client-only activation")
            self.verify_client(message["client"])
            self.record("client")
        elif action == "client-begin":
            if self.plan["actions"]["server"] or not self.plan["actions"]["client"]:
                raise ValueError("unexpected client-only mutation")
            self.verify_client(self.plan["client_identity"], staged=True)
            components.mark_uncertain(self.state, self.plan, "client")
        elif action == "finish":
            if self.failure.exists():
                raise ValueError("handoff remains quarantined")
            expected = {name for name in components.COMPONENTS if self.plan["actions"][name]}
            if not expected.issubset(self.done):
                raise ValueError("planned actions have not all succeeded")
            self.record()
        else:
            raise ValueError("unknown transaction action")


def main():
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--stage", type=Path, required=True)
    parser.add_argument("--approved-restart-sha", default="")
    args = parser.parse_args()
    runtime = Runtime(args.root, args.stage, args.approved_restart_sha)
    def interrupted(signum, frame):
        raise InterruptedError(f"transaction interrupted by signal {signum}")
    signal.signal(signal.SIGTERM, interrupted)
    signal.signal(signal.SIGINT, interrupted)
    with os.fdopen(os.open(runtime.data / ".newhaven-runtime.lock", os.O_WRONLY | os.O_CREAT | os.O_NOFOLLOW, 0o600), "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        runtime.lock_fd = lock.fileno()
        runtime.check()
        print(json.dumps({"ok": True}), flush=True)
        try:
            for line in sys.stdin:
                message = json.loads(line)
                runtime.command(message)
                print(json.dumps({"ok": True}), flush=True)
                if message["action"] == "finish":
                    return
            raise ValueError("coordinator disconnected; transaction incomplete, recovery evidence retained")
        finally:
            if runtime.prepared and not runtime.activated:
                runtime.shell('nh_quarantine "$1" "$2" component-transaction 1', runtime.failure, runtime.channel)


if __name__ == "__main__":
    main()
