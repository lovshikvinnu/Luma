"""Unit tests for the compact frameless FloatingWidget."""

from __future__ import annotations

import os

import pytest
from PySide6.QtCore import QEvent, QPointF, Qt
from PySide6.QtGui import QMouseEvent
from PySide6.QtWidgets import QApplication

from luma.models import CameraStatus, MonitoringSnapshot, MonitoringStatus, ReminderEvent
from luma.ui.floating_widget import FloatingWidget

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")


@pytest.fixture(scope="module")
def qapp() -> QApplication:
    app = QApplication.instance()
    if app is None:
        app = QApplication([])
    return app  # type: ignore[return-value]


def _snapshot(
    *,
    status: MonitoringStatus = MonitoringStatus.MONITORING,
    camera: CameraStatus = CameraStatus.ACTIVE,
    face: bool = True,
    blinks: int = 5,
    elapsed: float = 3.2,
    reminder: ReminderEvent | None = None,
) -> MonitoringSnapshot:
    return MonitoringSnapshot(
        monitoring_status=status,
        camera_status=camera,
        face_detected=face,
        total_blinks=blinks,
        time_since_last_blink_s=elapsed,
        timer_paused=not face,
        current_ear=0.28 if face else None,
        left_ear=0.28 if face else None,
        right_ear=0.28 if face else None,
        status_message="OK",
        reminder_event=reminder,
    )


def test_widget_is_frameless_and_always_on_top(qapp: QApplication) -> None:
    widget = FloatingWidget(initial_pos=(100, 120))
    flags = widget.windowFlags()
    assert bool(flags & Qt.WindowType.FramelessWindowHint)
    assert bool(flags & Qt.WindowType.WindowStaysOnTopHint)
    assert widget.x() == 100 and widget.y() == 120
    widget.close()


def test_widget_displays_live_stats_and_face_status(qapp: QApplication) -> None:
    widget = FloatingWidget()
    widget.apply_snapshot(_snapshot(blinks=12, elapsed=4.7, face=True))
    assert widget._blinks_value.text() == "12"
    assert widget._elapsed_value.text() == "4.7 s"
    assert "Detected" in widget._face_label.text()

    widget.apply_snapshot(
        _snapshot(status=MonitoringStatus.FACE_NOT_DETECTED, face=False, blinks=12, elapsed=4.7)
    )
    assert widget._status_label.text() == "No face"
    assert "Not detected" in widget._face_label.text()
    widget.close()


def test_widget_highlights_reminder_and_clears_on_blink(qapp: QApplication) -> None:
    widget = FloatingWidget(reminder_display_duration_s=5.0)
    widget.show()
    reminder = ReminderEvent(10.0, 8.5, "Time to blink — no blink detected for 8.5 s.")
    widget.apply_snapshot(_snapshot(blinks=3, elapsed=8.5, reminder=reminder))

    assert widget.is_reminder_active is True
    assert widget._card.property("reminder") == "true"
    assert widget._reminder_label.isVisible() is True
    assert "blink" in widget._reminder_label.text().lower()

    # Subsequent blink resets elapsed -> reminder highlight clears automatically.
    widget.apply_snapshot(_snapshot(blinks=4, elapsed=0.1, reminder=None))
    assert widget.is_reminder_active is False
    assert widget._card.property("reminder") == "false"
    assert widget._reminder_label.isVisible() is False
    widget.close()


def test_widget_shows_camera_unavailable_error(qapp: QApplication) -> None:
    widget = FloatingWidget()
    widget.apply_snapshot(
        _snapshot(
            status=MonitoringStatus.ERROR,
            camera=CameraStatus.UNAVAILABLE,
            face=False,
        )
    )
    assert widget._status_label.text() == "Camera err"
    assert "unavailable" in widget._face_label.text().lower()
    widget.close()


def test_click_opens_dashboard_and_drag_repositions_without_opening(qapp: QApplication) -> None:
    widget = FloatingWidget(initial_pos=(100, 100))
    opened: list[bool] = []
    moved: list[tuple[int, int]] = []
    widget.open_dashboard_requested.connect(lambda: opened.append(True))
    widget.position_changed.connect(lambda x, y: moved.append((x, y)))

    # Short click (no movement)
    press = QMouseEvent(
        QEvent.Type.MouseButtonPress,
        QPointF(20, 20),
        QPointF(120, 120),
        Qt.MouseButton.LeftButton,
        Qt.MouseButton.LeftButton,
        Qt.KeyboardModifier.NoModifier,
    )
    release = QMouseEvent(
        QEvent.Type.MouseButtonRelease,
        QPointF(20, 20),
        QPointF(120, 120),
        Qt.MouseButton.LeftButton,
        Qt.MouseButton.NoButton,
        Qt.KeyboardModifier.NoModifier,
    )
    widget.mousePressEvent(press)
    widget.mouseReleaseEvent(release)
    assert len(opened) == 1
    assert moved == []

    # Drag beyond drag threshold
    opened.clear()
    press_drag = QMouseEvent(
        QEvent.Type.MouseButtonPress,
        QPointF(20, 20),
        QPointF(120, 120),
        Qt.MouseButton.LeftButton,
        Qt.MouseButton.LeftButton,
        Qt.KeyboardModifier.NoModifier,
    )
    move_drag = QMouseEvent(
        QEvent.Type.MouseMove,
        QPointF(80, 60),
        QPointF(180, 160),
        Qt.MouseButton.NoButton,
        Qt.MouseButton.LeftButton,
        Qt.KeyboardModifier.NoModifier,
    )
    release_drag = QMouseEvent(
        QEvent.Type.MouseButtonRelease,
        QPointF(80, 60),
        QPointF(180, 160),
        Qt.MouseButton.LeftButton,
        Qt.MouseButton.NoButton,
        Qt.KeyboardModifier.NoModifier,
    )
    widget.mousePressEvent(press_drag)
    widget.mouseMoveEvent(move_drag)
    widget.mouseReleaseEvent(release_drag)
    assert opened == []
    assert moved == [(160, 140)]
    widget.close()
