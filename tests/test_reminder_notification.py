"""Tests for blink-triggered dismissal of ReminderNotification."""

from __future__ import annotations

import os
from pathlib import Path

import pytest
from PySide6.QtCore import QEventLoop, QObject, QTimer, Qt, Signal
from PySide6.QtGui import QImage
from PySide6.QtWidgets import QApplication, QLineEdit

from luma.app_controller import LumaController
from luma.config import AppConfig, BlinkDetectionConfig, ReminderConfig, load_config
from luma.core.blink_detector import BlinkDetector
from luma.core.blink_state import BlinkStateTracker
from luma.core.reminder import ReminderEngine
from luma.models import BlinkEvent, CameraStatus, EyeState, MonitoringSnapshot, MonitoringStatus, ReminderEvent
from luma.ui.reminder_notification import ReminderNotification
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
        self.running = False
        return True

    def set_preview_enabled(self, enabled: bool) -> None:
        pass

    def emit_snapshot(
        self,
        *,
        elapsed: float,
        face_detected: bool = True,
        blinks: int = 0,
        reminder: ReminderEvent | None = None,
        blink_event: BlinkEvent | None = None,
    ) -> None:
        status = (
            MonitoringStatus.MONITORING if face_detected else MonitoringStatus.FACE_NOT_DETECTED
        )
        self.snapshot_ready.emit(
            MonitoringSnapshot(
                monitoring_status=status,
                camera_status=CameraStatus.ACTIVE,
                face_detected=face_detected,
                total_blinks=blinks,
                time_since_last_blink_s=elapsed,
                timer_paused=not face_detected,
                current_ear=0.29 if face_detected else None,
                left_ear=0.29 if face_detected else None,
                right_ear=0.29 if face_detected else None,
                status_message="Monitoring active" if face_detected else "No face detected",
                reminder_event=reminder,
                blink_event=blink_event,
            )
        )


def _make_controller(
    tmp_path: Path,
    *,
    animation_ms: int = 0,
) -> tuple[LumaController, list[_FakeWorker], list[_FakeTrayIcon]]:
    workers: list[_FakeWorker] = []
    trays: list[_FakeTrayIcon] = []

    cfg = load_config()
    tray = LumaTrayController(
        availability_check=lambda: True,
        tray_factory=lambda icon, parent=None: (trays.append(_FakeTrayIcon(icon, parent)), trays[-1])[1],
    )
    controller = LumaController(
        cfg,
        config_path=tmp_path / "config.json",
        worker_factory=lambda c: (workers.append(_FakeWorker(c)), workers[-1])[1],
        tray_controller=tray,
        notification_animation_ms=animation_ms,
        quit_on_exit=False,
    )
    return controller, workers, trays


def test_notification_flags_do_not_steal_focus(qapp: QApplication) -> None:
    editor = QLineEdit()
    editor.show()
    editor.activateWindow()
    editor.setFocus()
    qapp.processEvents()

    notif = ReminderNotification(animation_duration_ms=0)
    flags = notif.windowFlags()
    assert bool(flags & Qt.WindowType.FramelessWindowHint)
    assert bool(flags & Qt.WindowType.WindowStaysOnTopHint)
    assert bool(flags & Qt.WindowType.WindowDoesNotAcceptFocus)
    assert notif.testAttribute(Qt.WidgetAttribute.WA_ShowWithoutActivating) is True
    assert notif.focusPolicy() == Qt.FocusPolicy.NoFocus
    assert not hasattr(notif, "_auto_hide_timer")

    notif.show_notification(ReminderEvent(15.0, 15.0, "Time to blink"))
    qapp.processEvents()

    assert notif.isVisible() is True
    assert notif.hasFocus() is False
    assert qapp.focusWidget() is not notif

    notif.force_hide()
    notif.close()
    editor.close()


def test_hidden_during_normal_monitoring_and_stays_visible_beyond_5s_and_30s(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()

    assert controller.floating_widget.isVisible() is False
    assert controller.reminder_notification.isVisible() is False

    # Normal monitoring before threshold -> stays hidden.
    workers[0].emit_snapshot(elapsed=6.0, reminder=None)
    assert controller.reminder_notification.isVisible() is False

    # Threshold reached at 15.0 s -> notification appears.
    workers[0].emit_snapshot(
        elapsed=15.0,
        reminder=ReminderEvent(15.0, 15.0, "Time to blink"),
    )
    assert controller.reminder_notification.isVisible() is True
    assert (
        controller.reminder_notification._message_label.text()
        == "Time to blink! Give your eyes a little break."
    )

    # Remains visible past 5 seconds and past 30 seconds when no blink occurs.
    for t in (21.0, 28.0, 36.0, 48.0):
        workers[0].emit_snapshot(elapsed=t, reminder=None)
        assert controller.reminder_notification.isVisible() is True

    # Also verify no short-lived timer hides it asynchronously.
    loop = QEventLoop()
    QTimer.singleShot(80, loop.quit)
    loop.exec()
    assert controller.reminder_notification.isVisible() is True
    assert trays[0].show_message_calls == 0

    controller.exit_application()


def test_complete_validated_blink_dismisses_while_closure_and_face_loss_do_not(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, _ = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()

    detector = BlinkDetector(
        BlinkDetectionConfig(
            ear_threshold=0.21,
            ear_hysteresis=0.02,
            min_blink_duration_s=0.05,
            max_blink_duration_s=0.50,
            min_consecutive_closed_frames=2,
        )
    )
    tracker = BlinkStateTracker()
    engine = ReminderEngine(ReminderConfig(threshold_seconds=15.0, cooldown_seconds=30.0))

    # Establish open baseline and reach 15s threshold.
    assert detector.update(0.30, 0.0) is None
    tracker.update(0.0, True)
    elapsed = tracker.update(15.0, True)
    rem = engine.evaluate(15.0, True, elapsed)
    assert rem is not None
    workers[0].emit_snapshot(elapsed=elapsed, blinks=tracker.total_blinks, reminder=rem)
    assert controller.reminder_notification.isVisible() is True

    # Eye closure without reopening -> must NOT dismiss.
    assert detector.update(0.14, 15.04) is None
    assert detector.state is EyeState.CLOSED
    elapsed = tracker.update(15.04, True)
    workers[0].emit_snapshot(elapsed=elapsed, blinks=tracker.total_blinks)
    assert controller.reminder_notification.isVisible() is True

    # Face loss while closed -> detector resets, no BlinkEvent -> must NOT dismiss.
    assert detector.update(None, 15.08) is None
    elapsed = tracker.update(15.08, False)
    workers[0].emit_snapshot(elapsed=elapsed, face_detected=False, blinks=tracker.total_blinks)
    assert controller.reminder_notification.isVisible() is True

    # Face returns open (recovered baseline, still no blink) -> must NOT dismiss.
    assert detector.update(0.30, 16.00) is None
    elapsed = tracker.update(16.00, True)
    workers[0].emit_snapshot(elapsed=elapsed, face_detected=True, blinks=tracker.total_blinks)
    assert controller.reminder_notification.isVisible() is True

    # Complete validated blink (open -> closed >=2 frames -> open) -> MUST dismiss immediately!
    assert detector.update(0.14, 16.04) is None
    assert detector.update(0.12, 16.08) is None
    blink = detector.update(0.29, 16.14)
    assert blink is not None
    elapsed = tracker.update(16.14, True, blink_event=blink)
    workers[0].blink_detected.emit(blink)
    workers[0].emit_snapshot(elapsed=elapsed, blinks=tracker.total_blinks, blink_event=blink)

    assert controller.reminder_notification.isVisible() is False
    assert controller.is_worker_running is True
    assert len(workers) == 1

    controller.exit_application()


def test_manual_dismiss_does_not_stop_monitoring_and_stale_events_do_not_reopen(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()

    reminder_1 = ReminderEvent(15.0, 15.0, "Time to blink")
    workers[0].emit_snapshot(elapsed=15.0, reminder=reminder_1)
    assert controller.reminder_notification.isVisible() is True

    # Optional manual dismissal keeps monitoring running.
    controller.reminder_notification.dismiss()
    assert controller.reminder_notification.isVisible() is False
    assert controller.is_worker_running is True
    assert workers[0].stop_requested is False

    # Stale or duplicate reminder with timestamp <= 15.0 must NOT reopen it.
    workers[0].emit_snapshot(elapsed=15.0, reminder=reminder_1)
    workers[0].emit_snapshot(
        elapsed=14.0, reminder=ReminderEvent(14.0, 14.0, "Stale reminder")
    )
    assert controller.reminder_notification.isVisible() is False

    # Stale reminder from before a blink must NOT reopen after blink cleared it.
    workers[0].emit_snapshot(
        elapsed=45.0, reminder=ReminderEvent(45.0, 45.0, "Second reminder")
    )
    assert controller.reminder_notification.isVisible() is True
    blink = BlinkEvent(timestamp=46.0, duration_s=0.12, min_ear=0.11)
    workers[0].blink_detected.emit(blink)
    assert controller.reminder_notification.isVisible() is False

    # Out-of-order reminder from timestamp <= 46.0 must stay ignored.
    workers[0].emit_snapshot(
        elapsed=45.5, reminder=ReminderEvent(45.5, 45.5, "Stale out-of-order")
    )
    assert controller.reminder_notification.isVisible() is False

    # A genuinely new post-cooldown reminder at t=76.0 DOES appear.
    workers[0].emit_snapshot(
        elapsed=30.0, reminder=ReminderEvent(76.0, 30.0, "New post-cooldown reminder")
    )
    assert controller.reminder_notification.isVisible() is True
    assert trays[0].show_message_calls == 0

    controller.exit_application()


def test_animated_entrance_and_blink_dismiss_completes_cleanly(qapp: QApplication) -> None:
    notif = ReminderNotification(animation_duration_ms=20)
    notif.show_notification(ReminderEvent(15.0, 15.0, "Time to blink"))
    assert notif.isVisible() is True

    # Trigger fade-out via authoritative blink and wait for animation to complete.
    notif.dismiss_on_blink(BlinkEvent(timestamp=16.0, duration_s=0.11, min_ear=0.12))
    loop = QEventLoop()
    QTimer.singleShot(80, loop.quit)
    loop.exec()

    assert notif.isVisible() is False
    notif.close()


def test_cooldown_still_prevents_repeats_with_blink_dismissal(
    qapp: QApplication, tmp_path: Path
) -> None:
    controller, workers, trays = _make_controller(tmp_path)
    controller.start()
    controller.start_monitoring()

    engine = ReminderEngine(ReminderConfig(threshold_seconds=15.0, cooldown_seconds=30.0))

    ev1 = engine.evaluate(timestamp=15.0, face_detected=True, elapsed_without_blink_s=15.0)
    assert ev1 is not None
    workers[0].emit_snapshot(elapsed=15.0, reminder=ev1)
    assert controller.reminder_notification.isVisible() is True

    # Blink at t=17.0 clears notification immediately.
    blink = BlinkEvent(timestamp=17.0, duration_s=0.12, min_ear=0.12)
    workers[0].blink_detected.emit(blink)
    assert controller.reminder_notification.isVisible() is False

    # User stares 15s again -> t=32.0 (only 17s since ev1, inside 30s cooldown) -> suppressed.
    ev2 = engine.evaluate(timestamp=32.0, face_detected=True, elapsed_without_blink_s=15.0)
    assert ev2 is None
    workers[0].emit_snapshot(elapsed=15.0, reminder=ev2)
    assert controller.reminder_notification.isVisible() is False

    # At t=45.0 (30s cooldown expired, elapsed=28.0 >= 15.0) -> reminder fires again.
    ev3 = engine.evaluate(timestamp=45.0, face_detected=True, elapsed_without_blink_s=28.0)
    assert ev3 is not None
    workers[0].emit_snapshot(elapsed=28.0, reminder=ev3)
    assert controller.reminder_notification.isVisible() is True
    assert trays[0].show_message_calls == 0

    controller.exit_application()
