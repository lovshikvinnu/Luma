# Third-Party Notices

Luma bundles and relies on third-party software components and model assets. Their respective licenses and notices are summarized below.

## Bundled Runtime Libraries & Assets

| Component | Purpose | License |
| --- | --- | --- |
| **Python 3.12** | Runtime interpreter | PSF License |
| **PySide6-Essentials / shiboken6** | Qt 6 desktop UI framework (dynamically linked in `_internal/PySide6/`) | LGPL-3.0-only (or GPL-2.0-only / GPL-3.0-only) |
| **MediaPipe** | Facial landmark inference pipeline | Apache License 2.0 |
| **MediaPipe Face Landmarker (`face_landmarker.task`)** | Pretrained facial landmark model asset | Apache License 2.0 |
| **OpenCV (`opencv-contrib-python`)** | Webcam frame capture and color conversion | Apache License 2.0 |
| **NumPy** | Array operations | BSD-3-Clause (with bundled subcomponents) |
| **Pillow** | Icon generation during build | HPND / MIT-CMU |
| **PyInstaller** | Windows application bundler | GPL-2.0-or-later with Bootloader Exception |

## LGPL-3.0 Notice (PySide6 / Qt)

In compliance with the GNU Lesser General Public License v3.0 (LGPL-3.0), Luma distributes PySide6 and Qt libraries as separate dynamic shared libraries inside the `_internal\` directory of the standalone Windows release so end users may inspect or replace them with compatible versions. Full Qt / PySide6 license details are available at https://www.qt.io/licensing/ and https://pypi.org/project/PySide6-Essentials/.

## Apache License 2.0 Notice (MediaPipe, Face Landmarker Model, OpenCV)

MediaPipe, the `face_landmarker.task` model asset (Google MediaPipe Tasks), and OpenCV are provided under the Apache License, Version 2.0. You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0.
