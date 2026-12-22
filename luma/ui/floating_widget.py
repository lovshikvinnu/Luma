"""Compact, frameless, always-on-top floating desktop widget for Luma.

Updates strictly via Qt signals/slots and never performs webcam capture or CV.
All reminders are visual and silent (no sound, no Windows toast notifications).
"""

from __future__ import annotations

from PySide6.QtCore import QPoint, Qt, QTimer, Signal
from PySide6.QtGui import QMouseEvent
from PySide6.QtWidgets import (
    QApplication,
    QFrame,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QVBoxLayout,
    QWidget,
)

from luma.models import CameraStatus, MonitoringSnapshot, MonitoringStatus, ReminderEvent

_FLOATING_WIDGET_STYLESHEET = """
QFrame#FloatingCard {
    background-color: rgba(15, 23, 42, 240);
    border: 1px solid #334155;
    border-radius: 12px;
}

QFrame#FloatingCard[reminder="true"] {
    background-color: rgba(66, 32, 6, 246);
    border: 1.5px solid #F59E0B;
    border-radius: 12px;
}

QLabel#WidgetBrand {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 12px;
    font-weight: 700;
    color: #F8FAFC;
}

QLabel#WidgetDot {
    min-width: 8px;
    max-width: 8px;
    min-height: 8px;
    max-height: 8px;
    border-radius: 4px;
    background-color: #64748B;
}

QLabel#WidgetDot[state="monitoring"] {
    background-color: #22C55E;
}

QLabel#WidgetDot[state="face_not_detected"] {
    background-color: #F59E0B;
}

QLabel#WidgetDot[state="starting"] {
    background-color: #38BDF8;
}

QLabel#WidgetDot[state="error"] {
    background-color: #EF4444;
}

QLabel#WidgetStatus {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    font-weight: 600;
    color: #94A3B8;
}

QPushButton#WidgetHideBtn {
    background-color: transparent;
    color: #94A3B8;
    border: none;
    border-radius: 4px;
    font-size: 14px;
    font-weight: 600;
    min-width: 20px;
    max-width: 20px;
    min-height: 20px;
    max-height: 20px;
}

QPushButton#WidgetHideBtn:hover {
    background-color: rgba(148, 163, 184, 50);
    color: #F8FAFC;
}

QLabel#WidgetStatValue {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 19px;
    font-weight: 700;
    color: #F8FAFC;
}

QLabel#WidgetStatLabel {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 10px;
    font-weight: 600;
    color: #64748B;
    letter-spacing: 0.4px;
}

QLabel#WidgetMeta {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    color: #CBD5E1;
}

QLabel#WidgetReminder {
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 11px;
    font-weight: 600;
    color: #FEF3C7;
}
"""

_STATUS_SHORT_LABELS: dict[MonitoringStatus, str] = {
    MonitoringStatus.IDLE: "Idle",
    MonitoringStatus.STARTING: "Starting...",
    MonitoringStatus.MONITORING: "Monitoring",
    MonitoringStatus.FACE_NOT_DETECTED: "No face",
    MonitoringStatus.STOPPING: "Stopping...",
    MonitoringStatus.ERROR: "Unavailable",
}


class FloatingWidget(QWidget):
    """Compact always-on-top status & reminder companion widget."""

    open_dashboard_requested = Signal()
    hide_requested = Signal()
    position_changed = Signal(int, int)

    def __init__(
        self,
        *,
        reminder_display_duration_s: float = 5.0,
        initial_pos: tuple[int, int] | None = None,
        parent: QWidget | None = None,
    ) -> None:
        super().__init__(parent)
        self._reminder_display_duration_s = reminder_display_duration_s
        self._drag_origin_global: QPoint | None = None
        self._drag_start_window_pos: QPoint | None = None
        self._is_dragging = False
        self._reminder_active = False

        self._reminder_timer = QTimer(self)
        self._reminder_timer.setSingleShot(True)
        self._reminder_timer.timeout.connect(self.clear_reminder)

        self.setWindowTitle("Luma Widget")
        self.setWindowFlags(
            Qt.WindowType.FramelessWindowHint
            | Qt.WindowType.WindowStaysOnTopHint
            | Qt.WindowType.Tool
        )
        self.setAttribute(Qt.WidgetAttribute.WA_TranslucentBackground, True)
        self.setFixedSize(244, 134)
        self.setStyleSheet(_FLOATING_WIDGET_STYLESHEET)

        self._build_ui()
        self._place_initial(initial_pos)

    @property
    def is_reminder_active(self) -> bool:
        """Return True while a visual blink reminder highlight is currently displayed."""
        return self._reminder_active

    @property
    def reminder_display_duration_s(self) -> float:
        """Seconds the visual reminder stays highlighted on the widget."""
        return self._reminder_display_duration_s

    def set_reminder_display_duration(self, seconds: float) -> None:
        """Update auto-clear duration for visual reminders."""
        if seconds > 0.0:
            self._reminder_display_duration_s = seconds

    def _build_ui(self) -> None:
        outer = QVBoxLayout(self)
        outer.setContentsMargins(2, 2, 2, 2)

        self._card = QFrame()
        self._card.setObjectName("FloatingCard")
        self._card.setProperty("reminder", "false")
        self._card.setCursor(Qt.CursorShape.PointingHandCursor)

        card_layout = QVBoxLayout(self._card)
        card_layout.setContentsMargins(12, 9, 10, 9)
        card_layout.setSpacing(6)

        # Header: dot + branding + status + hide button
        header = QHBoxLayout()
        header.setSpacing(6)

        self._dot = QLabel()
        self._dot.setObjectName("WidgetDot")
        self._dot.setProperty("state", "idle")
        header.addWidget(self._dot)

        brand = QLabel("Luma")
        brand.setObjectName("WidgetBrand")
        header.addWidget(brand)

        self._status_label = QLabel("Idle")
        self._status_label.setObjectName("WidgetStatus")
        header.addWidget(self._status_label)

        header.addStretch(1)

        hide_btn = QPushButton("×")
        hide_btn.setObjectName("WidgetHideBtn")
        hide_btn.setToolTip("Hide floating widget (monitoring continues)")
        hide_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        hide_btn.clicked.connect(self.hide_requested.emit)
        header.addWidget(hide_btn)
        card_layout.addLayout(header)

        # Stats row: Blink count & time since last blink
        stats_row = QHBoxLayout()
        stats_row.setSpacing(12)

        blinks_col = QVBoxLayout()
        blinks_col.setSpacing(0)
        self._blinks_value = QLabel("0")
        self._blinks_value.setObjectName("WidgetStatValue")
        blinks_lbl = QLabel("BLINKS")
        blinks_lbl.setObjectName("WidgetStatLabel")
        blinks_col.addWidget(self._blinks_value)
        blinks_col.addWidget(blinks_lbl)
        stats_row.addLayout(blinks_col)

        elapsed_col = QVBoxLayout()
        elapsed_col.setSpacing(0)
        self._elapsed_value = QLabel("0.0 s")
        self._elapsed_value.setObjectName("WidgetStatValue")
        elapsed_lbl = QLabel("LAST BLINK")
        elapsed_lbl.setObjectName("WidgetStatLabel")
        elapsed_col.addWidget(self._elapsed_value)
        elapsed_col.addWidget(elapsed_lbl)
        stats_row.addLayout(elapsed_col)

        stats_row.addStretch(1)
        card_layout.addLayout(stats_row)

        # Bottom row: Face detection status / Reminder state
        self._face_label = QLabel("Face: —")
        self._face_label.setObjectName("WidgetMeta")
        card_layout.addWidget(self._face_label)

        self._reminder_label = QLabel("Quiet companion · No alerts")
        self._reminder_label.setObjectName("WidgetReminder")
        self._reminder_label.setVisible(False)
        card_layout.addWidget(self._reminder_label)

        outer.addWidget(self._card)

    def _place_initial(self, initial_pos: tuple[int, int] | None) -> None:
        if initial_pos is not None:
            self.move(initial_pos[0], initial_pos[1])
            return

        screen = QApplication.primaryScreen()
        if screen is not None:
            geom = screen.availableGeometry()
            x = geom.right() - self.width() - 24
            y = geom.bottom() - self.height() - 24
            self.move(max(geom.left(), x), max(geom.top(), y))

    @staticmethod
    def _repolish(widget: QWidget) -> None:
        widget.style().unpolish(widget)
        widget.style().polish(widget)

    def apply_snapshot(self, snapshot: MonitoringSnapshot) -> None:
        """Update compact telemetry labels strictly from a MonitoringSnapshot."""
        status = snapshot.monitoring_status
        status_text = _STATUS_SHORT_LABELS.get(status, status.value.title())
        if snapshot.camera_status in (CameraStatus.UNAVAILABLE, CameraStatus.ERROR):
            status_text = "Camera err"
            dot_state = "error"
        else:
            dot_state = status.value

        self._status_label.setText(status_text)
        if self._dot.property("state") != dot_state:
            self._dot.setProperty("state", dot_state)
            self._repolish(self._dot)

        self._blinks_value.setText(str(snapshot.total_blinks))
        self._elapsed_value.setText(f"{snapshot.time_since_last_blink_s:.1f} s")

        if snapshot.camera_status in (CameraStatus.UNAVAILABLE, CameraStatus.ERROR):
            self._face_label.setText("Face: Camera unavailable")
        elif status is MonitoringStatus.IDLE:
            self._face_label.setText("Face: —  ·  Click to open")
        elif status is MonitoringStatus.STARTING:
            self._face_label.setText("Face: Connecting...")
        elif status is MonitoringStatus.STOPPING:
            self._face_label.setText("Face: Stopping...")
        elif snapshot.face_detected:
            self._face_label.setText("Face: Detected  ·  Active")
        else:
            self._face_label.setText("Face: Not detected (paused)")

        if snapshot.reminder_event is not None:
            self.show_reminder(snapshot.reminder_event)
        elif snapshot.face_detected and snapshot.time_since_last_blink_s < 0.5 and self._reminder_active:
            # User blinked after a reminder — gently clear the highlight.
            self.clear_reminder()

    def show_reminder(self, event: ReminderEvent) -> None:
        """Highlight the widget and show a gentle silent blink reminder."""
        self._reminder_active = True
        self._card.setProperty("reminder", "true")
        self._repolish(self._card)
        self._reminder_label.setText("Gentle reminder: take a blink")
        self._reminder_label.setToolTip(event.message)
        self._reminder_label.setVisible(True)
        self._face_label.setVisible(False)
        duration_ms = int(self._reminder_display_duration_s * 1000)
        self._reminder_timer.start(duration_ms)

    def clear_reminder(self) -> None:
        """Clear the visual reminder highlight back to normal state."""
        self._reminder_timer.stop()
        self._reminder_active = False
        self._card.setProperty("reminder", "false")
        self._repolish(self._card)
        self._reminder_label.setVisible(False)
        self._face_label.setVisible(True)

    def mousePressEvent(self, event: QMouseEvent) -> None:
        if event.button() == Qt.MouseButton.LeftButton:
            self._drag_origin_global = event.globalPosition().toPoint()
            self._drag_start_window_pos = self.pos()
            self._is_dragging = False
            event.accept()
            return
        super().mousePressEvent(event)

    def mouseMoveEvent(self, event: QMouseEvent) -> None:
        if (
            self._drag_origin_global is not None
            and self._drag_start_window_pos is not None
            and (event.buttons() & Qt.MouseButton.LeftButton)
        ):
            delta = event.globalPosition().toPoint() - self._drag_origin_global
            if delta.manhattanLength() >= QApplication.startDragDistance():
                self._is_dragging = True
            if self._is_dragging:
                self.move(self._drag_start_window_pos + delta)
            event.accept()
            return
        super().mouseMoveEvent(event)

    def mouseReleaseEvent(self, event: QMouseEvent) -> None:
        if event.button() == Qt.MouseButton.LeftButton and self._drag_origin_global is not None:
            was_dragging = self._is_dragging
            self._drag_origin_global = None
            self._drag_start_window_pos = None
            self._is_dragging = False
            if was_dragging:
                pos = self.pos()
                self.position_changed.emit(pos.x(), pos.y())
            else:
                self.open_dashboard_requested.emit()
            event.accept()
            return
        super().mouseReleaseEvent(event)
