"""Build-matrix and artifact helpers for Clear F3's GitHub workflows."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import tomllib
import zipfile


ROOT = Path(__file__).resolve().parents[2]


def properties(path):
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith(("#", "!")) and "=" in line:
            key, value = line.split("=", 1)
            result[key.strip()] = value.strip()
    return result


def component(value):
    if not re.fullmatch(r"[0-9][0-9A-Za-z.+_-]*", value):
        raise ValueError(f"Invalid version component: {value!r}")
    return value


def targets(root, selection=""):
    version = component(properties(root / "gradle.properties")["version"])
    primary = (root / "fabric/versions/mainProject").read_text(encoding="utf-8").strip()
    result = []
    shared = {}
    for loader, dependency in (("fabric", "fabric_api_version"), ("neoforge", "neoforge_version")):
        versions = json.loads((root / loader / "versions.json").read_text(encoding="utf-8"))["versions"]
        if not versions or len(set(versions)) != len(versions) or primary not in versions:
            raise ValueError(f"{loader} targets must be unique and include {primary}")
        for minecraft in versions:
            if not re.fullmatch(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", minecraft):
                raise ValueError(f"Invalid Minecraft target: {minecraft!r}")
            specific = properties(root / loader / "versions" / minecraft / "gradle.properties")
            if specific["minecraft_version"] != minecraft:
                raise ValueError(f"Mismatched Minecraft properties for {loader}:{minecraft}")
            if loader == "fabric":
                shared[minecraft] = specific["java_version"]
            elif shared.get(minecraft) != specific["java_version"]:
                raise ValueError(f"NeoForge {minecraft} needs a matching common source node and Java version")
            result.append({"loader": loader, "minecraft": minecraft,
                           "dependency": component(specific[dependency]),
                           "common": loader == "fabric" and minecraft == primary})
    for target in result:
        loader, minecraft = target["loader"], target["minecraft"]
        target["id"] = f"{loader}:{minecraft}"
        target["task"] = f":{loader}:{minecraft}:build"
        target["smoke"] = f":{loader}:{minecraft}:runSmokeTest" if loader == "neoforge" else ""
        target["artifact"] = f"clear-f3-target-{loader}-{minecraft}"
        if loader == "fabric":
            target["filename"] = f"clean-f3-v{version}-fabric-{target['dependency']}mc.jar"
        else:
            target["filename"] = f"clean-f3-v{version}-mc-{minecraft}-{loader}-{target['dependency']}.jar"
    if len({target["filename"] for target in result}) != len(result):
        raise ValueError("Multiple build targets produce the same release filename")
    if selection.strip():
        selected = set()
        for selector in selection.split(","):
            selector = selector.strip()
            matches = [target["id"] for target in result
                       if selector in (target["loader"], target["id"])]
            if not matches:
                raise ValueError(f"Unknown target: {selector!r}")
            selected.update(matches)
        result = [target for target in result if target["id"] in selected]
    return result


def build_matrix(root, selection=""):
    fields = ("loader", "minecraft", "task", "artifact", "common", "smoke")
    return {"include": [{field: target[field] for field in fields} for target in targets(root, selection)]}


def output(name, value):
    print(f"{name}={value}")
    if destination := os.environ.get("GITHUB_OUTPUT"):
        with open(destination, "a", encoding="utf-8") as stream:
            stream.write(f"{name}={value}\n")


def require_files(paths):
    for path in paths:
        if not path.is_file() or path.stat().st_size == 0:
            raise ValueError(f"Missing or empty installable JAR: {path}")


def copy_files(paths, destinations):
    require_files(paths)
    for source, destination in zip(paths, destinations):
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination)


def checksums(directory, paths):
    lines = []
    for path in sorted(paths):
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        lines.append(f"{digest}  {path.relative_to(directory).as_posix()}")
    (directory / "SHA256SUMS").write_text("\n".join(lines) + "\n", encoding="utf-8")


def verify_jar(root, target, path):
    """Check the actual mod descriptor, Java release and F3 integration before upload."""
    loader, minecraft = target["loader"], target["minecraft"]
    mc = tuple(map(int, minecraft.split(".")))
    props = properties(root / loader / "versions" / minecraft / "gradle.properties")
    java = int(props["java_version"])
    neo = loader == "neoforge"
    native = neo and (minecraft == "1.20.1" or (1, 21) <= mc < (1, 21, 9))
    prefix = "io/github/piscescup/"

    def check(ok, reason):
        if not ok:
            raise ValueError(f"{path.name}: {reason}")

    require_files([path])
    with zipfile.ZipFile(path) as jar:
        names = set(jar.namelist())
        classes = {name for name in names if name.startswith(prefix) and name.endswith(".class")}
        check(prefix + "mc/clear_f3/client/debug/DebugOverlay.class" in classes, "missing shared renderer")
        check(not any("/ClearF3SmokeTest" in name for name in classes), "test classes in installable JAR")
        for name in classes:
            with jar.open(name) as stream:
                header = stream.read(8)
            check(header[:4] == b"\xca\xfe\xba\xbe" and int.from_bytes(header[6:8], "big") == java + 44,
                  f"expected Java {java} bytecode for {name}")
        for locale in ("en_us", "zh_cn"):
            check(f"assets/clear_f3/lang/{locale}.json" in names, f"missing {locale} translations")

        if neo:
            descriptor = "META-INF/" + ("mods.toml" if mc < (1, 20, 5) else "neoforge.mods.toml")
            check(names & {"META-INF/mods.toml", "META-INF/neoforge.mods.toml"} == {descriptor},
                  "incorrect NeoForge descriptor")
            check("fabric.mod.json" not in names and "clear_f3.accesswidener" not in names
                  and not any(c.startswith(prefix + "fabricmc/") for c in classes), "Fabric files in NeoForge mod")
            data = tomllib.loads(jar.read(descriptor).decode())
            check(data["mods"][0]["modId"] == "clear_f3" and data["loaderVersion"] == props["fml_version_range"],
                  "incorrect mod ID or loader range")
            deps = {dep["modId"]: dep["versionRange"] for dep in data["dependencies"]["clear_f3"]}
            loader_id = "forge" if minecraft == "1.20.1" else "neoforge"
            check(deps == {"minecraft": props["minecraft_version_range"], loader_id: props["neoforge_version_range"]},
                  "incorrect game or NeoForge range")
            check("META-INF/accesstransformer.cfg" not in names and "accessTransformers" not in data,
                  "unexpected access transformer")
            check(data.get("mixins", []) == ([] if native else [{"config": "clear_f3.mixins.json"}]),
                  "incorrect Mixin registration")
            entry = prefix + "neoforgemc/clear_f3/ClearF3NeoForge"
            check(entry + ".class" in classes, "missing NeoForge entrypoint")
            client = b"".join(jar.read(c) for c in classes if c.startswith(entry))
            check((b"CustomizeGuiOverlayEvent$DebugText" in client) == native, "incorrect DebugText event registration")
            check((b"RegisterRenderPipelinesEvent" in client) == (mc >= (26, 3)),
                  "incorrect pipeline event registration")
            if minecraft == "1.20.1":
                # Minecraft.getInstance() must have its SRG runtime name in the published 47.x JAR.
                check(b"m_91087_" in client, "expected a reobfuscated 1.20.1 JAR")
        else:
            data = json.loads(jar.read("fabric.mod.json"))
            check(data["depends"]["minecraft"] == props["minecraft_dependency"], "incorrect Fabric game range")
            check(not any(c.startswith(prefix + "neoforgemc/") for c in classes), "NeoForge files in Fabric mod")

        hooks = {c for c in classes if c.endswith("DebugScreenOverlayMixin.class")}
        if native:
            check(not hooks and "clear_f3.mixins.json" not in names, "duplicate F3 hook on event-based target")
        else:
            mixins = json.loads(jar.read("clear_f3.mixins.json"))
            hook = ("Legacy" if mc < (1, 21, 9) else "") + "DebugScreenOverlayMixin"
            check(mixins["client"] == ["client." + hook] and mixins["compatibilityLevel"] == f"JAVA_{java}"
                  and hooks == {prefix + "mc/clear_f3/mixin/client/" + hook + ".class"}, "incorrect Mixin target")


def collect(root, loader, minecraft):
    target = next((target for target in targets(root) if target["id"] == f"{loader}:{minecraft}"), None)
    if target is None:
        raise ValueError(f"Unknown target: {loader}:{minecraft}")
    module = root / loader / "versions" / minecraft
    source = module / "build/libs" / target["filename"]
    verify_jar(root, target, source)
    destination = root / "build/ci" / loader / target["filename"]
    copy_files([source], [destination])
    return destination


def gather(root, selection=""):
    chosen = targets(root, selection)
    source = root / "build/targets"
    sources = [source / target["artifact"] / target["filename"] for target in chosen]
    if set(source.rglob("*.jar")) != set(sources):
        raise ValueError("Downloaded JARs do not match the selected build matrix")
    directory = root / "build/releases"
    destinations = [directory / target["loader"] / target["filename"] for target in chosen]
    copy_files(sources, destinations)
    checksums(directory, destinations)
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(summary, "a", encoding="utf-8") as stream:
            stream.write("## Clear F3 build artifacts\n\n| Loader | Minecraft | JAR |\n| --- | --- | --- |\n")
            for target in chosen:
                stream.write(f"| {target['loader']} | {target['minecraft']} | `{target['filename']}` |\n")
            stream.write("\nDownload **clear-f3-mod-jars** for the loader directories and SHA256SUMS.\n")
    return destinations


def release_notes(root, tag):
    version = component(properties(root / "gradle.properties")["version"])
    if tag not in (version, f"v{version}"):
        raise ValueError(f"Release tag must be {version!r} or {'v' + version!r}, got {tag!r}")
    changelog = (root / "CHANGELOG.md").read_text(encoding="utf-8")
    pattern = rf"^##[ \t]+(?:\[{re.escape(version)}\]|{re.escape(version)})(?:[ \t]+[^\n]*)?$"
    matches = list(re.finditer(pattern, changelog, re.MULTILINE))
    if not matches:
        raise ValueError(f"CHANGELOG.md has no section for {version}")
    if len(matches) > 1:
        raise ValueError(f"CHANGELOG.md has duplicate sections for {version}. Use one version heading for all languages.")
    remaining = changelog[matches[0].end():]
    end = re.search(r"^##[ \t]+", remaining, re.MULTILINE)
    notes = remaining[:end.start()] if end else remaining
    if not notes.strip():
        raise ValueError(f"CHANGELOG.md section for {version} is empty")
    return notes.strip() + "\n"


def release_assets(root):
    directory = root / "build/release-assets"
    chosen = targets(root)
    sources = [root / "build/releases" / target["loader"] / target["filename"] for target in chosen]
    destinations = [directory / target["filename"] for target in chosen]
    copy_files(sources, destinations)
    checksums(directory, destinations)
    return destinations


def publish_matrix(root, platform, selection=""):
    version = component(properties(root / "gradle.properties")["version"])
    platforms = ("curseforge", "modrinth") if platform == "both" else (platform,)
    return {"include": [
        {"platform": destination, "loader": target["loader"], "minecraft": target["minecraft"],
         "file": f"build/releases/{target['loader']}/{target['filename']}",
         "version": f"{version}+mc{target['minecraft']}-{target['loader']}"}
        for target in targets(root, selection)
        for destination in platforms
    ]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    for name in ("matrix", "gather", "verify"):
        commands.add_parser(name).add_argument("--targets", default="")
    collect_parser = commands.add_parser("collect")
    collect_parser.add_argument("--loader", required=True, choices=("fabric", "neoforge"))
    collect_parser.add_argument("--minecraft", required=True)
    commands.add_parser("release-info").add_argument("--tag", required=True)
    commands.add_parser("release-assets")
    publish_parser = commands.add_parser("publish-matrix")
    publish_parser.add_argument("--platform", required=True, choices=("both", "curseforge", "modrinth"))
    publish_parser.add_argument("--targets", default="")
    args = parser.parse_args()
    try:
        if args.command == "matrix":
            output("matrix", json.dumps(build_matrix(ROOT, args.targets), separators=(",", ":")))
        elif args.command == "collect":
            output("path", collect(ROOT, args.loader, args.minecraft).relative_to(ROOT).as_posix())
        elif args.command == "gather":
            gather(ROOT, args.targets)
        elif args.command == "verify":
            for target in targets(ROOT, args.targets):
                verify_jar(ROOT, target, ROOT / "build/releases" / target["loader"] / target["filename"])
                print(f"Verified {target['id']}")
        elif args.command == "release-info":
            notes = release_notes(ROOT, args.tag)
            destination = ROOT / "build/release-notes.md"
            destination.parent.mkdir(parents=True, exist_ok=True)
            destination.write_text(notes, encoding="utf-8")
            output("tag", args.tag)
        elif args.command == "release-assets":
            release_assets(ROOT)
        else:
            output("matrix", json.dumps(publish_matrix(ROOT, args.platform, args.targets), separators=(",", ":")))
    except (KeyError, OSError, ValueError, zipfile.BadZipFile) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
