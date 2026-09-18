#!/usr/bin/env python3
"""Small, Git-backed deployment plans and per-component applied receipts.

No component is stamped as applied just because another one changed. Missing
receipts bootstrap through the existing full handoff; malformed receipts fail.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import stat
import tempfile
import tomllib
from datetime import datetime, timezone

COMPONENTS = ("server", "data", "client", "bot")
SERVER_ONLY = {"bluemap", "chunky", "servercore", "spark"}
DEPENDENCIES = {"newhaven-core": ("gooddog",)}
SHA = re.compile(r"[0-9a-f]{40}")
HASH = re.compile(r"[0-9a-f]{64}")


def digest(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(",", ":")).encode()).hexdigest()


def git(repo, *args):
    return subprocess.check_output(["git", "-C", str(repo), *args], timeout=30)


def source_files(repo, revision):
    if not SHA.fullmatch(revision):
        raise ValueError("an exact source commit is required")
    files = {}
    for row in git(repo, "ls-tree", "-rz", revision).split(b"\0"):
        if not row:
            continue
        metadata, path = row.split(b"\t", 1)
        mode, kind, blob = metadata.decode().split()
        files[path.decode()] = (mode, kind, blob)
    return files


def text(repo, revision, path):
    return git(repo, "show", f"{revision}:{path}").decode()


def service(text_value, name):
    """Extract the repository's two-space service block; retain scalar contents."""
    match = re.search(rf"(?m)^  {re.escape(name)}:\s*$", text_value)
    if not match:
        return ""
    lines = []
    for line in text_value[match.end():].splitlines():
        if line.strip() and not line.lstrip().startswith("#"):
            if len(line) - len(line.lstrip()) <= 2:
                break
            lines.append(line.rstrip())
    return "\n".join(lines)


def block(value, key):
    match = re.search(rf"(?m)^(\s*){key}:\s*\|\s*$", value)
    if not match:
        return []
    indent = len(match[1])
    result = []
    for line in value[match.end():].splitlines():
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        if len(line) - len(line.lstrip()) <= indent:
            break
        result.append(line.strip())
    return result


def module_files(files, mod):
    prefix = f"mods/{mod}/"
    return {p: value for p, value in files.items() if p.startswith(prefix)
            and not p.endswith(".md") and not p.startswith(tuple(prefix + part for part in
                ("src/test/", "src/gametest/", "docs/")))}


def check_classification(files, mods):
    """New deployment inputs need an explicit rule, rather than becoming no-ops."""
    for path in files:
        if path.endswith(".md") or path in ("LICENSE", ".gitignore"):
            continue
        if path.startswith(("docs/", "reference/", ".github/", "apps/pipeline-dashboard/",
                            "scripts/", "systemd/", "client/", "pack/datapacks/",
                            "pack/worldgen/", "mods-vendored/", "server/config-overrides/")):
            continue
        if path in ("pack/version.toml", "mods/manifest.toml", "server/compose.yml",
                    "server/beta/compose.yml", "server/beta/compose.feedback.yml",
                    "server/.gitignore", "server/beta/.gitignore", "server/server-icon.png"):
            continue
        if path.startswith("server/discord-bot/"):
            continue
        if path.startswith("mods/") and path.split("/")[1] in mods:
            continue
        raise ValueError(f"unclassified deployment input: {path}")


def fingerprints(repo, revision, channel):
    if channel not in ("beta", "prod"):
        raise ValueError("unknown deployment channel")
    files = source_files(repo, revision)
    mods = tomllib.loads(text(repo, revision, "mods/manifest.toml"))["mods"]
    check_classification(files, mods)
    for mod, entry in mods.items():
        if not re.fullmatch(r"[a-z0-9-]+", mod) or not re.fullmatch(r"[A-Za-z0-9_.+-]+\.jar", entry["jar"]):
            raise ValueError("unsafe module/artifact name")
    compose_path = "server/beta/compose.yml" if channel == "beta" else "server/compose.yml"
    compose = text(repo, revision, compose_path)
    minecraft = service(compose, "minecraft")
    if not minecraft:
        raise ValueError("Minecraft service missing")
    active = {m: e for m, e in mods.items() if e.get("deploy_" + channel) or e.get("prebuilt")}
    client_mods = {m: e for m, e in mods.items() if e.get("client")}
    module_inputs = {m: module_files(files, m) for m in mods}
    module_hashes = {}
    for mod in mods:
        inputs = {**module_inputs[mod]}
        for dependency in DEPENDENCIES.get(mod, ()):
            inputs.update(module_inputs[dependency])
        module_hashes[mod] = digest(inputs)
    runtime = {}
    for mod in active:
        runtime.update(module_inputs[mod])
        for dependency in DEPENDENCIES.get(mod, ()):
            runtime.update(module_inputs[dependency])
    runtime.update({p: v for p, v in files.items() if
        p.startswith(("server/config-overrides/", "pack/worldgen/"))
        or (p.startswith("mods-vendored/") and p.endswith(".jar"))
        or p in ("server/server-icon.png", "scripts/deploy/park-reference-content.py", "scripts/ci/mod-manifest.py")})
    configured = {Path(p).name for p in block(minecraft, "DATAPACKS")}
    data = {p: v for p, v in files.items() if p.startswith("pack/datapacks/")
            and p.split("/")[2] in configured and not p.endswith((".md", ".py"))}
    client = {p: v for p, v in files.items() if
        (p.startswith("client/") and not p.endswith(".md"))
        or p in ("pack/version.toml", "scripts/gen-client-pack.sh", "scripts/gen-servers-dat.py", "scripts/ci/mod-manifest.py",
                 "scripts/ci/verify-client-pins.py", "scripts/publish-client-pack.sh", "scripts/sync-smallships-client-config.py", "server/config-overrides/smallships-common.toml")
        or (p.startswith("mods-vendored/") and Path(p).name.startswith(("framework-", "backpacked-")))}
    for mod in client_mods:
        client.update(module_inputs[mod])
        for dependency in DEPENDENCIES.get(mod, ()):
            client.update(module_inputs[dependency])
    pins = [p for p in block(minecraft, "MODRINTH_PROJECTS") if p.split(":")[0] not in SERVER_ONLY]
    bot = {p: v for p, v in files.items() if p.startswith("server/discord-bot/")
           and not p.endswith(".md") and not p.startswith(("server/discord-bot/tests/", "server/discord-bot/test/"))}
    # Global Compose definitions affect both services; reject unexpected services
    # instead of silently declaring a new runtime component deployed.
    names = re.findall(r"(?m)^  ([a-zA-Z0-9_-]+):\s*$", compose)
    if set(names) - {"minecraft", "discord-bot"}:
        raise ValueError("unclassified Compose service; extend the deployment rules")
    globals_text = "\n".join(line for line in compose.splitlines()
                             if line and not line.startswith((" ", "#")) and line != "services:")
    if globals_text or "\t" in compose:
        raise ValueError("unclassified Compose structure; extend the deployment rules")
    versions = {}
    for key in ("VERSION", "NEOFORGE_VERSION"):
        matches = re.findall(rf"(?m)^      {key}:\s*([^\n]+)$", minecraft)
        if len(matches) != 1:
            raise ValueError(f"expected one explicit Minecraft {key}")
        versions[key] = matches[0]
    used = active.keys() | client_mods.keys()
    return {
        "hashes": {
            "server": digest([runtime, minecraft, globals_text, {m: e["jar"] for m, e in active.items()}]),
            "data": digest(data),
            "client": digest([client, pins, versions, block(minecraft, "MODS"), {m: e["jar"] for m, e in client_mods.items()}]),
            "bot": digest([bot, service(compose, "discord-bot"), globals_text]) if channel == "prod" else None,
        },
        "module_hashes": {m: module_hashes[m] for m in used},
        "component_modules": {"server": sorted(active), "client": sorted(client_mods)},
        "jars": {m: e["jar"] for m, e in active.items()},
        "buildable": sorted(m for m in used if not mods[m].get("prebuilt")),
        "data_files": data,
        "configured_datapacks": sorted(configured),
        "version": tomllib.loads(text(repo, revision, "pack/version.toml"))["version"],
    }


def validate_state(state, channel):
    if not isinstance(state, dict) or type(state.get("schema_version")) is not int or state.get("schema_version") != 1 or state.get("kind") != "component_deployment" or state.get("channel") != channel:
        raise ValueError("invalid component deployment receipt")
    if not isinstance(state.get("components"), dict):
        raise ValueError("component receipt has no applied components")
    uncertain = state.get("uncertain", [])
    if not isinstance(uncertain, list) or any(name not in COMPONENTS for name in uncertain):
        raise ValueError("invalid uncertain component state")
    if "inputs_by_channel" in state and (not isinstance(state["inputs_by_channel"], dict) or
            any(not isinstance(value, dict) for value in state["inputs_by_channel"].values())):
        raise ValueError("invalid evaluated channel inputs")
    for name, entry in state["components"].items():
        if name not in COMPONENTS or not isinstance(entry, dict) or not valid_hash(entry.get("input_hash"), HASH) or not valid_hash(entry.get("source_sha"), SHA):
            raise ValueError("invalid applied component record")
        if name == "bot" and channel == "beta":
            raise ValueError("beta has no managed bot component")
        if not isinstance(entry.get("version"), str) or not entry["version"]:
            raise ValueError("applied component version missing")
        try:
            applied = datetime.fromisoformat(entry["applied_at"])
        except (KeyError, TypeError, ValueError) as exc:
            raise ValueError("applied component timestamp missing/invalid") from exc
        if applied.tzinfo is None:
            raise ValueError("applied component timestamp has no timezone")
        if name == "server" and (not isinstance(entry.get("artifacts"), dict) or not entry["artifacts"] or
                                  any(not valid_hash(value, HASH) for value in entry["artifacts"].values())):
            raise ValueError("applied server artifact evidence missing/invalid")
        if name == "client" and not valid_hash(entry.get("pack_sha256"), HASH):
            raise ValueError("applied client artifact evidence missing/invalid")
        if "module_hashes" in entry and (not isinstance(entry["module_hashes"], dict) or
                any(not valid_hash(value, HASH) for value in entry["module_hashes"].values())):
            raise ValueError("invalid applied module hashes")
    return state


def valid_hash(value, pattern):
    return isinstance(value, str) and pattern.fullmatch(value) is not None


def read_json(path):
    try:
        mode = path.lstat().st_mode
    except FileNotFoundError:
        return None
    if stat.S_ISLNK(mode):
        raise ValueError(f"receipt must not be a symlink: {path}")
    if not stat.S_ISREG(mode):
        raise ValueError(f"receipt must be a regular file: {path}")
    value = json.loads(path.read_text())
    if not isinstance(value, dict):
        raise ValueError(f"expected a JSON object: {path}")
    return value


def snapshot(data, channel):
    if not data.is_dir() or data.is_symlink():
        raise ValueError("runtime data directory missing or symlinked")
    state = read_json(data / ".newhaven-components.json")
    if state is not None:
        validate_state(state, channel)
    failure = read_json(data / ".newhaven-handoff-failure.json")
    return {"state": state, "legacy": read_json(data / ".newhaven-deploy.json"),
            "quarantined": failure is not None, "failure": failure}


def validate_quarantine(failure, channel):
    if not isinstance(failure, dict) or type(failure.get("schema_version")) is not int or failure.get("schema_version") != 1 or failure.get("kind") != "handoff_failure" or failure.get("channel") != channel:
        raise ValueError("recovery needs a valid quarantine marker for this channel")
    source = failure.get("source", {})
    if not isinstance(source, dict) or not valid_hash(source.get("sha"), SHA) or source.get("kind") != "github" or source.get("dirty") is not False:
        raise ValueError("quarantine lacks clean source provenance; inspect before recovering")


def reload_safe(before, after):
    changed = [p for p in before.keys() | after.keys() if before.get(p) != after.get(p)]
    if not changed:
        return True
    packs_before = {p.split("/")[2] for p in before}
    packs_after = {p.split("/")[2] for p in after}
    if packs_before != packs_after or any(
            f"pack/datapacks/{name}/pack.mcmeta" not in before or
            f"pack/datapacks/{name}/pack.mcmeta" not in after for name in packs_before):
        return False
    # First version: only recipes, loot, predicates, and non-function tags in an
    # existing pack. New/removed packs, functions, advancements and worldgen restart.
    pattern = re.compile(r"^pack/datapacks/[^/]+/data/[^/]+/(recipe|loot_table|predicate|tags/(?!function(?:/|$))[^/]+)/.*\.json$")
    return all(pattern.match(path) for path in changed)


def make_plan(repo, revision, channel, observed, world_snapshot="none", recover=False):
    if world_snapshot not in ("none", "stopped"):
        raise ValueError("world snapshot must be none or stopped")
    if channel != "prod" and world_snapshot != "none":
        raise ValueError("stopped-world recovery snapshots are production-only")
    if not isinstance(observed, dict) or type(observed.get("quarantined")) is not bool:
        raise ValueError("snapshot must explicitly report quarantine state")
    if observed["quarantined"] and not recover:
        raise ValueError("existing handoff is quarantined; recover that transaction first")
    if recover:
        if not observed["quarantined"]:
            raise ValueError("there is no quarantined transaction to recover")
        validate_quarantine(observed.get("failure"), channel)
    if "state" not in observed:
        raise ValueError("snapshot has no component state")
    state = observed.get("state")
    if state is not None:
        validate_state(state, channel)
    current = fingerprints(repo, revision, channel)
    old = state["components"] if state else {}
    changes = {c: current["hashes"][c] is not None and old.get(c, {}).get("input_hash") != current["hashes"][c] for c in COMPONENTS}
    for name in (state or {}).get("uncertain", []):
        changes[name] = True
    if recover:
        # Failed runtime swaps can have replaced jars even without a receipt.
        # Rebuild and re-establish the complete tested server/client pair.
        changes.update(server=True, data=True, client=True)
    restart = changes["server"]
    if changes["data"] and not restart:
        previous = fingerprints(repo, old["data"]["source_sha"], channel)["data_files"] if "data" in old else {}
        restart = "data" not in old or "data" in (state or {}).get("uncertain", []) or not reload_safe(previous, current["data_files"])
    modules = set()
    for component in ("server", "client"):
        if changes[component] or (component == "server" and restart):
            previous_modules = old.get(component, {}).get("module_hashes", {})
            modules.update(m for m in current["component_modules"][component]
                           if m in current["buildable"] and previous_modules.get(m) != current["module_hashes"][m])
    for mod in tuple(modules):
        modules.update(DEPENDENCIES.get(mod, ()))
    if recover:
        modules.update(current["buildable"])
    modules = list(modules)
    # The one local compile dependency is staged/built before its dependent.
    modules.sort(key=lambda m: (m != "gooddog", m))
    legacy = observed.get("legacy") or {}
    if not isinstance(legacy, dict) or (legacy and not isinstance(legacy.get("source"), dict)):
        raise ValueError("invalid legacy deployment provenance")
    previous_server = old.get("server", {}).get("source_sha") or legacy.get("source", {}).get("sha")
    owned_before = fingerprints(repo, previous_server, channel)["configured_datapacks"] if valid_hash(previous_server, SHA) else []
    if recover:
        failed_sha = observed["failure"]["source"]["sha"]
        owned_before = sorted(set(owned_before) | set(fingerprints(repo, failed_sha, channel)["configured_datapacks"]))
    return {"schema_version": 1, "channel": channel, "source_sha": revision,
            "base_components": old, "base_observation_hash": digest(observed), "bootstrap": state is None,
            "previous_datapacks": owned_before,
            "recovery": recover,
            "inputs": current, "inputs_by_channel": {
                lane: fingerprints(repo, revision, lane)["hashes"] for lane in ("beta", "prod")},
            "actions": {"server": restart, "data": changes["data"], "client": changes["client"],
                        "bot": changes["bot"], "reload": changes["data"] and not restart,
                        "smoke": restart or changes["client"], "build_mods": modules},
            "world_snapshot": world_snapshot if restart else "none"}


def atomic_json(path, value, mode=0o600):
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, name = tempfile.mkstemp(prefix="." + path.name, dir=path.parent)
    try:
        with os.fdopen(fd, "w") as stream:
            os.fchmod(stream.fileno(), mode)
            json.dump(value, stream, indent=2, sort_keys=True)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(name, path)
        directory = os.open(path.parent, os.O_RDONLY | os.O_DIRECTORY)
        try:
            os.fsync(directory)
        finally:
            os.close(directory)
    finally:
        if os.path.exists(name):
            os.unlink(name)


def record(path, plan, components, client_sha=None, client_hash=None, artifact_root=None):
    """Caller must hold the runtime mutation lock through apply and this write."""
    state = read_json(path)
    assert_base(state, plan)
    if state is None:
        state = {"schema_version": 1, "kind": "component_deployment", "channel": plan["channel"], "components": {}}
    validate_state(state, plan["channel"])
    now = datetime.now(timezone.utc).isoformat()
    for name in components:
        if name not in COMPONENTS or plan["inputs"]["hashes"][name] is None:
            raise ValueError("unknown/inactive component")
        if not plan["actions"][name] and not (name == "data" and plan["actions"]["server"]):
            raise ValueError("cannot stamp an unplanned component")
        entry = {"input_hash": plan["inputs"]["hashes"][name], "source_sha": plan["source_sha"], "applied_at": now,
                 "version": plan["inputs"]["version"]}
        if name in ("server", "client"):
            entry["module_hashes"] = {m: plan["inputs"]["module_hashes"][m]
                                      for m in plan["inputs"]["component_modules"][name]}
        if name == "client":
            if not SHA.fullmatch(client_sha or "") or not HASH.fullmatch(client_hash or ""):
                raise ValueError("verified client publication identity required")
            entry.update(source_sha=client_sha, pack_sha256=client_hash, version=plan["inputs"]["version"])
        if name == "server":
            if artifact_root is None:
                raise ValueError("server artifact root required")
            entry["artifacts"] = {m: hashlib.sha256((artifact_root / "mods" / m / "build/libs" / jar).read_bytes()).hexdigest()
                                  for m, jar in plan["inputs"]["jars"].items()}
        state["components"][name] = entry
    state["uncertain"] = sorted(set(state.get("uncertain", [])) - set(components))
    # No-op receipts advance evaluation, never an unchanged component's applied SHA.
    complete = not state["uncertain"] and all(value is None or state["components"].get(c, {}).get("input_hash") == value
                   for c, value in plan["inputs"]["hashes"].items())
    if complete:
        state["evaluated_source"] = {"sha": plan["source_sha"], "kind": "github", "dirty": False}
        state["inputs_by_channel"] = plan["inputs_by_channel"]
        state["completed_at"] = now
    else:
        state.pop("evaluated_source", None)
        state.pop("inputs_by_channel", None)
        state.pop("completed_at", None)
    # Only artifact provenance is shared with read-only dashboard/bot consumers.
    # Plans, staged inputs and private rollback data retain their private modes.
    atomic_json(path, state, mode=0o644)
    return state


def mark_uncertain(path, plan, name):
    """Durably invalidate success before a non-restart mutation (lock required)."""
    state = read_json(path)
    assert_base(state, plan)
    if state is None or name not in COMPONENTS or not plan["actions"][name]:
        raise ValueError("cannot begin an unplanned component mutation")
    state["uncertain"] = sorted(set(state.get("uncertain", [])) | {name})
    for field in ("evaluated_source", "inputs_by_channel", "completed_at"):
        state.pop(field, None)
    atomic_json(path, state, mode=0o644)


def verify_evaluation(repo, revision, state, channel):
    validate_state(state, channel)
    if state.get("uncertain"):
        raise ValueError("component deployment is uncertain")
    source = state.get("evaluated_source", {})
    if not isinstance(source, dict) or source.get("kind") != "github" or source.get("dirty") is not False or not valid_hash(source.get("sha"), SHA):
        raise ValueError("component deployment is incomplete or not clean GitHub provenance")
    expected = fingerprints(repo, revision, channel)["hashes"]
    if any(value is not None and state["components"].get(c, {}).get("input_hash") != value for c, value in expected.items()):
        raise ValueError("candidate component inputs do not match the applied release")
    for lane in ("beta", "prod"):
        if state.get("inputs_by_channel", {}).get(lane) != fingerprints(repo, revision, lane)["hashes"]:
            raise ValueError(f"candidate {lane} inputs were not evaluated by this deployment")
    return source["sha"]


def assert_base(state, plan):
    if state is None:
        if not plan["bootstrap"]:
            raise ValueError("applied receipt disappeared after planning")
        return
    validate_state(state, plan["channel"])
    for name in COMPONENTS:
        current = state["components"].get(name)
        if current != plan["base_components"].get(name) and (
                not current or current["input_hash"] != plan["inputs"]["hashes"][name]):
            raise ValueError(f"{name} changed after planning; regenerate the plan")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    read = sub.add_parser("snapshot")
    read.add_argument("--data", type=Path, required=True)
    read.add_argument("--channel", choices=("beta", "prod"), required=True)
    plan = sub.add_parser("plan")
    plan.add_argument("--repo", type=Path, required=True)
    plan.add_argument("--source-sha", required=True)
    plan.add_argument("--channel", choices=("beta", "prod"), required=True)
    plan.add_argument("--snapshot", type=Path, required=True)
    plan.add_argument("--output", type=Path, required=True)
    plan.add_argument("--world-snapshot", choices=("none", "stopped"), default="none")
    save = sub.add_parser("record")
    save.add_argument("--state", type=Path, required=True)
    save.add_argument("--plan", type=Path, required=True)
    save.add_argument("--components", nargs="*", default=[])
    save.add_argument("--client-sha")
    save.add_argument("--client-hash")
    save.add_argument("--artifact-root", type=Path)
    value = sub.add_parser("value")
    value.add_argument("plan", type=Path)
    value.add_argument("field")
    check = sub.add_parser("assert-base")
    check.add_argument("--state", type=Path, required=True)
    check.add_argument("--plan", type=Path, required=True)
    args = parser.parse_args()
    if args.command == "snapshot":
        print(json.dumps(snapshot(args.data, args.channel)))
    elif args.command == "plan":
        result = make_plan(args.repo, args.source_sha, args.channel, json.loads(args.snapshot.read_text()), args.world_snapshot)
        atomic_json(args.output, result)
        print(json.dumps(result["actions"], indent=2))
    elif args.command == "record":
        record(args.state, json.loads(args.plan.read_text()), args.components, args.client_sha, args.client_hash, args.artifact_root)
    elif args.command == "assert-base":
        assert_base(read_json(args.state), json.loads(args.plan.read_text()))
    else:
        value = json.loads(args.plan.read_text())
        for key in args.field.split("."):
            value = value[key]
        if isinstance(value, list):
            print("\n".join(value))
        elif isinstance(value, bool):
            print(str(value).lower())
        elif isinstance(value, dict):
            print(json.dumps(value, sort_keys=True))
        else:
            print(value)


if __name__ == "__main__":
    main()
