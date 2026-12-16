#!/usr/bin/env python3
"""Builds and installs the Freestyle Learning RPG micro-pack.

Usage:
  python3 tools/build_micro_pack.py                 # download/verify, install, build all artifacts
  python3 tools/build_micro_pack.py --no-install    # build .mrpack + TLauncher zip + SHA256SUMS only
  python3 tools/build_micro_pack.py --no-mrpack     # skip .mrpack
  python3 tools/build_micro_pack.py --no-tlauncher  # skip TLauncher zip

Environment:
  PRISM_ROOT  override the Prism/ElyPrism data directory used for --prism-root
"""

from __future__ import annotations

import argparse
import hashlib
import os
import json
import shutil
import urllib.request
import uuid
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANIFEST_PATH = ROOT / "micro-pack" / "manifest.json"
OVERRIDES_DIR = ROOT / "micro-pack" / "overrides"
CACHE_DIR = ROOT / "build" / "pack-cache"
DEFAULT_INSTANCE = "FreestyleRPG"
DEFAULT_PRISM_ROOT = Path(
    os.environ.get("PRISM_ROOT", Path.home() / ".local/share/ElyPrismLauncher")
)
README_TLAUNCHER = ROOT / "micro-pack" / "README-TLauncher.txt"
USER_AGENT = "freestyle-micro-pack-builder/1.0"


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def verify(path: Path, expected_sha1: str, expected_sha512: str) -> bool:
    h1 = hashlib.sha1()
    h512 = hashlib.sha512()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            h1.update(chunk)
            h512.update(chunk)
    return h1.hexdigest() == expected_sha1 and h512.hexdigest() == expected_sha512


def download(url: str, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    tmp = destination.with_suffix(destination.suffix + ".part")
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=120) as response, tmp.open("wb") as out:
        shutil.copyfileobj(response, out)
    tmp.replace(destination)


def resolve_mods(manifest: dict, refresh: bool = False) -> list[tuple[dict, Path]]:
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    resolved: list[tuple[dict, Path]] = []
    for entry in manifest["mods"]:
        target = CACHE_DIR / entry["file"]
        if target.exists() and not verify(target, entry["sha1"], entry["sha512"]):
            target.unlink()
        if not target.exists():
            print(f"Downloading {entry['name']} ({entry['version']}) -> {entry['file']}")
            download(entry["download"], target)
            if not verify(target, entry["sha1"], entry["sha512"]):
                target.unlink()
                raise RuntimeError(f"Hash mismatch after downloading {entry['file']}")
        resolved.append((entry, target))

    for entry in manifest.get("localMods", []):
        source = ROOT / entry["path"]
        if not source.is_file():
            raise RuntimeError(f"Missing local mod {source}; run ./gradlew build first")
        target = CACHE_DIR / entry["file"]
        if refresh or not target.exists() or source.stat().st_mtime > target.stat().st_mtime:
            shutil.copy2(source, target)
        resolved.append((entry, target))
    return resolved


def ensure_instance(prism_root: Path, instance: str, manifest: dict) -> Path:
    instances_dir = prism_root / "instances"
    instance_dir = instances_dir / instance
    minecraft_dir = instance_dir / "minecraft"
    minecraft_dir.mkdir(parents=True, exist_ok=True)

    template_dir = instances_dir / "FreestyleDev"
    instance_cfg = instance_dir / "instance.cfg"
    if not instance_cfg.exists():
        lines = [
            "[General]",
            "ConfigVersion=1.3",
            "InstanceType=OneSix",
            f"name={instance}",
            f"uuid={uuid.uuid4().hex}",
            "totalTimePlayed=0",
        ]
        if (template_dir / "instance.cfg").exists():
            for line in (template_dir / "instance.cfg").read_text().splitlines():
                if line.startswith(("JavaPath=", "JavaArchitecture=", "JavaRealArchitecture=",
                                    "JavaSignature=", "JavaVendor=", "JavaVersion=",
                                    "OverrideJavaLocation=", "AutomaticJava=")):
                    lines.append(line)
        instance_cfg.write_text("\n".join(lines) + "\n")

    forge_version = manifest["forge"]
    minecraft_version = manifest["minecraft"]
    mmc_pack = {
        "components": [
            {
                "cachedName": "LWJGL 3",
                "cachedVersion": "3.3.1",
                "cachedVolatile": True,
                "dependencyOnly": True,
                "uid": "org.lwjgl3",
                "version": "3.3.1",
            },
            {
                "cachedName": "Minecraft",
                "cachedRequires": [{"suggests": "3.3.1", "uid": "org.lwjgl3"}],
                "cachedVersion": minecraft_version,
                "important": True,
                "uid": "net.minecraft",
                "version": minecraft_version,
            },
            {
                "cachedConflicts": [{"equals": minecraft_version, "uid": "net.minecraft"}],
                "cachedName": "Forge",
                "cachedRequires": [{"equals": minecraft_version, "uid": "net.minecraft"}],
                "cachedVersion": forge_version,
                "uid": "net.minecraftforge",
                "version": forge_version,
            },
        ],
        "formatVersion": 1,
    }
    (instance_dir / "mmc-pack.json").write_text(json.dumps(mmc_pack, indent=4) + "\n")
    return instance_dir


def install_instance(
    prism_root: Path, instance: str, manifest: dict, resolved: list[tuple[dict, Path]]
) -> Path:
    instance_dir = ensure_instance(prism_root, instance, manifest)
    minecraft_dir = instance_dir / "minecraft"
    mods_dir = minecraft_dir / "mods"
    if mods_dir.exists():
        for old in mods_dir.iterdir():
            if old.is_file() and old.suffix in {".jar", ".disabled"}:
                old.unlink()
    mods_dir.mkdir(parents=True, exist_ok=True)
    for entry, source in resolved:
        shutil.copy2(source, mods_dir / entry["file"])
    for source_file in OVERRIDES_DIR.rglob("*"):
        if source_file.is_file():
            relative = source_file.relative_to(OVERRIDES_DIR)
            destination = minecraft_dir / relative
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(source_file, destination)
    print(f"Installed {len(resolved)} mods + config overrides into {instance_dir}")
    return instance_dir


def build_mrpack(
    manifest: dict,
    resolved: list[tuple[dict, Path]],
    output: Path,
) -> Path:
    output.parent.mkdir(parents=True, exist_ok=True)
    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": manifest["version"],
        "name": manifest["name"],
        "summary": manifest["description"],
        "files": [],
        "dependencies": {
            "minecraft": manifest["minecraft"],
            "net.minecraftforge": manifest["forge"],
        },
    }
    for entry, _ in resolved:
        if entry.get("role") == "local" or entry.get("source") == "local":
            continue
        index["files"].append(
            {
                "path": f"mods/{entry['file']}",
                "hashes": {"sha1": entry["sha1"], "sha512": entry["sha512"]},
                "env": entry.get("env", {"client": "required", "server": "required"}),
                "downloads": [entry["download"]],
                "fileSize": entry["size"],
            }
        )
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        zf.writestr("modrinth.index.json", json.dumps(index, indent=2, ensure_ascii=False))
        for source_file in sorted(OVERRIDES_DIR.rglob("*")):
            if source_file.is_file():
                relative = source_file.relative_to(OVERRIDES_DIR)
                zf.write(source_file, Path("overrides") / relative)
        for entry, source in resolved:
            if entry.get("role") == "local" or entry.get("source") == "local":
                zf.write(source, Path("overrides/mods") / entry["file"])
    print(f"Built {output} ({output.stat().st_size / (1024 * 1024):.1f} MB)")
    return output


def build_tlauncher(
    manifest: dict,
    resolved: list[tuple[dict, Path]],
    output: Path,
) -> Path:
    """Builds a plain .minecraft archive for TLauncher (mods + overrides + README)."""
    output.parent.mkdir(parents=True, exist_ok=True)
    if not README_TLAUNCHER.is_file():
        raise RuntimeError(f"Missing {README_TLAUNCHER}")
    readme = README_TLAUNCHER.read_bytes()
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for entry, source in resolved:
            zf.write(source, Path("mods") / entry["file"])
        for source_file in sorted(OVERRIDES_DIR.rglob("*")):
            if source_file.is_file():
                zf.write(source_file, source_file.relative_to(OVERRIDES_DIR))
        zf.writestr("README-TLauncher.txt", readme)
    print(f"Built {output} ({output.stat().st_size / (1024 * 1024):.1f} MB)")
    return output


def write_checksums(manifest: dict, outputs: list[Path]) -> Path:
    """Writes build/micro-pack/SHA256SUMS for the built artifacts."""
    out_dir = ROOT / "build" / "micro-pack"
    jar = ROOT / "build" / "libs" / f"freestyle-{manifest['version']}.jar"
    files = [jar if jar.is_file() else None, *outputs]
    lines = []
    for path in files:
        if path is not None and path.is_file():
            lines.append(f"{sha256(path)}  {path.name}")
    target = out_dir / "SHA256SUMS"
    target.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Wrote {target}")
    return target


def write_manifest_summary(manifest: dict, resolved: list[tuple[dict, Path]]) -> None:
    lines = [
        f"# {manifest['name']} {manifest['version']}",
        f"# Minecraft {manifest['minecraft']} · Forge {manifest['forge']}",
        "# role\tfile\tversion\tsha256",
    ]
    for entry, source in resolved:
        lines.append(
            f"{entry['role']}\t{entry['file']}\t{entry.get('version', manifest['version'])}\t{sha256(source)}"
        )
    summary = ROOT / "micro-pack" / "LOCKFILES.txt"
    summary.write_text("\n".join(lines) + "\n")
    print(f"Wrote {summary}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--prism-root", type=Path, default=DEFAULT_PRISM_ROOT)
    parser.add_argument("--instance", default=DEFAULT_INSTANCE)
    parser.add_argument("--mrpack", type=Path, default=ROOT / "build" / "micro-pack" / "FreestyleRPG-1.0.0.mrpack")
    parser.add_argument(
        "--tlauncher",
        type=Path,
        default=ROOT / "build" / "micro-pack" / "FreestyleRPG-TLauncher-1.0.0.zip",
    )
    parser.add_argument("--no-install", action="store_true")
    parser.add_argument("--no-mrpack", action="store_true")
    parser.add_argument("--no-tlauncher", action="store_true")
    parser.add_argument("--refresh-local", action="store_true")
    args = parser.parse_args()

    manifest = json.loads(MANIFEST_PATH.read_text())
    resolved = resolve_mods(manifest, refresh=args.refresh_local)
    write_manifest_summary(manifest, resolved)
    if not args.no_install:
        install_instance(args.prism_root, args.instance, manifest, resolved)
    outputs: list[Path] = []
    if not args.no_mrpack:
        outputs.append(build_mrpack(manifest, resolved, args.mrpack))
    if not args.no_tlauncher:
        outputs.append(build_tlauncher(manifest, resolved, args.tlauncher))
    write_checksums(manifest, outputs)


if __name__ == "__main__":
    main()
