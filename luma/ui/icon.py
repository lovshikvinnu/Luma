"""Programmatic eye icon generator for Luma window and system tray."""

from __future__ import annotations

from PySide6.QtCore import QRectF, Qt
from PySide6.QtGui import QColor, QIcon, QPainter, QPen, QPixmap

_ACCENT_COLORS: dict[str, str] = {
    "idle": "#64748B",
    "active": "#22C55E",
    "warning": "#F59E0B",
    "error": "#EF4444",
}


def build_luma_icon(state: str = "idle", size: int = 64) -> QIcon:
    """Render a minimal high-DPI Luma icon with a subtle state accent color."""
    pixmap = QPixmap(size, size)
    pixmap.fill(Qt.GlobalColor.transparent)

    painter = QPainter(pixmap)
    painter.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    # Rounded dark-slate badge background
    bg_rect = QRectF(4, 4, size - 8, size - 8)
    painter.setBrush(QColor("#0F172A"))
    painter.setPen(QPen(QColor("#334155"), 2.5))
    painter.drawRoundedRect(bg_rect, size * 0.24, size * 0.24)

    # Minimal eye outline
    accent = QColor(_ACCENT_COLORS.get(state, _ACCENT_COLORS["idle"]))
    eye_rect = QRectF(size * 0.20, size * 0.34, size * 0.60, size * 0.32)
    painter.setBrush(Qt.BrushStyle.NoBrush)
    painter.setPen(QPen(QColor("#F8FAFC"), 3.5))
    painter.drawEllipse(eye_rect)

    # Iris pupil tinted with current state
    iris_r = size * 0.095
    center = eye_rect.center()
    painter.setBrush(accent)
    painter.setPen(Qt.PenStyle.NoPen)
    painter.drawEllipse(center, iris_r, iris_r)

    painter.end()
    return QIcon(pixmap)
