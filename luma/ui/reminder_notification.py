"""Non-focus-stealing floating blink reminder notification dismissed by a real blink."""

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

from luma.models import BlinkEvent, ReminderEvent
from luma.ui.icon import build_luma_icon

_DEFAULT_MESSAGE = "Time to blink! Give your eyes a little break."

_NOTIFICATION_STYLESHEET = """
QFrame#ReminderCard {
    background-color: rgba(15, 23, 42, 245);
    border: 1.5px solid #F59E0B;
    border-radius: 12px;
}

QLabel#NotifBrand {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    font-weight: 700;
    color: #FBBF24;
    letter-spacing: 0.4px;
}

QLabel#NotifMessage {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 13px;
    font-weight: 600;
    color: #F8FAFC;
}

QLabel#NotifSubtext {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    color: #94A3B8;
}

QPushButton#NotifCloseBtn {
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

QPushButton#NotifCloseBtn:hover {
    background-color: rgba(148, 163, 184, 50);
    color: #F8FAFC;
}
"""


class ReminderNotification(QWidget):
    """Frameless, unobtrusive, silent floating card shown when a reminder triggers.

    Remains visible until an authoritative blink is detected (or the user
    optionally clicks the close button). Never uses an auto-dismiss timer,
    never steals keyboard focus, plays no audio, and sends no Windows toasts.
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
        self._active_reminder_ts: float | None = None
        self._last_cleared_ts: float | None = None

        self.setWindowTitle("Luma Reminder")
        self.setWindowFlags(
            Qt.WindowType.FramelessWindowHint
            | Qt.WindowType.WindowStaysOnTopHint
            | Qt.WindowType.Tool
            | Qt.WindowType.WindowDoesNotAcceptFocus
        )
        self.setAttribute(Qt.WidgetAttribute.WA_TranslucentBackground, True)
        self.setAttribute(Qt.WidgetAttribute.WA_ShowWithoutActivating, True)
        self.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        self.setFixedSize(336, 86)
        self.setStyleSheet(_NOTIFICATION_STYLESHEET)

        self._opacity_anim = QPropertyAnimation(self, b"windowOpacity", self)
        self._opacity_anim.finished.connect(self._on_animation_finished)

        self._build_ui()
        self._position_bottom_right()
        self.setWindowOpacity(0.0)

    def reset_session(self) -> None:
        """Clear stale-timestamp guards when starting a fresh monitoring session."""
        self._active_reminder_ts = None
        self._last_cleared_ts = None
        self.force_hide()

    def _build_ui(self) -> None:
        outer = QVBoxLayout(self)
        outer.setContentsMargins(2, 2, 2, 2)

        card = QFrame()
        card.setObjectName("ReminderCard")
        card.setFocusPolicy(Qt.FocusPolicy.NoFocus)

        row = QHBoxLayout(card)
        row.setContentsMargins(12, 10, 10, 10)
        row.setSpacing(10)

        icon_label = QLabel()
        icon_label.setPixmap(build_luma_icon("warning", size=32).pixmap(28, 28))
        icon_label.setFixedSize(28, 28)
        icon_label.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        row.addWidget(icon_label, alignment=Qt.AlignmentFlag.AlignTop)

        text_col = QVBoxLayout()
        text_col.setSpacing(2)

        header_row = QHBoxLayout()
        header_row.setSpacing(6)
        brand = QLabel("LUMA")
        brand.setObjectName("NotifBrand")
        header_row.addWidget(brand)
        header_row.addStretch(1)

        close_btn = QPushButton("×")
        close_btn.setObjectName("NotifCloseBtn")
        close_btn.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        close_btn.setToolTip("Dismiss reminder (monitoring continues)")
        close_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        close_btn.clicked.connect(self.dismiss)
        header_row.addWidget(close_btn)
        text_col.addLayout(header_row)

        self._message_label = QLabel(_DEFAULT_MESSAGE)
        self._message_label.setObjectName("NotifMessage")
        self._message_label.setWordWrap(False)
        text_col.addWidget(self._message_label)

        self._subtext_label = QLabel("Blink naturally to dismiss")
        self._subtext_label.setObjectName("NotifSubtext")
        text_col.addWidget(self._subtext_label)

        row.addLayout(text_col, stretch=1)
        outer.addWidget(card)

    def _position_bottom_right(self) -> None:
        screen = QApplication.primaryScreen()
        if screen is not None:
            geom = screen.availableGeometry()
            x = geom.right() - self.width() - 24
            y = geom.bottom() - self.height() - 24
            self.move(max(geom.left(), x), max(geom.top(), y))

    def show_notification(self, event: ReminderEvent | None = None) -> None:
        """Display the floating reminder card without stealing keyboard focus.

        Ignores stale or duplicate reminder events whose timestamp is at or
        before the most recently shown or cleared reminder/blink timestamp.
        """
        if event is not None:
            if self._last_cleared_ts is not None and event.timestamp <= self._last_cleared_ts:
                return
            if self._active_reminder_ts is not None and event.timestamp <= self._active_reminder_ts:
                return
            self._active_reminder_ts = event.timestamp

        self._dismissing = False
        self._opacity_anim.stop()

        self._message_label.setText(_DEFAULT_MESSAGE)
        if event is not None:
            self._subtext_label.setText(
                f"No blink for {event.elapsed_without_blink_s:.1f} s · Blink to dismiss"
            )
        else:
            self._subtext_label.setText("Blink naturally to dismiss")
        self._subtext_label.setVisible(True)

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

    def dismiss_on_blink(self, blink_event: BlinkEvent) -> None:
        """Dismiss the notification when an authoritative blink is detected."""
        if (
            self._last_cleared_ts is None
            or blink_event.timestamp > self._last_cleared_ts
        ):
            self._last_cleared_ts = blink_event.timestamp
        self.dismiss()

    def dismiss(self) -> None:
        """Fade out and hide the notification without stopping monitoring."""
        if self._active_reminder_ts is not None:
            if (
                self._last_cleared_ts is None
                or self._active_reminder_ts > self._last_cleared_ts
            ):
                self._last_cleared_ts = self._active_reminder_ts
            self._active_reminder_ts = None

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
        """Immediately stop animations and hide (used during shutdown/reset)."""
        self._opacity_anim.stop()
        self._dismissing = False
        self._active_reminder_ts = None
        self.setWindowOpacity(0.0)
        self.hide()

    def _finish_dismiss(self) -> None:
        self._dismissing = False
        self.hide()
        self.dismissed.emit()

    def _on_animation_finished(self) -> None:
        if self._dismissing:
            self._finish_dismiss()
