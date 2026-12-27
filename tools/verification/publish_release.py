"""Verify and archive a Fabric release inside the independent Horizon project."""
import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import tempfile
import zipfile

from verify_release import verify, source_files, source_digest
from install_native_artifacts import native_source_files


def publish(source, build_id, targets, *, with_zip=False):
    source = source.resolve()
    properties = dict(line.split("=", 1) for line in (source / "gradle.properties").read_text().splitlines()
                      if "=" in line and not line.startswith("#"))
    version = properties["vss_version"]
    targets = targets or [properties["minecraft_version"]]
    jars = [source / "lib" / ("vss-" + version + "-fabric-" + target + ".jar") for target in targets]
    artifacts = [verify(jar, "fabric", build_id, source, target) for jar, target in zip(jars, targets)]
    # Keep the established production digest, and archive the complete source
    # and regression fixtures so the release can be checked against the checkout.
    snapshot_paths = set(source_files(source)) | set(native_source_files(source))
    snapshot_paths |= {p for p in (source / "src").rglob("*") if p.is_file()}
    snapshot_paths |= {p for p in (source / "tools/rust/vss-native-core/tests").rglob("*") if p.is_file()}
    snapshot = {p.relative_to(source).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
                for p in sorted(snapshot_paths)}
    manifest = {"version": version, "buildId": build_id, "minecraft": targets,
                "sourceSha256": source_digest(source),
                "createdAtUtc": datetime.now(timezone.utc).isoformat(), "artifacts": artifacts}
    # Keep previous verified outputs recoverable and never touch the sibling ports.
    archive_dir = source / "lib" / "archives" / build_id
    archive_dir.mkdir(parents=True, exist_ok=False)
    with tempfile.TemporaryDirectory(dir=source / "lib") as temporary:
        staging = Path(temporary)
        (staging / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        (staging / "source-snapshot.json").write_text(json.dumps(snapshot, indent=2) + "\n", encoding="utf-8")
        outputs = list(jars)
        if with_zip:
            bundle = staging / ("vss-" + version + ".zip")
            with zipfile.ZipFile(bundle, "w", zipfile.ZIP_DEFLATED) as output:
                for jar, target in zip(jars, targets):
                    output.write(jar, "fabric-" + target + "/" + jar.name)
                output.write(staging / "manifest.json", "manifest.json")
                output.write(staging / "source-snapshot.json", "source-snapshot.json")
                output.write(source / "LICENSE", "LICENSE")
                output.write(source / "README.md", "README.md")
                output.write(source / "CHANGELOG.md", "CHANGELOG.md")
                for name in (
                    "docs/history/performance/climate-sharing-implementation-20261102.md",
                    "docs/history/performance/climate-height-production-20261102.md",
                    "docs/history/performance/modern-generation-repair-20261102.md",
                    "docs/history/performance/decoration-pruning-20261102.md",
                    "docs/history/performance/cross-version-pruning-20261102.md",
                    "docs/history/performance/evaluation-pipeline-20261102.md",
                    "docs/history/rendering/real-authority-repair-20261102.md",
                    "docs/history/rendering/storage-helper-loading-20261102.md",
                    "docs/history/rendering/sodium-options-20261102.md",
                    "docs/compatibility/freeterraforged.md",
                ):
                    report = source / name
                    if report.is_file():
                        output.write(report, name)
            outputs.append(bundle)
        checksums = staging / "SHA256SUMS.txt"
        checksums.write_text("".join(
            hashlib.sha256(path.read_bytes()).hexdigest() + "  " + path.name + "\n"
            for path in outputs), encoding="utf-8")
        import shutil
        for path in [*outputs, checksums, staging / "manifest.json", staging / "source-snapshot.json"]:
            shutil.copy2(path, archive_dir / path.name)
        if with_zip:
            bundle.replace(source / "lib" / bundle.name)
        checksums.replace(source / "lib" / checksums.name)
        (staging / "manifest.json").replace(source / "lib" / "manifest.json")
        (staging / "source-snapshot.json").replace(source / "lib" / "source-snapshot.json")
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--build-id", required=True)
    parser.add_argument("--minecraft", action="append", choices=["1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "1.21.1", "1.20.1"])
    parser.add_argument("--with-zip", action="store_true", help="Include the optional release ZIP")
    args = parser.parse_args()
    if not args.build_id or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_." for c in args.build_id):
        parser.error("Build ID must be a simple directory name")
    publish(args.source, args.build_id, args.minecraft, with_zip=args.with_zip)
