"""Integration tests for LumaController background monitoring, tray, widget, and lifecycle."""

from __future__ import annotations

import os
from dataclasses import replace
from pathlib import Path

import pytest
from PySide6.QtCore import QEventLoop, QObject, QTimer, Signal
from PySide6.QtGui import QImage
from PySide6.QtWidgets import QApplication

from luma.app_controller import LumaController
from luma.config import AppConfig, load_config
from luma.models import CameraStatus, MonitoringSnapshot, MonitoringStatus, ReminderEvent
from luma.platform.lifecycle import (
    PBT_APMRESUMEAUTOMATIC,
    PBT_APMSUSPEND,
    WM_POWERBROADCAST,
    WM_WTSSESSION_CHANGE,
    WTS_SESSION_LOCK,
    WTS_SESSION_UNLOCK,
)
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
    finished = Signal()

    def __init__(self, config: AppConfig) -> None:
        super().__init__()
        self.config = config
        self.running = False
        self.stop_requested = False
        self.terminated = False
        self.camera_released = False
        self.preview_enabled = True
        self.reminder_config = config.reminder
        self.wait_calls: list[int] = []

    def isRunning(self) -> bool:
        return self.running

    def start(self) -> None:
        self.running = True
        self.stop_requested = False
        self.camera_released = False

    def request_stop(self) -> None:
        self.stop_requested = True

    def wait(self, timeout_ms: int = 0) -> bool:
        self.wait_calls.append(timeout_ms)
        if self.running and self.stop_requested:
            self.finish_cleanly()
        return not self.running

    def terminate(self) -> None:
        self.terminated = True
        self.running = False

    def finish_cleanly(self) -> None:
        self.running = False
        self.camera_released = True
        self.finished.emit()

    def set_preview_enabled(self, enabled: bool) -> None:
        self.preview_enabled = enabled

    def update_reminder_config(self, config) -> None:
        self.reminder_config = config

    def emit_active_snapshot(self, blinks: int = 6, elapsed: float = 2.5, reminder: ReminderEvent | None = None) -> None:
        self.snapshot_ready.emit(
            MonitoringSnapshot(
                monitoring_status=MonitoringStatus.MONITORING,
                camera_status=CameraStatus.ACTIVE,
                face_detected=True,
                total_blinks=blinks,
                time_since_last_blink_s=elapsed,
                timer_paused=False,
                current_ear=0.29,
                left_ear=0.29,
                right_ear=0.29,
                status_message="Monitoring active — tracking both eyes locally.",
                reminder_event=reminder,
            )
        )


def _make_controller(
    tmp_path: Path,
    *,
    tray_available: bool = True,
    autostart: bool = False,
    resume_delay_ms: int = 10,
) -> tuple[LumaController, list[_FakeWorker], list[_FakeTrayIcon]]:
    workers: list[_FakeWorker] = []
    trays: list[_FakeTrayIcon] = []

    def worker_factory(cfg: AppConfig) -> _FakeWorker:
        w = _FakeWorker(cfg)
        workers.append(w)
        return w

    def tray_factory(icon, parent=None) -> _FakeTrayIcon:
        t = _FakeTrayIcon(icon, parent)
        trays.append(t)
        return t

    cfg = replace(
        load_config(),
        preferences=replace(
            load_config().preferences,
            start_monitoring_on_launch=autostart,
        ),
    )
    tray = LumaTrayController(
        availability_check=lambda: tray_available,
        tray_factory=tray_factory,
    )
    controller = LumaController(
        cfg,
        config_path=tmp_path / "luma_config.json",
        worker_factory=worker_factory,
        tray_controller=tray,
        resume_delay_ms=resume_delay_ms,
        quit_on_exit=False,
    )
    return controller, workers, trays


def test_duplicate_worker_prevention_and_single_camera(qapp: QApplication, tmp_path: Path) -> None:
    controller, workers, _ = _make_controller(tmp_path)
    controller.start()

    assert controller.start_monitoring() is True
    assert len(workers) == 1
    assert controller.start_monitoring() is False
    assert len(workers) == 1

    workers[0].emit_active_snapshot(blinks=3)
    assert controller.is_monitoring_active is True

    controller.exit_application()
    assert workers[0].camera_released is True
    assert workers[0].terminated is False


def test_dashboard_minimize_close_to_tray_and_restore_keep_same_worker(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()
    workers[0].emit_active_snapshot(blinks=9, elapsed=4.1)

    # Close dashboard -> hides to tray, monitoring keeps running.
    controller.dashboard.close()
    assert controller.dashboard.isVisible() is False
    assert controller.is_worker_running is True
    assert len(workers) == 1
    assert workers[0].preview_enabled is False

    # Restore dashboard -> existing worker & state appear, no second worker created.
    controller.show_dashboard()
    assert controller.dashboard.isVisible() is True
    assert len(workers) == 1
    assert workers[0].preview_enabled is True
    assert controller.dashboard._blink_count_value.text() == "9"
    assert controller.dashboard._time_since_value.text() == "4.1 s"

    # Minimize dashboard -> monitoring still active.
    controller.dashboard.showMinimized()
    qapp.processEvents()
    assert controller.is_worker_running is True

    assert trays[0].show_message_calls == 0
    controller.exit_application()


def test_floating_widget_hide_and_show_independent_of_monitoring(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, _ = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()
    # Phase 2.1: permanent floating widget is hidden/disabled by default.
    assert controller.floating_widget.isVisible() is False

    # Opt-in show via tray/controller still works independently.
    controller.show_floating_widget()
    assert controller.floating_widget.isVisible() is True

    controller.hide_floating_widget()
    assert controller.floating_widget.isVisible() is False
    assert controller.is_worker_running is True
    assert controller.config.preferences.floating_widget_visible is False

    # Reminder still reaches hidden/restored widget snapshot state; no toast ever fired.
    reminder = ReminderEvent(20.0, 8.2, "Time to blink — no blink detected for 8.2 s.")
    workers[0].emit_active_snapshot(blinks=4, elapsed=8.2, reminder=reminder)

    controller.show_floating_widget()
    assert controller.floating_widget.isVisible() is True
    assert controller.floating_widget._blinks_value.text() == "4"
    assert controller.floating_widget.is_reminder_active is True
    assert controller.config.preferences.floating_widget_visible is True

    controller.exit_application()


def test_session_lock_unlock_and_sleep_resume_lifecycle(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, _ = _make_controller(tmp_path, resume_delay_ms=10)
    controller.start()
    controller.start_monitoring()
    workers[0].emit_active_snapshot(blinks=2)

    # Session lock stops worker and releases camera.
    controller.lifecycle.handle_win32_message(WM_WTSSESSION_CHANGE, WTS_SESSION_LOCK)
    assert workers[0].stop_requested is True
    workers[0].finish_cleanly()
    assert workers[0].camera_released is True
    assert controller.is_monitoring_active is False

    # Unlock schedules restart.
    controller.lifecycle.handle_win32_message(WM_WTSSESSION_CHANGE, WTS_SESSION_UNLOCK)
    loop = QEventLoop()
    QTimer.singleShot(40, loop.quit)
    loop.exec()
    assert len(workers) == 2
    assert workers[1].isRunning() is True

    # Simulate sleep -> camera released; resume -> camera unavailable -> not claimed active.
    controller.lifecycle.handle_win32_message(WM_POWERBROADCAST, PBT_APMSUSPEND)
    assert workers[1].stop_requested is True
    workers[1].finish_cleanly()

    controller.lifecycle.handle_win32_message(WM_POWERBROADCAST, PBT_APMRESUMEAUTOMATIC)
    loop2 = QEventLoop()
    QTimer.singleShot(40, loop2.quit)
    loop2.exec()
    assert len(workers) == 3

    workers[2].snapshot_ready.emit(
        MonitoringSnapshot(
            monitoring_status=MonitoringStatus.ERROR,
            camera_status=CameraStatus.UNAVAILABLE,
            face_detected=False,
            total_blinks=0,
            time_since_last_blink_s=0.0,
            timer_paused=True,
            current_ear=None,
            left_ear=None,
            right_ear=None,
            status_message="Camera index 0 could not be opened.",
        )
    )
    assert controller.is_monitoring_active is False
    assert controller.floating_widget._status_label.text() == "Camera err"

    controller.exit_application()


def test_close_without_tray_exits_gracefully_and_releases_camera(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path, tray_available=False)
    controller.start()
    assert trays == []
    assert controller.start_monitoring() is True

    # Closing dashboard without a system tray performs graceful shutdown (no orphan worker).
    controller.dashboard.close()
    assert workers[0].stop_requested is True
    assert workers[0].camera_released is True
    assert workers[0].terminated is False
    assert controller.active_worker is None
