"""Non-focus-stealing floating screen-break notification (manual dismissal only)."""

from __future__ import annotations

from PySide6.QtCore import (
    QEasingCurve,
    QPropertyAnimation,
    Qt,
    Signal,
)
from PySide6.QtWidgets import (
    QApplication,
    QFrame,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QVBoxLayout,
    QWidget,
)

from luma.models import ScreenBreakEvent
from luma.ui.icon import build_luma_icon

_SCREEN_BREAK_STYLESHEET = """
QFrame#ScreenBreakCard {
    background-color: rgba(15, 23, 42, 246);
    border: 1.5px solid #38BDF8;
    border-radius: 12px;
}

QLabel#BreakBrand {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    font-weight: 700;
    color: #38BDF8;
    letter-spacing: 0.4px;
}

QLabel#BreakTitle {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 13px;
    font-weight: 700;
    color: #F8FAFC;
}

QLabel#BreakMessage {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    color: #CBD5E1;
}

QPushButton#BreakCloseBtn {
    background-color: transparent;
    color: #94A3B8;
    border: none;
    border-radius: 4px;
    font-size: 14px;
    font-weight: 600;
    min-width: 22px;
    max-width: 22px;
    min-height: 22px;
    max-height: 22px;
}

QPushButton#BreakCloseBtn:hover {
    background-color: rgba(148, 163, 184, 50);
    color: #F8FAFC;
}
"""


class ScreenBreakNotification(QWidget):
    """Frameless, unobtrusive floating card for recurring 20-minute screen breaks.

    Dismisses only on manual close button click (never on blinks or timer).
    Never steals keyboard focus, plays no audio, and sends no Windows toasts.
    """

    dismissed = Signal()

    def __init__(
        self,
        *,
        animation_duration_ms: int = 180,
        parent: QWidget | None = None,
    ) -> None:
        super().__init__(parent)
        self._animation_duration_ms = max(0, animation_duration_ms)
        self._dismissing = False
        self._bottom_offset_px = 0

        self.setWindowTitle("Luma Screen Break")
        self.setWindowFlags(
            Qt.WindowType.FramelessWindowHint
            | Qt.WindowType.WindowStaysOnTopHint
            | Qt.WindowType.Tool
            | Qt.WindowType.WindowDoesNotAcceptFocus
        )
        self.setAttribute(Qt.WidgetAttribute.WA_TranslucentBackground, True)
        self.setAttribute(Qt.WidgetAttribute.WA_ShowWithoutActivating, True)
        self.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        self.setFixedSize(360, 118)
        self.setStyleSheet(_SCREEN_BREAK_STYLESHEET)

        self._opacity_anim = QPropertyAnimation(self, b"windowOpacity", self)
        self._opacity_anim.finished.connect(self._on_animation_finished)

        self._build_ui()
        self._position_bottom_right()
        self.setWindowOpacity(0.0)

    def _build_ui(self) -> None:
        outer = QVBoxLayout(self)
        outer.setContentsMargins(2, 2, 2, 2)

        card = QFrame()
        card.setObjectName("ScreenBreakCard")
        card.setFocusPolicy(Qt.FocusPolicy.NoFocus)

        row = QHBoxLayout(card)
        row.setContentsMargins(12, 10, 10, 10)
        row.setSpacing(10)

        icon_label = QLabel()
        icon_label.setPixmap(build_luma_icon("active", size=32).pixmap(28, 28))
        icon_label.setFixedSize(28, 28)
        icon_label.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        row.addWidget(icon_label, alignment=Qt.AlignmentFlag.AlignTop)

        text_col = QVBoxLayout()
        text_col.setSpacing(3)

        header_row = QHBoxLayout()
        header_row.setSpacing(6)
        brand = QLabel("LUMA · SCREEN BREAK")
        brand.setObjectName("BreakBrand")
        header_row.addWidget(brand)
        header_row.addStretch(1)

        close_btn = QPushButton("×")
        close_btn.setObjectName("BreakCloseBtn")
        close_btn.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        close_btn.setToolTip("Dismiss break reminder (monitoring continues)")
        close_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        close_btn.clicked.connect(self.dismiss)
        header_row.addWidget(close_btn)
        text_col.addLayout(header_row)

        self._title_label = QLabel("Time for a break!")
        self._title_label.setObjectName("BreakTitle")
        text_col.addWidget(self._title_label)

        self._message_label = QLabel(
            "You've been at your screen for 20 minutes. Look away, get up, and take a "
            "short walk. Your eyes and body deserve a little break."
        )
        self._message_label.setObjectName("BreakMessage")
        self._message_label.setWordWrap(True)
        text_col.addWidget(self._message_label, stretch=1)

        row.addLayout(text_col, stretch=1)
        outer.addWidget(card)

    def set_bottom_offset(self, offset_px: int) -> None:
        """Adjust vertical offset so simultaneous notifications stack without overlap."""
        self._bottom_offset_px = max(0, offset_px)
        self._position_bottom_right()

    def _position_bottom_right(self) -> None:
        screen = QApplication.primaryScreen()
        if screen is not None:
            geom = screen.availableGeometry()
            x = geom.right() - self.width() - 24
            y = geom.bottom() - self.height() - 24 - self._bottom_offset_px
            self.move(max(geom.left(), x), max(geom.top(), y))

    def show_notification(
        self,
        event: ScreenBreakEvent | None = None,
        *,
        bottom_offset_px: int | None = None,
    ) -> None:
        """Display the screen-break notification without stealing keyboard focus."""
        if bottom_offset_px is not None:
            self._bottom_offset_px = max(0, bottom_offset_px)

        if event is not None:
            self._title_label.setText(event.title)
            self._message_label.setText(event.message)

        self._dismissing = False
        self._opacity_anim.stop()
        self._position_bottom_right()

        if not self.isVisible():
            self.setWindowOpacity(0.0 if self._animation_duration_ms > 0 else 1.0)
            self.show()

        if self._animation_duration_ms > 0:
            self._opacity_anim.setDuration(self._animation_duration_ms)
            self._opacity_anim.setStartValue(float(self.windowOpacity()))
            self._opacity_anim.setEndValue(1.0)
            self._opacity_anim.setEasingCurve(QEasingCurve.Type.OutCubic)
            self._opacity_anim.start()
        else:
            self.setWindowOpacity(1.0)

    def dismiss(self) -> None:
        """Fade out and hide the notification without affecting monitoring or blink state."""
        if not self.isVisible():
            self._dismissing = False
            return

        if self._animation_duration_ms <= 0:
            self._finish_dismiss()
            return

        if self._dismissing:
            return

        self._dismissing = True
        self._opacity_anim.stop()
        self._opacity_anim.setDuration(self._animation_duration_ms)
        self._opacity_anim.setStartValue(float(self.windowOpacity()))
        self._opacity_anim.setEndValue(0.0)
        self._opacity_anim.setEasingCurve(QEasingCurve.Type.InCubic)
        self._opacity_anim.start()

    def force_hide(self) -> None:
        """Immediately stop animations and hide (used during shutdown)."""
        self._opacity_anim.stop()
        self._dismissing = False
        self.setWindowOpacity(0.0)
        self.hide()

    def _finish_dismiss(self) -> None:
        self._dismissing = False
        self.hide()
        self.dismissed.emit()

    def _on_animation_finished(self) -> None:
        if self._dismissing:
            self._finish_dismiss()
