"""Tests for MonitoringWorker power/CPU optimizations and reliability preservation."""

from __future__ import annotations

import os
import time
from dataclasses import replace

import numpy as np
import pytest
from PySide6.QtCore import QEventLoop, QObject, QTimer, Signal
from PySide6.QtWidgets import QApplication

from luma.config import (
    BlinkDetectionConfig,
    CameraConfig,
    FaceDetectionConfig,
    ReminderConfig,
    load_config,
)
from luma.models import BlinkEvent, EyeLandmarks, MonitoringStatus
from luma.ui.tray import LumaTrayController
from luma.workers.monitoring_worker import MonitoringWorker

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")


@pytest.fixture(scope="module")
def qapp() -> QApplication:
    app = QApplication.instance()
    if app is None:
        app = QApplication([])
    return app  # type: ignore[return-value]


def _make_eye_landmarks(vertical_opening: float) -> EyeLandmarks:
    """Create symmetric 6-point EyeLandmarks yielding EAR = vertical_opening / 10."""
    vo = vertical_opening / 2.0
    left = ((-5.0, 0.0), (-2.5, -vo), (2.5, -vo), (5.0, 0.0), (2.5, vo), (-2.5, vo))
    right = ((15.0, 0.0), (17.5, -vo), (22.5, -vo), (25.0, 0.0), (22.5, vo), (17.5, vo))
    return EyeLandmarks(left=left, right=right)


class _TaggedFakeCamera:
    """Produces numbered frames at a controlled pace and records release()."""

    def __init__(self, *, frame_interval_s: float = 0.01) -> None:
        self._frame_interval_s = frame_interval_s
        self._open = False
        self.released = False
        self.frames_read = 0
        self._base = np.zeros((480, 640, 3), dtype=np.uint8)

    @property
    def is_open(self) -> bool:
        return self._open

    def open(self) -> None:
        self._open = True
        self.released = False

    def read(self):
        if self._frame_interval_s > 0.0:
            time.sleep(self._frame_interval_s)
        self.frames_read += 1
        frame = self._base.copy()
        # Encode frame sequence id in pixel (0, 0) so we can verify stale-frame dropping
        frame[0, 0, 0] = self.frames_read % 256
        return frame

    def release(self) -> None:
        self._open = False
        self.released = True


class _ScriptedLandmarker:
    """Fake FaceLandmarker recording inference timestamps and frame IDs."""

    def __init__(self, fn) -> None:
        self._fn = fn
        self.opened = False
        self.closed = False
        self.calls: list[tuple[float, int]] = []

    def open(self) -> None:
        self.opened = True

    def detect_eyes(self, bgr_frame, timestamp_s: float):
        frame_id = int(bgr_frame[0, 0, 0])
        self.calls.append((timestamp_s, frame_id))
        return self._fn(len(self.calls), timestamp_s, frame_id)

    def close(self) -> None:
        self.closed = True


def _run_worker_for(worker: MonitoringWorker, duration_ms: int) -> None:
    loop = QEventLoop()
    QTimer.singleShot(duration_ms, loop.quit)
    loop.exec()
    worker.request_stop()
    assert worker.wait(5000) is True


def test_frame_dropping_latest_frame_and_active_throttling(qapp: QApplication) -> None:
    cfg = replace(
        load_config(),
        camera=CameraConfig(width=640, height=480, fps=15),
        face_detection=FaceDetectionConfig(
            active_inference_fps=12.0,
            no_face_inference_fps=4.0,
        ),
    )
    worker = MonitoringWorker(cfg)
    cam = _TaggedFakeCamera(frame_interval_s=0.008)  # ~125 FPS input
    open_eyes = _make_eye_landmarks(3.0)
    lm = _ScriptedLandmarker(lambda _idx, _ts, _fid: open_eyes)
    worker._camera = cam  # type: ignore[assignment]
    worker._landmarker = lm  # type: ignore[assignment]

    worker.start()
    _run_worker_for(worker, 500)

    assert cam.released is True
    assert lm.closed is True
    # Capture ran much faster than inference -> stale frames were dropped, not queued.
    assert worker.dropped_frames_count > 0
    assert worker.capture_count > worker.inference_count
    # At 12 FPS over ~0.5s, expect ~5–8 inferences (far below ~50–60 captured frames).
    assert 3 <= worker.inference_count <= 9
    # Every inference processed a newer frame id (monotonically increasing, gaps prove dropping).
    frame_ids = [fid for _, fid in lm.calls]
    assert frame_ids == sorted(frame_ids)
    assert frame_ids[-1] - frame_ids[0] >= len(frame_ids)


def test_adaptive_no_face_rate_and_restoration_without_false_blink(qapp: QApplication) -> None:
    cfg = replace(
        load_config(),
        face_detection=FaceDetectionConfig(
            active_inference_fps=15.0,
            no_face_inference_fps=4.0,
        ),
    )
    worker = MonitoringWorker(cfg)
    cam = _TaggedFakeCamera(frame_interval_s=0.01)

    # First 2 inferences: no face; then face returns open.
    open_eyes = _make_eye_landmarks(3.0)
    def _scripted(call_idx: int, _ts: float, _fid: int):
        return None if call_idx <= 3 else open_eyes

    lm = _ScriptedLandmarker(_scripted)
    worker._camera = cam  # type: ignore[assignment]
    worker._landmarker = lm  # type: ignore[assignment]

    blinks: list[BlinkEvent] = []
    snapshots = []
    worker.blink_detected.connect(blinks.append)
    worker.snapshot_ready.connect(snapshots.append)

    worker.start()
    _run_worker_for(worker, 950)

    # Check gap between no-face calls (~250ms for 4 FPS) vs restored active calls (~67ms for 15 FPS)
    assert len(lm.calls) >= 5
    no_face_gap = lm.calls[2][0] - lm.calls[1][0]
    restored_gap = lm.calls[-1][0] - lm.calls[-2][0]
    assert no_face_gap >= 0.18
    assert restored_gap < 0.13
    # Face loss + face return must not create a false blink.
    assert blinks == []
    assert any(s.monitoring_status is MonitoringStatus.FACE_NOT_DETECTED for s in snapshots)
    assert any(s.monitoring_status is MonitoringStatus.MONITORING for s in snapshots)


def test_background_monitoring_skips_preview_but_validates_blinks_and_reminders(
    qapp: QApplication,
) -> None:
    cfg = replace(
        load_config(),
        face_detection=FaceDetectionConfig(
            active_inference_fps=20.0,
            no_face_inference_fps=4.0,
        ),
        blink_detection=BlinkDetectionConfig(
            ear_threshold=0.21,
            ear_hysteresis=0.02,
            min_blink_duration_s=0.04,
            max_blink_duration_s=0.50,
            min_consecutive_closed_frames=2,
        ),
        reminder=ReminderConfig(threshold_seconds=0.15, cooldown_seconds=30.0),
    )
    worker = MonitoringWorker(cfg)
    worker.set_preview_enabled(False)  # Background mode (no preview rendering)
    cam = _TaggedFakeCamera(frame_interval_s=0.005)

    open_eyes = _make_eye_landmarks(3.0)    # EAR = 0.30
    closed_eyes = _make_eye_landmarks(1.2)  # EAR = 0.12

    # First 5 inferences: open (triggers 0.15s reminder), then 3 closed frames, then open -> 1 valid blink
    def _scripted(call_idx: int, _ts: float, _fid: int):
        if call_idx in (6, 7, 8):
            return closed_eyes
        return open_eyes

    lm = _ScriptedLandmarker(_scripted)
    worker._camera = cam  # type: ignore[assignment]
    worker._landmarker = lm  # type: ignore[assignment]

    frames_emitted = []
    blinks: list[BlinkEvent] = []
    snapshots = []
    worker.frame_ready.connect(frames_emitted.append)
    worker.blink_detected.connect(blinks.append)
    worker.snapshot_ready.connect(snapshots.append)

    worker.start()
    _run_worker_for(worker, 750)

    # Preview rendering was completely skipped in background mode.
    assert frames_emitted == []
    # Authoritative blink was detected with valid duration >= min_blink_duration_s.
    assert len(blinks) >= 1
    assert 0.04 <= blinks[0].duration_s <= 0.50
    # Reminder also triggered cleanly in background mode.
    assert any(s.reminder_event is not None for s in snapshots)
    assert cam.released is True
    assert lm.closed is True


def test_tray_icon_caches_icons_and_skips_redundant_updates(qapp: QApplication) -> None:
    class _CountingTray(QObject):
        activated = Signal(object)

        def __init__(self, icon, parent=None) -> None:
            super().__init__(parent)
            self.set_icon_calls = 0
            self.set_tooltip_calls = 0

        def setToolTip(self, text: str) -> None:
            self.set_tooltip_calls += 1

        def setContextMenu(self, menu) -> None:
            pass

        def setIcon(self, icon) -> None:
            self.set_icon_calls += 1

        def show(self) -> None:
            pass

        def hide(self) -> None:
            pass

    created: list[_CountingTray] = []
    tray_ctrl = LumaTrayController(
        availability_check=lambda: True,
        tray_factory=lambda icon, parent=None: (created.append(_CountingTray(icon, parent)), created[-1])[1],
    )
    tray_ctrl.initialize()

    # Repeated identical updates must NOT call setIcon or setToolTip again.
    for _ in range(10):
        tray_ctrl.update_state(
            monitoring_running=True,
            widget_enabled=False,
            widget_visible=False,
            tooltip="Luma — Monitoring (5 blinks)",
            icon_state="active",
        )

    # initialize() sets "Luma — Idle" once; first update sets "Luma — Monitoring (5 blinks)" once;
    # remaining 9 identical updates must be skipped.
    assert created[0].set_icon_calls == 1
    assert created[0].set_tooltip_calls == 2
