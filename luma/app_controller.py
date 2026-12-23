"""Central application controller owning the single worker, tray, widget, and dashboard."""

from __future__ import annotations

import logging
from dataclasses import replace
from pathlib import Path
from typing import Any, Callable

from PySide6.QtCore import QObject, QTimer, Signal
from PySide6.QtGui import QImage
from PySide6.QtWidgets import QApplication

from luma.config import AppConfig, DEFAULT_CONFIG_PATH, save_config
from luma.core.screen_break import SCREEN_BREAK_INTERVAL_SECONDS, ScreenBreakTracker
from luma.models import BlinkEvent, CameraStatus, MonitoringSnapshot, MonitoringStatus, ScreenBreakEvent
from luma.platform.lifecycle import WindowsLifecycleMonitor
from luma.ui.floating_widget import FloatingWidget
from luma.ui.main_window import MainWindow
from luma.ui.reminder_notification import ReminderNotification
from luma.ui.screen_break_notification import ScreenBreakNotification
from luma.ui.settings_dialog import SettingsDialog
from luma.ui.tray import LumaTrayController
from luma.workers.monitoring_worker import MonitoringWorker

logger = logging.getLogger(__name__)

_DEFAULT_RESUME_DELAY_MS = 1500
_DEFAULT_SHUTDOWN_TIMEOUT_MS = 10000


def _idle_snapshot(message: str = "Ready to monitor.") -> MonitoringSnapshot:
    return MonitoringSnapshot(
        monitoring_status=MonitoringStatus.IDLE,
        camera_status=CameraStatus.DISCONNECTED,
        face_detected=False,
        total_blinks=0,
        time_since_last_blink_s=0.0,
        timer_paused=True,
        current_ear=None,
        left_ear=None,
        right_ear=None,
        status_message=message,
    )


class LumaController(QObject):
    """Coordinates Luma's background monitoring lifecycle across all UI surfaces.

    Guarantees:
    - At most one active MonitoringWorker (and therefore one camera) at a time.
    - Monitoring continues when the dashboard is minimized, hidden, or closed to tray,
      or when the floating widget is hidden.
    - Reminders are delivered silently through the floating widget (and inline banner
      when the dashboard is open) with no sound and no Windows toast notifications.
    - Normal shutdown never calls ``QThread.terminate()``.
    """

    snapshot_updated = Signal(object)  # MonitoringSnapshot
    reminder_triggered = Signal(object)  # ReminderEvent
    blink_detected = Signal(object)  # BlinkEvent
    screen_break_triggered = Signal(object)  # ScreenBreakEvent

    def __init__(
        self,
        config: AppConfig,
        *,
        config_path: Path = DEFAULT_CONFIG_PATH,
        worker_factory: Callable[[AppConfig], Any] | None = None,
        tray_controller: LumaTrayController | None = None,
        lifecycle_monitor: WindowsLifecycleMonitor | None = None,
        resume_delay_ms: int = _DEFAULT_RESUME_DELAY_MS,
        shutdown_timeout_ms: int = _DEFAULT_SHUTDOWN_TIMEOUT_MS,
        notification_animation_ms: int = 180,
        screen_break_interval_s: float = SCREEN_BREAK_INTERVAL_SECONDS,
        instance_guard: Any = None,
        quit_on_exit: bool = True,
        parent: QObject | None = None,
    ) -> None:
        super().__init__(parent)
        self._config = config
        self._config_path = config_path
        self._worker_factory = worker_factory or (lambda cfg: MonitoringWorker(cfg, parent=self))
        self._shutdown_timeout_ms = shutdown_timeout_ms
        self._instance_guard = instance_guard
        self._quit_on_exit = quit_on_exit

        self._worker: Any = None
        self._latest_snapshot = _idle_snapshot()
        self._latest_blink_ts: float | None = None
        self._last_break_offset: int | None = None
        self._shutting_down = False
        self._resume_after_unlock = False
        self._resume_after_sleep = False
        self._stop_reason_message: str | None = None

        self._resume_timer = QTimer(self)
        self._resume_timer.setSingleShot(True)
        self._resume_timer.setInterval(resume_delay_ms)
        self._resume_timer.timeout.connect(self._attempt_resume_monitoring)

        # Independent 20-minute screen-break timer
        self.screen_break_tracker = ScreenBreakTracker(
            enabled=config.preferences.screen_break_reminder_enabled,
            interval_seconds=screen_break_interval_s,
        )
        self._screen_break_timer = QTimer(self)
        self._screen_break_timer.setInterval(1000)
        self._screen_break_timer.timeout.connect(self.tick_screen_break)

        # Build UI surfaces (none own workers or cameras)
        self.dashboard = MainWindow(config)
        initial_pos: tuple[int, int] | None = None
        if (
            config.preferences.floating_widget_x is not None
            and config.preferences.floating_widget_y is not None
        ):
            initial_pos = (
                config.preferences.floating_widget_x,
                config.preferences.floating_widget_y,
            )
        self.floating_widget = FloatingWidget(
            initial_pos=initial_pos,
        )
        self.reminder_notification = ReminderNotification(
            animation_duration_ms=notification_animation_ms,
        )
        self.screen_break_notification = ScreenBreakNotification(
            animation_duration_ms=notification_animation_ms,
        )
        self.tray = tray_controller or LumaTrayController(parent=self)
        self.lifecycle = lifecycle_monitor or WindowsLifecycleMonitor(parent=self)

        self._wire_signals()

    @property
    def config(self) -> AppConfig:
        """Current validated application configuration."""
        return self._config

    @property
    def latest_snapshot(self) -> MonitoringSnapshot:
        """Most recent monitoring state snapshot."""
        return self._latest_snapshot

    @property
    def active_worker(self) -> Any:
        """Currently active worker instance, or None."""
        return self._worker

    @property
    def is_worker_running(self) -> bool:
        """Return True if a monitoring worker thread is currently alive."""
        return self._worker is not None and bool(self._worker.isRunning())

    @property
    def is_monitoring_active(self) -> bool:
        """Return True only when the worker is running AND camera is active."""
        return (
            self.is_worker_running
            and self._latest_snapshot.camera_status is CameraStatus.ACTIVE
            and self._latest_snapshot.monitoring_status
            in (MonitoringStatus.MONITORING, MonitoringStatus.FACE_NOT_DETECTED)
        )

    def _wire_signals(self) -> None:
        # Dashboard actions
        self.dashboard.start_monitoring_requested.connect(self.start_monitoring)
        self.dashboard.stop_monitoring_requested.connect(self.stop_monitoring)
        self.dashboard.settings_requested.connect(self.open_settings)
        self.dashboard.exit_requested.connect(self.exit_application)
        self.dashboard.preview_visibility_changed.connect(self._on_preview_visibility_changed)

        # Floating widget actions
        self.floating_widget.open_dashboard_requested.connect(self.show_dashboard)
        self.floating_widget.hide_requested.connect(self.hide_floating_widget)
        self.floating_widget.position_changed.connect(self._on_widget_position_changed)

        # System tray actions
        self.tray.open_dashboard_requested.connect(self.show_dashboard)
        self.tray.show_widget_requested.connect(self.show_floating_widget)
        self.tray.hide_widget_requested.connect(self.hide_floating_widget)
        self.tray.toggle_monitoring_requested.connect(self.toggle_monitoring)
        self.tray.exit_requested.connect(self.exit_application)

        # Windows lifecycle events
        self.lifecycle.session_locked.connect(self.on_session_locked)
        self.lifecycle.session_unlocked.connect(self.on_session_unlocked)
        self.lifecycle.system_suspending.connect(self.on_system_suspending)
        self.lifecycle.system_resumed.connect(self.on_system_resumed)

        # Broadcast snapshots, reminders, and authoritative blinks strictly via Qt signals
        self.snapshot_updated.connect(self.dashboard.apply_snapshot)
        self.snapshot_updated.connect(self.floating_widget.apply_snapshot)
        self.reminder_triggered.connect(self._show_blink_reminder)
        self.blink_detected.connect(self._handle_blink_dismissal)
        self.blink_detected.connect(self.dashboard.clear_reminder_on_blink)
        self.screen_break_triggered.connect(self._show_screen_break_reminder)
        self.reminder_notification.dismissed.connect(self._reposition_notifications)
        self.screen_break_notification.dismissed.connect(self._reposition_notifications)

    def start(self) -> None:
        """Initialize tray, dashboard, optional floating widget, and OS lifecycle hooks."""
        tray_ready = self.tray.initialize()
        hide_to_tray = self._config.preferences.minimize_to_tray_on_close and tray_ready
        self.dashboard.set_hide_to_tray_enabled(hide_to_tray)

        app = QApplication.instance()
        if isinstance(app, QApplication):
            app.setQuitOnLastWindowClosed(not tray_ready)

        self.dashboard.show()
        self.lifecycle.install(hwnd=int(self.dashboard.winId()))

        if (
            self._config.preferences.floating_widget_enabled
            and self._config.preferences.floating_widget_visible
        ):
            self.floating_widget.show()

        self._publish_snapshot(self._latest_snapshot)
        self._sync_controls_and_tray()

        if self._config.preferences.start_monitoring_on_launch:
            self.start_monitoring()

    def _publish_snapshot(self, snapshot: MonitoringSnapshot) -> None:
        self._latest_snapshot = snapshot
        self.snapshot_updated.emit(snapshot)
        self._sync_controls_and_tray()

    def _sync_controls_and_tray(self) -> None:
        running = self.is_worker_running
        stopping = self._latest_snapshot.monitoring_status is MonitoringStatus.STOPPING
        self.dashboard.set_controls_state(monitoring_running=running, stopping=stopping)

        snap = self._latest_snapshot
        if snap.camera_status in (CameraStatus.UNAVAILABLE, CameraStatus.ERROR):
            tooltip = "Luma — Camera Unavailable"
            icon_state = "error"
        elif snap.monitoring_status is MonitoringStatus.MONITORING:
            tooltip = f"Luma — Monitoring ({snap.total_blinks} blinks)"
            icon_state = "active"
        elif snap.monitoring_status is MonitoringStatus.FACE_NOT_DETECTED:
            tooltip = f"Luma — Face Not Detected ({snap.total_blinks} blinks)"
            icon_state = "warning"
        elif snap.monitoring_status is MonitoringStatus.STARTING:
            tooltip = "Luma — Starting..."
            icon_state = "idle"
        else:
            tooltip = "Luma — Idle"
            icon_state = "idle"

        self.tray.update_state(
            monitoring_running=running,
            widget_enabled=self._config.preferences.floating_widget_enabled,
            widget_visible=self.floating_widget.isVisible(),
            tooltip=tooltip,
            icon_state=icon_state,
        )

    def _on_preview_visibility_changed(self, visible: bool) -> None:
        if self._worker is not None and hasattr(self._worker, "set_preview_enabled"):
            self._worker.set_preview_enabled(visible)

    def _on_frame_ready(self, image: QImage) -> None:
        self.dashboard.apply_frame(image)

    def _show_blink_reminder(self, event: Any) -> None:
        self.reminder_notification.show_notification(event)
        self._reposition_notifications()

    def _handle_blink_dismissal(self, blink_event: BlinkEvent) -> None:
        self.reminder_notification.dismiss_on_blink(blink_event)
        self._reposition_notifications()

    def _show_screen_break_reminder(self, event: ScreenBreakEvent) -> None:
        offset = (
            self.reminder_notification.height() + 12
            if self.reminder_notification.isVisible()
            else 0
        )
        self.screen_break_notification.show_notification(event, bottom_offset_px=offset)

    def _reposition_notifications(self) -> None:
        offset = (
            self.reminder_notification.height() + 12
            if self.reminder_notification.isVisible()
            else 0
        )
        if offset != self._last_break_offset:
            self._last_break_offset = offset
            self.screen_break_notification.set_bottom_offset(offset)

    def tick_screen_break(self, timestamp: float | None = None) -> ScreenBreakEvent | None:
        """Advance the independent 20-minute screen-break timer and emit if due."""
        event = self.screen_break_tracker.tick(timestamp)
        if event is not None:
            self.screen_break_triggered.emit(event)
        return event

    def _pause_screen_break_timer(self) -> None:
        self._screen_break_timer.stop()
        self.screen_break_tracker.pause()

    def _sync_screen_break_timer(self, snapshot: MonitoringSnapshot) -> None:
        active = (
            self.is_worker_running
            and snapshot.camera_status is CameraStatus.ACTIVE
            and snapshot.monitoring_status
            in (MonitoringStatus.MONITORING, MonitoringStatus.FACE_NOT_DETECTED)
        )
        if active:
            if not self.screen_break_tracker.is_running:
                self.screen_break_tracker.start()
            if not self._screen_break_timer.isActive():
                self._screen_break_timer.start()
        elif self.screen_break_tracker.is_running or self._screen_break_timer.isActive():
            self._pause_screen_break_timer()

    def _on_authoritative_blink(self, blink_event: BlinkEvent) -> None:
        if (
            self._latest_blink_ts is not None
            and blink_event.timestamp <= self._latest_blink_ts
        ):
            return
        self._latest_blink_ts = blink_event.timestamp
        self.blink_detected.emit(blink_event)

    def _on_worker_snapshot(self, snapshot: MonitoringSnapshot) -> None:
        if snapshot.blink_event is not None:
            self._on_authoritative_blink(snapshot.blink_event)

        self._sync_screen_break_timer(snapshot)
        self._publish_snapshot(snapshot)
        if (
            snapshot.reminder_event is not None
            and self._config.preferences.reminder_notification_enabled
            and (
                self._latest_blink_ts is None
                or snapshot.reminder_event.timestamp > self._latest_blink_ts
            )
        ):
            self.reminder_triggered.emit(snapshot.reminder_event)

    def _on_worker_finished(self) -> None:
        logger.info("Monitoring worker thread finished.")
        self._worker = None
        self._pause_screen_break_timer()
        if self._shutting_down:
            return
        if self._stop_reason_message is not None:
            msg = self._stop_reason_message
            self._stop_reason_message = None
            self._publish_snapshot(_idle_snapshot(msg))
            return

        if self._latest_snapshot.monitoring_status is not MonitoringStatus.ERROR:
            self._publish_snapshot(
                _idle_snapshot("Monitoring stopped. Camera released.")
            )
        else:
            self._sync_controls_and_tray()

    def start_monitoring(self) -> bool:
        """Start the single background monitoring worker if none is running."""
        if self._shutting_down:
            return False

        self._resume_timer.stop()
        if self.is_worker_running:
            logger.debug("Ignoring duplicate start_monitoring request; worker already active.")
            return False

        self._stop_reason_message = None
        self._latest_blink_ts = None
        self.reminder_notification.reset_session()
        worker = self._worker_factory(self._config)
        if hasattr(worker, "set_preview_enabled"):
            worker.set_preview_enabled(self.dashboard.is_preview_active())
        worker.frame_ready.connect(self._on_frame_ready)
        worker.snapshot_ready.connect(self._on_worker_snapshot)
        if hasattr(worker, "blink_detected"):
            worker.blink_detected.connect(self._on_authoritative_blink)
        worker.finished.connect(self._on_worker_finished)

        self._worker = worker
        self._publish_snapshot(
            MonitoringSnapshot(
                monitoring_status=MonitoringStatus.STARTING,
                camera_status=CameraStatus.CONNECTING,
                face_detected=False,
                total_blinks=0,
                time_since_last_blink_s=0.0,
                timer_paused=True,
                current_ear=None,
                left_ear=None,
                right_ear=None,
                status_message="Opening camera and loading Face Landmarker...",
            )
        )
        worker.start()
        self._sync_controls_and_tray()
        logger.info("Single background monitoring worker started.")
        return True

    def stop_monitoring(self, *, reason_message: str | None = None, clear_resume: bool = True) -> None:
        """Request a clean stop of the active worker and camera release."""
        self._pause_screen_break_timer()
        if clear_resume:
            self._resume_timer.stop()
            self._resume_after_unlock = False
            self._resume_after_sleep = False

        if not self.is_worker_running:
            if reason_message is not None:
                self._publish_snapshot(_idle_snapshot(reason_message))
            else:
                self._sync_controls_and_tray()
            return

        self._stop_reason_message = reason_message
        self._publish_snapshot(
            MonitoringSnapshot(
                monitoring_status=MonitoringStatus.STOPPING,
                camera_status=self._latest_snapshot.camera_status,
                face_detected=False,
                total_blinks=self._latest_snapshot.total_blinks,
                time_since_last_blink_s=self._latest_snapshot.time_since_last_blink_s,
                timer_paused=True,
                current_ear=None,
                left_ear=None,
                right_ear=None,
                status_message=reason_message or "Stopping and releasing camera...",
                last_blink_timestamp=self._latest_snapshot.last_blink_timestamp,
            )
        )
        self._worker.request_stop()

    def toggle_monitoring(self) -> None:
        """Toggle between starting and stopping background monitoring."""
        if self.is_worker_running:
            self.stop_monitoring()
        else:
            self.start_monitoring()

    def show_dashboard(self) -> None:
        """Restore and focus the main dashboard without creating a new worker."""
        self.dashboard.showNormal()
        self.dashboard.raise_()
        self.dashboard.activateWindow()
        self.dashboard.apply_snapshot(self._latest_snapshot)
        self._on_preview_visibility_changed(True)
        self._sync_controls_and_tray()

    def show_floating_widget(self) -> None:
        """Show the floating widget and persist visibility preference."""
        if not self._config.preferences.floating_widget_enabled:
            self._persist_preferences(
                floating_widget_enabled=True, floating_widget_visible=True
            )
        else:
            self._persist_preferences(floating_widget_visible=True)
        self.floating_widget.apply_snapshot(self._latest_snapshot)
        self.floating_widget.show()
        self.floating_widget.raise_()
        self._sync_controls_and_tray()

    def hide_floating_widget(self) -> None:
        """Hide only the floating widget; monitoring continues unaffected."""
        self.floating_widget.hide()
        self._persist_preferences(floating_widget_visible=False)
        self._sync_controls_and_tray()

    def _on_widget_position_changed(self, x: int, y: int) -> None:
        self._persist_preferences(floating_widget_x=x, floating_widget_y=y)

    def _persist_preferences(self, **changes: Any) -> None:
        new_prefs = replace(self._config.preferences, **changes)
        new_config = replace(self._config, preferences=new_prefs)
        self._config = new_config
        try:
            save_config(new_config, self._config_path)
        except Exception:
            logger.exception("Failed to persist user preferences to %s", self._config_path)

    def apply_config(self, new_config: AppConfig) -> None:
        """Persist and apply updated user preferences and reminder timings live."""
        save_config(new_config, self._config_path)
        self._config = new_config
        self.dashboard.update_config(new_config)
        self.dashboard.set_hide_to_tray_enabled(
            new_config.preferences.minimize_to_tray_on_close and self.tray.is_available
        )
        self.screen_break_tracker.set_enabled(
            new_config.preferences.screen_break_reminder_enabled
        )
        if not new_config.preferences.screen_break_reminder_enabled:
            self.screen_break_notification.force_hide()
        if not new_config.preferences.reminder_notification_enabled:
            self.reminder_notification.force_hide()

        if (
            new_config.preferences.floating_widget_enabled
            and new_config.preferences.floating_widget_visible
        ):
            self.floating_widget.apply_snapshot(self._latest_snapshot)
            self.floating_widget.show()
        else:
            self.floating_widget.hide()

        if self._worker is not None and hasattr(self._worker, "update_reminder_config"):
            self._worker.update_reminder_config(new_config.reminder)

        self._sync_controls_and_tray()

    def open_settings(self) -> None:
        """Open the preferences dialog and persist accepted changes."""
        dialog = SettingsDialog(self._config, parent=self.dashboard)
        if dialog.exec():
            self.apply_config(dialog.updated_config())

    def on_session_locked(self) -> None:
        """Pause monitoring and release the webcam on Windows session lock."""
        if self.is_worker_running:
            self._resume_after_unlock = True
            self.stop_monitoring(
                reason_message="Paused — Windows session locked. Camera released.",
                clear_resume=False,
            )

    def on_session_unlocked(self) -> None:
        """Schedule monitoring restart after session unlock if previously active."""
        if self._resume_after_unlock and not self._shutting_down:
            self._resume_after_unlock = False
            self._resume_timer.start()

    def on_system_suspending(self) -> None:
        """Stop monitoring and release the webcam before Windows sleep/suspend."""
        if self.is_worker_running:
            self._resume_after_sleep = True
            self.stop_monitoring(
                reason_message="Paused — system entering sleep. Camera released.",
                clear_resume=False,
            )

    def on_system_resumed(self) -> None:
        """Schedule monitoring restart after wake so webcam drivers can settle."""
        if self._resume_after_sleep and not self._shutting_down:
            self._resume_after_sleep = False
            self._resume_timer.start()

    def _attempt_resume_monitoring(self) -> None:
        if not self._shutting_down and not self.is_worker_running:
            logger.info("Attempting to resume monitoring after OS pause/resume.")
            self.start_monitoring()

    def exit_application(self) -> None:
        """Gracefully stop monitoring, release all resources, and exit the app."""
        if self._shutting_down:
            return
        self._shutting_down = True
        logger.info("Exiting Luma gracefully...")

        self._resume_timer.stop()
        self._pause_screen_break_timer()
        self._resume_after_unlock = False
        self._resume_after_sleep = False
        self.lifecycle.uninstall()

        worker = self._worker
        if worker is not None and worker.isRunning():
            worker.request_stop()
            finished = bool(worker.wait(self._shutdown_timeout_ms))
            if not finished:
                logger.warning(
                    "Monitoring worker did not finish within %d ms during shutdown; "
                    "not calling terminate().",
                    self._shutdown_timeout_ms,
                )
        self._worker = None

        self.reminder_notification.force_hide()
        self.reminder_notification.close()
        self.screen_break_notification.force_hide()
        self.screen_break_notification.close()
        self.floating_widget.hide()
        self.floating_widget.close()
        self.tray.hide()
        if self._instance_guard is not None:
            self._instance_guard.release()
        self.dashboard.prepare_for_exit()
        self.dashboard.close()

        if self._quit_on_exit:
            app = QApplication.instance()
            if app is not None:
                app.quit()
