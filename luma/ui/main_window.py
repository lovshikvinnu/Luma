"""Main PySide6 desktop window for Luma (decoupled from webcam, worker, and tray)."""

from __future__ import annotations

import logging

from PySide6.QtCore import QEvent, Qt, Signal
from PySide6.QtGui import QCloseEvent, QHideEvent, QImage, QPixmap, QShowEvent
from PySide6.QtWidgets import (
    QFrame,
    QHBoxLayout,
    QLabel,
    QMainWindow,
    QProgressBar,
    QPushButton,
    QSizePolicy,
    QVBoxLayout,
    QWidget,
)

from luma.config import AppConfig
from luma.models import CameraStatus, MonitoringSnapshot, MonitoringStatus, ReminderEvent
from luma.ui.icon import build_luma_icon
from luma.ui.styles import APP_STYLESHEET

logger = logging.getLogger(__name__)

_STATUS_LABELS: dict[MonitoringStatus, str] = {
    MonitoringStatus.IDLE: "Idle",
    MonitoringStatus.STARTING: "Starting...",
    MonitoringStatus.MONITORING: "Monitoring",
    MonitoringStatus.FACE_NOT_DETECTED: "Face Not Detected",
    MonitoringStatus.STOPPING: "Stopping...",
    MonitoringStatus.ERROR: "Error",
}

_CAMERA_LABELS: dict[CameraStatus, str] = {
    CameraStatus.DISCONNECTED: "Camera: Disconnected",
    CameraStatus.CONNECTING: "Camera: Connecting...",
    CameraStatus.ACTIVE: "Camera: Active",
    CameraStatus.UNAVAILABLE: "Camera: Unavailable",
    CameraStatus.ERROR: "Camera: Error",
}


class MainWindow(QMainWindow):
    """Primary desktop dashboard window for Luma.

    Delegates monitoring lifecycle, tray actions, and floating widget control to
    ``LumaController`` via Qt signals. Never instantiates OpenCV, MediaPipe, or
    a background worker directly.
    """

    start_monitoring_requested = Signal()
    stop_monitoring_requested = Signal()
    settings_requested = Signal()
    closed_to_tray = Signal()
    exit_requested = Signal()
    preview_visibility_changed = Signal(bool)

    def __init__(self, config: AppConfig) -> None:
        super().__init__()
        self._config = config
        self._allow_close = False
        self._has_been_shown = False
        self._hide_to_tray_enabled = config.preferences.minimize_to_tray_on_close

        self.setWindowTitle("Luma — Blink Monitor")
        self.setWindowIcon(build_luma_icon("idle"))
        self.setMinimumSize(940, 560)
        self.setStyleSheet(APP_STYLESHEET)

        self._build_ui()
        self._apply_idle_state()

    def set_hide_to_tray_enabled(self, enabled: bool) -> None:
        """Control whether clicking the close button hides to tray instead of exiting."""
        self._hide_to_tray_enabled = enabled

    def prepare_for_exit(self) -> None:
        """Permit the next closeEvent to close the window permanently."""
        self._allow_close = True

    def update_config(self, config: AppConfig) -> None:
        """Apply updated configuration values to visible labels and hints."""
        self._config = config
        self._timer_hint.setText(
            f"Reminder after {config.reminder.threshold_seconds:.0f} s "
            f"(cooldown {config.reminder.cooldown_seconds:.0f} s)"
        )
        if self._ear_value.text() == "—":
            self._ear_detail.setText(
                f"L: —  ·  R: —  ·  Threshold: {config.blink_detection.ear_threshold:.2f}"
            )

    def set_controls_state(self, *, monitoring_running: bool, stopping: bool = False) -> None:
        """Synchronize Start/Stop button enablement with controller worker state."""
        self._start_button.setEnabled(not monitoring_running and not stopping)
        self._stop_button.setEnabled(monitoring_running and not stopping)

    def _build_ui(self) -> None:
        central = QWidget()
        central.setObjectName("CentralWidget")
        self.setCentralWidget(central)

        root = QVBoxLayout(central)
        root.setContentsMargins(24, 20, 24, 20)
        root.setSpacing(16)

        # Header
        header = QHBoxLayout()
        header.setSpacing(12)

        title_col = QVBoxLayout()
        title_col.setSpacing(2)
        title = QLabel("Luma")
        title.setObjectName("AppTitle")
        subtitle = QLabel("Real-time blink monitoring")
        subtitle.setObjectName("AppSubtitle")
        title_col.addWidget(title)
        title_col.addWidget(subtitle)
        header.addLayout(title_col)

        header.addStretch(1)

        self._status_badge = QLabel("Idle")
        self._status_badge.setObjectName("StatusBadge")
        self._status_badge.setProperty("state", "idle")
        header.addWidget(self._status_badge, alignment=Qt.AlignmentFlag.AlignVCenter)
        root.addLayout(header)

        # Inline reminder banner
        self._reminder_banner = QFrame()
        self._reminder_banner.setObjectName("ReminderBanner")
        self._reminder_banner.setVisible(False)
        banner_layout = QHBoxLayout(self._reminder_banner)
        banner_layout.setContentsMargins(14, 10, 14, 10)
        banner_layout.setSpacing(12)

        self._reminder_label = QLabel("")
        self._reminder_label.setObjectName("ReminderText")
        self._reminder_label.setWordWrap(True)
        banner_layout.addWidget(self._reminder_label, stretch=1)

        dismiss_btn = QPushButton("Dismiss")
        dismiss_btn.setObjectName("DismissButton")
        dismiss_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        dismiss_btn.clicked.connect(self._hide_reminder_banner)
        banner_layout.addWidget(dismiss_btn)
        root.addWidget(self._reminder_banner)

        # Main 2-column content area
        content = QHBoxLayout()
        content.setSpacing(16)

        # Left column: Preview card
        preview_card = QFrame()
        preview_card.setObjectName("PreviewCard")
        preview_layout = QVBoxLayout(preview_card)
        preview_layout.setContentsMargins(14, 14, 14, 12)
        preview_layout.setSpacing(10)

        self._preview_label = QLabel("Click Start Monitoring to enable the webcam preview.")
        self._preview_label.setObjectName("PreviewCanvas")
        self._preview_label.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self._preview_label.setMinimumSize(
            self._config.ui.preview_width,
            self._config.ui.preview_height,
        )
        self._preview_label.setSizePolicy(
            QSizePolicy.Policy.Expanding, QSizePolicy.Policy.Expanding
        )
        preview_layout.addWidget(self._preview_label, stretch=1)

        cam_row = QHBoxLayout()
        cam_row.setSpacing(8)
        self._camera_dot = QLabel()
        self._camera_dot.setObjectName("CameraDot")
        self._camera_dot.setProperty("state", "disconnected")
        self._camera_status_label = QLabel(_CAMERA_LABELS[CameraStatus.DISCONNECTED])
        self._camera_status_label.setObjectName("CameraStatusText")
        self._status_message_label = QLabel("Ready to monitor.")
        self._status_message_label.setObjectName("StatusMessage")
        self._status_message_label.setAlignment(
            Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter
        )
        self._status_message_label.setSizePolicy(
            QSizePolicy.Policy.Expanding, QSizePolicy.Policy.Preferred
        )
        cam_row.addWidget(self._camera_dot)
        cam_row.addWidget(self._camera_status_label)
        cam_row.addWidget(self._status_message_label, stretch=1)
        preview_layout.addLayout(cam_row)

        content.addWidget(preview_card, stretch=3)

        # Right column: Telemetry metric cards
        metrics_col = QVBoxLayout()
        metrics_col.setSpacing(12)

        # Card 1: Total blinks
        blinks_card = self._create_metric_card("TOTAL BLINKS")
        self._blink_count_value = QLabel("0")
        self._blink_count_value.setObjectName("MetricValue")
        blinks_hint = QLabel("Valid blinks detected this session")
        blinks_hint.setObjectName("MetricHint")
        blinks_card.layout().addWidget(self._blink_count_value)
        blinks_card.layout().addWidget(blinks_hint)
        metrics_col.addWidget(blinks_card)

        # Card 2: Time since last blink
        timer_card = self._create_metric_card("TIME SINCE LAST BLINK")
        self._time_since_value = QLabel("0.0 s")
        self._time_since_value.setObjectName("MetricValueSecondary")
        self._timer_bar = QProgressBar()
        self._timer_bar.setObjectName("BlinkTimerBar")
        self._timer_bar.setTextVisible(False)
        self._timer_bar.setRange(0, 100)
        self._timer_bar.setValue(0)
        self._timer_bar.setProperty("overdue", "false")
        self._timer_hint = QLabel(
            f"Reminder after {self._config.reminder.threshold_seconds:.0f} s "
            f"(cooldown {self._config.reminder.cooldown_seconds:.0f} s)"
        )
        self._timer_hint.setObjectName("MetricHint")
        timer_card.layout().addWidget(self._time_since_value)
        timer_card.layout().addWidget(self._timer_bar)
        timer_card.layout().addWidget(self._timer_hint)
        metrics_col.addWidget(timer_card)

        # Card 3: Current EAR (debug)
        ear_card = self._create_metric_card("EYE ASPECT RATIO (DEBUG)")
        self._ear_value = QLabel("—")
        self._ear_value.setObjectName("MetricValueSecondary")
        self._ear_detail = QLabel(
            f"L: —  ·  R: —  ·  Threshold: {self._config.blink_detection.ear_threshold:.2f}"
        )
        self._ear_detail.setObjectName("MetricHint")
        ear_card.layout().addWidget(self._ear_value)
        ear_card.layout().addWidget(self._ear_detail)
        metrics_col.addWidget(ear_card)

        metrics_col.addStretch(1)

        privacy = QLabel("100% local processing · Frames are never saved or uploaded.")
        privacy.setObjectName("PrivacyNote")
        privacy.setWordWrap(True)
        metrics_col.addWidget(privacy)

        content.addLayout(metrics_col, stretch=2)
        root.addLayout(content, stretch=1)

        # Footer controls
        controls = QHBoxLayout()
        controls.setSpacing(12)

        self._settings_button = QPushButton("Preferences")
        self._settings_button.setObjectName("SecondaryButton")
        self._settings_button.setCursor(Qt.CursorShape.PointingHandCursor)
        self._settings_button.clicked.connect(self.settings_requested.emit)
        controls.addWidget(self._settings_button)

        controls.addStretch(1)

        self._start_button = QPushButton("Start Monitoring")
        self._start_button.setObjectName("PrimaryButton")
        self._start_button.setCursor(Qt.CursorShape.PointingHandCursor)
        self._start_button.clicked.connect(self.start_monitoring_requested.emit)
        controls.addWidget(self._start_button)

        self._stop_button = QPushButton("Stop Monitoring")
        self._stop_button.setObjectName("SecondaryButton")
        self._stop_button.setCursor(Qt.CursorShape.PointingHandCursor)
        self._stop_button.clicked.connect(self.stop_monitoring_requested.emit)
        controls.addWidget(self._stop_button)

        root.addLayout(controls)

    @staticmethod
    def _create_metric_card(label_text: str) -> QFrame:
        card = QFrame()
        card.setObjectName("MetricCard")
        layout = QVBoxLayout(card)
        layout.setContentsMargins(16, 14, 16, 14)
        layout.setSpacing(6)
        label = QLabel(label_text)
        label.setObjectName("MetricLabel")
        layout.addWidget(label)
        return card

    @staticmethod
    def _repolish(widget: QWidget) -> None:
        widget.style().unpolish(widget)
        widget.style().polish(widget)

    def _set_monitoring_badge(self, status: MonitoringStatus) -> None:
        if self._status_badge.property("state") == status.value:
            return
        self._status_badge.setText(_STATUS_LABELS[status])
        self._status_badge.setProperty("state", status.value)
        self._repolish(self._status_badge)

    def _set_camera_status(self, status: CameraStatus) -> None:
        if self._camera_dot.property("state") == status.value:
            return
        self._camera_status_label.setText(_CAMERA_LABELS[status])
        self._camera_dot.setProperty("state", status.value)
        self._repolish(self._camera_dot)

    def _apply_idle_state(self) -> None:
        self._set_monitoring_badge(MonitoringStatus.IDLE)
        self._set_camera_status(CameraStatus.DISCONNECTED)
        self._status_message_label.setText("Ready to monitor.")
        self._preview_label.clear()
        self._preview_label.setText("Click Start Monitoring to enable the webcam preview.")
        self.set_controls_state(monitoring_running=False)
        self._ear_value.setText("—")
        self._ear_detail.setText(
            f"L: —  ·  R: —  ·  Threshold: {self._config.blink_detection.ear_threshold:.2f}"
        )

    def apply_frame(self, image: QImage) -> None:
        """Render the latest mirrored webcam frame when the preview is visible."""
        if image.isNull() or not self.isVisible() or self.isMinimized():
            return
        pixmap = QPixmap.fromImage(image)
        scaled = pixmap.scaled(
            self._preview_label.size(),
            Qt.AspectRatioMode.KeepAspectRatio,
            Qt.TransformationMode.FastTransformation,
        )
        self._preview_label.setPixmap(scaled)

    def apply_snapshot(self, snapshot: MonitoringSnapshot) -> None:
        """Update dashboard indicators and telemetry from a MonitoringSnapshot."""
        self._set_monitoring_badge(snapshot.monitoring_status)
        self._set_camera_status(snapshot.camera_status)

        if (
            self._has_been_shown
            and not self.is_preview_active()
            and snapshot.reminder_event is None
            and snapshot.monitoring_status
            not in (MonitoringStatus.ERROR, MonitoringStatus.IDLE, MonitoringStatus.STARTING)
        ):
            return

        if self._status_message_label.toolTip() != snapshot.status_message:
            elided_msg = self._status_message_label.fontMetrics().elidedText(
                snapshot.status_message, Qt.TextElideMode.ElideRight, 340
            )
            self._status_message_label.setText(elided_msg)
            self._status_message_label.setToolTip(snapshot.status_message)

        self._blink_count_value.setText(str(snapshot.total_blinks))
        self._time_since_value.setText(f"{snapshot.time_since_last_blink_s:.1f} s")

        threshold = self._config.reminder.threshold_seconds
        pct = min(100, int(round((snapshot.time_since_last_blink_s / threshold) * 100.0)))
        self._timer_bar.setValue(pct)
        overdue = "true" if snapshot.time_since_last_blink_s >= threshold else "false"
        if self._timer_bar.property("overdue") != overdue:
            self._timer_bar.setProperty("overdue", overdue)
            self._repolish(self._timer_bar)

        if snapshot.monitoring_status is MonitoringStatus.FACE_NOT_DETECTED:
            self._timer_hint.setText("Paused — face not detected.")
        else:
            self._timer_hint.setText(
                f"Reminder after {threshold:.0f} s "
                f"(cooldown {self._config.reminder.cooldown_seconds:.0f} s)"
            )

        if snapshot.current_ear is not None:
            self._ear_value.setText(f"{snapshot.current_ear:.3f}")
            left_txt = f"{snapshot.left_ear:.3f}" if snapshot.left_ear is not None else "—"
            right_txt = f"{snapshot.right_ear:.3f}" if snapshot.right_ear is not None else "—"
            self._ear_detail.setText(
                f"L: {left_txt}  ·  R: {right_txt}  ·  "
                f"Threshold: {self._config.blink_detection.ear_threshold:.2f}"
            )
        else:
            self._ear_value.setText("—")
            self._ear_detail.setText(
                f"L: —  ·  R: —  ·  Threshold: {self._config.blink_detection.ear_threshold:.2f}"
            )

        if snapshot.monitoring_status is MonitoringStatus.ERROR:
            self._preview_label.clear()
            self._preview_label.setText(snapshot.status_message)
        elif snapshot.monitoring_status is MonitoringStatus.IDLE:
            self._preview_label.clear()
            self._preview_label.setText(
                snapshot.status_message or "Monitoring stopped. Click Start Monitoring to resume."
            )
        elif snapshot.monitoring_status is MonitoringStatus.STARTING:
            self._preview_label.clear()
            self._preview_label.setText(snapshot.status_message)

        if snapshot.reminder_event is not None:
            self._show_reminder(snapshot.reminder_event)

    def _show_reminder(self, event: ReminderEvent) -> None:
        """Show the inline silent reminder banner until a blink or manual dismiss."""
        self._reminder_label.setText(event.message)
        self._reminder_banner.setVisible(True)

    def clear_reminder_on_blink(self, _blink_event: object = None) -> None:
        """Dismiss the inline banner when an authoritative blink is detected."""
        self._hide_reminder_banner()

    def _hide_reminder_banner(self) -> None:
        self._reminder_banner.setVisible(False)

    def is_preview_active(self) -> bool:
        """Return True when the dashboard is visible and not minimized."""
        return self.isVisible() and not self.isMinimized()

    def showEvent(self, event: QShowEvent) -> None:
        self._has_been_shown = True
        super().showEvent(event)
        self.preview_visibility_changed.emit(not self.isMinimized())

    def hideEvent(self, event: QHideEvent) -> None:
        super().hideEvent(event)
        self.preview_visibility_changed.emit(False)

    def changeEvent(self, event: QEvent) -> None:
        super().changeEvent(event)
        if event.type() == QEvent.Type.WindowStateChange:
            self.preview_visibility_changed.emit(self.is_preview_active())

    def closeEvent(self, event: QCloseEvent) -> None:
        """Hide to tray when configured; otherwise ask controller for graceful exit."""
        if self._allow_close:
            super().closeEvent(event)
            return

        event.ignore()
        if self._hide_to_tray_enabled:
            logger.info("Hiding Luma dashboard to system tray; monitoring continues.")
            self.hide()
            self.closed_to_tray.emit()
        else:
            logger.info("Dashboard closed without tray hide; requesting graceful shutdown.")
            self.exit_requested.emit()
