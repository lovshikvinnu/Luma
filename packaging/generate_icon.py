"""Generate packaging/luma.ico from Luma's programmatic eye icon."""

from __future__ import annotations

import io
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")

from PIL import Image
from PySide6.QtCore import QBuffer, QIODevice
from PySide6.QtWidgets import QApplication

from luma.ui.icon import build_luma_icon

OUTPUT_ICO = Path(__file__).resolve().parent / "luma.ico"


def main() -> None:
    app = QApplication.instance() or QApplication([])
    _ = app
    icon = build_luma_icon("active", size=256)
    pixmap = icon.pixmap(256, 256)

    buffer = QBuffer()
    buffer.open(QIODevice.OpenModeFlag.WriteOnly)
    pixmap.save(buffer, "PNG")
    png_bytes = bytes(buffer.data())
    buffer.close()

    img = Image.open(io.BytesIO(png_bytes)).convert("RGBA")
    img.save(
        OUTPUT_ICO,
        format="ICO",
        sizes=[(256, 256), (128, 128), (64, 64), (48, 48), (32, 32), (16, 16)],
    )
    print(f"Generated {OUTPUT_ICO} ({OUTPUT_ICO.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
