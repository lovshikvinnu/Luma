# Third-Party Notices

Luma's own source code and original assets are source-available under the **PolyForm Noncommercial License 1.0.0** (see [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE)).

**Luma's license applies only to Luma's original code and assets. It does not override, replace, restrict, or modify the licenses or permissions of any third-party software, libraries, or model assets listed below.**

In the standalone Windows release (`Luma-v1.0.0-win64.zip`), full third-party license texts are bundled under the `licenses\` directory (in addition to package license files preserved under `_internal\`).

## Bundled Runtime Libraries & Assets

| Component | Version | License | Required Attribution | Bundled License Text Location | Special Distribution Conditions |
| --- | --- | --- | --- | --- | --- |
| **Python** | 3.12 | PSF License | Copyright (c) Python Software Foundation | Standard PSF license (runtime DLL) | Retain PSF copyright notice. |
| **PySide6-Essentials** | 6.12.1 | LGPL-3.0-only *(OR GPL-2.0-only / GPL-3.0-only)* | Copyright (C) The Qt Company Ltd. and contributors | `licenses/LGPL-3.0.txt`, `licenses/GPL-3.0.txt`, `licenses/PYSIDE6-QT-LGPL-NOTICE.txt` | Dynamically linked in `_internal/PySide6/` (Qt6Core, Qt6Gui, Qt6Network, Qt6Svg, Qt6Widgets + plugins). Users may replace DLLs/PYDs with ABI-compatible builds; see LGPL-3.0 §4(e) note below. |
| **shiboken6** | 6.12.1 | LGPL-3.0-only *(OR GPL-2.0-only / GPL-3.0-only)* | Copyright (C) The Qt Company Ltd. and contributors | `licenses/LGPL-3.0.txt`, `licenses/GPL-3.0.txt`, `licenses/PYSIDE6-QT-LGPL-NOTICE.txt` | Dynamically linked in `_internal/shiboken6/` (`shiboken6.abi3.dll`, `Shiboken.pyd`). Same LGPL-3.0 terms as PySide6. |
| **MediaPipe** | 1.5.0 | Apache-2.0 | Copyright Google LLC / MediaPipe Authors | `_internal/mediapipe-1.5.0.dist-info/licenses/LICENSE`, `_internal/mediapipe-1.5.0.dist-info/licenses/NOTICE`, `licenses/Apache-2.0.txt` | Include Apache-2.0 license and NOTICE file. |
| **MediaPipe Face Landmarker (`face_landmarker.task`)** | bundled | Apache-2.0 | Google MediaPipe Tasks | `licenses/Apache-2.0.txt` | Pretrained model asset bundled at `_internal/models/face_landmarker.task`. |
| **OpenCV (`opencv-contrib-python`)** | 5.1.0.95 | Apache-2.0 | Copyright OpenCV team and third-party contributors | `licenses/opencv-contrib-python/LICENSE.txt`, `licenses/opencv-contrib-python/LICENSE-3RD-PARTY.txt` | Includes OpenCV third-party component notices. |
| **NumPy** | 2.5.5 | BSD-3-Clause AND 0BSD AND MIT AND Zlib AND CC0-1.0 | Copyright (c) NumPy Developers | `_internal/numpy-2.5.5.dist-info/licenses/` (all subcomponent notices) | Retain copyright and subcomponent notices. |
| **Pillow** | 13.0.0 | MIT-CMU | Copyright (c) Secret Labs AB / Pillow contributors | `licenses/pillow/LICENSE` | Retain copyright notice and permission notice. |
| **Matplotlib** | 3.11.2 | Matplotlib License (PSF-based) | Copyright (c) Matplotlib Development Team | `licenses/matplotlib/LICENSE`, `_internal/matplotlib/mpl-data/fonts/ttf/LICENSE_DEJAVU`, `_internal/matplotlib/mpl-data/fonts/ttf/LICENSE_STIX` | Transitive dependency imported by MediaPipe; includes DejaVu/STIX font notices. |
| **contourpy** | 1.4.0 | BSD-3-Clause | Copyright (c) ContourPy Developers | `licenses/contourpy/LICENSE` | Transitive dependency of Matplotlib. |
| **cycler** | 0.12.1 | BSD-3-Clause | Copyright (c) matplotlib project | `licenses/cycler/LICENSE` | Transitive dependency of Matplotlib. |
| **fonttools** | 4.69.1 | MIT | Copyright (c) FontTools Developers | `licenses/fonttools/LICENSE`, `licenses/fonttools/LICENSE.external` | Transitive dependency of Matplotlib. |
| **kiwisolver** | 1.5.1 | BSD-3-Clause | Copyright (c) Nucleic Development Team | `licenses/kiwisolver/LICENSE` | Transitive dependency of Matplotlib. |
| **pyparsing** | 3.3.4 | MIT | Copyright (c) Paul T. McGuire | `licenses/pyparsing/LICENSE` | Transitive dependency of Matplotlib. |
| **python-dateutil** | 4.0.0 | BSD-3-Clause | Copyright (c) Gustavo Niemeyer / Paul Ganssle | `licenses/python-dateutil/LICENSE`, `licenses/python-dateutil/AUTHORS.md` | Transitive dependency of Matplotlib. |
| **tzdata** | 2026.6 | Apache-2.0 | Copyright (c) Python tzdata maintainers (IANA TZDB is public domain) | `licenses/tzdata/LICENSE`, `licenses/tzdata/LICENSE_APACHE` | Transitive timezone data dependency. |
| **sounddevice** (`_sounddevice_data`) | 0.5.6 | MIT | Copyright (c) Matthias Geier | `licenses/sounddevice/LICENSE` | Transitive dependency bundled via MediaPipe. |
| **cffi** | 2.1.1 | MIT-0 | Copyright (c) Armin Rigo, Maciej Fijalkowski | `licenses/cffi/LICENSE` | Transitive dependency of sounddevice. |
| **pycparser** | 3.12 | BSD-3-Clause | Copyright (c) Eli Bendersky | `licenses/pycparser/LICENSE` | Transitive dependency of cffi. |
| **absl-py** | 2.5.1 | Apache-2.0 | Copyright (c) The Abseil Authors | `licenses/absl-py/LICENSE`, `licenses/absl-py/AUTHORS` | Transitive dependency of MediaPipe. |
| **flatbuffers** | 25.12.19 | Apache-2.0 | Copyright Google Inc. | `licenses/Apache-2.0.txt` | Upstream wheel omits a license file; canonical Apache-2.0 text is bundled in `licenses/Apache-2.0.txt`. |
| **certifi** | 2026.11.20 | MPL-2.0 | Copyright (c) Kenneth Reitz / certifi maintainers | `licenses/certifi/LICENSE` | Bundled CA certificate bundle. |
| **packaging** | 26.4 | Apache-2.0 OR BSD-2-Clause | Copyright (c) Donald Stufft and contributors | `licenses/packaging/LICENSE`, `licenses/packaging/LICENSE.APACHE`, `licenses/packaging/LICENSE.BSD` | Transitive metadata dependency. |
| **Microsoft Visual C++ Runtime** (`MSVCP140*.dll`, `VCRUNTIME140*.dll`) | bundled via PySide6/Python | Microsoft Redistributable | Copyright (c) Microsoft Corporation | System / Qt runtime component | Bundled unmodified as required runtime DLLs. |
| **opengl32sw.dll** (Mesa software OpenGL) | bundled via PySide6 | MIT-style / Mesa | Copyright (c) Mesa / Qt contributors | Qt upstream notice | Bundled unmodified inside `_internal/PySide6/`. |

## Build-Time & Development Dependencies (Not Runtime Application Code)

| Component | Version | License | Purpose |
| --- | --- | --- | --- |
| **PyInstaller** | 6.22.3 | GPL-2.0-or-later with Bootloader Exception | Windows bundler (exception permits distributing bundled apps under Luma's license). |
| **pyinstaller-hooks-contrib** | 2026.11 | Apache-2.0 OR GPL-2.0-or-later | PyInstaller community hooks. |
| **altgraph / pefile / setuptools** | 0.17.5 / 2024.8.26 / 84.2.1 | MIT | PyInstaller packaging dependencies. |
| **pywin32-ctypes** | 0.2.3 | BSD-3-Clause | PyInstaller Windows dependency. |
| **pytest / iniconfig / pluggy** | 9.2.0 / 2.3.1 / 1.7.0 | MIT | Test runner (excluded from release bundle). |
| **colorama / Pygments** | 0.4.6 / 2.21.0 | BSD / BSD-2-Clause | Test runner dependencies (excluded from release bundle). |

## Original Luma Assets

The following assets are original works created for Luma (covered by `LICENSE`, PolyForm Noncommercial 1.0.0):

- `luma/ui/icon.py` — Programmatic vector drawing using Qt `QPainter`.
- `packaging/luma.ico` — Windows icon generated by `packaging/generate_icon.py`.
- `docs/assets/luma-logo.png` — Logo PNG generated from `luma/ui/icon.py`.
- `docs/assets/*.png` — Screenshots captured directly from Luma's UI using a synthetic geometric sample preview (no real webcam footage).

## LGPL-3.0 §4(e) & PolyForm Noncommercial 1.0.0 Interaction

Luma selects **LGPL-3.0-only** for `PySide6-Essentials` and `shiboken6` (no GPL-only Qt add-on modules are bundled; only `Qt6Core`, `Qt6Gui`, `Qt6Network`, `Qt6Svg`, `Qt6Widgets`, and standard plugins are included).

- **Dynamic linking & replacement:** All PySide6, shiboken6, and Qt binaries are shipped as separate `.dll`/`.pyd` files inside `_internal\PySide6\` and `_internal\shiboken6\`.
- **Reverse engineering for debugging LGPL libraries:** Per **LGPL-3.0 §4(e)**, nothing in Luma's `LICENSE` (PolyForm Noncommercial 1.0.0), `NOTICE`, or `COMMERCIAL-LICENSE.md` prohibits or restricts users from modifying or reverse engineering the combined work strictly as necessary to debug modifications made to the LGPL-3.0-covered Qt/PySide6 libraries.
- **No override:** PolyForm Noncommercial 1.0.0 governs only Luma's original code and assets. Third-party license permissions remain intact.
- **Disclaimer:** This documentation is provided for transparency and compliance hygiene and does not constitute formal legal advice.
