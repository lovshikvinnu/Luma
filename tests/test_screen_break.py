"""Tests for the independent 20-minute screen-break reminder system."""

from __future__ import annotations

import math
import os
import time
from dataclasses import replace
from pathlib import Path

import pytest
from PySide6.QtCore import QEventLoop, QObject, QTimer, Qt, Signal
from PySide6.QtGui import QImage
from PySide6.QtWidgets import QApplication

from luma.app_controller import LumaController
from luma.config import AppConfig, load_config
from luma.core.screen_break import (
    SCREEN_BREAK_INTERVAL_SECONDS,
    SCREEN_BREAK_MESSAGE,
    SCREEN_BREAK_TITLE,
    ScreenBreakTracker,
)
from luma.models import BlinkEvent, CameraStatus, MonitoringSnapshot, MonitoringStatus, ReminderEvent
from luma.platform.lifecycle import (
    PBT_APMRESUMEAUTOMATIC,
    PBT_APMSUSPEND,
    WM_POWERBROADCAST,
    WM_WTSSESSION_CHANGE,
    WTS_SESSION_LOCK,
    WTS_SESSION_UNLOCK,
)
from luma.ui.settings_dialog import SettingsDialog
from luma.ui.tray import LumaTrayController

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")


@pytest.fixture(scope="module")
def qapp() -> QApplication:
    app = QApplication.instance()
    if app is None:
        app = QApplication([])
    return app  # type: ignore[return-value]


class _FakeTrayIcon(QObject):
    activated = Signal(object)

    def __init__(self, icon, parent=None) -> None:
        super().__init__(parent)
        self.shown = False
        self.tooltip = ""
        self.show_message_calls = 0

    def setToolTip(self, text: str) -> None:
        self.tooltip = text

    def setContextMenu(self, menu) -> None:
        self.menu = menu

    def setIcon(self, icon) -> None:
        self.icon = icon

    def show(self) -> None:
        self.shown = True

    def hide(self) -> None:
        self.shown = False

    def showMessage(self, *args, **kwargs) -> None:
        self.show_message_calls += 1


class _FakeWorker(QObject):
    frame_ready = Signal(QImage)
    snapshot_ready = Signal(object)
    blink_detected = Signal(object)
    finished = Signal()

    def __init__(self, config: AppConfig) -> None:
        super().__init__()
        self.config = config
        self.running = False
        self.stop_requested = False

    def isRunning(self) -> bool:
        return self.running

    def start(self) -> None:
        self.running = True
        self.stop_requested = False

    def request_stop(self) -> None:
        self.stop_requested = True

    def wait(self, timeout_ms: int = 0) -> bool:
        if self.running and self.stop_requested:
            self.finish_cleanly()
        return not self.running

    def finish_cleanly(self) -> None:
        self.running = False
        self.finished.emit()

    def set_preview_enabled(self, enabled: bool) -> None:
        pass

    def emit_active(
        self,
        *,
        elapsed_blink: float = 2.0,
        blinks: int = 5,
        reminder: ReminderEvent | None = None,
        blink_event: BlinkEvent | None = None,
    ) -> None:
        self.snapshot_ready.emit(
            MonitoringSnapshot(
                monitoring_status=MonitoringStatus.MONITORING,
                camera_status=CameraStatus.ACTIVE,
                face_detected=True,
                total_blinks=blinks,
                time_since_last_blink_s=elapsed_blink,
                timer_paused=False,
                current_ear=0.29,
                left_ear=0.29,
                right_ear=0.29,
                status_message="Monitoring active",
                reminder_event=reminder,
                blink_event=blink_event,
            )
        )


def _make_controller(
    tmp_path: Path,
    *,
    enabled: bool = True,
    interval_s: float = SCREEN_BREAK_INTERVAL_SECONDS,
) -> tuple[LumaController, list[_FakeWorker], list[_FakeTrayIcon]]:
    workers: list[_FakeWorker] = []
    trays: list[_FakeTrayIcon] = []

    cfg = replace(
        load_config(),
        preferences=replace(
            load_config().preferences,
            screen_break_reminder_enabled=enabled,
        ),
    )
    tray = LumaTrayController(
        availability_check=lambda: True,
        tray_factory=lambda icon, parent=None: (trays.append(_FakeTrayIcon(icon, parent)), trays[-1])[1],
    )
    controller = LumaController(
        cfg,
        config_path=tmp_path / "config.json",
        worker_factory=lambda c: (workers.append(_FakeWorker(c)), workers[-1])[1],
        tray_controller=tray,
        resume_delay_ms=10,
        notification_animation_ms=0,
        screen_break_interval_s=interval_s,
        quit_on_exit=False,
    )
    return controller, workers, trays


def test_triggers_only_after_20_minutes_and_repeats_at_subsequent_intervals() -> None:
    tracker = ScreenBreakTracker(enabled=True)
    assert tracker.interval_seconds == 1200.0

    tracker.start(timestamp=0.0)
    assert tracker.tick(timestamp=600.0) is None
    assert tracker.tick(timestamp=1199.9) is None
    assert math.isclose(tracker.accumulated_active_s, 1199.9)

    ev1 = tracker.tick(timestamp=1200.0)
    assert ev1 is not None
    assert ev1.title == SCREEN_BREAK_TITLE
    assert ev1.message == SCREEN_BREAK_MESSAGE
    assert math.isclose(ev1.accumulated_active_s, 1200.0)
    assert tracker.accumulated_active_s == 0.0

    # Second 20-minute interval
    assert tracker.tick(timestamp=2399.0) is None
    ev2 = tracker.tick(timestamp=2400.0)
    assert ev2 is not None
    assert math.isclose(ev2.accumulated_active_s, 1200.0)


def test_timer_pauses_when_stopped_and_resumes_accumulated_time() -> None:
    tracker = ScreenBreakTracker(enabled=True, interval_seconds=1200.0)

    tracker.start(timestamp=0.0)
    assert tracker.tick(timestamp=700.0) is None
    tracker.pause(timestamp=750.0)
    assert not tracker.is_running
    assert math.isclose(tracker.accumulated_active_s, 750.0)

    # 5000 seconds pass while stopped -> must not accumulate or trigger.
    assert tracker.tick(timestamp=5750.0) is None
    assert math.isclose(tracker.accumulated_active_s, 750.0)

    # Resume -> needs remaining 450s (total 1200s active).
    tracker.start(timestamp=5750.0)
    assert tracker.tick(timestamp=6199.0) is None
    ev = tracker.tick(timestamp=6200.0)
    assert ev is not None
    assert math.isclose(ev.accumulated_active_s, 1200.0)


def test_controller_pauses_timer_on_stop_lock_and_sleep_then_resumes(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, _ = _make_controller(tmp_path)
    controller.start()
    assert controller.screen_break_tracker.is_running is False

    controller.start_monitoring()
    # Still paused while camera is connecting
    assert controller.screen_break_tracker.is_running is False

    # Becomes active when camera is ACTIVE
    workers[0].emit_active()
    assert controller.screen_break_tracker.is_running is True

    # Stop monitoring pauses timer
    controller.stop_monitoring()
    workers[0].finish_cleanly()
    assert controller.screen_break_tracker.is_running is False

    # Restart monitoring -> active again
    controller.start_monitoring()
    workers[1].emit_active()
    assert controller.screen_break_tracker.is_running is True

    # Windows session lock pauses timer; unlock resumes
    controller.lifecycle.handle_win32_message(WM_WTSSESSION_CHANGE, WTS_SESSION_LOCK)
    workers[1].finish_cleanly()
    assert controller.screen_break_tracker.is_running is False

    controller.lifecycle.handle_win32_message(WM_WTSSESSION_CHANGE, WTS_SESSION_UNLOCK)
    loop = QEventLoop()
    QTimer.singleShot(40, loop.quit)
    loop.exec()
    workers[2].emit_active()
    assert controller.screen_break_tracker.is_running is True

    # Windows sleep pauses timer; resume restarts
    controller.lifecycle.handle_win32_message(WM_POWERBROADCAST, PBT_APMSUSPEND)
    workers[2].finish_cleanly()
    assert controller.screen_break_tracker.is_running is False

    controller.lifecycle.handle_win32_message(WM_POWERBROADCAST, PBT_APMRESUMEAUTOMATIC)
    loop2 = QEventLoop()
    QTimer.singleShot(40, loop2.quit)
    loop2.exec()
    workers[3].emit_active()
    assert controller.screen_break_tracker.is_running is True

    controller.exit_application()


def test_manual_dismiss_does_not_stop_monitoring_and_blinks_do_not_dismiss_break(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()
    base = time.monotonic()
    workers[0].emit_active()

    ev = controller.tick_screen_break(timestamp=base + 1201.0)
    assert ev is not None
    assert controller.screen_break_notification.isVisible() is True
    assert controller.screen_break_notification._title_label.text() == "Time for a break!"
    assert "20 minutes" in controller.screen_break_notification._message_label.text()
    assert controller.screen_break_notification.focusPolicy() == Qt.FocusPolicy.NoFocus

    # Authoritative blink must NOT dismiss the 20-minute screen-break notification!
    workers[0].blink_detected.emit(BlinkEvent(timestamp=1201.0, duration_s=0.12, min_ear=0.12))
    assert controller.screen_break_notification.isVisible() is True

    # Manual close dismisses without stopping monitoring or altering blink reminders.
    controller.screen_break_notification.dismiss()
    assert controller.screen_break_notification.isVisible() is False
    assert controller.is_worker_running is True
    assert trays[0].show_message_calls == 0

    controller.exit_application()


def test_simultaneous_blink_and_screen_break_reminders_stack_without_losing_either(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()
    base = time.monotonic()
    workers[0].emit_active()

    # 1) Blink reminder triggers first.
    workers[0].emit_active(
        elapsed_blink=15.0,
        reminder=ReminderEvent(15.0, 15.0, "Time to blink — no blink detected for 15.0 s."),
    )
    assert controller.reminder_notification.isVisible() is True

    # 2) Screen-break reminder triggers right after -> BOTH visible & non-overlapping!
    ev = controller.tick_screen_break(timestamp=base + 1201.0)
    assert ev is not None
    assert controller.reminder_notification.isVisible() is True
    assert controller.screen_break_notification.isVisible() is True
    assert not controller.reminder_notification.geometry().intersects(
        controller.screen_break_notification.geometry()
    )

    # 3) Blink clears ONLY the blink reminder; screen-break reminder remains visible!
    workers[0].blink_detected.emit(BlinkEvent(timestamp=1201.0, duration_s=0.11, min_ear=0.12))
    assert controller.reminder_notification.isVisible() is False
    assert controller.screen_break_notification.isVisible() is True

    # 4) Blink reminder fires again while screen-break is visible -> BOTH visible & non-overlapping!
    workers[0].emit_active(
        elapsed_blink=15.0,
        reminder=ReminderEvent(1250.0, 15.0, "Time to blink — no blink detected for 15.0 s."),
    )
    assert controller.reminder_notification.isVisible() is True
    assert controller.screen_break_notification.isVisible() is True
    assert not controller.reminder_notification.geometry().intersects(
        controller.screen_break_notification.geometry()
    )
    assert trays[0].show_message_calls == 0

    controller.exit_application()


def test_disabled_setting_suppresses_screen_break_and_persists_via_settings(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, _ = _make_controller(tmp_path, enabled=False)
    controller.start()
    controller.start_monitoring()
    base = time.monotonic()
    workers[0].emit_active()

    # Disabled -> even after 20+ minutes active, no screen-break event or notification.
    assert controller.tick_screen_break(timestamp=base) is None
    assert controller.tick_screen_break(timestamp=base + 1500.0) is None
    assert controller.screen_break_notification.isVisible() is False

    # Enable via SettingsDialog -> persists and works live without restarting worker.
    dialog = SettingsDialog(controller.config)
    assert dialog._screen_break_cb.isChecked() is False
    dialog._screen_break_cb.setChecked(True)
    new_cfg = dialog.updated_config()
    dialog.close()

    controller.apply_config(new_cfg)
    assert len(workers) == 1
    assert controller.screen_break_tracker.enabled is True

    reloaded = load_config(tmp_path / "config.json")
    assert reloaded.preferences.screen_break_reminder_enabled is True

    assert controller.tick_screen_break(timestamp=time.monotonic() + 1201.0) is not None
    assert controller.screen_break_notification.isVisible() is True

    controller.exit_application()
