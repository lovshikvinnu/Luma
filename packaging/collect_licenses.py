"""Collect exact third-party license and notice files for the standalone Windows release."""
from __future__ import annotations

import importlib.metadata
import pathlib
import shutil
import sys

PROJECT_ROOT = pathlib.Path(__file__).resolve().parent.parent
CANONICAL_DIR = PROJECT_ROOT / "packaging" / "licenses"

# Package name -> list of relative paths inside dist-info/site-packages to collect
TARGETS: dict[str, tuple[str, ...]] = {
    "opencv-contrib-python": ("cv2/LICENSE.txt", "cv2/LICENSE-3RD-PARTY.txt"),
    "certifi": ("certifi-*/licenses/LICENSE",),
    "absl-py": ("absl_py-*/licenses/LICENSE", "absl_py-*/licenses/AUTHORS"),
    "tzdata": ("tzdata-*/licenses/LICENSE", "tzdata-*/licenses/licenses/LICENSE_APACHE"),
    "packaging": (
        "packaging-*/licenses/LICENSE",
        "packaging-*/licenses/LICENSE.APACHE",
        "packaging-*/licenses/LICENSE.BSD",
    ),
    "sounddevice": ("sounddevice-*/licenses/LICENSE",),
    "cffi": ("cffi-*/licenses/LICENSE",),
    "pycparser": ("pycparser-*/licenses/LICENSE",),
    "contourpy": ("contourpy-*/licenses/LICENSE",),
    "cycler": ("cycler-*/LICENSE",),
    "fonttools": ("fonttools-*/licenses/LICENSE", "fonttools-*/licenses/LICENSE.external"),
    "kiwisolver": ("kiwisolver-*/licenses/LICENSE",),
    "pyparsing": ("pyparsing-*/licenses/LICENSE",),
    "python-dateutil": (
        "python_dateutil-*/licenses/LICENSE",
        "python_dateutil-*/licenses/AUTHORS.md",
    ),
    "pillow": ("pillow-*/licenses/LICENSE",),
    "matplotlib": ("matplotlib-*/LICENSE",),
}


def collect(dest_dir: pathlib.Path) -> list[str]:
    dest_dir.mkdir(parents=True, exist_ok=True)
    copied: list[str] = []

    # 1. Copy canonical license texts (LGPL-3.0, GPL-3.0, Apache-2.0)
    for name in ("LGPL-3.0.txt", "GPL-3.0.txt", "Apache-2.0.txt"):
        src = CANONICAL_DIR / name
        if not src.is_file():
            raise FileNotFoundError(f"Missing canonical license text: {src}")
        shutil.copy2(src, dest_dir / name)
        copied.append(name)

    # 2. Resolve site-packages root from installed distributions
    site_packages: set[pathlib.Path] = set()
    for dist in importlib.metadata.distributions():
        try:
            root = pathlib.Path(dist._path).parent  # type: ignore[attr-defined]
            if root.is_dir():
                site_packages.add(root)
        except Exception:
            continue

    # 3. Copy exact license/notice files from each target package
    for pkg, patterns in sorted(TARGETS.items()):
        pkg_dir = dest_dir / pkg
        pkg_found = False
        for pattern in patterns:
            matches: list[pathlib.Path] = []
            for sp in sorted(site_packages):
                matches.extend(sorted(sp.glob(pattern)))
            for src in matches:
                if not src.is_file():
                    continue
                pkg_dir.mkdir(parents=True, exist_ok=True)
                target_name = src.name
                if (pkg_dir / target_name).exists() and src.parent.name != pkg:
                    target_name = f"{src.parent.name}_{src.name}"
                shutil.copy2(src, pkg_dir / target_name)
                copied.append(f"{pkg}/{target_name}")
                pkg_found = True
        if not pkg_found:
            print(f"WARNING: No license file found for {pkg}", file=sys.stderr)

    # 4. Add Python / PySide6 / Qt LGPL & third-party note file inside licenses/
    qt_note = """PySide6 / Qt 6 — LGPL-3.0 Notice
================================

Luma bundles PySide6-Essentials (6.12.1) and shiboken6 (6.12.1), including the
Qt 6 Core, Gui, Network, Svg, and Widgets modules and standard Qt plugins, under
the terms of the GNU Lesser General Public License, version 3 (LGPL-3.0-only).
See LGPL-3.0.txt and GPL-3.0.txt in this directory for the complete license texts.

Copyright (C) The Qt Company Ltd. and other contributors.
Source code for PySide6, shiboken6, and Qt 6 is available from:
  - https://code.qt.io/cgit/pyside/pyside-setup.git
  - https://download.qt.io/official_releases/qt/

Dynamic Linking & Library Replacement
-------------------------------------
All PySide6, shiboken6, and Qt 6 binaries are distributed as separate dynamic
shared libraries (.dll and .pyd files) inside _internal\\PySide6\\ and
_internal\\shiboken6\\ so end users may inspect, debug, or replace them with
ABI-compatible versions.

Luma's PolyForm Noncommercial License 1.0.0 applies ONLY to Luma's original
source code and assets. It does NOT restrict any rights granted under LGPL-3.0,
including reverse engineering of the combined work strictly to the extent
required to debug modifications made to the LGPL-3.0 libraries (LGPL-3.0 §4(e)).
"""
    (dest_dir / "PYSIDE6-QT-LGPL-NOTICE.txt").write_text(qt_note, encoding="utf-8")
    copied.append("PYSIDE6-QT-LGPL-NOTICE.txt")

    return sorted(copied)


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: collect_licenses.py <destination_licenses_dir>", file=sys.stderr)
        return 2
    dest = pathlib.Path(sys.argv[1]).resolve()
    copied = collect(dest)
    print(f"Collected {len(copied)} license/notice files into {dest}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
