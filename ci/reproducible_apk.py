#!/usr/bin/env python3
"""Normalize an AGP debug APK, then align and sign it with the lab test key."""

import argparse
import subprocess
import tempfile
import zipfile
from pathlib import Path

ZIP_EPOCH = (1980, 1, 1, 0, 0, 0)  # Earliest timestamp representable by ZIP.
SIGNATURE_SUFFIXES = (".RSA", ".DSA", ".EC", ".SF")


def is_old_signature(name: str) -> bool:
    upper = name.upper()
    return upper.startswith("META-INF/") and (
        upper == "META-INF/MANIFEST.MF" or upper.endswith(SIGNATURE_SUFFIXES)
    )


def normalize(source_path: Path, normalized_path: Path) -> None:
    with zipfile.ZipFile(source_path) as source, zipfile.ZipFile(
        normalized_path, "w", compression=zipfile.ZIP_STORED, allowZip64=False
    ) as output:
        names = source.namelist()
        if len(names) != len(set(names)):
            raise ValueError("APK contains duplicate ZIP entry names")
        for name in sorted(names):
            original = source.getinfo(name)
            if original.is_dir() or is_old_signature(name):
                continue
            entry = zipfile.ZipInfo(name, ZIP_EPOCH)
            entry.compress_type = zipfile.ZIP_STORED
            entry.create_system = 3
            entry.external_attr = 0o100644 << 16
            output.writestr(entry, source.read(original))


def run(*args: str) -> None:
    subprocess.run(args, check=True)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--keystore", type=Path, required=True)
    args = parser.parse_args()
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.output.parent) as temporary:
        temporary_path = Path(temporary)
        normalized = temporary_path / "normalized.apk"
        aligned = temporary_path / "aligned.apk"
        normalize(args.input, normalized)
        run(str(args.build_tools / "zipalign"), "-f", "4", str(normalized), str(aligned))
        run(
            str(args.build_tools / "apksigner"), "sign",
            "--ks", str(args.keystore),
            "--ks-key-alias", "lab-debug",
            "--ks-pass", "pass:test-only-fintrust",
            "--key-pass", "pass:test-only-fintrust",
            "--min-sdk-version", "26",
            "--v1-signing-enabled", "false",
            "--v2-signing-enabled", "true",
            "--v3-signing-enabled", "false",
            "--v4-signing-enabled", "false",
            "--out", str(args.output), str(aligned),
        )
    run(str(args.build_tools / "zipalign"), "-c", "4", str(args.output))
    run(str(args.build_tools / "apksigner"), "verify", "--verbose", str(args.output))


if __name__ == "__main__":
    main()
