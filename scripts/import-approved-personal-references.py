#!/usr/bin/env python3
"""Verify the four owner-approved files before writing them. No auto-commit or push."""
from pathlib import Path
import hashlib
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "design-references/personal/approved/"
EXPECTED = {
    "P01-Home.webp": (62192, "5f554f4812e43a408a9c10c9e140410134e3b1c53ffcea14321597ec2beac35a"),
    "P02-Debts.webp": (63376, "51d9b6ee997cfaf550ef9391be1b9cd76311d1e56d618c28e87cb522b3d60ad3"),
    "P03-Budget.webp": (65772, "507db12dcc1b60aa2002c50da78a42cf2a443ebafbe83b8d7e5bdfc94a558d0b"),
    "P04-Account.webp": (51160, "3feb5af958c2b4b2bcdeef6ee15b144dfeb962c157f013e5bc6d37b8fce5214c"),
}
def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python scripts/import-approved-personal-references.py <approved-zip>")
    payloads = {}
    with zipfile.ZipFile(sys.argv[1]) as archive:
        for name, (size, digest) in EXPECTED.items():
            info = archive.getinfo(PREFIX + name)
            if info.file_size != size:
                raise SystemExit("Unexpected size: " + name)
            data = archive.read(info)
            if hashlib.sha256(data).hexdigest() != digest:
                raise SystemExit("Unexpected hash: " + name)
            target = ROOT / PREFIX / name
            if target.exists() and target.read_bytes() != data:
                raise SystemExit("Conflicting existing asset: " + name)
            payloads[target] = data
    for target, data in payloads.items():
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        print("Verified:", target.relative_to(ROOT))
if __name__ == "__main__":
    main()
