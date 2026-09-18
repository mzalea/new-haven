#!/usr/bin/env python3
"""Plan from applied state; execute only selected components under both locks.

Default is read-only planning. --execute opts into mutation; production restart
also requires --approved-restart-sha matching the candidate. No automatic override.
"""
import argparse
import fcntl
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import shlex
import shutil
import subprocess
import sys
import tarfile
import tempfile
import uuid

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


planner = load("planner", HERE / "component-plan.py")
runtime = load("runtime", HERE / "component-runtime.py")


def run(args, *, cwd=None, env=None, capture=False, input=None, timeout=1800):
    result = subprocess.run([str(arg) for arg in args], cwd=cwd, env=env, input=input,
                            check=True, text=True, stdout=subprocess.PIPE if capture else sys.stderr,
                            timeout=timeout)
    return result.stdout.strip() if capture else None


class Target:
    def __init__(self, root, host):
        self.root, self.host = root, host
        self.ssh = shlex.split(os.environ.get("NH_DEPLOY_SSH", "ssh"))

    def command(self, args):
        return [*self.ssh, self.host, shlex.join([str(arg) for arg in args])] if self.host else args

    def snapshot(self, channel):
        data = self.root / ("server/beta/data" if channel == "beta" else "server/data")
        return json.loads(run(self.command(["python3", "-", "snapshot", "--data", data, "--channel", channel]),
                              input=(HERE / "component-plan.py").read_text(), capture=True))

    def fetch_artifact(self, relative, destination):
        destination.parent.mkdir(parents=True, exist_ok=True)
        if self.host:
            run(["rsync", "-a", "--protect-args", "-e", shlex.join(self.ssh), f"{self.host}:{self.root / relative}", destination])
        else:
            shutil.copy2(self.root / relative, destination)

    def stage(self, source, destination):
        run(self.command(["mkdir", "-p", destination]))
        args = ["rsync", "-a", "--protect-args", "--exclude=.gradle/", "--exclude=client/modpack*",
                "--include=build/", "--include=build/libs/***", "--exclude=build/*"]
        if self.host:
            args += ["-e", shlex.join(self.ssh)]
        run([*args, str(source) + "/", (f"{self.host}:" if self.host else "") + str(destination) + "/"])


def client_identity(repo, channel, source, version, env, base_url=None, expected_hash=None):
    url = base_url or "https://pack.mzalea.com" + ("/beta" if channel == "beta" else "")
    with tempfile.TemporaryDirectory(prefix="nh-client-proof-") as directory:
        proof = Path(directory) / "hash"
        args = ["python3", repo / "scripts/verify-client-pack.py", "--base-url", url,
             "--channel", channel, "--source-sha", source, "--version", version,
             "--require-clean", "--timeout", "300", "--emit-pack-sha", proof]
        if expected_hash:
            args += ["--expected-pack-sha", expected_hash]
        run(args, env=env)
        return {"sha": source, "hash": proof.read_text().strip()}


def build_inputs(repo, plan, target, snapshot):
    """Build changed modules; reuse unchanged jars only with applied byte hashes."""
    for mod in plan["actions"]["build_mods"]:
        run(["./gradlew", "build"], cwd=repo / "mods" / mod)
    recorded = (snapshot.get("state") or {}).get("components", {}).get("server", {}).get("artifacts", {})
    artifacts = {}
    for mod, jar in plan["inputs"]["jars"].items():
        relative = Path("mods") / mod / "build/libs" / jar
        path = repo / relative
        if mod not in plan["actions"]["build_mods"] and mod in plan["inputs"]["buildable"]:
            target.fetch_artifact(relative, path)
            if hashlib.sha256(path.read_bytes()).hexdigest() != recorded.get(mod):
                raise ValueError(f"unchanged artifact cannot be verified: {mod}; repair receipt/artifact before deploying")
        artifacts[mod] = hashlib.sha256(path.read_bytes()).hexdigest()
    planner.atomic_json(repo / "artifacts.json", artifacts)


def transact(process, plan, activate_client, before_action=lambda: None):
    def response():
        line = process.stdout.readline()
        if not line or json.loads(line) != {"ok": True}:
            raise ValueError("target transaction failed; inspect retained staging and quarantine evidence")

    def send(action, **payload):
        before_action()
        process.stdin.write(json.dumps({"action": action, **payload}) + "\n")
        process.stdin.flush()
        response()

    response()
    actions = plan["actions"]
    if actions["server"]:
        send("prepare")
        send("activate", client=activate_client())
    elif actions["client"]:
        send("client-begin")
        send("client", client=activate_client())
    if actions["reload"]:
        send("reload")
    if actions["bot"]:
        send("bot")
    send("finish")


def deploy(args):
    repo = args.repo.resolve()
    sha = run(["git", "rev-parse", "HEAD"], cwd=repo, capture=True)
    target = Target(args.root, args.host)
    observed = target.snapshot(args.channel)
    plan = planner.make_plan(repo, sha, args.channel, observed, args.world_snapshot, recover=getattr(args, "recover", False))
    print(json.dumps({"source_sha": sha, "actions": plan["actions"], "world_snapshot": plan["world_snapshot"]}, indent=2), flush=True)
    if args.output:
        planner.atomic_json(args.output, plan)
    if not args.execute:
        return
    # Before builds, staging, bot mutation, or publishing even an immutable stage.
    runtime.require_restart_approval(plan, args.approved_restart_sha)
    run(["python3", repo / "scripts/check-pipeline-block.py", "deploy-" + args.channel])
    with tempfile.TemporaryDirectory(prefix="nh-selective-") as directory:
        source = Path(directory)
        archive = subprocess.Popen(["git", "-C", str(repo), "archive", sha], stdout=subprocess.PIPE)
        try:
            with tarfile.open(fileobj=archive.stdout, mode="r|") as stream:
                stream.extractall(source, filter="data")
        finally:
            archive.stdout.close()
            if archive.wait():
                raise ValueError("could not stage exact source archive")
        planner.atomic_json(source / "plan.json", plan)
        if not (source / "scripts/deploy/component-runtime.py").is_file():
            raise ValueError("candidate commit predates selective deployment; commit the implementation before executing")
        env = {**os.environ, "NH_SOURCE_REPO": str(source), "NH_SOURCE_SHA": sha,
               "NH_SOURCE_KIND": "github", "NH_SOURCE_DIRTY": "false", "NH_HANDOFF_LOCK_HELD": "1",
               "NH_CLIENT_RECOVERY": "0",
               "PACK": str(source / "client" / ("modpack-beta" if args.channel == "beta" else "modpack")),
               "COMPOSE": str(source / ("server/beta/compose.yml" if args.channel == "beta" else "server/compose.yml"))}
        if plan["actions"]["server"] or plan["actions"]["client"]:
            build_inputs(source, plan, target, observed)
        if plan["actions"]["client"]:
            run(["bash", source / "scripts/publish-client-pack-gate.sh", args.channel], cwd=source, env=env)
            staged_url = f"https://pack.mzalea.com/handoff/{args.channel}/{sha}"
            generated = source / "client" / ("modpack-beta" if args.channel == "beta" else "modpack") / "pack.toml"
            generated_hash = hashlib.sha256(generated.read_bytes()).hexdigest()
            identity = client_identity(source, args.channel, sha, plan["inputs"]["version"], env, staged_url, generated_hash)
        elif plan["actions"]["server"]:
            identity = client_identity(source, args.channel, plan["base_components"]["client"]["source_sha"],
                                       plan["inputs"]["version"], env, expected_hash=plan["base_components"]["client"]["pack_sha256"])
            staged_url = "https://pack.mzalea.com" + ("/beta" if args.channel == "beta" else "")
        if plan["actions"]["smoke"]:
            # The smoke starts a disposable beta-configured server, never production.
            run(["bash", source / "scripts/ci/client-join-smoke.sh"], cwd=source,
                env={**env, "NH_EXPECTED_PACK_SHA256": identity["hash"],
                     "NH_SMOKE_PACK_URL": staged_url + "/pack.toml"}, timeout=1800)
            plan["client_identity"] = identity
            planner.atomic_json(source / "plan.json", plan)
        if args.channel == "prod":
            if not args.beta_root:
                raise ValueError("production needs the permanent beta home for candidate verification")
            run(["python3", repo / "scripts/ci/verify-beta-candidate.py", "--repo", repo,
                 "--target-sha", sha, "--beta-root", args.beta_root])
        destination = args.root / ".newhaven-staging" / (sha + "-" + uuid.uuid4().hex[:12])
        paths = set(planner.source_files(repo, sha)) | {"plan.json"}
        if plan["actions"]["server"] or plan["actions"]["client"]:
            paths.add("artifacts.json")
            paths.update(f"mods/{mod}/build/libs/{jar}" for mod, jar in plan["inputs"]["jars"].items())
        manifest = {}
        for relative in sorted(paths):
            path = source / relative
            if path.name == ".env" or path.is_symlink():
                raise ValueError(f"private configuration or symlink is not a staged source input: {relative}")
            manifest[relative] = hashlib.sha256(path.read_bytes()).hexdigest()
        planner.atomic_json(source / "stage-manifest.json", manifest)
        target.stage(source, destination)
        print(f"Recovery inputs retained at {destination}", file=sys.stderr)

        def activate_client():
            run(["python3", source / "scripts/check-pipeline-block.py", "deploy-" + args.channel])
            if plan["actions"]["client"]:
                run(["bash", source / "scripts/promote-client-pack.sh", args.channel], cwd=source, env=env)
                return client_identity(source, args.channel, sha, plan["inputs"]["version"], env, expected_hash=identity["hash"])
            return identity

        command = target.command(["python3", destination / "scripts/deploy/component-runtime.py",
                                  "--root", args.root, "--stage", destination,
                                  "--approved-restart-sha", args.approved_restart_sha])
        process = subprocess.Popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, bufsize=1)
        try:
            transact(process, plan, activate_client,
                     lambda: run(["python3", source / "scripts/check-pipeline-block.py", "deploy-" + args.channel]))
        finally:
            process.stdin.close()
            try:
                status = process.wait(timeout=180)
            except subprocess.TimeoutExpired:
                process.terminate()
                process.wait(timeout=180)
                raise
        if status:
            raise ValueError(f"target exited with status {status}; release incomplete")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("channel", choices=("beta", "prod"))
    parser.add_argument("--repo", type=Path, default=HERE.parents[1])
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--host", default="")
    parser.add_argument("--beta-root", type=Path)
    parser.add_argument("--execute", action="store_true")
    parser.add_argument("--recover", action="store_true", help="explicit forward recovery of a stopped quarantined handoff")
    parser.add_argument("--approved-restart-sha", default="")
    parser.add_argument("--world-snapshot", choices=("none", "stopped"), default="none")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    if not args.root.is_absolute() or str(args.root) == "/":
        parser.error("permanent runtime root must be an absolute non-root path")
    lock_root = Path(os.environ.get("NH_HANDOFF_LOCK_ROOT", os.environ.get("XDG_RUNTIME_DIR", "/tmp") + "/new-haven-handoffs"))
    lock_root.mkdir(parents=True, exist_ok=True)
    with (lock_root / (args.channel + ".lock")).open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        deploy(args)


if __name__ == "__main__":
    main()
