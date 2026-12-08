#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || ! -d "$1" ]]; then
  echo "Usage: bash apple-port/verify_bundled_models.sh path/to/BobsBunnyCarrotCity.app" >&2
  exit 2
fi

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
python3 - "$repo_root/assets/models" "$1" <<'PY'
import hashlib
import sys
from pathlib import Path

source, app = map(Path, sys.argv[1:])
candidates = [folder for folder in (app / "models", app / "Contents/Resources/models") if folder.is_dir()]
if len(candidates) != 1:
    raise SystemExit(f"Expected exactly one bundled models directory in {app}")
bundle = candidates[0]

manifest = source / "SHA256SUMS"
entries = [line.split(maxsplit=1) for line in manifest.read_text().splitlines()]
expected = {name for _, name in entries}
if len(entries) != 22 or len(expected) != 22:
    raise SystemExit("Expected 22 unique approved GLBs")
if (bundle / manifest.name).read_bytes() != manifest.read_bytes():
    raise SystemExit("Packaged SHA256SUMS differs from source")

actual = {path.relative_to(bundle).as_posix() for path in bundle.rglob("*.glb")}
if actual != expected:
    raise SystemExit(f"Packaged GLB paths differ: missing={expected - actual}, extra={actual - expected}")
for digest, name in entries:
    source_bytes = (source / name).read_bytes()
    packaged = (bundle / name).read_bytes()
    if packaged != source_bytes or hashlib.sha256(packaged).hexdigest() != digest:
        raise SystemExit(f"Packaged GLB bytes/hash mismatch: {name}")

print(f"GLB package integrity passed: {len(actual)}/{len(expected)} source-matching files")
PY
